package com.jemon.app.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.jemon.app.JemonApp
import java.net.URLDecoder
import java.net.URLEncoder

object Routes {
    const val HOME = "home"
    const val SETTINGS = "settings"
    const val VIDEO_DETAIL = "video/{videoId}"
    const val PLAYER = "player/{streamUrl}/{startMs}/{endMs}/{title}/{score}"
    const val COMPARE = "compare/{videoId}/{startMs}/{endMs}"

    fun videoDetail(videoId: String): String = "video/$videoId"

    fun player(streamUrl: String, startMs: Long, endMs: Long, title: String, score: Double?): String {
        val encStream = URLEncoder.encode(streamUrl, "UTF-8")
        val encTitle = URLEncoder.encode(title, "UTF-8")
        val scoreArg = score?.toString() ?: "-1"
        return "player/$encStream/$startMs/$endMs/$encTitle/$scoreArg"
    }

    fun compare(videoId: String, startMs: Long, endMs: Long): String =
        "compare/$videoId/$startMs/$endMs"
}

@Composable
fun JemonNavHost(app: JemonApp) {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                repository = app.repository,
                onSettingsClick = { nav.navigate(Routes.SETTINGS) },
                onVideoClick = { video -> nav.navigate(Routes.videoDetail(video.id)) },
                onHitClick = { hit ->
                    nav.navigate(
                        Routes.player(
                            streamUrl = hit.streamUrl,
                            startMs = hit.startMs,
                            endMs = hit.endMs,
                            title = hit.videoTitle,
                            score = hit.score,
                        ),
                    )
                },
            )
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                settingsStore = app.settingsStore,
                repository = app.repository,
                onBack = { nav.popBackStack() },
            )
        }
        composable(
            Routes.VIDEO_DETAIL,
            arguments = listOf(navArgument("videoId") { type = NavType.StringType }),
        ) { entry ->
            val videoId = entry.arguments?.getString("videoId").orEmpty()
            VideoDetailScreen(
                videoId = videoId,
                repository = app.repository,
                onBack = { nav.popBackStack() },
                onPlaySegment = { segment, video ->
                    nav.navigate(
                        Routes.player(
                            streamUrl = video.streamUrl,
                            startMs = segment.startMs,
                            endMs = segment.endMs,
                            title = video.filename,
                            score = null,
                        ),
                    )
                },
                onPlayFromStart = { video ->
                    nav.navigate(
                        Routes.player(
                            streamUrl = video.streamUrl,
                            startMs = 0L,
                            endMs = ((video.durationSeconds ?: 0.0) * 1000).toLong(),
                            title = video.filename,
                            score = null,
                        ),
                    )
                },
                onCompareSegment = { segment ->
                    nav.navigate(Routes.compare(segment.videoId, segment.startMs, segment.endMs))
                },
                onDeleted = { nav.popBackStack() },
            )
        }
        composable(
            Routes.COMPARE,
            arguments = listOf(
                navArgument("videoId") { type = NavType.StringType },
                navArgument("startMs") { type = NavType.LongType },
                navArgument("endMs") { type = NavType.LongType },
            ),
        ) { entry ->
            val vid = entry.arguments?.getString("videoId").orEmpty()
            val startMs = entry.arguments?.getLong("startMs") ?: 0L
            val endMs = entry.arguments?.getLong("endMs") ?: 0L
            CompareScreen(
                videoId = vid,
                startMs = startMs,
                endMs = endMs,
                repository = app.repository,
                onBack = { nav.popBackStack() },
                onHitClick = { hit ->
                    nav.navigate(
                        Routes.player(
                            streamUrl = hit.streamUrl,
                            startMs = hit.startMs,
                            endMs = hit.endMs,
                            title = hit.videoTitle,
                            score = hit.score,
                        ),
                    )
                },
            )
        }
        composable(
            Routes.PLAYER,
            arguments = listOf(
                navArgument("streamUrl") { type = NavType.StringType },
                navArgument("startMs") { type = NavType.LongType },
                navArgument("endMs") { type = NavType.LongType },
                navArgument("title") { type = NavType.StringType },
                navArgument("score") { type = NavType.StringType },
            ),
        ) { entry ->
            val raw = entry.arguments?.getString("streamUrl").orEmpty()
            val decoded = URLDecoder.decode(raw, "UTF-8")
            val rawTitle = entry.arguments?.getString("title").orEmpty()
            val decodedTitle = URLDecoder.decode(rawTitle, "UTF-8")
            val startMs = entry.arguments?.getLong("startMs") ?: 0L
            val endMs = entry.arguments?.getLong("endMs") ?: 0L
            val scoreRaw = entry.arguments?.getString("score").orEmpty()
            val score = scoreRaw.toDoubleOrNull()?.takeIf { it >= 0 }
            PlayerScreen(
                streamUrl = decoded,
                startMs = startMs,
                endMs = endMs,
                videoTitle = decodedTitle,
                score = score,
                onBack = { nav.popBackStack() },
            )
        }
    }
}
