package com.romanianguy.klover

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.romanianguy.klover.data.history.ContinueShortcut
import com.romanianguy.klover.data.notify.OpenSeriesIntent
import com.romanianguy.klover.ui.KloverRoot
import com.romanianguy.klover.ui.LaunchRequests

class MainActivity : ComponentActivity() {
    @Volatile
    private var ready = false

    override fun onCreate(savedInstanceState: Bundle?) {
        splashScreen.setOnExitAnimationListener { splash ->
            splash.animate().alpha(0f).setDuration(SPLASH_FADE_MS).withEndAction { splash.remove() }.start()
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        holdFirstFrame()
        handle(intent)
        setContent { KloverRoot(onReady = { ready = true }) }
    }

    // holds the launch screen until the first frame is how it will stay (one change instead of three); a short limit so it never waits for good
    private fun holdFirstFrame() {
        val content = findViewById<View>(android.R.id.content)
        val started = SystemClock.elapsedRealtime()
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (ready || SystemClock.elapsedRealtime() - started > FIRST_FRAME_LIMIT_MS) {
                    content.viewTreeObserver.removeOnPreDrawListener(this)
                    return true
                }
                return false
            }
        })
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        when (intent?.action) {
            ContinueShortcut.ACTION -> {
                val chapter = intent.getIntExtra(ContinueShortcut.EXTRA_CHAPTER, 0)
                val account = intent.getStringExtra(ContinueShortcut.EXTRA_ACCOUNT)
                if (chapter > 0 && account != null) LaunchRequests.pending.value = LaunchRequests.Continue(chapter, account)
            }
            OpenSeriesIntent.ACTION -> {
                val series = intent.getIntExtra(OpenSeriesIntent.EXTRA_SERIES, 0)
                val account = intent.getStringExtra(OpenSeriesIntent.EXTRA_ACCOUNT)
                if (series > 0 && account != null) LaunchRequests.pending.value = LaunchRequests.OpenSeries(series, account)
            }
            else -> return
        }
        // handled once: turning the phone or coming back must not open it again
        intent.action = null
    }

    private companion object {
        const val FIRST_FRAME_LIMIT_MS = 1_500L
        const val SPLASH_FADE_MS = 260L
    }
}
