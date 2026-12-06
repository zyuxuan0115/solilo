package cc.kate0115.solilo.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cc.kate0115.solilo.data.ApiEndpoints
import cc.kate0115.solilo.data.ConnectAccountOutcome
import cc.kate0115.solilo.data.derivePublicSiteOrigin
import cc.kate0115.solilo.model.ConnectedAccount
import cc.kate0115.solilo.model.FediversePlatform
import cc.kate0115.solilo.model.PostMedia
import cc.kate0115.solilo.model.ThemePreference
import cc.kate0115.solilo.model.UserProfile
import cc.kate0115.solilo.model.UserReadApiKey
import cc.kate0115.solilo.ui.theme.LocalSoliloColors
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun copyPlainText(context: Context, label: String, value: String): Boolean {
  return runCatching {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, value))
    true
  }.getOrDefault(false)
}

@Composable
fun UserAvatarBadge(
  avatarUrl: String?,
  displayName: String?,
  size: Dp = 28.dp,
) {
  val soliloColors = LocalSoliloColors.current
  val initial = displayName?.trim()?.firstOrNull()?.uppercaseChar()?.toString() ?: "◌"

  Box(
    modifier = Modifier
      .size(size)
      .clip(CircleShape)
      .background(soliloColors.subtleSurface)
      .border(1.dp, soliloColors.border, CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    if (!avatarUrl.isNullOrBlank()) {
      AsyncImage(
        model = avatarUrl,
        contentDescription = displayName ?: "头像",
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Text(
        text = initial,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountsDialog(
  open: Boolean,
  isSandbox: Boolean,
  initialPlatform: FediversePlatform,
  accounts: List<ConnectedAccount>,
  onDismiss: () -> Unit,
  onConnect: suspend (FediversePlatform, String) -> ConnectAccountOutcome,
  onDisconnect: suspend (String) -> Unit,
) {
  if (!open) return

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val soliloColors = LocalSoliloColors.current

  var platform by remember(initialPlatform, open) { mutableStateOf(initialPlatform) }
  var instanceInput by remember { mutableStateOf("") }
  var connecting by remember { mutableStateOf(false) }
  var removingId by remember { mutableStateOf<String?>(null) }
  var errorText by remember { mutableStateOf<String?>(null) }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .heightIn(max = 640.dp),
      shape = RoundedCornerShape(18.dp),
      border = BorderStroke(1.dp, soliloColors.border),
      color = MaterialTheme.colorScheme.surface,
    ) {
      Column(
        modifier = Modifier
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "联邦宇宙账号 (${accounts.size})",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          TextButton(onClick = onDismiss) { Text("关闭") }
        }

        if (accounts.isEmpty()) {
          Text(
            text = "暂未绑定任何外部账号，所有更新默认仅保存在 Solilo。",
            style = MaterialTheme.typography.bodySmall,
            color = soliloColors.muted,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            accounts.forEach { acc ->
              Surface(
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, soliloColors.border),
                color = MaterialTheme.colorScheme.background,
              ) {
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    PlatformDot(platform = acc.platform)
                    Column {
                      Text(acc.acct, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                      Text(acc.platform.displayLabel, style = MaterialTheme.typography.labelSmall, color = soliloColors.muted)
                    }
                  }
                  OutlinedButton(
                    onClick = {
                      scope.launch {
                        removingId = acc.id
                        errorText = null
                        try {
                          onDisconnect(acc.id)
                        } catch (e: Exception) {
                          errorText = e.message ?: "解绑失败。"
                        } finally {
                          removingId = null
                        }
                      }
                    },
                    enabled = removingId != acc.id,
                  ) {
                    Text(if (removingId == acc.id) "移除中…" else "解绑")
                  }
                }
              }
            }
          }
        }

        HorizontalDivider(color = soliloColors.border)

        Text(
          text = "添加新账号",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )

        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FilterChip(
            selected = platform == FediversePlatform.MASTODON,
            onClick = { platform = FediversePlatform.MASTODON },
            label = { Text("Mastodon (OAuth)") },
          )
          FilterChip(
            selected = platform == FediversePlatform.MISSKEY,
            onClick = { platform = FediversePlatform.MISSKEY },
            label = { Text("Misskey (MiAuth)") },
          )
        }

        OutlinedTextField(
          value = instanceInput,
          onValueChange = {
            instanceInput = it
            if (errorText != null) errorText = null
          },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
          label = { Text("实例域名") },
          placeholder = {
            Text(if (platform == FediversePlatform.MASTODON) "mastodon.social" else "misskey.io")
          },
          shape = RoundedCornerShape(10.dp),
        )

        if (!errorText.isNullOrBlank()) {
          Text(
            text = errorText!!,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
          )
        }

        SoliloPrimaryButton(
          onClick = {
            if (instanceInput.isBlank()) return@SoliloPrimaryButton
            scope.launch {
              connecting = true
              errorText = null
              try {
                val res = onConnect(platform, instanceInput.trim())
                instanceInput = ""
                if (!res.authorizeUrl.isNullOrBlank()) {
                  onDismiss()
                  openUrlInBrowserOrTab(context, res.authorizeUrl)
                }
              } catch (e: Exception) {
                errorText = e.message ?: "发起绑定失败，请检查实例域名。"
              } finally {
                connecting = false
              }
            }
          },
          modifier = Modifier.fillMaxWidth(),
          enabled = !connecting,
        ) {
          Text(
            text = when {
              connecting -> "正在连接实例…"
              isSandbox -> "模拟绑定 ${platform.displayLabel}"
              else -> "前往 ${platform.displayLabel} 授权"
            },
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDialog(
  open: Boolean,
  profile: UserProfile?,
  userEmail: String?,
  readApiKey: UserReadApiKey?,
  apiBaseUrl: String,
  themePreference: ThemePreference,
  onDismiss: () -> Unit,
  onUpdateDisplayName: suspend (String) -> UserProfile,
  onUploadAvatar: suspend (Context, Uri) -> UserProfile,
  onDeleteAvatar: suspend () -> UserProfile,
  onUpdateOrigins: suspend (List<String>) -> UserReadApiKey,
  onUpdateApiBaseUrl: (String) -> Unit,
  onChangeTheme: (ThemePreference) -> Unit,
) {
  if (!open) return

  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val soliloColors = LocalSoliloColors.current

  var displayNameDraft by remember(profile?.displayName, open) {
    mutableStateOf(profile?.displayName ?: userEmail?.substringBefore('@').orEmpty())
  }
  var savingProfile by remember { mutableStateOf(false) }
  var profileSaved by remember { mutableStateOf(false) }
  var avatarBusy by remember { mutableStateOf(false) }
  var profileError by remember { mutableStateOf<String?>(null) }

  var originsDraft by remember(readApiKey, open) {
    mutableStateOf(readApiKey?.allowedOrigins?.joinToString(", ").orEmpty())
  }
  var serverDraft by remember(apiBaseUrl, open) { mutableStateOf(apiBaseUrl) }
  var savingOrigins by remember { mutableStateOf(false) }
  var originsSaved by remember { mutableStateOf(false) }
  var copiedSlot by remember { mutableStateOf<String?>(null) }
  var errorText by remember { mutableStateOf<String?>(null) }

  val avatarPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia(),
  ) { pickedUri ->
    if (pickedUri != null) {
      scope.launch {
        avatarBusy = true
        profileError = null
        try {
          onUploadAvatar(context, pickedUri)
        } catch (e: Exception) {
          profileError = e.message ?: "上传头像失败。"
        } finally {
          avatarBusy = false
        }
      }
    }
  }

  LaunchedEffect(copiedSlot) {
    if (copiedSlot != null) {
      delay(2000)
      copiedSlot = null
    }
  }

  val displayKey = readApiKey?.rawKey ?: "正在读取专属只读密钥…"
  val publicSiteBase = "${derivePublicSiteOrigin(apiBaseUrl)}/apps/solilo"
  val htmlSnippet = """
    <script type="module" src="$publicSiteBase/embed.js"></script>
    <solilo-timeline
      api-url="$publicSiteBase/api"
      api-key="$displayKey"
      limit="10"
    ></solilo-timeline>
  """.trimIndent()

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp)
        .heightIn(max = 680.dp),
      shape = RoundedCornerShape(18.dp),
      border = BorderStroke(1.dp, soliloColors.border),
      color = MaterialTheme.colorScheme.surface,
    ) {
      Column(
        modifier = Modifier
          .verticalScroll(rememberScrollState())
          .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "设置",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
          )
          TextButton(onClick = onDismiss) { Text("关闭") }
        }

        // 1. User Profile (Display Name & Custom Avatar)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(
            text = "1. 个人资料（用户名与自定义头像）",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          Text(
            text = "用户名与自定义头像会显示在时间线顶栏、网页嵌入组件，并随公开只读 API 一并返回。",
            style = MaterialTheme.typography.bodySmall,
            color = soliloColors.muted,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            UserAvatarBadge(
              avatarUrl = profile?.avatarUrl,
              displayName = profile?.displayName ?: displayNameDraft,
              size = 56.dp,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                OutlinedButton(
                  onClick = {
                    avatarPickerLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                  },
                  enabled = !avatarBusy,
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                  Text(if (avatarBusy) "处理中…" else "上传自定义头像")
                }
                if (!profile?.avatarUrl.isNullOrBlank()) {
                  TextButton(
                    onClick = {
                      scope.launch {
                        avatarBusy = true
                        profileError = null
                        try {
                          onDeleteAvatar()
                        } catch (e: Exception) {
                          profileError = e.message ?: "移除头像失败。"
                        } finally {
                          avatarBusy = false
                        }
                      }
                    },
                    enabled = !avatarBusy,
                  ) {
                    Text("移除头像", color = MaterialTheme.colorScheme.error)
                  }
                }
              }
              Text(
                text = "支持 JPEG / PNG / WebP / GIF，最大 5MB",
                style = MaterialTheme.typography.labelSmall,
                color = soliloColors.muted,
              )
            }
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = displayNameDraft,
              onValueChange = {
                displayNameDraft = it.take(50)
                profileSaved = false
                if (profileError != null) profileError = null
              },
              modifier = Modifier.weight(1f),
              singleLine = true,
              label = { Text("用户名 / 显示昵称") },
              shape = RoundedCornerShape(10.dp),
            )
            OutlinedButton(
              onClick = {
                val trimmed = displayNameDraft.trim()
                if (trimmed.isEmpty()) {
                  profileError = "用户名不能为空。"
                  return@OutlinedButton
                }
                scope.launch {
                  savingProfile = true
                  profileError = null
                  try {
                    onUpdateDisplayName(trimmed)
                    profileSaved = true
                  } catch (e: Exception) {
                    profileError = e.message ?: "保存用户名失败。"
                  } finally {
                    savingProfile = false
                  }
                }
              },
              enabled = !savingProfile && displayNameDraft.isNotBlank(),
            ) {
              Text(if (savingProfile) "保存中…" else if (profileSaved) "已保存 ✓" else "保存")
            }
          }

          if (!profileError.isNullOrBlank()) {
            Text(
              text = profileError!!,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodySmall,
            )
          }
        }

        HorizontalDivider(color = soliloColors.border)

        // 2. Permanent Read-Only API Key
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("2. 你的固定只读 API Key", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
          Text(
            text = "与 Web 端相同的唯一固定只读密钥，用于个人网站读取「公开」时间线。",
            style = MaterialTheme.typography.bodySmall,
            color = soliloColors.muted,
          )
          Surface(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
            color = soliloColors.subtleSurface,
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text("专属只读密钥：", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                OutlinedButton(
                  onClick = {
                    if (readApiKey != null && copyPlainText(context, "Solilo API Key", readApiKey.rawKey)) {
                      copiedSlot = "key"
                    }
                  },
                  enabled = readApiKey != null,
                  contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                  Text(if (copiedSlot == "key") "已复制 ✓" else "复制密钥")
                }
              }
              Text(
                text = displayKey,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }

          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = originsDraft,
              onValueChange = {
                originsDraft = it
                originsSaved = false
              },
              modifier = Modifier.weight(1f),
              singleLine = true,
              label = { Text("允许跨域网站白名单（可选）") },
              placeholder = { Text("https://kate0115.cc") },
              shape = RoundedCornerShape(10.dp),
            )
            OutlinedButton(
              onClick = {
                scope.launch {
                  savingOrigins = true
                  errorText = null
                  try {
                    val list = originsDraft.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }
                    onUpdateOrigins(list)
                    originsSaved = true
                  } catch (e: Exception) {
                    errorText = e.message ?: "保存失败。"
                  } finally {
                    savingOrigins = false
                  }
                }
              },
              enabled = !savingOrigins && readApiKey != null,
            ) {
              Text(if (savingOrigins) "保存中…" else if (originsSaved) "已保存 ✓" else "保存")
            }
          }
          if (!errorText.isNullOrBlank()) {
            Text(errorText!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
          }
        }

        HorizontalDivider(color = soliloColors.border)

        // 3. Website Embed Snippet
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text("3. 个人网站嵌入代码", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            OutlinedButton(
              onClick = {
                if (copyPlainText(context, "Solilo Embed HTML", htmlSnippet)) {
                  copiedSlot = "html"
                }
              },
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            ) {
              Text(if (copiedSlot == "html") "已复制 ✓" else "复制代码")
            }
          }
          Surface(
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, soliloColors.border),
            color = MaterialTheme.colorScheme.background,
          ) {
            Text(
              text = htmlSnippet,
              fontFamily = FontFamily.Monospace,
              style = MaterialTheme.typography.labelSmall,
              modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            )
          }
        }

        HorizontalDivider(color = soliloColors.border)

        // 4. Theme Preference
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("4. 界面主题偏好", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemePreference.entries.forEach { option ->
              FilterChip(
                selected = themePreference == option,
                onClick = { onChangeTheme(option) },
                label = { Text(option.label) },
              )
            }
          }
        }

        HorizontalDivider(color = soliloColors.border)

        // 5. API Endpoint Switcher
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text("5. 后端 API 地址", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = serverDraft == ApiEndpoints.EMULATOR_LOCAL_API,
              onClick = {
                serverDraft = ApiEndpoints.EMULATOR_LOCAL_API
                onUpdateApiBaseUrl(ApiEndpoints.EMULATOR_LOCAL_API)
              },
              label = { Text("本地模拟器 (10.0.2.2)") },
            )
            FilterChip(
              selected = serverDraft == ApiEndpoints.PRODUCTION_API,
              onClick = {
                serverDraft = ApiEndpoints.PRODUCTION_API
                onUpdateApiBaseUrl(ApiEndpoints.PRODUCTION_API)
              },
              label = { Text("线上 (kate0115.cc)") },
            )
          }
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            OutlinedTextField(
              value = serverDraft,
              onValueChange = { serverDraft = it },
              modifier = Modifier.weight(1f),
              singleLine = true,
              shape = RoundedCornerShape(10.dp),
            )
            OutlinedButton(onClick = { onUpdateApiBaseUrl(serverDraft) }) {
              Text("应用")
            }
          }
        }
      }
    }
  }
}

