package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.KokpitMainScaffold
import com.example.ui.ObdViewModel
import com.example.ui.theme.KokpitObdTheme

class MainActivity : ComponentActivity() {
  private val viewModel: ObdViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    enableEdgeToEdge()
    setContent {
      val prefs by viewModel.preferences.collectAsStateWithLifecycle()
      val lifecycleOwner = LocalLifecycleOwner.current

      DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
          when (event) {
            Lifecycle.Event.ON_START -> viewModel.onAppForeground()
            Lifecycle.Event.ON_STOP -> viewModel.onAppBackground()
            else -> Unit
          }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
      }

      KokpitObdTheme(
        themeMode = prefs.themeMode,
        accentScheme = prefs.accentScheme,
        fontFamily = prefs.fontFamily,
        fontWeight = prefs.fontWeight,
        fontSize = prefs.fontSize,
      ) {
        KokpitMainScaffold(viewModel = viewModel)
      }
    }
  }
}
