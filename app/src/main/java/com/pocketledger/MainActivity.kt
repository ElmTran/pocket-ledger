package com.pocketledger

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        val prefs = Prefs(newBase)
        applyOverrideConfiguration(Configuration().apply {
            setLocale(Locale.forLanguageTag(prefs.language))
            uiMode = prefs.theme
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val light = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
        setContent { PocketLedgerApp(viewModel()) }
        // When the activity is recreated the platform layout may fit the cutout a second time.
        val content = findViewById<android.view.View>(android.R.id.content)
        (content.parent as? android.view.View)?.fitsSystemWindows = false
    }
}
