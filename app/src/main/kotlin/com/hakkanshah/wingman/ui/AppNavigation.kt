package com.hakkanshah.wingman.ui

import androidx.lifecycle.Lifecycle
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.hakkanshah.wingman.core.reply.Links
import com.hakkanshah.wingman.ui.chats.DetailTab
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.ui.chats.ChatDetailScreen
import com.hakkanshah.wingman.ui.chats.ChatsScreen
import com.hakkanshah.wingman.ui.chats.ContextScreen
import com.hakkanshah.wingman.ui.home.HomeScreen
import com.hakkanshah.wingman.ui.home.MainScreen
import com.hakkanshah.wingman.ui.home.Place
import com.hakkanshah.wingman.ui.settings.StyleScreen
import com.hakkanshah.wingman.ui.onboarding.OnboardingScreen
import com.hakkanshah.wingman.ui.providers.ProviderScreen
import com.hakkanshah.wingman.ui.providers.ProvidersScreen
import com.hakkanshah.wingman.ui.settings.DiagnosticsScreen
import com.hakkanshah.wingman.ui.settings.ReportScreen
import com.hakkanshah.wingman.ui.settings.SettingsScreen
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.ui.update.UpdateScreen

@Composable
fun AppNavigation(onboarded: Boolean, open: Destination?, onUpdateNow: () -> Unit, onReturn: () -> Unit, onOpened: () -> Unit) {
    val nav = rememberNavController()
    // Read once: finishing onboarding navigates by itself and must not rebuild the graph.
    val start = remember { if (onboarded) "home" else "onboarding" }
    // The visit that began in a chat. Going back from it leads there and not to Home.
    var visit by rememberSaveable { mutableStateOf<String?>(null) }
    // Asked for from outside, a screen is simply there, without Home sliding away first.
    var jumping by remember { mutableStateOf(open != null) }
    LaunchedEffect(open) {
        if (open == null) return@LaunchedEffect
        if (onboarded) {
            jumping = true
            nav.navigate(open.link) { popUpTo("home") }
            visit = if (open.fromChat) nav.currentBackStackEntry?.id else null
            if (open.updateNow) onUpdateNow()
        }
        onOpened()
    }
    // Only the screen that has arrived may move on. A second tap during the slide would open things twice or go back too far.
    fun settled() = nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED
    val back: () -> Unit = {
        if (settled()) {
            val returns = visit != null && nav.currentBackStackEntry?.id == visit
            if (returns) { visit = null; jumping = true; onReturn() } else jumping = false
            nav.popBackStack()
        }
    }
    fun go(to: String) { if (settled()) { jumping = false; nav.navigate(to) { launchSingleTop = true } } }
    val travel = tween<IntOffset>(Motion.TRAVEL, easing = Motion.level)

    // The new screen slides over the old one, which gives way a little. Both stay solid, so nothing flashes between them.
    NavHost(
        // Whatever was open last must not flash up before the screen that was asked for.
        nav, start, Modifier.background(LocalWing.current.ground).drawWithContent { if (open == null || !onboarded) drawContent() },
        enterTransition = { if (jumping) EnterTransition.None else slideInHorizontally(travel) { it } },
        exitTransition = { if (jumping) ExitTransition.None else slideOutHorizontally(travel) { -it / 4 } },
        popEnterTransition = { if (jumping) EnterTransition.None else slideInHorizontally(travel) { -it / 4 } },
        popExitTransition = { if (jumping) ExitTransition.None else slideOutHorizontally(travel) { it } },
    ) {
        composable("onboarding") { OnboardingScreen { nav.navigate("home") { popUpTo("onboarding") { inclusive = true } } } }
        composable("home") {
            MainScreen { place, to ->
                when (place) {
                    Place.CHATS -> HomeScreen(onSearch = { go("chats") }, onChat = { go("chat/$it") }, onProviders = { go("providers") }, onSettings = { to(Place.SETTINGS) }, onUpdate = { go("update") })
                    Place.STYLE -> StyleScreen()
                    Place.SETTINGS -> SettingsScreen(onProviders = { go("providers") }, onUpdate = { go("update") }, onDiagnostics = { go("diagnostics") }, onReport = { go("report") }, onErased = { nav.navigate("onboarding") { popUpTo(0) } })
                }
            }
        }
        composable("chats") { ChatsScreen(back) { go("chat/$it") } }
        composable("chat/{id}?tab={tab}", listOf(navArgument("id") { type = NavType.LongType }, optional("tab"))) { e ->
            val id = e.arguments!!.getLong("id")
            ChatDetailScreen(back, DetailTab.entries.firstOrNull { it.name == e.arguments?.getString("tab") } ?: DetailTab.MESSAGES, onContext = { go("context/$id") })
        }
        composable("context/{id}", listOf(navArgument("id") { type = NavType.LongType })) { ContextScreen(back) }
        composable("providers") { ProvidersScreen(back) { go("provider/${it.id}") } }
        composable("provider/{provider}?at={at}", listOf(optional("at"))) { e ->
            ProviderScreen(ProviderId.fromId(e.arguments!!.getString("provider")!!)!!, back, Links.Field.entries.firstOrNull { it.name == e.arguments?.getString("at") })
        }
        composable("update") { UpdateScreen(back) }
        composable("diagnostics") { DiagnosticsScreen(back) }
        composable("report") { ReportScreen(back) }
    }
    // After the NavHost, so that this answers the system's back gesture before it does.
    val top by nav.currentBackStackEntryAsState()
    BackHandler(visit != null && top?.id == visit, back)
}

private fun optional(name: String) = navArgument(name) { type = NavType.StringType; nullable = true; defaultValue = null }
