package dz.kherja.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/**
 * Diagnostic screen, only ever started by [CrashReporter] in builds made with -Pbubu.diagCrash=true. It runs in its own process (":crash")
 * so it can still appear when the main process dies while starting up.
 */
class CrashActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val trace = intent.getStringExtra("trace") ?: "(no trace)"
        val text = TextView(this).apply { this.text = trace; textSize = 10f; setTextIsSelectable(true); setPadding(24, 24, 24, 24) }
        val copy = Button(this).apply {
            this.text = "Copy"
            setOnClickListener {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("crash", trace))
            }
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(context).apply { this.text = "BUBU stopped: send a screenshot of this page"; textSize = 15f; setPadding(24, 48, 24, 8) })
            addView(copy)
            addView(ScrollView(context).apply { addView(text) })
        })
    }
    private val android.view.View.context get() = this@CrashActivity
}
