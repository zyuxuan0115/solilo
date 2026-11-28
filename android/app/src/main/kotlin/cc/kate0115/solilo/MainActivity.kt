package cc.kate0115.solilo

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cc.kate0115.solilo.ui.AuthScreen
import cc.kate0115.solilo.ui.SoliloViewModel
import cc.kate0115.solilo.ui.TimelineWorkspaceScreen
import cc.kate0115.solilo.ui.theme.LocalSoliloColors
import cc.kate0115.solilo.ui.theme.SoliloTheme
import coil.Coil
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder

class MainActivity : ComponentActivity() {
  private val viewModel: SoliloViewModel by viewModels()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    Coil.setImageLoader(
      ImageLoader.Builder(applicationContext)
        .components {
          if (Build.VERSION.SDK_INT >= 28) {
            add(ImageDecoderDecoder.Factory())
          } else {
            add(GifDecoder.Factory())
          }
        }
        .build(),
    )

    viewModel.handleOAuthCallbackUri(intent?.data)
    enableEdgeToEdge()

    setContent {
      val state by viewModel.uiState.collectAsStateWithLifecycle()

      SoliloTheme(themePreference = state.themePreference) {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background,
        ) {
          when {
            !state.authReady -> {
              Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("正在载入 Solilo…", color = LocalSoliloColors.current.muted)
              }
            }
            !state.isAuthenticated && !state.isSandbox -> {
              AuthScreen(
                apiBaseUrl = state.apiBaseUrl,
                authBusy = state.authBusy,
                authError = state.authError,
                onSubmitAuth = { email, pw, isSignUp ->
                  viewModel.signInOrSignUp(email, pw, isSignUp)
                },
                onUpdateApiBaseUrl = { viewModel.updateApiBaseUrl(it) },
                onEnterSandbox = { viewModel.enterSandbox() },
              )
            }
            else -> {
              TimelineWorkspaceScreen(
                state = state,
                viewModel = viewModel,
              )
            }
          }
        }
      }
    }
  }

  override fun onNewIntent(intent: Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    viewModel.handleOAuthCallbackUri(intent.data)
  }
}
