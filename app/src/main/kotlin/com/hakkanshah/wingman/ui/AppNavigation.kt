package com.hakkanshah.wingman.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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

@Composable
fun AppNavigation(onboarded: Boolean, open: String?, onOpened: () -> Unit) {
    val nav = rememberNavController()
    // Read once: finishing onboarding navigates by itself and must not rebuild the graph.
    val start = remember { if (onboarded) "home" else "onboarding" }
    LaunchedEffect(open) { if (open != null) { if (onboarded) nav.navigate(open) { launchSingleTop = true }; onOpened() } }
    val back: () -> Unit = { nav.popBackStack() }
    val ease = tween<IntOffset>(Motion.STANDARD, easing = Motion.level)

    NavHost(
        nav, start, Modifier.background(LocalWing.current.ground),
        enterTransition = { slideInHorizontally(ease) { it / 5 } + fadeIn(tween(Motion.QUICK)) },
        exitTransition = { fadeOut(tween(Motion.QUICK)) },
        popEnterTransition = { fadeIn(tween(Motion.QUICK)) },
        popExitTransition = { slideOutHorizontally(ease) { it / 5 } + fadeOut(tween(Motion.QUICK)) },
    ) {
        composable("onboarding") { OnboardingScreen { nav.navigate("home") { popUpTo("onboarding") { inclusive = true } } } }
        composable("home") { HomeScreen(onChats = { nav.navigate("chats") }, onChat = { nav.navigate("chat/$it") }, onProviders = { nav.navigate("providers") }, onSettings = { nav.navigate("settings") }) }
        composable("chats") { ChatsScreen(back) { nav.navigate("chat/$it") } }
        composable("chat/{id}", listOf(navArgument("id") { type = NavType.LongType })) { e ->
            val id = e.arguments!!.getLong("id")
            ChatDetailScreen(back, onContext = { nav.navigate("context/$id") })
        }
        composable("context/{id}", listOf(navArgument("id") { type = NavType.LongType })) { ContextScreen(back) }
        composable("providers") { ProvidersScreen(back) { nav.navigate("provider/${it.id}") } }
        composable("provider/{provider}") { e -> ProviderScreen(ProviderId.fromId(e.arguments!!.getString("provider")!!)!!, back) }
        composable("settings") { SettingsScreen(back, onProviders = { nav.navigate("providers") }, onMore = { nav.navigate("more") }, onErased = { nav.navigate("onboarding") { popUpTo(0) } }) }
        composable("more") { MoreSettingsScreen(back, onDiagnostics = { nav.navigate("diagnostics") }) }
        composable("diagnostics") { DiagnosticsScreen(back) }
    }
}
