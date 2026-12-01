package com.androidmanager

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.androidmanager.ui.AppRoot
import com.androidmanager.ui.theme.AndroidManagerTheme

/**
 * AppCompatActivity is used (instead of plain ComponentActivity) so that
 * AppCompatDelegate.setApplicationLocales() can switch the in-app language
 * on every Android version (Automatic / Русский / English).
 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            AndroidManagerTheme {
                AppRoot()
            }
        }
    }
}
