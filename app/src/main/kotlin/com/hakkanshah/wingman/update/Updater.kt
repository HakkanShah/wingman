package com.hakkanshah.wingman.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.os.Build
import com.hakkanshah.wingman.feedback.Journal
import com.hakkanshah.wingman.BuildConfig
import com.hakkanshah.wingman.capture.CaptureState
import com.hakkanshah.wingman.core.ai.HttpClients
import com.hakkanshah.wingman.core.update.Release
import com.hakkanshah.wingman.core.update.ReleaseFeed
import com.hakkanshah.wingman.ui.MainActivity
import com.hakkanshah.wingman.ui.SystemAccess
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class Stage { CURRENT, AVAILABLE, DOWNLOADING, READY, INSTALLING }

data class UpdateState(
    val stage: Stage = Stage.CURRENT,
    /** The newest version known. In [Stage.CURRENT] it is the one that is running, if its notes are known. */
    val release: Release? = null,
    val progress: Float = 0f,
    val checking: Boolean = false,
    val checkedAt: Long = 0,
    val problem: String? = null,
    val auto: Boolean = true,
    val offered: Boolean = true,
)

/** Finds new versions, fetches them and hands them to Android. The only class that knows the whole way of an update. */
@Singleton
class Updater @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scope: CoroutineScope,
    private val store: UpdateStore,
    private val notices: UpdateNotices,
    private val capture: CaptureState,
) {
    private val feed = ReleaseFeed(BuildConfig.RELEASES, HttpClients.create())
    private val folder = File(context.noBackupFilesDir, "update")
    private val busy = Mutex()
    private var work: Job? = null

    /** The download that is running, whoever asked for it. */
    @Volatile private var fetching: Job? = null

    /** The install that was handed to Android last. */
    @Volatile private var session = -1

    /** The app is on screen, so it can speak for itself and need not send notifications. */
    @Volatile private var visible = false

    /** Android is asking the user to confirm. */
    @Volatile private var asking = false

    private val _state = MutableStateFlow(initial())
    val state: StateFlow<UpdateState> = _state

    private fun initial(): UpdateState {
        val r = store.release
        val stage = when {
            r == null || !r.newerThan(BuildConfig.VERSION_NAME) -> Stage.CURRENT
            file(r).length() == r.size -> Stage.READY
            else -> Stage.AVAILABLE
        }
        return UpdateState(stage, r?.takeIf { stage != Stage.CURRENT || it.version == BuildConfig.VERSION_NAME }, checkedAt = store.checkedAt, auto = store.auto, offered = store.offered)
    }

    private fun file(r: Release) = File(folder, "${r.sha256}.apk")

    /** Whether Android lets the app replace itself without asking each time. */
    fun quiet() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SystemAccess.mayInstall(context)

    fun setAuto(on: Boolean) { store.auto = on; _state.update { it.copy(auto = on) } }

    fun answerOffer() { store.offered = true; _state.update { it.copy(offered = true) } }

    /** The app has come to the front. */
    fun shown() {
        visible = true
        notices.clear()
        if (asking) { asking = false; _state.update { if (it.stage == Stage.INSTALLING) it.copy(stage = Stage.READY) else it } }
        val goOn = store.wanted
        store.wanted = false
        if (goOn && SystemAccess.mayInstall(context)) update()
        else if (System.currentTimeMillis() - store.checkedAt > RECENT) check()
    }

    fun hidden() { visible = false }

    fun check() {
        if (work?.isActive == true) return
        work = scope.launch {
            _state.update { it.copy(checking = true, problem = null) }
            try { busy.withLock { look() } } catch (_: IOException) { ensureActive(); _state.update { it.copy(problem = NO_ANSWER) } } finally { _state.update { it.copy(checking = false) } }
        }
    }

    /** Everything after the tap on "Update": fetch, then install. */
    fun update() {
        // A tap on "Update" is worth more than a check that happens to be running.
        if (_state.value.checking) work?.cancel() else if (work?.isActive == true) return
        val r = _state.value.release?.takeIf { it.newerThan(BuildConfig.VERSION_NAME) } ?: return
        work = scope.launch {
            try {
                busy.withLock {
                    _state.update { it.copy(problem = null) }
                    fetch(r)
                    when {
                        // The user has gone elsewhere meanwhile. Android would not show its question now.
                        !visible && !quiet() -> { store.announced = r.version; notices.ready(r) }
                        !SystemAccess.mayInstall(context) -> { store.wanted = true; SystemAccess.openInstalls(context) }
                        else -> {
                            // Open again afterwards, but only for someone who is still here.
                            if (visible) store.startedAt = System.currentTimeMillis()
                            install(r)
                        }
                    }
                }
            } catch (_: IOException) {
                ensureActive()
                _state.update { if (it.release != r) it else it.copy(stage = if (file(r).exists()) Stage.READY else Stage.AVAILABLE, problem = "The download stopped. Check your connection and try again.") }
            }
        }
    }

    fun cancel() {
        if (_state.value.stage != Stage.DOWNLOADING) return
        work?.cancel()
        fetching?.cancel()
    }

    /** Called now and then while the app is not in use. Returns false to be called again soon. */
    suspend fun background(): Boolean = busy.withLock {
        val r = look() ?: return true
        val quietly = store.auto && store.refused != r.version && quiet()
        val metered = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered
        if (store.auto && !metered) {
            // Without the file there is still something to tell.
            try { fetch(r) } catch (_: IOException) { currentCoroutineContext().ensureActive() }
        }
        if (quietly && _state.value.stage == Stage.READY) {
            // Replacing the app closes it, so wait until nobody is looking at it or at a chat it helps in.
            if (visible || capture.chat.value != null) return false
            install(r)
            return true
        }
        if (!visible && store.announced != r.version) { store.announced = r.version; notices.available(r) }
        true
    }

    /** Asks for the newest release. Returns it if it is newer than this app. */
    private suspend fun look(): Release? {
        val r = feed.latest()
        store.checkedAt = System.currentTimeMillis()
        // The release this app came from is kept, for its notes.
        if (r != null && r != store.release && (r.newerThan(BuildConfig.VERSION_NAME) || r.version == BuildConfig.VERSION_NAME)) store.release = r
        val next = initial()
        _state.update { if (it.stage == Stage.INSTALLING) it else next.copy(checking = it.checking) }
        withContext(Dispatchers.IO) { folder.listFiles()?.forEach { f -> if (next.stage == Stage.CURRENT || f != next.release?.let(::file)) f.delete() } }
        return next.release?.takeIf { next.stage != Stage.CURRENT }
    }

    private suspend fun fetch(r: Release) {
        val to = file(r)
        val before = _state.value.stage
        // Everything may have been erased meanwhile. Then there is nothing left to report on.
        fun move(change: (UpdateState) -> UpdateState) = _state.update { if (it.release != r) it else change(it) }
        try {
            val there = withContext(Dispatchers.IO) { folder.mkdirs(); ReleaseFeed.matches(to, r) }
            if (!there) {
                move { it.copy(stage = Stage.DOWNLOADING, progress = 0f) }
                var last = 0
                coroutineScope {
                    val download = async { feed.download(r, to) { p -> val now = (p * 100).toInt(); if (now != last) { last = now; move { it.copy(progress = p) } } } }
                    fetching = download
                    download.await()
                }
            }
            move { it.copy(stage = Stage.READY) }
        } catch (e: CancellationException) {
            move { it.copy(stage = Stage.AVAILABLE) }
            currentCoroutineContext().ensureActive()
            throw IOException("Cancelled", e) // Only the download was, not what it was for.
        } catch (e: IOException) {
            move { it.copy(stage = if (before == Stage.READY) Stage.AVAILABLE else before) }
            throw e
        }
    }

    /** Hands the file to Android, which checks that it is signed with the same key as this app. */
    private suspend fun install(r: Release) = withContext(Dispatchers.IO) {
        _state.update { it.copy(stage = Stage.INSTALLING) }
        val installer = context.packageManager.packageInstaller
        try {
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(r.size)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val id = installer.createSession(params)
            session = id
            installer.mySessions.filter { it.sessionId != id }.forEach { runCatching { installer.abandonSession(it.sessionId) } }
            installer.openSession(id).use { s ->
                s.openWrite("wingman", 0, r.size).use { out -> file(r).inputStream().use { it.copyTo(out) }; s.fsync(out) }
                // Android fills in the result, so this one has to be mutable. It is addressed to our own receiver only.
                val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val answer = PendingIntent.getBroadcast(context, 0, Intent(context, UpdateReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or mutable)
                s.commit(answer.intentSender)
            }
        } catch (e: IOException) {
            failed(e.message)
        } catch (e: SecurityException) {
            failed(e.message)
        }
    }

    /** Whether an answer is about the current install. One that was given up also answers, later. */
    fun owns(id: Int) = session == -1 || id == session

    /** Android wants the user to confirm the install. */
    fun confirm(question: Intent) {
        val r = _state.value.release ?: return
        if (visible) {
            asking = true
            try { context.startActivity(question.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: RuntimeException) { failed(e.message) }
        } else {
            // Nobody is there to confirm. From now on this version waits for the user.
            store.refused = r.version
            _state.update { it.copy(stage = Stage.READY) }
            store.announced = r.version
            notices.ready(r)
        }
    }

    fun failed(reason: String?, cancelled: Boolean = false) {
        asking = false
        store.startedAt = 0
        val r = _state.value.release
        if (!cancelled) Journal.note("Update not installed")
        _state.update { it.copy(stage = Stage.READY, problem = if (cancelled) null else "Android could not install the update." + reason?.let { why -> "\n$why" }.orEmpty()) }
        if (!cancelled && !visible && r != null) { store.refused = r.version; if (store.announced != r.version) { store.announced = r.version; notices.ready(r) } }
    }

    /** Runs in the new version, right after it replaced the old one. */
    fun replaced() {
        val mine = System.currentTimeMillis() - store.startedAt < REOPEN
        store.startedAt = 0
        folder.deleteRecursively()
        notices.clear()
        val r = store.release?.takeIf { it.version == BuildConfig.VERSION_NAME } ?: return
        notices.updated(r)
        // Allowed because Wingman may display over other apps. If it is not, the notification is the way back.
        if (mine && SystemAccess.check(context).overlay) runCatching { context.startActivity(notices.open(MainActivity.UPDATES)) }
    }

    fun clear() { work?.cancel(); fetching?.cancel(); folder.deleteRecursively(); store.clear(); _state.value = initial() }

    private companion object {
        const val RECENT = 15 * 60_000L
        const val REOPEN = 5 * 60_000L
        const val NO_ANSWER = "Couldn't check for updates. Check your connection and try again."
    }
}
