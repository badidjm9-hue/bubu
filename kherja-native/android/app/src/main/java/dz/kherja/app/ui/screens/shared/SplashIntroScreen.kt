package dz.kherja.app.ui.screens.shared

import android.app.Activity
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import dz.kherja.app.BuildConfig
import dz.kherja.app.R
import androidx.compose.ui.res.stringResource
import dz.kherja.app.ui.shared.MotoEngineSound
import dz.kherja.app.ui.theme.RoyalBlue
import kotlinx.coroutines.delay

private enum class Phase { LOGO, VIDEO }

/**
 * BUBU animated splash / intro, shown once on cold start (see RootScreen
 * in MainActivity).
 *
 * Sequence:
 *   1. BUBU app logo, full-screen (1.5 s)
 *   2. The single-scene video, FULL-SCREEN edge-to-edge — one scene:
 *      the camera starts very close on BUBU's blue car (BUBU driving,
 *      girl BUBU beside him), then a loud motorcycle horn, the camera
 *      pulls back and BUBU's blue motorcycle (helmeted BUBU riding, a
 *      second BUBU behind) zooms past at crazy speed — BUBU in the car
 *      is startled, then angry, while BUBU on the bike laughs. The clip
 *      is portrait 720×1280, 10 s, and plays with resize_mode FILL
 *      (aspect fill), so it covers the whole phone screen with no black
 *      bars, no padding and no letterboxing. System bars are hidden
 *      (immersive mode) while the intro is on screen. The engine sound
 *      plays for the whole intro (logo phase + video); the horn sounds
 *      when the video starts (see MotoEngineSound).
 *   3. The normal app (onboarding / login / home)
 *
 * Tap anywhere — or the Skip pill — to jump straight to the app. When the
 * user has animations turned off (animator duration scale 0 — Android's
 * closest equivalent to Reduce Motion), only the static BUBU logo is
 * shown briefly (1 s): no video, no sound.
 */
@OptIn(UnstableApi::class)
@Composable
fun SplashIntroScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val reduceMotion = remember {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        ) == 0f
    }
    var phase by remember { mutableStateOf(Phase.LOGO) }
    var finished by remember { mutableStateOf(false) }
    val sound = remember { MotoEngineSound(context) }

    fun finish() {
        if (finished) return
        finished = true
        sound.stop()
        onFinished()
    }

    // Immersive mode for the whole intro: hide status + navigation bars,
    // restore them when the intro leaves.
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            sound.stop()
        }
    }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            // Reduced motion: static logo only, briefly — no video,
            // no engine sound.
            delay(1000)
            finish()
        } else {
            // The engine loop starts with the splash (logo phase) and
            // runs for the whole intro — logo + video — until the intro
            // ends or the user skips it (finish() stops it).
            sound.play()
            delay(1500)
            if (!finished) {
                phase = Phase.VIDEO
                sound.playHorn()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable { finish() }
    ) {
        when (phase) {
            // W-01 LOGO phase (prototype): full royal-blue screen — the
            // approved BU badge (white BU on royal blue, so the tile
            // blends into the background and only the monogram shows),
            // the BUBU mascot in a white circle, three dots, and the
            // "Version 1.0 · Made in Algeria" footer (real version from
            // BuildConfig). Video / sound / timing logic is untouched.
            Phase.LOGO -> Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(RoyalBlue),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize().padding(32.dp)
                ) {
                    // Top weight spacer centres the logo/mascot/dots group;
                    // the bottom one pins the version footer to the foot.
                    Spacer(modifier = Modifier.weight(1f))
                    Image(
                        painter = painterResource(R.drawable.bubu_logo_bu),
                        contentDescription = null,
                        modifier = Modifier.size(140.dp)
                    )
                    Spacer(modifier = Modifier.height(32.dp))
                    Image(
                        painter = painterResource(R.drawable.bubu),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(120.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .border(3.dp, Color.White, CircleShape)
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    // W-01 welcome copy (prototype): title + subtitle +
                    // tagline. The brand name is BUBU (the prototype still
                    // says KHERJA in this line; the rebrand renamed it).
                    Text(
                        text = stringResource(R.string.splash_welcome_title),
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.splash_welcome_subtitle),
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(R.string.splash_tagline),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.6f))
                        )
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.35f))
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME} · Made in Algeria",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Phase.VIDEO -> SplashVideo(onEnded = { finish() })
        }
        // Skip pill — bottom end; tapping it (or anywhere) skips.
        Text(
            text = stringResource(R.string.common_skip),
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

/**
 * The single-scene splash video, played FULL-SCREEN edge-to-edge with
 * ExoPlayer: PlayerView resize_mode FILL (aspect fill) on a view that
 * fills the whole screen — no padding, no margins, no letterboxing.
 * The clip is portrait 720×1280, 10 s, so on a phone it fills the
 * screen with (almost) no cropping. Muted: the engine sound + horn is
 * the intro audio.
 */
@OptIn(UnstableApi::class)
@Composable
private fun SplashVideo(onEnded: () -> Unit) {
    val context = LocalContext.current
    var ended by remember { mutableStateOf(false) }
    fun endOnce() {
        if (!ended) {
            ended = true
            onEnded()
        }
    }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(
                MediaItem.fromUri(
                    "android.resource://${context.packageName}/${R.raw.bubu_splash_scare_final}"
                )
            )
            volume = 0f
            repeatMode = Player.REPEAT_MODE_OFF
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(state: Int) {
                    if (state == Player.STATE_ENDED) endOnce()
                }
            })
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(Unit) { onDispose { player.release() } }

    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                useController = false // no playback controls on the intro
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FILL
                this.player = player
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}
