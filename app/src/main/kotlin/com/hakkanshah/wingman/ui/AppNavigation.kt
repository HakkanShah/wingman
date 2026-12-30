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
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hakkanshah.wingman.core.ai.ProviderId
import com.hakkanshah.wingman.ui.chats.ChatDetailScreen
import com.hakkanshah.wingman.ui.chats.ChatsScreen
import com.hakkanshah.wingman.ui.chats.ContextScreen
import com.hakkanshah.wingman.ui.home.HomeScreen
import com.hakkanshah.wingman.ui.onboarding.OnboardingScreen
import com.hakkanshah.wingman.ui.providers.ProviderScreen
import com.hakkanshah.wingman.ui.providers.ProvidersScreen
import com.hakkanshah.wingman.ui.settings.DiagnosticsScreen
import com.hakkanshah.wingman.ui.settings.MoreSettingsScreen
import com.hakkanshah.wingman.ui.settings.SettingsScreen
import com.hakkanshah.wingman.ui.theme.LocalWing
import com.hakkanshah.wingman.ui.theme.Motion
import com.hakkanshah.wingman.ui.update.UpdateScreen

@Composable
fun AppNavigation(onboarded: Boolean, open: String?, onUpdateNow: () -> Unit, onOpened: () -> Unit) {
    val nav = rememberNavController()
    // Read once: finishing onboarding navigates by itself and must not rebuild the graph.
    val start = remember { if (onboarded) "home" else "onboarding" }
    LaunchedEffect(open) { 
        if (open == null) return@LaunchedEffect
        if (onboarded) { nav.navigate("update") { launchSingleTop = true }; if (open == MainActivity.UPDATE_NOW) onUpdateNow() }
        onOpened()
    }
    // Only the screen that has arrived may move on. A second tap during the slide would open things twice or go back too far.
    fun settled() = nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED
    val back: () -> Unit = { if (settled()) nav.popBackStack() }
    fun go(to: String) { if (settled()) nav.navigate(to) { launchSingleTop = true } }
    val travel = tween<IntOffset>(Motion.TRAVEL, easing = Motion.level)

    // The new screen slides over the old one, which gives way a little. Both stay solid, so nothing flashes between them.
    NavHost(
        nav, start, Modifier.background(LocalWing.current.ground),
        enterTransition = { slideInHorizontally(travel) { it } },
        exitTransition = { slideOutHorizontally(travel) { -it / 4 } },
        popEnterTransition = { slideInHorizontally(travel) { -it / 4 } },
        popExitTransition = { slideOutHorizontally(travel) { it } },
    ) {
        composable("onboarding") { OnboardingScreen { nav.navigate("home") { popUpTo("onboarding") { inclusive = true } } } }
        composable("home") { HomeScreen(onChats = { go("chats") }, onChat = { go("chat/$it") }, onProviders = { go("providers") }, onSettings = { go("settings") }, onUpdate = { go("update") }) }
        composable("chats") { ChatsScreen(back) { go("chat/$it") } }
        composable("chat/{id}", listOf(navArgument("id") { type = NavType.LongType })) { e ->
            val id = e.arguments!!.getLong("id")
            ChatDetailScreen(back, onContext = { go("context/$id") })
        }
        composable("context/{id}", listOf(navArgument("id") { type = NavType.LongType })) { ContextScreen(back) }
        composable("providers") { ProvidersScreen(back) { go("provider/${it.id}") } }
        composable("provider/{provider}") { e -> ProviderScreen(ProviderId.fromId(e.arguments!!.getString("provider")!!)!!, back) }
        composable("settings") { SettingsScreen(back, onProviders = { go("providers") }, onMore = { go("more") }, onUpdate = { go("update") }, onErased = { nav.navigate("onboarding") { popUpTo(0) } }) }
        composable("more") { MoreSettingsScreen(back, onDiagnostics = { go("diagnostics") }) }
        composable("update") { UpdateScreen(back) }
        composable("diagnostics") { DiagnosticsScreen(back) }
    }
}
