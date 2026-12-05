package dz.kherja.app.ui.screens.shared

import androidx.compose.runtime.Composable

/**
 * Legacy entry point kept so older call sites / screenshot tests still compile. The old implementation (a 10 s ExoPlayer
 * video of the blue car and a blue "Get Started" splash, engine/horn sounds, immersive mode) was the pre-Aqua look and has
 * been removed together with its video/audio resources and the media3 dependency. It now simply shows the Aqua splash.
 */
@Composable
fun SplashIntroScreen(onFinished: () -> Unit) = BubuAquaSplash(firstLaunch = true, onFinished = onFinished)
