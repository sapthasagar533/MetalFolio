package com.sagar.metalfolio

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.sagar.metalfolio.ui.AppRoot
import com.sagar.metalfolio.ui.theme.MetalFolioTheme

/** Single activity; all screens live inside [AppRoot]'s NavHost. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MetalFolioTheme {
                AppRoot()
            }
        }
    }
}
