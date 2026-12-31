package com.hakkanshah.wingman.feedback

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.os.StatFs
import com.hakkanshah.wingman.BuildConfig
import com.hakkanshah.wingman.capture.CaptureState
import com.hakkanshah.wingman.core.ai.HealthTracker
import com.hakkanshah.wingman.core.ai.ProviderConfig
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.core.report.Report
import com.hakkanshah.wingman.core.report.Report.Section
import com.hakkanshah.wingman.data.ProviderStore
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.SettingsStore
import com.hakkanshah.wingman.ui.SystemAccess
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Puts together what helps to find a problem. It is made when the user asks for it and goes nowhere by itself. */
@Singleton
class Reporter @Inject constructor(
    @ApplicationContext private val app: Context,
    private val settings: SettingsStore,
    private val providers: ProviderStore,
    private val health: HealthTracker,
    private val capture: CaptureState,
) {
    suspend fun report(): Report = withContext(Dispatchers.IO) {
        val s = settings.settings.first()
        val list = providers.current()
        Report.of(
            listOf(
                Section("Checks", Checks.of(app, SystemAccess.check(app), s, capture).map { (if (it.problem) "! " else "") + "${it.name}: ${it.text}" }),
                Section("Phone", phone()),
                Section("Settings", choices(s)),
                Section("Providers", list.filter { it.enabled || it.complete }.map(::provider).ifEmpty { listOf("None set up") }),
                Section("When Wingman was closed", exits()),
                Section("Log", Journal.entries().asReversed().map { "${time(it.at)}  ${it.text}" + if (it.times > 1) "  (${it.times} times)" else "" }),
            ),
            list.flatMap { c -> c.keys.map { it.key } + c.apiKey + c.accountId }.filter { it.isNotBlank() },
        )
    }

    /** As the file that is attached to the mail. */
    suspend fun file(): File = withContext(Dispatchers.IO) { val text = report().text(); File(folder().apply { mkdirs() }, "wingman-report.txt").apply { writeText(text) } }

    fun forget() { folder().deleteRecursively(); Journal.clear() }

    private fun folder() = File(app.cacheDir, "report")

    private fun phone(): List<String> {
        val screen = app.resources.displayMetrics
        val look = app.resources.configuration
        val memory = ActivityManager.MemoryInfo().also { app.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        val disk = StatFs(Environment.getDataDirectory().path)
        val power = app.getSystemService(PowerManager::class.java)
        return listOf(
            "Made on: ${time(System.currentTimeMillis())}",
            "Model: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE})",
            "Android: ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT}, security patch ${Build.VERSION.SECURITY_PATCH}",
            "System: ${Build.DISPLAY}",
            "Processor: ${Build.SUPPORTED_ABIS.firstOrNull()}",
            "Screen: ${screen.widthPixels} x ${screen.heightPixels}, ${screen.densityDpi} dpi, text size ${look.fontScale}",
            "Language: ${look.locales[0].toLanguageTag()}",
            "Memory: ${memory.availMem / MB} of ${memory.totalMem / MB} MB free",
            "Storage: ${disk.availableBytes / MB} MB free",
            "Battery saver: ${if (power.isPowerSaveMode) "on" else "off"}, battery limits for Wingman: ${if (power.isIgnoringBatteryOptimizations(app.packageName)) "off" else "on"}",
            "Wingman: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        )
    }

    private fun choices(s: Settings) = listOf(
        "Apps: ${s.enabledPackages.sorted().joinToString().ifEmpty { "none" }}",
        "Paused: ${s.paused}, notifications: ${s.readNotifications}, summaries: ${s.autoSummary}",
        "Button: ${s.bubble}, size ${s.bubbleSizeDp}, suggest first: ${s.peek}, send on tap: ${s.sendOnTap}",
        "Chat sent: ${s.tokenBudget}, other providers: ${s.allowFallback}, keeps messages: ${if (s.retentionDays == 0) "always" else "${s.retentionDays} days"}",
        "Sounds: ${s.sounds.label}, vibration: ${s.haptics}, theme: ${s.theme.name.lowercase()}",
    )

    private fun provider(c: ProviderConfig): String {
        val h = health.of(c.id)
        val state = when { !c.usable -> "not ready"; h.needsAttention -> "needs attention"; !h.available(System.currentTimeMillis()) -> "resting"; else -> "ready" }
        // The address of an own server is the user's business.
        val model = if (c.id == ProviderId.CUSTOM) "own server" else c.model
        return "${c.id.label}: $model, $state, ${c.keys.size} keys" + h.lastError?.let { ", last problem: ${if (c.id == ProviderId.CUSTOM) it.replace(c.model, "own model") else it}" }.orEmpty()
    }

    /** Why Android ended the app before. This is what tells "it keeps switching off" from a crash. */
    private fun exits(): List<String> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val all = try { app.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(app.packageName, 0, 12) } catch (_: RuntimeException) { return emptyList() }
        return all.map { "${time(it.timestamp)}  ${why(it.reason)}" }
    }

    private fun why(reason: Int) = when (reason) {
        ApplicationExitInfo.REASON_ANR -> "did not answer"
        ApplicationExitInfo.REASON_CRASH -> "crashed"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "crashed outside of its own code"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "the phone was out of memory"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "used too much battery or memory"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "closed by the user"
        ApplicationExitInfo.REASON_USER_STOPPED -> "stopped by the user"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "a permission was changed"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "could not start"
        ApplicationExitInfo.REASON_EXIT_SELF -> "closed itself"
        ApplicationExitInfo.REASON_SIGNALED -> "ended by the system"
        else -> "other reason ($reason)"
    }

    private fun time(at: Long): String = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date(at))

    private companion object { const val MB = 1024 * 1024L }
}
