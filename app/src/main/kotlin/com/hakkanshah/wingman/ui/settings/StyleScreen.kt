package com.hakkanshah.wingman.ui.settings

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hakkanshah.wingman.core.context.Spice
import com.hakkanshah.wingman.core.context.Tone
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.ui.components.ChoiceRow
import com.hakkanshah.wingman.ui.components.LocalBar
import com.hakkanshah.wingman.ui.components.SwitchRow
import com.hakkanshah.wingman.ui.home.SheetEdge
import com.hakkanshah.wingman.ui.home.TopCover
import com.hakkanshah.wingman.ui.theme.Flare
import com.hakkanshah.wingman.ui.theme.Ink
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Soft
import com.hakkanshah.wingman.ui.theme.Space
import com.hakkanshah.wingman.ui.theme.Type
import kotlin.math.abs
import kotlinx.coroutines.launch

/** A way of talking as a colour, with one message answered that way. The examples are written here, no provider is asked. */
private class Look(val color: Color, val ink: Color, val about: String, val english: String, val hinglish: String)

private val Bone = Color(0xFFF6F6F4)
private fun look(tone: Tone) = when (tone) {
    Tone.NATURAL -> Look(Flare, Ink, "Your words, your spelling, your length", "yeah for sure, 8 works. you get the snacks", "haan pakka, 8 baje. snacks tu laana")
    Tone.SHORT -> Look(Color(0xFFFFC533), Ink, "A few words and done", "yep, 8", "haan, 8 baje")
    Tone.FUNNY -> Look(Color(0xFFFF86BC), Ink, "Light, never forced", "only if I can blame you when we lose", "aa raha hu, haare toh tu manhoos")
    Tone.SARCASTIC -> Look(Color(0xFF3CC08A), Ink, "Playful, never cruel", "no no, I'd much rather fold laundry", "nahi nahi, main toh kapde dhone wala tha")
    Tone.SAVAGE -> Look(Color(0xFF7E0F22), Bone, "A roast between friends", "coming. someone there has to know football", "aa raha hu, kisi ko toh match samajh aana chahiye")
    Tone.CASUAL -> Look(Color(0xFF67BDFF), Ink, "Relaxed and friendly", "yeah I'm in, see you around 8", "haan chalo, 8 baje milte hain")
    Tone.POLITE -> Look(Color(0xFF2F49D8), Bone, "Warm and courteous", "I'd love to, thank you. Can I bring anything?", "Zaroor, bulane ke liye shukriya. Kuch leke aau?")
    Tone.DIRECT -> Look(Color(0xFFC9EB4E), Ink, "Straight to the point", "Coming. 8 pm. Save me a seat.", "Aa raha hu. 8 baje. Seat rakhna.")
    Tone.PROFESSIONAL -> Look(Color(0xFF0E5559), Bone, "Clear, without stiffness", "Yes, I'll be there at 8. See you then.", "Ji, 8 baje milte hain. Dhanyavaad.")
}

@Composable
fun StyleScreen(vm: SettingsViewModel = hiltViewModel()) {
    val s by vm.settings.collectAsStateWithLifecycle()
    StyleLayout(s, vm::update)
}

/** How replies sound. Every way of talking fills the page with its colour, and a swipe picks the next one. */
@Composable
fun StyleLayout(s: Settings, update: ((Settings) -> Settings) -> Unit) {
    val c = LocalWing.current
    val pager = rememberPagerState(s.tone.ordinal) { Tone.entries.size }
    val looks = remember { Tone.entries.map(::look) }
    PickBySwipe(pager, s, update)

    val density = LocalDensity.current
    // The settings below have to show, or nobody would look for them. Large text is fitted into what is left.
    val tall = LocalConfiguration.current.screenHeightDp
    val height = ((tall * .62f).coerceIn(430f, 620f) * density.fontScale.coerceIn(1f, 1.35f)).coerceAtMost(maxOf(tall * .66f, 320f)).dp
    val scroll = rememberScrollState()
    val covered by remember { derivedStateOf { scroll.value > with(density) { (height - 60.dp).toPx() } } }
    BarIcons(dark = if (covered) !c.dark else looks[pager.targetPage].ink == Ink, rest = !c.dark)

    /** Between two pages the colour is between their colours, too. */
    fun mixed(of: (Look) -> Color): Color {
        val at = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, looks.lastIndex.toFloat())
        val i = at.toInt()
        return lerp(of(looks[i]), of(looks[(i + 1).coerceAtMost(looks.lastIndex)]), at - i)
    }
    Box(Modifier.fillMaxSize().background(c.sheet)) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().height(height).drawBehind {
                val color = mixed { it.color }
                drawRect(color)
                drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = .20f), Color.Transparent), Offset(size.width * .95f, size.height * .06f), size.width * .95f))
            }) {
                HorizontalPager(pager, Modifier.fillMaxSize()) { page -> TonePage(Tone.entries[page], looks[page]) }
                BasicText("Style", Modifier.statusBarsPadding().padding(start = Space.edge, top = Space.snug).semantics { heading() }, style = Type.hero, color = { mixed { it.ink } })
                Dots(pager, { mixed { it.ink } }, Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 68.dp))
                SheetEdge(Modifier.align(Alignment.BottomCenter))
            }
            Column(Modifier.padding(horizontal = Space.edge)) {
                SwitchRow("Suggest before I ask", s.peek, detail = "The W opens with a reply when a new message arrives in an open chat. Each one sends that chat to your AI provider and uses a request.") { on -> update { it.copy(peek = on) } }
                SwitchRow("Send when I tap a reply", s.sendOnTap, detail = "A tap also presses send, so check the reply first. If you had already typed something, or it has a gap like [time], it waits for you.") { on -> update { it.copy(sendOnTap = on) } }
                ChoiceRow("Slang and swearing", Spice.entries.map { it to it.label }, s.spice, "Unfiltered is for adults. Your AI provider may still refuse some things.") { x -> update { it.copy(spice = x) } }
                ChoiceRow("Language", LANGUAGES, s.replyLanguage) { l -> update { it.copy(replyLanguage = l) } }
            }
            Spacer(Modifier.navigationBarsPadding().height(Space.wide + LocalBar.current))
        }
        TopCover(c.sheet, covered)
    }
}

