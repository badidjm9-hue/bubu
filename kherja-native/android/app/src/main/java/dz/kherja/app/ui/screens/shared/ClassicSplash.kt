package dz.kherja.app.ui.screens.shared

import dz.kherja.app.ui.glass.BubuColor
import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.widget.VideoView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dz.kherja.app.R
import dz.kherja.app.ui.shared.MotoEngineSound
import kotlinx.coroutines.delay

/** True when the phone is in silent/vibrate mode or the media volume is zero: the classic horn must then stay quiet. */
fun deviceIsSilent(context: Context): Boolean = try {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    am.ringerMode != AudioManager.RINGER_MODE_NORMAL || am.getStreamVolume(AudioManager.STREAM_MUSIC) == 0
} catch (e: Exception) { false }

/**
 * The ORIGINAL BUBU intro (remote ca43c43): the BUBU logo for 1.5 s, then the 10 s portrait video edge-to-edge (aspect fill, system bars
 * hidden) with the horn (MotoEngineSound.playHorn; the engine loop file was never bundled, so it stays a no-op exactly as before).
 * The video itself is muted — the horn is the intro audio. Tap anywhere or the Skip pill to leave. Unlike the old ExoPlayer version this uses the
 * platform [VideoView]/MediaPlayer (no media3 dependency). Any playback error calls [onFallback] so the caller shows the Aqua splash instead.
 */
@Composable
fun ClassicBubuSplash(withSound: Boolean, onFinished: () -> Unit, onFallback: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    var video by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    val sound = remember { MotoEngineSound(context) }
    fun finish() { if (!done) { done = true; sound.stop(); onFinished() } }
    fun fallback() { if (!done) { done = true; sound.stop(); onFallback() } }

    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()); sound.stop() }
    }
    LaunchedEffect(Unit) {
        delay(1500)
        if (!done) { video = true; if (withSound) { sound.play(); sound.playHorn() } }
    }
    Box(Modifier.fillMaxSize().background(Color.Black).clickable { finish() }) {
        if (!video) {
            Box(Modifier.fillMaxSize().background(BubuColor.Card), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.bubu_logo_bu), contentDescription = null, modifier = Modifier.fillMaxWidth(0.6f))
            }
        } else {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoURI(Uri.parse("android.resource://${ctx.packageName}/${R.raw.bubu_splash_scare_final}"))
                        setOnPreparedListener { mp -> mp.setVolume(0f, 0f); mp.isLooping = false; start() }
                        setOnCompletionListener { finish() }
                        setOnErrorListener { _, _, _ -> fallback(); true }
                    }
                },
                onRelease = { it.stopPlayback() },
                modifier = Modifier.fillMaxSize()
            )
        }
        Text(
            stringResource(R.string.common_skip), color = Color.White,
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape).padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}
