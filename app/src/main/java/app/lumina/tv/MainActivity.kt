package app.lumina.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import app.lumina.tv.ui.AppRoot
import app.lumina.tv.ui.LocalRepo
import app.lumina.tv.ui.theme.LuminaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = (application as LuminaApp).repository
        setContent {
            CompositionLocalProvider(LocalRepo provides repository) {
                LuminaTheme {
                    AppRoot()
                }
            }
        }
    }
}
