package com.jemon.app.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.jemon.app.JemonApp

object Routes {
    const val HOME = "home"
    const val UPLOAD = "upload"
    const val SETTINGS = "settings"
    const val PLAYER = "player/{streamUrl}/{startMs}/{endMs}"
    fun player(streamUrl: String, startMs: Long, endMs: Long): String {
        val encoded = java.net.URLEncoder.encode(streamUrl, "UTF-8")
        return "player/$encoded/$startMs/$endMs"
    }
}

@Composable
fun JemonNavHost(app: JemonApp) {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                repository = app.repository,
                onUploadClick = { nav.navigate(Routes.UPLOAD) },
                onSettingsClick = { nav.navigate(Routes.SETTINGS) },
                onHitClick = { hit ->
                    nav.navigate(Routes.player(hit.streamUrl, hit.startMs, hit.endMs))
                },
            )
        }
        composable(Routes.UPLOAD) {
            UploadScreen(
                repository = app.repository,
                onDone = { nav.popBackStack() },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                settingsStore = app.settingsStore,
                onDone = { nav.popBackStack() },
            )
        }
        composable(
            Routes.PLAYER,
            arguments = listOf(
                navArgument("streamUrl") { type = NavType.StringType },
                navArgument("startMs") { type = NavType.LongType },
                navArgument("endMs") { type = NavType.LongType },
            ),
        ) { entry ->
            val raw = entry.arguments?.getString("streamUrl").orEmpty()
            val decoded = java.net.URLDecoder.decode(raw, "UTF-8")
            val start = entry.arguments?.getLong("startMs") ?: 0L
            val end = entry.arguments?.getLong("endMs") ?: 0L
            PlayerScreen(streamUrl = decoded, startMs = start, endMs = end, onBack = { nav.popBackStack() })
        }
    }
}
