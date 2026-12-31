package com.hakkanshah.wingman

import androidx.compose.ui.platform.ViewRootForTest
import com.hakkanshah.wingman.ui.brand.MarkView
import androidx.core.view.children
import android.view.ViewGroup
import android.view.View
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.swipe
import com.hakkanshah.wingman.ui.settings.StyleLayout
import com.hakkanshah.wingman.ui.settings.SettingsActions
import com.hakkanshah.wingman.ui.settings.ReportLayout
import com.hakkanshah.wingman.core.report.Report
import com.hakkanshah.wingman.feedback.Feedback
import com.hakkanshah.wingman.ui.home.Place
import com.hakkanshah.wingman.ui.home.MainScreen
import com.hakkanshah.wingman.ui.home.MainLayout
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import android.content.Context
import com.hakkanshah.wingman.ui.components.ChoiceRow
import com.hakkanshah.wingman.core.context.Spice
import com.hakkanshah.wingman.core.context.Tone
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.then
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hakkanshah.wingman.core.ai.Attempt
import com.hakkanshah.wingman.core.ai.LlmError
import com.hakkanshah.wingman.core.ai.NoProviderException
import com.hakkanshah.wingman.core.ai.ProviderConfig
import com.hakkanshah.wingman.core.ai.ProviderHealth
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.core.memory.StyleProfile
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.HistoryCoverage
import com.hakkanshah.wingman.core.model.MemoryKind
import com.hakkanshah.wingman.core.model.MessageSource
import com.hakkanshah.wingman.core.model.Platform
import com.hakkanshah.wingman.core.reply.Problem
import com.hakkanshah.wingman.core.reply.Links
import com.hakkanshah.wingman.core.ai.SavedKey
import com.hakkanshah.wingman.ui.providers.KeyActions
import com.hakkanshah.wingman.core.reply.Suggestion
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.ThemeMode
import com.hakkanshah.wingman.data.db.ConversationEntity
import com.hakkanshah.wingman.data.db.ConversationRow
import com.hakkanshah.wingman.data.db.MemoryEntity
import com.hakkanshah.wingman.data.db.MessageEntity
import com.hakkanshah.wingman.overlay.LineActions
import com.hakkanshah.wingman.overlay.LineLayout
import com.hakkanshah.wingman.overlay.PanelState
import com.hakkanshah.wingman.overlay.Thumb
import com.hakkanshah.wingman.overlay.click
import com.hakkanshah.wingman.overlay.LocalClock
import com.hakkanshah.wingman.ui.Access
import com.hakkanshah.wingman.ui.brand.Intro
import com.hakkanshah.wingman.ui.brand.Shot
import com.hakkanshah.wingman.ui.brand.backdrop
import com.hakkanshah.wingman.ui.chats.ChatDetailLayout
import com.hakkanshah.wingman.ui.chats.ChatDetailState
import com.hakkanshah.wingman.ui.chats.ChatsLayout
import com.hakkanshah.wingman.ui.chats.DetailActions
import com.hakkanshah.wingman.ui.chats.DetailTab
import com.hakkanshah.wingman.ui.home.HomeLayout
import com.hakkanshah.wingman.ui.home.HomeState
import com.hakkanshah.wingman.ui.onboarding.LocalHeldShot
import com.hakkanshah.wingman.ui.onboarding.OnboardingLayout
import com.hakkanshah.wingman.ui.providers.Check
import com.hakkanshah.wingman.ui.providers.ProviderLayout
import com.hakkanshah.wingman.ui.providers.ProviderRow
import com.hakkanshah.wingman.ui.providers.ProvidersLayout
import com.hakkanshah.wingman.ui.providers.ProvidersState
import com.hakkanshah.wingman.ui.settings.SettingsLayout
import com.hakkanshah.wingman.core.update.Release
import com.hakkanshah.wingman.ui.update.UpdateAccess
import com.hakkanshah.wingman.ui.update.UpdateCardLayout
import com.hakkanshah.wingman.ui.update.UpdateLayout
import com.hakkanshah.wingman.update.Stage
import com.hakkanshah.wingman.update.UpdateState
import com.hakkanshah.wingman.ui.theme.WingmanTheme
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.hakkanshah.wingman.core.context.Twist
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Renders every screen, checks the parts people act on, and saves a picture of each to the app's files folder. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule val rule = createComposeRule()

    private val on = Access(true, true, true)
    private val now = System.currentTimeMillis()
    private val rows = listOf(
        ConversationRow(1, Platform.WHATSAPP, "Rohan Mehta", false, true, "dinner at 8 tonight? that new place", now - 120_000, 1284),
        ConversationRow(2, Platform.WHATSAPP, "Goa trip", true, true, "Priya: tickets are booked!!", now - 3_600_000, 402),
        ConversationRow(3, Platform.TELEGRAM, "Ananya", false, false, "ok see you then", now - 86_400_000, 57),
    )
    private val panel = PanelState(
        "Rohan Mehta",
        suggestions = listOf(Suggestion("natural", "yes, 8 works. meet you outside the station?"), Suggestion("short", "in! see you at 8"), Suggestion("alternative", "could we do 8:30? I finish late today, and the metro has been slow all week")),
    )

    private fun shoot(name: String, dark: Boolean, shot: Int = 0, content: @Composable () -> Unit) {
        rule.setContent { CompositionLocalProvider(LocalHeldShot provides shot) { WingmanTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT, content) } }
        save(name)
    }

    private fun save(name: String) {
        val folder = ApplicationProvider.getApplicationContext<Context>().getExternalFilesDir("screens")
        // The very first frame can take longer than the two seconds the test library waits, on an emulator without acceleration.
        val image = generateSequence(1) { it + 1 }.firstNotNullOf { attempt ->
            try { rule.onRoot().captureToImage() } catch (e: ComposeTimeoutException) { if (attempt == 5) throw e else null }
        }
        File(folder, "$name.png").outputStream().use { image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The mark is drawn on its own thread, a moment after the page. Behind it is only a soft glow, so hard edges mean it is there. */
    private fun waitForTheMark() = rule.waitUntil(20_000) {
        val seen = try { rule.onRoot().captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false) } catch (e: ComposeTimeoutException) { return@waitUntil false }
        var edges = 0
        for (y in seen.height * 8 / 100 until seen.height * 22 / 100 step 6) for (x in seen.width / 2 until seen.width * 95 / 100 step 2) {
            val a = seen.getPixel(x, y); val b = seen.getPixel(x + 3, y)
            if (listOf(16, 8, 0).sumOf { kotlin.math.abs((a shr it and 255) - (b shr it and 255)) } > 60) edges++
        }
        edges > 40
    }

    @Composable private fun SmallPhoneLargeText(content: @Composable () -> Unit) =
        DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(360.dp, 640.dp)) then DeviceConfigurationOverride.FontScale(1.5f), content)

    /** The glass over a made-up chat, where the floating button would be. */
    @Composable private fun Line(s: PanelState, a: LineActions = LineActions(), thumb: Thumb? = null, night: Boolean = true) = Box(Modifier.fillMaxSize().background(if (night) Color(0xFF0B141A) else Color(0xFFEFE7DE))) {
        Column(Modifier.fillMaxSize().padding(12.dp), Arrangement.spacedBy(8.dp)) {
            repeat(9) { i -> Text(if (i % 2 == 0) "the match is at 7 and everyone is coming over" else "nice, who is bringing the food this time?", Modifier.align(if (i % 2 == 0) Alignment.Start else Alignment.End).background(if (night) (if (i % 2 == 0) Color(0xFF202C33) else Color(0xFF005C4B)) else if (i % 2 == 0) Color.White else Color(0xFFD9FDD3), RoundedCornerShape(14.dp)).padding(12.dp), color = if (night) Color.White else Color(0xFF111B21)) }
        }
        Box(Modifier.align(if (s.typing) Alignment.BottomCenter else Alignment.CenterEnd).padding(8.dp)) { LineLayout(s, a, thumb = thumb, animate = false) }
    }
    private val short = panel.copy(suggestions = panel.suggestions.take(2) + Suggestion("alternative", "could we do 8:30?"))
    /** A line that moves between its replies like the real one. */
    private fun live(from: PanelState, a: (((PanelState) -> PanelState) -> Unit) -> LineActions) =
        rule.setContent { WingmanTheme(ThemeMode.DARK) { var s by remember { mutableStateOf(from) }; Line(s, a { change -> s = change(s) }) } }

    @Test fun tappingTheReplyUsesIt() {
        val used = mutableListOf<String>()
        shoot("line-reply", true) { Line(short, LineActions(use = { used += it })) }
        rule.onNodeWithText("yes, 8 works", substring = true).performClick()
        assertEquals(listOf("yes, 8 works. meet you outside the station?"), used)
    }
    @Test fun swipingMovesAndCloses() {
        var closed = 0; val steps = mutableListOf<Int>()
        live(short) { set -> LineActions(close = { closed++ }, step = { by -> steps += by; set { it.copy(at = (it.at + by).mod(3), forward = by > 0) } }) }
        rule.onNodeWithText("yes, 8 works", substring = true).performTouchInput { swipeUp(startY = bottom, endY = bottom - 120f) }
        rule.onNodeWithText("in! see you at 8").assertIsDisplayed().performTouchInput { swipeRight(startX = left, endX = left + 40f) }
        rule.waitForIdle(); assertEquals(0, closed)
        rule.onNodeWithText("in! see you at 8").performTouchInput { swipeDown(startY = top, endY = top + 120f) }
        rule.onNodeWithText("yes, 8 works", substring = true).performTouchInput { swipeLeft() }
        rule.waitForIdle(); assertEquals(1, closed); assertEquals(listOf(1, -1), steps)
    }
    @Test fun aSwipeWithoutAnyStepsInBetweenIsNotATap() {
        val used = mutableListOf<String>(); val steps = mutableListOf<Int>()
        live(short) { LineActions(use = { u -> used += u }, step = { by -> steps += by }) }
        // What a phone that stutters delivers: the finger lands, then is somewhere else and gone.
        rule.onNodeWithText("yes, 8 works", substring = true).performTouchInput { down(center); updatePointerBy(0, Offset(0f, -90f)); up() }
        rule.waitForIdle(); assertEquals(listOf(1), steps); assertEquals(0, used.size)
    }
    @Test fun aLongReplyIsShownWhole() {
        val long = panel.suggestions[2].text + ", so I would rather not rush over there and then have to wait around outside"
        shoot("line-long", true) { Line(panel.copy(suggestions = listOf(Suggestion("natural", long))), night = false) }
        rule.onNodeWithText(long).assertIsDisplayed()
    }
    private fun wheel(): Pair<MutableList<Tone>, () -> PanelState> {
        val picked = mutableListOf<Tone>(); var now = short
        live(short) { set -> LineActions(modes = { on -> set { it.copy(modes = on) } }, tone = { t -> picked += t; set { it.copy(tone = t, modes = false).also { n -> now = n } } }) }
        rule.onNodeWithContentDescription("Modes").performClick()
        return picked to { now }
    }
    @Test fun lettingGoOfTheWheelPicksTheMode() {
        val (picked, now) = wheel()
        save("line-wheel")
        rule.onNodeWithText("Fix my text").assertDoesNotExist()
        rule.onNodeWithText("Like me").performTouchInput { down(center); moveBy(Offset(0f, -40.dp.toPx() * 3 / 1.7f)); up() }
        rule.waitForIdle()
        assertEquals(listOf(Tone.SARCASTIC), picked); assertEquals(Tone.SARCASTIC, now().tone)
        rule.onNodeWithText("yes, 8 works", substring = true).assertIsDisplayed()
    }
    @Test fun tappingALineOfTheWheelPicksIt() {
        val (picked, _) = wheel()
        rule.onNodeWithText("Short").performClick()
        rule.waitForIdle(); assertEquals(listOf(Tone.SHORT), picked)
    }
    @Test fun theWheelGoesRoundPastTheFirstMode() {
        val (picked, _) = wheel()
        // The last mode sits right above the first, so the panel has no empty part.
        rule.onNodeWithText("Professional").assertIsDisplayed().performClick()
        rule.waitForIdle(); assertEquals(listOf(Tone.PROFESSIONAL), picked)
    }
    @Test fun aSlideThatBeganOnTheButtonTurnsTheWheel() {
        val picked = mutableListOf<Tone>(); var thumb by mutableStateOf<Thumb?>(Thumb(0f, false)); var row = 0f
        rule.setContent { row = with(LocalDensity.current) { 40.dp.toPx() }; WingmanTheme(ThemeMode.DARK) { Line(short.copy(modes = true), LineActions(tone = { picked += it }), thumb) } }
        rule.runOnIdle { thumb = Thumb(-row * 8 / 1.7f, false) }
        rule.waitForIdle(); assertEquals(0, picked.size); save("line-wheel-end")
        rule.runOnIdle { thumb = Thumb(-row * 8 / 1.7f, true) }
        rule.waitForIdle(); assertEquals(listOf(Tone.PROFESSIONAL), picked)
    }
    @Test fun theWheelRestsOnALine() {
        assertEquals(2f, click(2f), 0f); assertEquals(2f, click(2.25f), .02f); assertEquals(-1f, click(-.75f), .02f)
        // No jump at the halfway point where one line hands over to the next.
        assertEquals(click(2.499f), click(2.501f), .03f)
    }
    @Test fun theWheelTurnsToAModeThatIsReadLate() {
        var s by mutableStateOf(short.copy(modes = true)); val picked = mutableListOf<Tone>(); var thumb by mutableStateOf<Thumb?>(Thumb(0f, false)); var row = 0f
        rule.setContent { row = with(LocalDensity.current) { 40.dp.toPx() }; WingmanTheme(ThemeMode.DARK) { Line(s, LineActions(tone = { picked += it }), thumb) } }
        rule.waitForIdle(); rule.runOnIdle { s = s.copy(tone = Tone.FUNNY) }
        rule.waitForIdle(); rule.runOnIdle { thumb = Thumb(-row / 1.7f, true) }
        rule.waitForIdle(); assertEquals(listOf(Tone.SARCASTIC), picked)
    }
    @Test fun ownTextToolsWithLargeText() {
        shoot("line-wheel-small", true) { SmallPhoneLargeText { Line(short.copy(draft = "ok i will", modes = true), night = false) } }
        rule.onNodeWithText("Translate").assertIsDisplayed(); rule.onNodeWithContentDescription("Close").assertIsDisplayed()
    }
    @Test fun holdingAReplyOffersChanges() {
        val twists = mutableListOf<Twist>()
        live(short.copy(tip = true)) { set -> LineActions(hold = { h -> set { it.copy(held = h, tip = false) } }, twist = { twists += it }) }
        rule.onNodeWithText("Swipe up", substring = true).assertIsDisplayed()
        save("line-tip")
        rule.onNodeWithText("yes, 8 works", substring = true).performTouchInput { longClick() }
        save("line-held")
        rule.onNodeWithText("Longer").performClick()
        rule.waitForIdle(); assertEquals(listOf(Twist.LONGER), twists)
        rule.onNodeWithContentDescription("Leave it as it is").performClick()
        rule.onNodeWithText("yes, 8 works", substring = true).assertIsDisplayed()
    }
    @Test fun aNewMessageOffersFreshReplies() {
        var n = 0
        shoot("line-stale", true) { Line(short.copy(stale = true), LineActions(refresh = { n++ })) }
        rule.onNodeWithText("New message", substring = true).performClick(); assertEquals(1, n)
    }
    @Test fun writingNamesTheMode() {
        rule.mainClock.autoAdvance = false
        shoot("line-writing", true) { Line(short.copy(working = true, suggestions = emptyList(), tone = Tone.SARCASTIC)) }
        rule.onNodeWithText("Sarcastic", useUnmergedTree = true).assertExists()
    }
    private fun trouble(kind: NoProviderException.Kind, reason: LlmError? = null, inMs: Long? = null, again: Boolean = false) =
        Problem.of(NoProviderException(kind, listOfNotNull(reason?.let { Attempt(ProviderId.GROQ, it.message.orEmpty()) }), inMs?.let { now + it }), now, again)
    private fun stuck(p: Problem) = panel.copy(suggestions = emptyList(), problem = p)

    @Test fun everyProblemIsOneShortLine() {
        val all = NoProviderException.Kind.ALL_FAILED
        val kinds = listOf(
            "busy" to trouble(all, LlmError.RateLimited(null), 12_000), "still-busy" to trouble(all, LlmError.RateLimited(null), 12_000, again = true),
            "limit" to trouble(all, LlmError.RateLimited(null), 14 * 60_000L), "daily" to trouble(NoProviderException.Kind.DAILY_LIMIT),
            "provider" to trouble(NoProviderException.Kind.NOT_CONFIGURED), "key" to trouble(all, LlmError.InvalidKey()), "model" to trouble(all, LlmError.ModelUnavailable("x")),
            "offline" to trouble(all, LlmError.Network()), "failed" to trouble(all, LlmError.Timeout()),
            "memory" to Problem.memoryOff(1), "same-name" to Problem.sameName,
        )
        var p by mutableStateOf(kinds[0].second); var large by mutableStateOf(false)
        rule.setContent { CompositionLocalProvider(LocalClock provides { now }) { WingmanTheme(ThemeMode.DARK) { if (large) SmallPhoneLargeText { Line(stuck(p)) } else Line(stuck(p)) } } }
        for ((name, problem) in kinds) {
            rule.runOnIdle { p = problem }; rule.waitForIdle()
            save("line-problem-$name")
            rule.onNodeWithContentDescription(problem.spoken(now)).assertIsDisplayed(); rule.onNodeWithContentDescription("Close").assertIsDisplayed()
        }
        rule.runOnIdle { large = true; p = kinds.first { it.first == "failed" }.second }; rule.waitForIdle()
        save("line-problem-large")
        rule.onNodeWithText("Retry").assertIsDisplayed(); rule.onNodeWithContentDescription("Close").assertIsDisplayed()
    }
    @Test fun aProblemSaysWhatToDo() {
        var opened = false; var closed = false
        rule.setContent { WingmanTheme(ThemeMode.DARK) { Line(stuck(trouble(NoProviderException.Kind.NOT_CONFIGURED)), LineActions(open = { opened = it == "providers" }, close = { closed = true })) } }
        rule.onNodeWithText("Set up").performClick(); rule.onNodeWithContentDescription("Close").performClick()
        assertTrue(opened); assertTrue(closed)
    }
    @Test fun aWaitThatIsOverOffersARetry() {
        var time = now; var n = 0
        val p = trouble(NoProviderException.Kind.COOLING_DOWN, inMs = 12_000, again = true)
        rule.setContent { CompositionLocalProvider(LocalClock provides { time }) { WingmanTheme(ThemeMode.DARK) { Line(stuck(p), LineActions(retry = { n++ })) } } }
        rule.onNodeWithText("Retry").assertDoesNotExist()
        rule.runOnIdle { time += 12_000 }
        rule.mainClock.advanceTimeBy(1_100); rule.waitForIdle()
        rule.onNodeWithText("Retry").performClick(); assertEquals(1, n)
        // What TalkBack reads out stays as it was.
        rule.onNodeWithContentDescription(p.spoken(now)).assertIsDisplayed()
    }
    @Test fun lineTyping() { shoot("line-typing", true) { Line(short.copy(typing = true, instruction = "say I'll be late")) }; rule.onNodeWithContentDescription("Write it").assertIsDisplayed() }

    private val home = HomeState(Settings(enabledPackages = setOf("com.whatsapp")), "Groq", rows, true)
    @Test fun homeDark() { shoot("home-dark", true) { MainLayout(Place.CHATS, {}) { HomeLayout(home, on, {}, {}, {}, {}, {}) } }; rule.onNodeWithText("Rohan Mehta").assertExists(); waitForTheMark(); save("home-dark") }
    @Test fun homeLight() { shoot("home-light", false) { MainLayout(Place.CHATS, {}) { HomeLayout(home, on, {}, {}, {}, {}, {}) } } }
    @Test fun theMarkAnswersInWords() {
        rule.setContent { WingmanTheme(ThemeMode.DARK) { MainLayout(Place.CHATS, {}) { HomeLayout(home, on, {}, {}, {}, {}, {}) } } }
        waitForTheMark()
        val before = rule.onNodeWithText("With you").fetchSemanticsNode().positionInRoot
        rule.onRoot().performTouchInput { val y = 150.dp.toPx(); down(Offset(width * .25f, y)); repeat(6) { moveBy(Offset(width * .09f, 0f), 16) }; up() }
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Wheee", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.mainClock.autoAdvance = false; rule.mainClock.advanceTimeBy(500); save("home-says")
        assertEquals("the page stays where it is", before, rule.onNodeWithText("With you").fetchSemanticsNode().positionInRoot)
    }
    /** Held until it jumps, the mark is a puppy. It has to fit between the buttons above and the words below. */
    private fun homeWithThePuppy(name: String, dark: Boolean) {
        rule.setContent { WingmanTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT) { MainLayout(Place.CHATS, {}) { HomeLayout(home, on, {}, {}, {}, {}, {}) } } }
        waitForTheMark()
        fun find(v: View): MarkView? = v as? MarkView ?: (v as? ViewGroup)?.children?.firstNotNullOfOrNull(::find)
        val mind = find((rule.onRoot().fetchSemanticsNode().root as ViewRootForTest).view)!!.mind
        // An emulator draws so slowly that its seconds are longer than ours.
        fun until(what: () -> Boolean) = rule.waitUntil(60_000) { Thread.sleep(20); what() }
        rule.onRoot().performTouchInput { down(Offset(width * .5f, 150.dp.toPx())) }
        rule.mainClock.advanceTimeBy(400)
        var from = mind.time; until { mind.time > from + 1.3f }
        rule.onRoot().performTouchInput { up() }
        until { mind.puppy.since > .6f }; save("$name-changing")
        until { mind.puppy.on && !mind.puppy.changing }
        from = mind.time; until { mind.time > from + 2 }; save(name)
    }
    @Test fun homePuppyDark() = homeWithThePuppy("home-puppy-dark", true)
    @Test fun homePuppyLight() = homeWithThePuppy("home-puppy-light", false)
    @Test fun homePausesAndResumesInPlace() {
        val asked = mutableListOf<Boolean>()
        rule.setContent { WingmanTheme(ThemeMode.DARK) { var s by remember { mutableStateOf(home) }; HomeLayout(s, on, { asked += it; s = s.copy(settings = s.settings.copy(paused = it)) }, {}, {}, {}, {}) } }
        rule.onNodeWithContentDescription("Help me in chats").performClick(); rule.waitForIdle(); save("home-paused")
        rule.onNodeWithContentDescription("Help me in chats").performClick()
        assertEquals(listOf(true, false), asked)
    }
    @Test fun theWheelStartsAtTheModeInUse() { rule.setContent { WingmanTheme(ThemeMode.DARK) { Line(short.copy(tone = Tone.PROFESSIONAL, modes = true), night = false) } }; rule.waitForIdle(); rule.onNodeWithText("Professional").assertIsDisplayed().assertIsSelected(); save("line-wheel-light") }
    @Test fun homeNoAccess() { shoot("home-off", false) { HomeLayout(home.copy(recent = emptyList()), Access(false, false, false), {}, {}, {}, {}, {}) }; rule.onNodeWithText("Turn it on").assertIsDisplayed(); waitForTheMark(); save("home-off") }

    @Test fun onboarding0() = shoot("onboarding-0", true, 2) { OnboardingLayout(0, Settings(), on, {}, { _, _ -> }, {}) }
    @Test fun onboarding2() {
        shoot("onboarding-2", false, 2) { OnboardingLayout(2, Settings(enabledPackages = setOf("com.whatsapp")), Access(false, false, false), {}, { _, _ -> }, {}) }
        rule.onNodeWithText("I agree, open settings").assertIsDisplayed()
        rule.onNodeWithText("You press send, unless", substring = true).assertIsDisplayed()
    }
    @Test fun onboardingApps() = shoot("onboarding-1", false) { OnboardingLayout(1, Settings(enabledPackages = setOf("com.whatsapp")), on, {}, { _, _ -> }, {}) }
    @Test fun onboardingNotifications() = shoot("onboarding-3", true, 1) { OnboardingLayout(3, Settings(), Access(true, false, false), {}, { _, _ -> }, {}) }
    @Test fun onboardingButton() = shoot("onboarding-4", false, 1) { OnboardingLayout(4, Settings(), Access(true, true, false), {}, { _, _ -> }, {}) }
    @Test fun onboardingReadingOn() = shoot("onboarding-2-on", true) { OnboardingLayout(2, Settings(enabledPackages = setOf("com.whatsapp")), on, {}, { _, _ -> }, {}) }
    @Test fun onboardingNotificationsOn() = shoot("onboarding-3-on", false) { OnboardingLayout(3, Settings(), on, {}, { _, _ -> }, {}) }
    @Test fun onboardingFinish() {
        var finished = 0
        var step = -1
        shoot("onboarding-4-on", true) { OnboardingLayout(4, Settings(), on, { step = it }, { _, _ -> }, { finished++ }) }
        rule.onNodeWithContentDescription("Step 5 of 5").assertExists()
        rule.onNodeWithText("Finish").performClick()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.runOnIdle { assertEquals(1, finished); assertEquals(3, step) }
    }
    @Test fun onboardingRestricted() {
        rule.setContent { CompositionLocalProvider(LocalHeldShot provides 1) { WingmanTheme(ThemeMode.DARK) { OnboardingLayout(2, Settings(enabledPackages = setOf("com.whatsapp")), Access(false, false, false), {}, { _, _ -> }, {}) } } }
        rule.onNodeWithText("Does Android say it's restricted?").performScrollTo().performClick()
        rule.onNodeWithText("Open App info").assertIsDisplayed()
        save("onboarding-restricted")
    }
    @Test fun onboardingSmallPhoneLargeText() = shoot("onboarding-small", true) { SmallPhoneLargeText { OnboardingLayout(2, Settings(enabledPackages = setOf("com.whatsapp")), Access(false, false, false), {}, { _, _ -> }, {}) } }
    @Test fun lineSmallPhoneLargeText() = shoot("line-small", true) { SmallPhoneLargeText { Line(panel) } }

    @Test fun chats() = shoot("chats-dark", true) { ChatsLayout("", {}, null, {}, rows, {}, {}) }

    private val chat = ConversationEntity(1, Platform.WHATSAPP, "com.whatsapp", null, "Rohan Mehta", "rohan mehta", false, preferences = "old college friend, keep it relaxed", summary = "Rohan and you are planning a Goa trip in March. He booked the hotel and you owe him for flights.")
    private fun m(i: Long, t: String, out: Boolean) = MessageEntity(i, 1, t, if (out) Direction.OUTGOING else Direction.INCOMING, null, now - (10 - i) * 60_000, true, MessageSource.SCREEN)
    private val detail = ChatDetailState(
        chat, listOf(m(1, "did you send the flight money?", false), m(2, "tomorrow for sure", true), m(3, "haha ok", false), m(4, "dinner at 8 tonight? that new place near the station", false)), 4,
        listOf(MemoryEntity(1, 1, MemoryKind.COMMITMENT, "You said you will send the flight money tomorrow", now), MemoryEntity(2, 1, MemoryKind.CORRECTION, "He is vegetarian", now, true)),
        HistoryCoverage.OBSERVED, StyleProfile(20, 5, .8, .05, .1, listOf("😂"), "English", false, .2), true,
    )
    @Test fun detailMessages() = shoot("detail-messages", false) { ChatDetailLayout(detail, DetailTab.MESSAGES, {}, false, {}, DetailActions()) }
    @Test fun detailMemory() = shoot("detail-memory", true) { ChatDetailLayout(detail, DetailTab.MEMORY, {}, false, {}, DetailActions()) }
    @Test fun detailOptions() { shoot("detail-options", false) { ChatDetailLayout(detail, DetailTab.OPTIONS, {}, false, {}, DetailActions()) }; rule.onNodeWithText("See what is sent").assertExists() }

    @Test fun providers() {
        fun c(id: ProviderId, ok: Boolean) = ProviderConfig(id, ok, if (ok) "k" else "", consented = ok)
        shoot("providers", true) {
            ProvidersLayout(
                ProvidersState(listOf(ProviderRow(c(ProviderId.GROQ, true), ProviderHealth(cooldownUntil = now + 60_000, rateLimited = true), 31), ProviderRow(c(ProviderId.GEMINI, true), ProviderHealth(), 4), ProviderRow(c(ProviderId.OPENROUTER, false), ProviderHealth(), 0), ProviderRow(c(ProviderId.CLOUDFLARE, false), ProviderHealth(), 0), ProviderRow(c(ProviderId.CUSTOM, false), ProviderHealth(), 0)), true, true),
                {}, {}, { _, _ -> }, {},
            )
        }
        rule.onNodeWithContentDescription("Move Groq down").assertExists()
    }
    @Test fun providerKeys() {
        var used = ""
        val c = ProviderConfig(ProviderId.GROQ, true, "gsk_first1111", consented = true, keys = listOf(SavedKey("Personal", "gsk_first1111"), SavedKey("Work", "gsk_second222")))
        rule.setContent { WingmanTheme(ThemeMode.DARK) { ProviderLayout(c, c, {}, false, null, {}, {}, {}, {}, {}, {}, Links.Field.KEY, KeyActions(use = { used = it })) } }
        rule.waitForIdle(); save("provider-keys")
        rule.onNodeWithText("Work").performScrollTo().performClick(); assertEquals("gsk_second222", used)
        rule.onNodeWithText("Add another key").performScrollTo().performClick(); rule.waitForIdle()
        rule.onNodeWithText("Add a key").assertIsDisplayed()
    }
    @Test fun provider() { val c = ProviderConfig(ProviderId.GEMINI, true, "abcdefghij", consented = true); shoot("provider", false) { ProviderLayout(c, c, {}, false, Check(true, "Works. It answered in 1.2 seconds."), {}, {}, {}, {}, {}, {}) }
        // What other apps can read from the screen: dots, marked as a password.
        val shown = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password)).fetchSemanticsNode().config
        assertEquals("•".repeat(10), shown[SemanticsProperties.EditableText].text)
    }
    @Test fun settings() = shoot("settings", true) { MainLayout(Place.SETTINGS, {}) { SettingsLayout(Settings(enabledPackages = setOf("com.whatsapp")), "Groq", on, {}, SettingsActions()) } }
    @Test fun writingToTheDeveloper() {
        val asked = mutableListOf<Any>()
        rule.setContent { WingmanTheme(ThemeMode.DARK) { MainLayout(Place.SETTINGS, {}) { SettingsLayout(Settings(), "Groq", on, {}, SettingsActions(write = { asked += it }, report = { asked += "report" })) } } }
        // The last line stands clear of the bar at the bottom once the page is all the way up.
        repeat(3) { rule.onRoot().performTouchInput { swipeUp() } }
        rule.onNodeWithText("What is attached").performClick()
        rule.onNodeWithText("Request a feature").performClick(); save("settings-feedback")
        rule.onNodeWithText("Something went wrong").performClick()
        assertEquals(listOf("report", Feedback.IDEA, Feedback.PROBLEM), asked)
    }
    @Test fun report() = shoot("report", true) { ReportLayout(Report.of(listOf(Report.Section("Checks", listOf("Screen reading: Running", "! Status: Paused")), Report.Section("Log", listOf("2026-12-31 14:03:05  No replies: all failed\n  Groq: The provider's rate limit was reached.", "2026-12-31 14:01:44  Started 1.8.0")))), {}) }
    @Test fun settingsOpenInPlace() {
        val asked = mutableListOf<String>()
        rule.setContent { WingmanTheme(ThemeMode.LIGHT) { MainLayout(Place.SETTINGS, {}) { SettingsLayout(Settings(), null, Access(true, false, true), {}, SettingsActions(diagnostics = { asked += "diagnostics" }, deleteChats = { asked += "delete" })) } } }
        rule.onNodeWithText("Permissions").performScrollTo().performClick(); rule.onNodeWithText("1 off").assertExists()
        rule.onNodeWithText("Your data").performScrollTo().performClick()
        rule.onNodeWithText("Diagnostics").performScrollTo().assertIsDisplayed(); save("settings-open")
        rule.onNodeWithText("Diagnostics").performClick()
        rule.onNodeWithText("Delete all chats and memories").performScrollTo().performClick()
        assertEquals(listOf("diagnostics"), asked)
        rule.onNodeWithText("Delete").performClick()
        assertEquals(listOf("diagnostics", "delete"), asked)
    }
    @Test fun everyStyleHasItsColour() {
        var s by mutableStateOf(Settings())
        rule.setContent { WingmanTheme(ThemeMode.DARK) { MainLayout(Place.STYLE, {}) { StyleLayout(s) { change -> s = change(s) } } } }
        save("style-0")
        rule.onRoot().performTouchInput { swipe(Offset(width * .9f, height * .3f), Offset(width * .1f, height * .3f), 200) }; rule.waitForIdle()
        assertEquals(Tone.SHORT, s.tone)
        for (i in 2..Tone.entries.lastIndex) { rule.onNodeWithContentDescription("Next style, ${Tone.entries[i].label}").performClick(); rule.waitForIdle(); assertEquals(Tone.entries[i], s.tone); save("style-$i") }
        // Changed on the wheel over a chat, it is followed here.
        rule.runOnIdle { s = s.copy(tone = Tone.FUNNY) }; rule.waitForIdle()
        rule.onNodeWithContentDescription("Next style, Sarcastic").assertExists(); assertEquals(Tone.FUNNY, s.tone)
    }
    @Test fun styleSmallPhoneLargeText() = shoot("style-small", false) { SmallPhoneLargeText { MainLayout(Place.STYLE, {}) { StyleLayout(Settings(tone = Tone.POLITE)) {} } } }
    @Test fun homeSmallPhoneLargeText() = shoot("home-small", true) { SmallPhoneLargeText { MainLayout(Place.CHATS, {}) { HomeLayout(home, on, {}, {}, {}, {}, {}) } } }
    @Test fun theBarChangesThePlace() {
        rule.setContent { WingmanTheme(ThemeMode.DARK) { MainScreen { place, _ -> Text("at ${place.name}", color = Color.White) } } }
        rule.onNodeWithContentDescription("Style").performClick(); rule.onNodeWithText("at STYLE").assertIsDisplayed()
        rule.onNodeWithContentDescription("Settings").performClick().assertIsSelected(); rule.onNodeWithText("at SETTINGS").assertIsDisplayed()
    }
    @Test fun homeFiltersByApp() {
        rule.setContent { WingmanTheme(ThemeMode.DARK) { HomeLayout(home.copy(recent = listOf(rows[0], rows[1].copy(platform = Platform.TELEGRAM))), on, {}, {}, {}, {}, {}) } }
        rule.onNodeWithText("Telegram").performClick(); rule.waitForIdle()
        rule.onNodeWithText(rows[1].title).assertIsDisplayed(); rule.onNodeWithText(rows[0].title).assertDoesNotExist()
    }
    private val news = Release("1.6.0", listOf("Replies arrive faster in long chats", "The mode wheel remembers where you left it", "Fixes a stutter when opening a chat"), "", 7_500_000, "")
    private fun update(name: String, dark: Boolean, s: UpdateState, access: UpdateAccess = UpdateAccess(true, true)) = shoot("update-$name", dark) { UpdateLayout(s, access, {}, {}, {}, {}, {}, {}, {}) }
    @Test fun updateCurrent() = update("current", true, UpdateState(checkedAt = System.currentTimeMillis()))
    @Test fun updateAvailable() = update("available", false, UpdateState(Stage.AVAILABLE, news), UpdateAccess(false, false))
    @Test fun updateDownloading() = update("downloading", true, UpdateState(Stage.DOWNLOADING, news, .62f))
    @Test fun updateReady() = update("ready", false, UpdateState(Stage.READY, news, problem = "Android could not install the update."))
    @Test fun updateOffer() = shoot("update-offer", true) { HomeLayout(home, on, {}, {}, {}, {}, {}) { UpdateCardLayout(UpdateState(offered = false), UpdateAccess(false, false), {}, {}, {}) } }
    @Test fun updateNews() = shoot("update-news", false) { HomeLayout(home, on, {}, {}, {}, {}, {}) { UpdateCardLayout(UpdateState(Stage.READY, news), UpdateAccess(true, true), {}, {}, {}) } }

    @Test fun choices() = shoot("choices", true) {
        Column(Modifier.background(Color(0xFF0B0B0C)).padding(20.dp)) {
            ChoiceRow("Slang and swearing", Spice.entries.map { it to it.label }, Spice.FITS, startOpen = true) {}
            ChoiceRow("Language", listOf("Follow the chat", "English", "Hindi", "Hinglish", "Bengali", "Banglish").map { it to it }, "Follow the chat", startOpen = true) {}
            ChoiceRow("Theme", listOf("Same as phone", "Light", "Dark").map { it to it }, "Dark", startOpen = true) {}
            ChoiceRow("Forget messages after", listOf("30 days", "3 months", "6 months", "1 year", "Never").map { it to it }, "6 months", startOpen = true) {}
        }
    }

    @Test fun choice() {
        var tone = Tone.NATURAL
        shoot("choice", true) { Column(Modifier.background(Color(0xFF0B0B0C)).padding(22.dp)) { ChoiceRow("How replies sound", Tone.entries.map { it to it.label }, tone, startOpen = true) { tone = it } } }
        rule.onNodeWithText("Sarcastic").performClick()
        assertEquals(Tone.SARCASTIC, tone)
    }

    @Test fun openingBackdrop() = shoot("intro", true) { Canvas(Modifier.fillMaxSize()) { backdrop(1.75f) } }
    @Test fun openingHandsTheMarkToHome() {
        rule.setContent { WingmanTheme(ThemeMode.LIGHT) { Intro(true) { HomeLayout(home, on, {}, {}, {}, {}, {}) } } }
        rule.waitUntil(20_000) { !Shot.playing }; rule.waitForIdle()
        rule.onNodeWithContentDescription("Help me in chats").performClick(); save("intro-home")
    }
    @Test fun openingEndsWithoutHome() {
        rule.setContent { WingmanTheme(ThemeMode.DARK) { Intro(true) { Text("first page", color = Color.White) } } }
        rule.waitUntil(20_000) { !Shot.playing }; rule.waitForIdle(); rule.onNodeWithText("first page").assertIsDisplayed()
    }
}
