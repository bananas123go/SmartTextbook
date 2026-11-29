package com.example.smarttextbook

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.smarttextbook.ui.AppRoot
import com.example.smarttextbook.ui.theme.AppTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = (application as SmartTextbookApp).container.settings
        setContent {
            val themeMode by settings.themeMode.collectAsState()
            val dynamicColor by settings.dynamicColor.collectAsState()
            AppTheme(themeMode = themeMode, dynamicColor = dynamicColor) {
                AppRoot()
            }
        }
    }
}
