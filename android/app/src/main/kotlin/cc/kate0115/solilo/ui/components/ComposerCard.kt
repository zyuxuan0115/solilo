package cc.kate0115.solilo.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.kate0115.solilo.data.MAX_PHOTOS_PER_POST
import cc.kate0115.solilo.data.MAX_POST_CHARS
import cc.kate0115.solilo.model.ConnectedAccount
import cc.kate0115.solilo.model.FediversePlatform
import cc.kate0115.solilo.model.FediverseVisibility
import cc.kate0115.solilo.model.PendingPhoto
import cc.kate0115.solilo.model.PostMedia
import cc.kate0115.solilo.model.PostMediaAttachmentInput
import cc.kate0115.solilo.model.SoliloVisibility
import cc.kate0115.solilo.ui.theme.LocalSoliloColors
import coil.compose.AsyncImage
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ComposerCard(
  accounts: List<ConnectedAccount>,
  onUploadPhoto: suspend (PendingPhoto) -> PostMedia,
  onPublish: suspend (
    content: String,
    contentWarning: String?,
    visibility: SoliloVisibility,
    fediverseVisibility: FediverseVisibility,
    media: List<PostMediaAttachmentInput>,
    accountIds: List<String>,
  ) -> Unit,
  onRequestOpenAccounts: (FediversePlatform) -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val soliloColors = LocalSoliloColors.current

  var content by rememberSaveable { mutableStateOf("") }
  var showCw by rememberSaveable { mutableStateOf(false) }
  var contentWarning by rememberSaveable { mutableStateOf("") }
  var pendingPhotos by remember { mutableStateOf<List<PendingPhoto>>(emptyList()) }
  var visibility by rememberSaveable { mutableStateOf(SoliloVisibility.PUBLIC) }
  var fediverseVisibility by rememberSaveable { mutableStateOf(FediverseVisibility.PUBLIC) }
  var selectedAccountIds by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
  var uploadingPhotos by remember { mutableStateOf(false) }
  var publishing by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }

  fun appendPickedUris(uris: List<Uri>) {
    if (uris.isEmpty()) return
    val remaining = MAX_PHOTOS_PER_POST - pendingPhotos.size
    if (remaining <= 0) {
      errorText = "按照 Mastodon 规则，每条动态最多只能上传 $MAX_PHOTOS_PER_POST 张照片。"
      return
    }
    val accepted = uris.take(remaining).map { uri ->
      PendingPhoto(
        localId = UUID.randomUUID().toString(),
        uri = uri,
      )
    }
    pendingPhotos = pendingPhotos + accepted
    errorText = if (uris.size > remaining) {
      "每条动态最多上传 $MAX_PHOTOS_PER_POST 张照片，多余的照片未添加。"
    } else {
      null
    }
  }

  val multiPhotoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS_PER_POST),
    onResult = ::appendPickedUris,
  )
  val singlePhotoPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
    onResult = { uri -> if (uri != null) appendPickedUris(listOf(uri)) },
  )

  fun launchPhotoPicker() {
    val remaining = MAX_PHOTOS_PER_POST - pendingPhotos.size
    if (remaining <= 0) return
    val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    if (remaining == 1) {
      singlePhotoPicker.launch(request)
    } else {
      multiPhotoPicker.launch(request)
    }
  }

  fun togglePlatformAll(platform: FediversePlatform, selectAll: Boolean) {
    val platformIds = accounts.filter { it.platform == platform }.map { it.id }.toSet()
    if (platformIds.isEmpty()) return
    val withoutPlatform = selectedAccountIds.filterNot { it in platformIds }
    selectedAccountIds = if (selectAll) withoutPlatform + platformIds else withoutPlatform
  }

  fun toggleSingleAccount(accountId: String) {
    selectedAccountIds = if (accountId in selectedAccountIds) {
      selectedAccountIds.filterNot { it == accountId }
    } else {
      selectedAccountIds + accountId
    }
  }

  val validSelectedIds = selectedAccountIds.filter { id -> accounts.any { it.id == id } }

  fun submitPost() {
    val trimmed = content.trim()
    if (trimmed.isEmpty() && pendingPhotos.isEmpty()) {
      errorText = "写点内容或添加至少一张照片吧。"
      return
    }

    scope.launch {
      errorText = null
      publishing = true
      try {
        val resolvedMedia: List<PostMedia> = if (pendingPhotos.isNotEmpty()) {
          uploadingPhotos = true
          try {
            val uploaded = pendingPhotos.map { item ->
              async { onUploadPhoto(context.let { item }) }
            }.awaitAll()
            pendingPhotos = pendingPhotos.mapIndexed { idx, item ->
              item.copy(uploadedMedia = uploaded.getOrNull(idx) ?: item.uploadedMedia)
            }
            uploaded
          } finally {
            uploadingPhotos = false
          }
        } else {
          emptyList()
        }

        val mediaInputs = resolvedMedia.mapIndexed { idx, media ->
          PostMediaAttachmentInput(
            id = media.id,
            alt = pendingPhotos.getOrNull(idx)?.alt?.trim()?.takeIf { it.isNotEmpty() },
          )
        }

        onPublish(
          trimmed,
          if (showCw) contentWarning.trim().takeIf { it.isNotEmpty() } else null,
          visibility,
          fediverseVisibility,
          mediaInputs,
          validSelectedIds,
        )

        content = ""
        contentWarning = ""
        showCw = false
        pendingPhotos = emptyList()
      } catch (e: Exception) {
        errorText = e.message ?: "发送失败，请稍后重试。"
      } finally {
        publishing = false
      }
    }
  }

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, soliloColors.border),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "写下此刻的喃喃自语",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          OutlinedButton(
            onClick = ::launchPhotoPicker,
            enabled = !publishing && pendingPhotos.size < MAX_PHOTOS_PER_POST,
            shape = RoundedCornerShape(999.dp),
          ) {
            Text(
              text = "＋ 照片 (${pendingPhotos.size}/$MAX_PHOTOS_PER_POST)",
              style = MaterialTheme.typography.labelMedium,
            )
          }
          OutlinedButton(
            onClick = { showCw = !showCw },
            enabled = !publishing,
            shape = RoundedCornerShape(999.dp),
          ) {
            Text(
              text = if (showCw) "移除 CW" else "＋ CW",
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }

      if (showCw) {
        OutlinedTextField(
          value = contentWarning,
          onValueChange = { contentWarning = it.take(500) },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          placeholder = { Text("折叠摘要（例如：剧透 / 深夜碎碎念）") },
          shape = RoundedCornerShape(10.dp),
        )
      }

      OutlinedTextField(
        value = content,
        onValueChange = {
          if (it.length <= MAX_POST_CHARS) {
            content = it
            if (errorText != null) errorText = null
          }
        },
        modifier = Modifier
          .fillMaxWidth()
          .defaultMinSize(minHeight = 112.dp),
        placeholder = { Text("今天想对自己记下什么？不勾选外部平台时，它只安静留在你的时间线里…") },
        shape = RoundedCornerShape(12.dp),
      )

      if (pendingPhotos.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          pendingPhotos.forEachIndexed { index, photo ->
            Surface(
              shape = RoundedCornerShape(12.dp),
              border = BorderStroke(1.dp, soliloColors.border),
              color = MaterialTheme.colorScheme.background,
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Box(
                  modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(soliloColors.subtleSurface),
                ) {
                  AsyncImage(
                    model = photo.uri,
                    contentDescription = photo.alt.ifBlank { "待上传照片 ${index + 1}" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                  )
                  Surface(
                    onClick = {
                      if (!publishing) {
                        pendingPhotos = pendingPhotos.filterNot { it.localId == photo.localId }
                      }
                    },
                    modifier = Modifier
                      .align(Alignment.TopEnd)
                      .padding(6.dp)
                      .size(30.dp),
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.72f),
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Text("✕", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                  }
                }
                OutlinedTextField(
                  value = photo.alt,
                  onValueChange = { nextAlt ->
                    pendingPhotos = pendingPhotos.map {
                      if (it.localId == photo.localId) it.copy(alt = nextAlt.take(1500)) else it
                    }
                  },
                  modifier = Modifier.fillMaxWidth(),
                  singleLine = true,
                  enabled = !publishing,
                  placeholder = { Text("图片描述 Alt（可选，同步至 Mastodon / Misskey）") },
                  shape = RoundedCornerShape(8.dp),
                )
              }
            }
          }
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Solilo 留存状态",
          style = MaterialTheme.typography.labelMedium,
          color = soliloColors.muted,
          fontWeight = FontWeight.SemiBold,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = visibility == SoliloVisibility.PUBLIC,
            onClick = { visibility = SoliloVisibility.PUBLIC },
            label = { Text("公开（允许网站 API 调取）") },
          )
          FilterChip(
            selected = visibility == SoliloVisibility.PRIVATE,
            onClick = { visibility = SoliloVisibility.PRIVATE },
            label = { Text("私密（仅自己可见）") },
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "同步发往联邦宇宙（直接勾选全选平台，点箭头可单独勾选账号）",
          style = MaterialTheme.typography.labelMedium,
          color = soliloColors.muted,
          fontWeight = FontWeight.SemiBold,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PlatformMultiSelectCombo(
            modifier = Modifier.weight(1f),
            platform = FediversePlatform.MASTODON,
            accounts = accounts.filter { it.platform == FediversePlatform.MASTODON },
            selectedIds = validSelectedIds,
            enabled = !publishing,
            onToggleAll = { selectAll -> togglePlatformAll(FediversePlatform.MASTODON, selectAll) },
            onToggleSingle = ::toggleSingleAccount,
            onRequestConnect = { onRequestOpenAccounts(FediversePlatform.MASTODON) },
          )
          PlatformMultiSelectCombo(
            modifier = Modifier.weight(1f),
            platform = FediversePlatform.MISSKEY,
            accounts = accounts.filter { it.platform == FediversePlatform.MISSKEY },
            selectedIds = validSelectedIds,
            enabled = !publishing,
            onToggleAll = { selectAll -> togglePlatformAll(FediversePlatform.MISSKEY, selectAll) },
            onToggleSingle = ::toggleSingleAccount,
            onRequestConnect = { onRequestOpenAccounts(FediversePlatform.MISSKEY) },
          )
        }
      }

      if (validSelectedIds.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = "外部实例可见性",
            style = MaterialTheme.typography.labelMedium,
            color = soliloColors.muted,
            fontWeight = FontWeight.SemiBold,
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = fediverseVisibility == FediverseVisibility.PUBLIC,
              onClick = { fediverseVisibility = FediverseVisibility.PUBLIC },
              label = { Text("公开时间轴") },
            )
            FilterChip(
              selected = fediverseVisibility == FediverseVisibility.UNLISTED,
              onClick = { fediverseVisibility = FediverseVisibility.UNLISTED },
              label = { Text("静默公开") },
            )
            FilterChip(
              selected = fediverseVisibility == FediverseVisibility.FOLLOWERS,
              onClick = { fediverseVisibility = FediverseVisibility.FOLLOWERS },
              label = { Text("仅关注者") },
            )
          }
        }
      }

      if (!errorText.isNullOrBlank()) {
        Text(
          text = errorText!!,
          color = MaterialTheme.colorScheme.error,
          style = MaterialTheme.typography.bodySmall,
        )
      }

      HorizontalDivider(color = soliloColors.border)

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${content.length} / $MAX_POST_CHARS",
          style = MaterialTheme.typography.labelMedium,
          color = soliloColors.muted,
        )
        SoliloPrimaryButton(
          onClick = ::submitPost,
          enabled = !publishing,
        ) {
          Text(
            text = when {
              uploadingPhotos -> "上传照片中…"
              publishing -> "发送中…"
              validSelectedIds.isNotEmpty() -> "记录并同步 (${validSelectedIds.size})"
              else -> "记入时间线"
            },
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

@Composable
private fun PlatformMultiSelectCombo(
  platform: FediversePlatform,
  accounts: List<ConnectedAccount>,
  selectedIds: List<String>,
  enabled: Boolean,
  onToggleAll: (Boolean) -> Unit,
  onToggleSingle: (String) -> Unit,
  onRequestConnect: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }
  val soliloColors = LocalSoliloColors.current

  val total = accounts.size
  val selectedCount = accounts.count { it.id in selectedIds }
  val allSelected = total > 0 && selectedCount == total
  val toggleState = when {
    total == 0 || selectedCount == 0 -> ToggleableState.Off
    allSelected -> ToggleableState.On
    else -> ToggleableState.Indeterminate
  }

  val badgeText = when {
    total == 0 -> "未绑定"
    allSelected -> "全部 ($total)"
    selectedCount > 0 -> "$selectedCount/$total"
    else -> "($total)"
  }

  val borderColor = if (selectedCount > 0) MaterialTheme.colorScheme.primary else soliloColors.border

  Box(modifier = modifier) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = 46.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.background)
        .border(1.dp, borderColor, RoundedCornerShape(12.dp)),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier
          .weight(1f)
          .clickable(enabled = enabled && total > 0) { onToggleAll(!allSelected) }
          .padding(start = 4.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        TriStateCheckbox(
          state = toggleState,
          onClick = if (enabled && total > 0) ({ onToggleAll(!allSelected) }) else null,
          enabled = enabled && total > 0,
        )
        PlatformDot(platform = platform)
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = platform.displayLabel,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = badgeText,
            style = MaterialTheme.typography.labelSmall,
            color = if (selectedCount > 0) MaterialTheme.colorScheme.primary else soliloColors.muted,
            maxLines = 1,
          )
        }
      }

      Box(
        modifier = Modifier
          .width(1.dp)
          .height(28.dp)
          .background(soliloColors.border),
      )

      Box(
        modifier = Modifier
          .width(38.dp)
          .height(46.dp)
          .clickable(enabled = enabled) { expanded = true },
        contentAlignment = Alignment.Center,
      ) {
        Text("▾", color = soliloColors.muted)
      }
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${platform.displayLabel} 账号 ($selectedCount/$total)",
          style = MaterialTheme.typography.labelMedium,
          color = soliloColors.muted,
        )
        if (total > 1) {
          TextButton(onClick = { onToggleAll(!allSelected) }) {
            Text(if (allSelected) "清空" else "全选")
          }
        }
      }

      if (total == 0) {
        Text(
          text = "暂未绑定 ${platform.displayLabel} 账号",
          style = MaterialTheme.typography.bodySmall,
          color = soliloColors.muted,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
      } else {
        accounts.forEach { acc ->
          val checked = acc.id in selectedIds
          DropdownMenuItem(
            text = {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Checkbox(checked = checked, onCheckedChange = null)
                Text(
                  text = acc.acct,
                  style = MaterialTheme.typography.bodyMedium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            },
            onClick = { onToggleSingle(acc.id) },
          )
        }
      }

      HorizontalDivider(color = soliloColors.border)

      DropdownMenuItem(
        text = {
          Text(
            text = "＋ 绑定新的 ${platform.displayLabel} 账号",
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
          )
        },
        onClick = {
          expanded = false
          onRequestConnect()
        },
      )
    }
  }
}