@Composable
fun ImageLightboxDialog(
  mediaList: List<PostMedia>?,
  activeIndex: Int,
  onChangeIndex: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  if (mediaList.isNullOrEmpty()) return
  val total = mediaList.size
  val safeIndex = activeIndex.coerceIn(0, total - 1)
  val current = mediaList[safeIndex]
  val soliloColors = LocalSoliloColors.current

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      shape = RoundedCornerShape(18.dp),
      border = BorderStroke(1.dp, soliloColors.border),
      color = MaterialTheme.colorScheme.surface,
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
            text = if (total > 1) "照片预览 (${safeIndex + 1} / $total)" else "照片预览",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
          )
          TextButton(onClick = onDismiss) { Text("关闭") }
        }

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background),
          contentAlignment = Alignment.Center,
        ) {
          AsyncImage(
            model = current.url,
            contentDescription = current.alt ?: "照片大图",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth(),
          )
        }

        if (!current.alt.isNullOrBlank()) {
          Text(
            text = current.alt,
            style = MaterialTheme.typography.bodySmall,
            color = soliloColors.muted,
          )
        }

        if (total > 1) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            OutlinedButton(onClick = { onChangeIndex((safeIndex - 1 + total) % total) }) {
              Text("‹ 上一张")
            }
            OutlinedButton(onClick = { onChangeIndex((safeIndex + 1) % total) }) {
              Text("下一张 ›")
            }
          }
        }
      }
    }
  }
}

@Composable
fun ConfirmDeleteDialog(
  open: Boolean,
  busy: Boolean,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  if (!open) return
  AlertDialog(
    onDismissRequest = { if (!busy) onDismiss() },
    title = { Text("删除这条记录？") },
    text = {
      Text("删除后将从你的 Solilo 时间线、云存储及网站嵌入缓存中移除（已同步发送到 Mastodon / Misskey 的远端动态不会自动撤回）。")
    },
    confirmButton = {
      Button(
        onClick = onConfirm,
        enabled = !busy,
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
      ) {
        Text(if (busy) "删除中…" else "确认删除")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, enabled = !busy) {
        Text("取消")
      }
    },
  )
}
