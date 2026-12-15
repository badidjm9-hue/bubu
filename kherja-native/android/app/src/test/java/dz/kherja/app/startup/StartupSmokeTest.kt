package dz.kherja.app.startup

import android.os.Looper
import androidx.test.core.app.ActivityScenario
import dz.kherja.app.KherjaApp
import dz.kherja.app.MainActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * Launches the REAL Application (KherjaApp.onCreate: container, Firebase push job, sync collector) and MainActivity of the
 * flavor under test, lets the splash / intro run for 10 simulated seconds (taps are not needed: the curtain ends by itself),
 * and asserts the process did not die and the activity is still alive. Any uncaught exception on the main thread fails the test.
 * Runs for both flavors (testPassengerDebugUnitTest / testDriverDebugUnitTest). Debug build only: R8 is not exercised here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = KherjaApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StartupSmokeTest {
    @Test fun appAndMainActivityStartAndSurviveTheSplash() {
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            repeat(100) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(100)) }
            sc.onActivity { a ->
                assertNotNull((a.application as KherjaApp).container)
                assertFalse(a.isFinishing)
            }
        }
    }
}
