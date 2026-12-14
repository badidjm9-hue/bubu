package dz.kherja.app

import android.app.AlertDialog
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Process
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Diagnostic aid, active ONLY in builds made with -Pbubu.diagCrash=true (BuildConfig.DIAG_CRASH). When the app dies from an uncaught
 * exception it saves the stack trace in the app's private storage; the next launch shows it in a dialog so it can be photographed.
 * With the flag off (every normal build) none of this runs.
 */
object CrashReporter {
    private const val FILE = "last_crash.txt"

    fun install(app: Application) {
        if (!BuildConfig.DIAG_CRASH) return
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val sw = StringWriter(); error.printStackTrace(PrintWriter(sw))
                File(app.filesDir, FILE).writeText("thread=${thread.name}\n$sw")
            }
            runCatching {
                val sw = StringWriter(); error.printStackTrace(PrintWriter(sw))
                app.startActivity(Intent(app, CrashActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    .putExtra("trace", "thread=${thread.name}\n" + sw.toString().take(12000)))
                Thread.sleep(400)
            }.onFailure { previous?.uncaughtException(thread, error) }
            Process.killProcess(Process.myPid())
        }
    }

    /** Shows the saved crash (if any) in a scrollable dialog, then deletes it when dismissed. */
    fun showPending(context: Context) {
        if (!BuildConfig.DIAG_CRASH) return
        val file = File(context.filesDir, FILE)
        val trace = runCatching { if (file.exists()) file.readText() else null }.getOrNull() ?: return
        val text = TextView(context).apply { this.text = trace.take(9000); textSize = 9f; setTextIsSelectable(true); setPadding(24, 24, 24, 24) }
        val scroll = ScrollView(context).apply { addView(text) }
        AlertDialog.Builder(context).setTitle("Last crash (diagnostic build)").setView(scroll)
            .setPositiveButton("Close") { _, _ -> runCatching { file.delete() } }.show()
    }
}