/** Saves the way of talking the pages come to rest on, and follows when it is changed somewhere else. */
@Composable
private fun PickBySwipe(pager: PagerState, s: Settings, update: ((Settings) -> Settings) -> Unit) {
    val now by rememberUpdatedState(s)
    val save by rememberUpdatedState(update)
    val touch = LocalHapticFeedback.current
    // Saving takes a moment. Until it is done the old value must not pull the pages back.
    var saving by remember { mutableStateOf<Tone?>(null) }
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { page ->
            val tone = Tone.entries[page]
            if (tone == (saving ?: now.tone)) return@collect
            saving = tone
            if (now.haptics) touch.performHapticFeedback(HapticFeedbackType.SegmentTick)
            save { it.copy(tone = tone) }
        }
    }
    LaunchedEffect(s.tone) {
        if (saving != null) { if (saving == s.tone) saving = null }
        else if (pager.settledPage != s.tone.ordinal) pager.scrollToPage(s.tone.ordinal)
    }
}

@Composable
private fun TonePage(tone: Tone, look: Look) {
    val indian = LocalConfiguration.current.locales[0].country == "IN"
    val soft = look.ink.copy(alpha = .78f)
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = Space.edge).padding(top = 76.dp, bottom = 52.dp)) {
        Text(if (indian) "To “raat ko match dekhne aa raha hai?”" else "To “coming over for the match tonight?”", style = Type.body.copy(fontSize = 15.sp), color = soft)
        Box(Modifier.weight(1f).padding(top = Space.tight, bottom = Space.snug)) {
            BasicText(
                if (indian) look.hinglish else look.english, style = Type.hero.copy(color = look.ink, lineHeight = 1.06.em, letterSpacing = (-0.04).em),
                autoSize = TextAutoSize.StepBased(20.sp, 50.sp, 1.sp),
            )
        }
        Text(tone.label, style = Type.title, color = look.ink)
        Text(look.about, Modifier.padding(top = 2.dp), style = Type.body, color = soft)
    }
}

/** Where this page is among the others. A tap goes on to the next one, for those who do not swipe. */
@Composable
private fun Dots(pager: PagerState, ink: () -> Color, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val next = Tone.entries[(pager.targetPage + 1) % Tone.entries.size]
    Row(
        modifier.clip(Soft.pill).clickable(role = Role.Button) { scope.launch { pager.animateScrollToPage(next.ordinal) } }.semantics { contentDescription = "Next style, ${next.label}" }
            .height(44.dp).padding(horizontal = 12.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        Spacer(Modifier.size((Tone.entries.size * 11 + 9).dp, 6.dp).drawBehind {
            val step = 11.dp.toPx(); val dot = 6.dp.toPx()
            val at = pager.currentPage + pager.currentPageOffsetFraction
            var x = 0f
            repeat(Tone.entries.size) { i ->
                val near = (1 - abs(at - i)).coerceIn(0f, 1f)
                val w = dot + 13.dp.toPx() * near
                drawRoundRect(ink().copy(alpha = .32f + .68f * near), Offset(x, 0f), Size(w, dot), CornerRadius(dot))
                x += w + step - dot
            }
        })
    }
}

/** The clock and the battery in black or white, whichever can be read on the colour behind them. */
@Composable
private fun BarIcons(dark: Boolean, rest: Boolean) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    val after by rememberUpdatedState(rest)
    LaunchedEffect(dark) { WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = dark }
    DisposableEffect(window) { onDispose { WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = after } }
}
