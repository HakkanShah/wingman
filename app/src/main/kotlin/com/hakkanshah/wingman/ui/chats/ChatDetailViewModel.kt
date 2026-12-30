package com.hakkanshah.wingman.ui.chats

import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.flowOn
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hakkanshah.wingman.core.ai.NoProviderException
import com.hakkanshah.wingman.core.capture.ParsedExport
import com.hakkanshah.wingman.core.capture.WhatsAppExportParser
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.core.memory.StyleProfile
import com.hakkanshah.wingman.core.model.HistoryCoverage
import com.hakkanshah.wingman.data.ConversationRepository
import com.hakkanshah.wingman.data.Exporter
import com.hakkanshah.wingman.data.db.ConversationEntity
import com.hakkanshah.wingman.data.db.MemoryEntity
import com.hakkanshah.wingman.data.db.MessageEntity
import com.hakkanshah.wingman.data.db.WingmanDatabase
import com.hakkanshah.wingman.engine.ContextPreview
import com.hakkanshah.wingman.engine.ReplyEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ChatDetailState(
    val chat: ConversationEntity? = null,
    val messages: List<MessageEntity> = emptyList(),
    val total: Int = 0,
    val memories: List<MemoryEntity> = emptyList(),
    val coverage: HistoryCoverage = HistoryCoverage.NONE,
    val style: StyleProfile = StyleProfile(),
    val loaded: Boolean = false,
)

data class PendingImport(val export: ParsedExport, val fileName: String)

@HiltViewModel
class ChatDetailViewModel @Inject constructor(
    saved: SavedStateHandle,
    @ApplicationContext private val app: Context,
    private val db: WingmanDatabase,
    private val repo: ConversationRepository,
    private val engine: ReplyEngine,
) : ViewModel() {
    private val id: Long = checkNotNull(saved["id"])
    private val shown = MutableStateFlow(200)
    val notice = MutableStateFlow<String?>(null)
    val busy = MutableStateFlow(false)
    val pending = MutableStateFlow<PendingImport?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val messages = shown.flatMapLatest { db.messages().observeRecent(id, it) }

    val state = combine(
        db.conversations().observe(id), messages, db.messages().observeCount(id), db.memories().observe(id),
        db.messages().observeSources(id).map { HistoryCoverage.of(it.toSet()) },
    ) { c, m, n, mem, cov -> ChatDetailState(c, m, n, mem, cov, loaded = true) }
        // Reading how the user writes takes a while in a long chat, so the page does not wait for it.
        .combine(db.messages().observeCount(id).map { engine.style(id) }.flowOn(Dispatchers.Default).onStart { emit(StyleProfile()) }) { s, style -> s.copy(style = style) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ChatDetailState())

    fun showMore() { shown.value += 400 }
    fun setCapture(on: Boolean) = act { db.conversations().setCapture(id, on) }
    fun setPreferences(text: String) = act { db.conversations().setPreferences(id, text.trim().take(600).ifEmpty { null }) }
    fun setTone(tone: Tone?) = act { db.conversations().setTone(id, tone?.name) }
    fun deleteMessage(m: MessageEntity) = act { db.messages().delete(m.id); db.conversations().refreshPreview(id) }
    fun addMemory(text: String) = act { if (text.isNotBlank()) repo.addCorrection(id, text.trim().take(300)) }
    fun editMemory(m: MemoryEntity, text: String) = act { if (text.isBlank()) db.memories().delete(m.id) else db.memories().edit(m.id, text.trim().take(300)) }
    fun deleteMemory(m: MemoryEntity) = act { db.memories().delete(m.id) }
    fun clearSummary() = act { db.conversations().setSummary(id, null, 0) }
    fun delete(then: () -> Unit) = act { repo.delete(id); then() }

    fun summarize() = work {
        notice.value = try {
            if (engine.summarizeNow(id)) "Summary updated" else "There is nothing new to add to the summary"
        } catch (e: NoProviderException) {
            e.attempts.lastOrNull()?.let { "${it.provider.label}: ${it.reason}" } ?: "No provider is ready. Check AI providers."
        }
    }

    fun export(to: Uri) = work {
        notice.value = try {
            Exporter(db).export(app.contentResolver.openOutputStream(to) ?: throw IOException(), id)
            "Chat exported"
        } catch (_: IOException) { "The file could not be written" }
    }

    fun openImport(from: Uri) = work {
        try {
            val name = app.contentResolver.query(from, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (!c.moveToFirst()) return@use "" else {
                    if (c.getLong(1) > MAX_IMPORT) { notice.value = "That file is larger than 30 MB. Export the chat without media."; return@work }
                    c.getString(0).orEmpty()
                }
            }.orEmpty()
            val parsed = withContext(Dispatchers.IO) { app.contentResolver.openInputStream(from)?.bufferedReader()?.use { r -> WhatsAppExportParser.parse(r.lineSequence()) } }
            if (parsed == null || parsed.lines.isEmpty()) notice.value = "No messages found. Pick the .txt file from WhatsApp's Export chat, without media."
            else pending.value = PendingImport(parsed, name)
        } catch (_: IOException) { notice.value = "The file could not be read" } catch (_: SecurityException) { notice.value = "Android did not allow reading that file" }
    }

    fun confirmImport(me: String) {
        val p = pending.value ?: return
        pending.value = null
        work {
            val added = repo.import(id, p.export, me)
            engine.forget()
            notice.value = if (added == 0) "All of those messages were already here" else "%,d messages added".format(added)
        }
    }

    private fun act(block: suspend () -> Unit) = viewModelScope.launch { block() }

    private fun work(block: suspend () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try { block() } catch (e: CancellationException) { throw e } finally { busy.value = false }
        }
    }

    private companion object { const val MAX_IMPORT = 30L * 1024 * 1024 }
}

@HiltViewModel
class ContextViewModel @Inject constructor(saved: SavedStateHandle, engine: ReplyEngine) : ViewModel() {
    val preview = MutableStateFlow<ContextPreview?>(null)
    init { viewModelScope.launch { preview.value = runCatching { engine.preview(checkNotNull(saved["id"])) }.getOrNull() } }
}
