package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.navigation.AsiAppRoot
import com.example.ui.theme.AsiManagerTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as AsiApplication
        setContent {
            AsiManagerTheme {
                AsiAppRoot(app = app)
            }
        }
    }
}
