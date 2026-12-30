package com.hakkanshah.wingman

import android.content.Context
import com.hakkanshah.wingman.ui.settings.MoreSettingsLayout
import com.hakkanshah.wingman.ui.components.ChoiceRow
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
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.hakkanshah.wingman.core.ai.ProviderConfig
import com.hakkanshah.wingman.core.ai.ProviderHealth
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.core.memory.StyleProfile
import com.hakkanshah.wingman.core.model.Direction
import com.hakkanshah.wingman.core.model.HistoryCoverage
import com.hakkanshah.wingman.core.model.MemoryKind
import com.hakkanshah.wingman.core.model.MessageSource
import com.hakkanshah.wingman.core.model.Platform
import com.hakkanshah.wingman.core.reply.Suggestion
import com.hakkanshah.wingman.data.Settings
import com.hakkanshah.wingman.data.ThemeMode
import com.hakkanshah.wingman.data.db.ConversationEntity
import com.hakkanshah.wingman.data.db.ConversationRow
import com.hakkanshah.wingman.data.db.MemoryEntity
import com.hakkanshah.wingman.data.db.MessageEntity
import com.hakkanshah.wingman.overlay.Fix
import com.hakkanshah.wingman.overlay.PeekLayout
import com.hakkanshah.wingman.overlay.PanelActions
import com.hakkanshah.wingman.overlay.PanelLayout
import com.hakkanshah.wingman.overlay.PanelState
import com.hakkanshah.wingman.overlay.Problem
import com.hakkanshah.wingman.ui.Access
import com.hakkanshah.wingman.ui.brand.introFrame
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
        File(folder, "$name.png").outputStream().use { rule.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable private fun SmallPhoneLargeText(content: @Composable () -> Unit) =
        DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(360.dp, 640.dp)) then DeviceConfigurationOverride.FontScale(1.5f), content)

    @Composable private fun Panel(s: PanelState, a: PanelActions = PanelActions()) =
        Box(Modifier.fillMaxSize().background(Color(0xFF0B141A)).padding(bottom = 60.dp), Alignment.BottomCenter) { PanelLayout(s, a, animate = false) }

    @Test fun oneTapPicksAReplyOnce() {
        val used = mutableListOf<String>()
        shoot("panel-dark", true) { Panel(panel, PanelActions(use = { used += it })) }
        rule.onNodeWithText("in! see you at 8").performClick()
        rule.onNodeWithText("in! see you at 8").performClick()
        assertEquals(listOf("in! see you at 8"), used)
    }
    @Test fun holdingAReplyOffersChanges() {
        val held = mutableListOf<String?>(); val twists = mutableListOf<Twist>()
        rule.setContent { WingmanTheme(ThemeMode.DARK) { var s by remember { mutableStateOf(panel.copy(tip = true)) }; Panel(s, PanelActions(hold = { held += it; s = s.copy(held = it, tip = false) }, twist = { twists += it })) } }
        rule.onNodeWithText("Hold a reply", substring = true).assertIsDisplayed()
        save("panel-tip")
        rule.onNodeWithText("in! see you at 8").performTouchInput { longClick() }
        save("panel-held")
        rule.onNodeWithText("Shorter").performClick()
        rule.onNodeWithContentDescription("Leave it as it is").performClick()
        assertEquals(listOf("in! see you at 8", null), held); assertEquals(listOf(Twist.SHORTER), twists)
        rule.onNodeWithText("Funny").assertExists()
    }
    @Test fun aNewMessageOffersFreshReplies() {
        var n = 0
        shoot("panel-stale", true) { Panel(panel.copy(stale = true), PanelActions(refresh = { n++ })) }
        rule.onNodeWithText("New message", substring = true).performClick(); assertEquals(1, n)
    }
    @Test fun aSwipeSendsTheSuggestionAway() {
        var gone = 0
        rule.setContent { WingmanTheme(ThemeMode.DARK) { PeekLayout("in! see you at 8", {}, {}, { gone++ }, animate = false) } }
        rule.onNodeWithText("in! see you at 8").performTouchInput { swipeRight(startX = centerX, endX = centerX + 40f) }
        rule.waitForIdle(); assertEquals(0, gone)
        rule.onNodeWithText("in! see you at 8").performTouchInput { swipeRight(startX = 10f, endX = width * 2f) }
        rule.waitForIdle(); assertEquals(1, gone)
    }
    @Test fun toolsForOwnTextOnlyWithADraft() {
        shoot("panel-light", false) { Panel(panel.copy(draft = "ok i will")) }
        rule.onNodeWithText("Fix my text").assertExists()
    }
    @Test fun noDraftNoTextTools() { rule.setContent { WingmanTheme(ThemeMode.DARK) { Panel(panel) } }; rule.onNodeWithText("Fix my text").assertDoesNotExist(); rule.onNodeWithText("Funny").assertExists() }
    @Test fun panelWorking() { rule.mainClock.autoAdvance = false; shoot("panel-working", true) { Panel(panel.copy(working = true, suggestions = panel.suggestions.take(1))) } }
    @Test fun panelProblem() {
        var opened = false
        shoot("panel-problem", false) { Panel(panel.copy(suggestions = emptyList(), problem = Problem("Add an AI provider to get replies. Groq and Gemini both have free keys.", Fix.PROVIDERS)), PanelActions(providers = { opened = true })) }
        rule.onNodeWithText("Set up providers").performClick()
        assertTrue(opened)
    }
    @Test fun peek() {
        val long = "could we do 8:30? I finish late today, and the metro has been slow all week"
        var used = false; var more = false
        shoot("peek", true) { Box(Modifier.fillMaxSize().background(Color(0xFF0B141A)).padding(bottom = 60.dp), Alignment.BottomEnd) { PeekLayout(long, { used = true }, { more = true }, {}, animate = false) } }
        rule.onNodeWithText(long).performClick()
        rule.onNodeWithContentDescription("Wingman").assertIsDisplayed().performClick()
        assertTrue(used && more)
    }
    @Test fun panelTyping() { shoot("panel-typing", true) { Panel(panel.copy(typing = true, instruction = "say I'll be late")) }; rule.onNodeWithContentDescription("Write it").assertIsDisplayed() }

    private val home = HomeState(Settings(enabledPackages = setOf("com.whatsapp")), "Groq", rows, true)
    @Test fun homeDark() { shoot("home-dark", true) { HomeLayout(home, on, {}, {}, {}, {}, {}) }; rule.onNodeWithText("Rohan Mehta").assertExists() }
    @Test fun homeLight() { shoot("home-light", false) { HomeLayout(home, on, {}, {}, {}, {}, {}) } }
    @Test fun homePausesAndResumesInPlace() {
        val asked = mutableListOf<Boolean>()
        rule.setContent { WingmanTheme(ThemeMode.DARK) { var s by remember { mutableStateOf(home) }; HomeLayout(s, on, { asked += it; s = s.copy(settings = s.settings.copy(paused = it)) }, {}, {}, {}, {}) } }
        rule.onNodeWithText("Help me in chats").performClick(); rule.waitForIdle(); save("home-paused")
        rule.onNodeWithText("Help me in chats").performClick()
        assertEquals(listOf(true, false), asked)
    }
    @Test fun panelFindsTheToneInUse() { rule.setContent { WingmanTheme(ThemeMode.LIGHT) { Panel(panel.copy(tone = Tone.PROFESSIONAL)) } }; rule.waitForIdle(); rule.onNodeWithText("Professional").assertIsDisplayed(); save("panel-tone") }
    @Test fun homeNoAccess() { shoot("home-off", false) { HomeLayout(home.copy(recent = emptyList()), Access(false, false, false), {}, {}, {}, {}, {}) }; rule.onNodeWithText("Turn it on").assertIsDisplayed() }

    @Test fun onboarding0() = shoot("onboarding-0", true, 2) { OnboardingLayout(0, Settings(), on, {}, { _, _ -> }, {}) }
    @Test fun onboarding2() {
        shoot("onboarding-2", false, 2) { OnboardingLayout(2, Settings(enabledPackages = setOf("com.whatsapp")), Access(false, false, false), {}, { _, _ -> }, {}) }
        rule.onNodeWithText("I agree, open settings").assertIsDisplayed()
        rule.onNodeWithText("It never presses send", substring = true).assertExists()
    }
    @Test fun onboardingApps() = shoot("onboarding-1", false) { OnboardingLayout(1, Settings(enabledPackages = setOf("com.whatsapp")), on, {}, { _, _ -> }, {}) }
    @Test fun onboardingNotifications() = shoot("onboarding-3", true, 1) { OnboardingLayout(3, Settings(), Access(true, false, false), {}, { _, _ -> }, {}) }
    @Test fun onboardingButton() = shoot("onboarding-4", false, 1) { OnboardingLayout(4, Settings(), Access(true, true, false), {}, { _, _ -> }, {}) }
    @Test fun onboardingRestricted() {
        rule.setContent { CompositionLocalProvider(LocalHeldShot provides 1) { WingmanTheme(ThemeMode.DARK) { OnboardingLayout(2, Settings(enabledPackages = setOf("com.whatsapp")), Access(false, false, false), {}, { _, _ -> }, {}) } } }
        rule.onNodeWithText("Does Android say it's restricted?").performScrollTo().performClick()
        rule.onNodeWithText("Open App info").assertIsDisplayed()
        save("onboarding-restricted")
    }
    @Test fun onboardingSmallPhoneLargeText() = shoot("onboarding-small", true) { SmallPhoneLargeText { OnboardingLayout(2, Settings(enabledPackages = setOf("com.whatsapp")), Access(false, false, false), {}, { _, _ -> }, {}) } }
    @Test fun panelSmallPhoneLargeText() = shoot("panel-small", true) { SmallPhoneLargeText { Panel(panel) } }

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
    @Test fun provider() { val c = ProviderConfig(ProviderId.GEMINI, true, "abcdefghij", consented = true); shoot("provider", false) { ProviderLayout(c, c, {}, false, Check(true, "Works. It answered in 1.2 seconds."), {}, {}, {}, {}, {}, {}) }
        // What other apps can read from the screen: dots, marked as a password.
        val shown = rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Password)).fetchSemanticsNode().config
        assertEquals("•".repeat(10), shown[SemanticsProperties.EditableText].text)
    }
    @Test fun settings() = shoot("settings", true) { SettingsLayout(Settings(enabledPackages = setOf("com.whatsapp")), "Groq", {}, {}, {}, {}, {}, {}, {}) }
    @Test fun more() = shoot("more", false) { MoreSettingsLayout(Settings(), on, {}, {}, {}, {}) }
    @Test fun choice() {
        var tone = Tone.NATURAL
        shoot("choice", true) { Column(Modifier.background(Color(0xFF0B0B0C)).padding(22.dp)) { ChoiceRow("How replies sound", Tone.entries.map { it to it.label }, tone, startOpen = true) { tone = it } } }
        rule.onNodeWithText("Sarcastic").performClick()
        assertEquals(Tone.SARCASTIC, tone)
    }

    @Test fun intro0() = intro(.2f)
    @Test fun intro1() = intro(.38f)
    @Test fun intro2() = intro(.6f)
    @Test fun intro3() = intro(.8f)
    @Test fun intro4() = intro(.95f)
    private fun intro(t: Float) = shoot("intro-${(t * 100).toInt()}", false) { HomeLayout(home, on, {}, {}, {}, {}, {}); Canvas(Modifier.fillMaxSize()) { introFrame(t) } }
}
