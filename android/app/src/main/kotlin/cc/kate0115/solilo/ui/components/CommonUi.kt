package cc.kate0115.solilo.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import cc.kate0115.solilo.model.FediversePlatform
import cc.kate0115.solilo.ui.theme.LocalSoliloColors
import cc.kate0115.solilo.ui.theme.MastodonDotColor
import cc.kate0115.solilo.ui.theme.MisskeyDotColor

@Composable
fun SoliloPrimaryButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
  content: @Composable RowScope.() -> Unit,
) {
  val soliloColors = LocalSoliloColors.current
  Button(
    onClick = onClick,
    modifier = modifier.defaultMinSize(minHeight = 46.dp),
    enabled = enabled,
    shape = RoundedCornerShape(999.dp),
    border = BorderStroke(1.dp, soliloColors.primaryButtonBorder),
    colors = ButtonDefaults.buttonColors(
      containerColor = soliloColors.primaryButtonBg,
      contentColor = soliloColors.primaryButtonFg,
      disabledContainerColor = soliloColors.primaryButtonBg.copy(alpha = 0.55f),
      disabledContentColor = soliloColors.primaryButtonFg.copy(alpha = 0.65f),
    ),
    contentPadding = contentPadding,
    content = content,
  )
}

@Composable
fun PlatformDot(platform: FediversePlatform, modifier: Modifier = Modifier) {
  val color = if (platform == FediversePlatform.MASTODON) MastodonDotColor else MisskeyDotColor
  Box(
    modifier = modifier
      .size(8.dp)
      .clip(CircleShape)
      .background(color),
  )
}

fun openUrlInBrowserOrTab(context: Context, rawUrl: String) {
  val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return
  runCatching {
    CustomTabsIntent.Builder().build().launchUrl(context, uri)
  }.onFailure {
    runCatching {
      context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
  }
}
