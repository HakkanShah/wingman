package com.hakkanshah.wingman.ui.chats

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Box
import com.hakkanshah.wingman.ui.brand.AppLogo
import com.hakkanshah.wingman.ui.components.scrolled
import com.hakkanshah.wingman.ui.components.underTitle
import com.hakkanshah.wingman.ui.components.pageEnds
import com.hakkanshah.wingman.ui.components.inset
import com.hakkanshah.wingman.ui.components.pane
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.rememberLazyListState
import com.hakkanshah.wingman.ui.theme.Soft
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hakkanshah.wingman.core.model.Platform
import com.hakkanshah.wingman.data.db.ConversationRow
import com.hakkanshah.wingman.data.db.WingmanDatabase
import com.hakkanshah.wingman.ui.components.Empty
import com.hakkanshah.wingman.ui.components.Field
import com.hakkanshah.wingman.ui.components.Monogram
import com.hakkanshah.wingman.ui.components.Screen
import com.hakkanshah.wingman.ui.components.Tabs
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class ChatsViewModel @Inject constructor(db: WingmanDatabase) : ViewModel() {
    val query = MutableStateFlow("")
    val platform = MutableStateFlow<Platform?>(null)

    @OptIn(ExperimentalCoroutinesApi::class)
    val chats = combine(query, platform) { q, p -> q.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") to p }
        .flatMapLatest { (q, p) -> db.conversations().list(q, p, 500) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

@Composable
fun ChatsScreen(onBack: () -> Unit, vm: ChatsViewModel = hiltViewModel(), onOpen: (Long) -> Unit) {
    val query by vm.query.collectAsStateWithLifecycle()
    val platform by vm.platform.collectAsStateWithLifecycle()
    val chats by vm.chats.collectAsStateWithLifecycle()
    ChatsLayout(query, { vm.query.value = it }, platform, { vm.platform.value = it }, chats, onBack, onOpen)
}

@Composable
fun ChatsLayout(query: String, onQuery: (String) -> Unit, platform: Platform?, onPlatform: (Platform?) -> Unit, chats: List<ConversationRow>?, onBack: () -> Unit, onOpen: (Long) -> Unit) = Screen("Chats", onBack) {
    // The field owns its text. Going through the view model and back could lose fast typing.
    var typed by rememberSaveable { mutableStateOf(query) }
    Field(typed, { typed = it; onQuery(it) }, "", Modifier.padding(horizontal = Space.edge).padding(top = Space.hair, bottom = Space.snug), placeholder = "Search by name or message")
    Tabs(listOf(null to "All") + Platform.entries.map { it to it.label }, platform, onSelect = onPlatform)
    val list = rememberLazyListState()
    // A new filter starts at its first chat.
    LaunchedEffect(platform) { list.scrollToItem(0) }
    LazyColumn(Modifier.fillMaxSize().imePadding().underTitle { list.scrolled() }, list, pageEnds(), verticalArrangement = Arrangement.spacedBy(Space.tight)) {
        if (chats != null && chats.isEmpty()) item {
            if (query.isBlank()) Empty("No chats yet", "Open a chat in an app you turned on. It shows up here once Wingman has read it.", Modifier.inset())
            else Empty("No match", "Nothing found for “$query”.", Modifier.inset())
        }
        items(chats.orEmpty(), key = { it.id }, contentType = { "chat" }) { ChatRow(it, Modifier.animateItem().pane(Soft.card)) { onOpen(it.id) } }
    }
}

@Composable
fun ChatRow(row: ConversationRow, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = LocalWing.current
    Row(modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = Space.inset, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box {
            Monogram(row.title)
            AppLogo(row.platform, 18.dp, Modifier.align(Alignment.BottomEnd).offset(x = 3.dp, y = 3.dp))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.title, Modifier.weight(1f).padding(end = Space.snug), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(remember(row.lastMessageAt) { shortTime(row.lastMessageAt) }, style = Type.small, color = c.muted)
            }
            Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(remember(row.preview) { row.preview.replace('\n', ' ').ifBlank { "No messages yet" } }, Modifier.weight(1f), style = Type.small, color = c.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!row.captureEnabled) Text("Memory off", Modifier.padding(start = Space.snug), style = Type.small, color = c.muted)
            }
        }
    }
}

fun shortTime(at: Long): String = if (at == 0L) "" else
    DateUtils.getRelativeTimeSpanString(at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_ALL).toString()
