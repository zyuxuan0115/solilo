package cc.kate0115.solilo.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.kate0115.solilo.data.MAX_POST_CHARS
import cc.kate0115.solilo.model.DeliveryReceipt
import cc.kate0115.solilo.model.DeliveryStatus
import cc.kate0115.solilo.model.FediversePlatform
import cc.kate0115.solilo.model.Post
import cc.kate0115.solilo.model.PostMedia
import cc.kate0115.solilo.model.SoliloVisibility
import cc.kate0115.solilo.ui.theme.LocalSoliloColors
import cc.kate0115.solilo.util.formatTimeOfDay
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimelinePostCard(
  post: Post,
  onUpdate: suspend (postId: String, content: String, cw: String?, visibility: SoliloVisibility) -> Unit,
  onRetryDelivery: suspend (postId: String, accountId: String) -> Post,
  onSyncStats: suspend (postId: String) -> Post,
  onRequestDelete: (Post) -> Unit,
  onOpenMedia: (List<PostMedia>, Int) -> Unit,
) {
  val soliloColors = LocalSoliloColors.current
  val scope = rememberCoroutineScope()

  var editing by rememberSaveable(post.id) { mutableStateOf(false) }
  var cwExpanded by rememberSaveable(post.id) { mutableStateOf(false) }
  var draftContent by remember(post.id, post.content) { mutableStateOf(post.content) }
  var draftCw by remember(post.id, post.contentWarning) { mutableStateOf(post.contentWarning.orEmpty()) }
  var draftVisibility by remember(post.id, post.visibility) { mutableStateOf(post.visibility) }
  var saving by remember { mutableStateOf(false) }
  var syncingStats by remember { mutableStateOf(false) }
  var editError by remember { mutableStateOf<String?>(null) }

  val mastodonDeliveries = post.deliveries.filter { it.platform == FediversePlatform.MASTODON }
  val misskeyDeliveries = post.deliveries.filter { it.platform == FediversePlatform.MISSKEY }
  val hasPublishedDelivery = post.deliveries.any {
    it.status == DeliveryStatus.PUBLISHED && (!it.remotePostId.isNullOrBlank() || !it.remoteUrl.isNullOrBlank())
  }
  val showEngagement = hasPublishedDelivery || post.likesCount > 0 || post.bookmarksCount > 0

  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    border = BorderStroke(1.dp, soliloColors.border),
    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
  ) {
    Column(
      modifier = Modifier.padding(14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = formatTimeOfDay(post.createdAt),
          style = MaterialTheme.typography.labelLarge,
          color = soliloColors.muted,
        )
        Surface(
          shape = RoundedCornerShape(6.dp),
          border = BorderStroke(1.dp, soliloColors.border),
          color = if (post.visibility == SoliloVisibility.PRIVATE) soliloColors.subtleSurface else Color.Transparent,
        ) {
          Text(
            text = if (post.visibility == SoliloVisibility.PUBLIC) "公开" else "私密",
            style = MaterialTheme.typography.labelSmall,
            color = soliloColors.muted,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }

      if (editing) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(
            value = draftCw,
            onValueChange = { draftCw = it.take(500) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("折叠提示（可选）") },
            shape = RoundedCornerShape(10.dp),
          )
          OutlinedTextField(
            value = draftContent,
            onValueChange = { if (it.length <= MAX_POST_CHARS) draftContent = it },
            modifier = Modifier
              .fillMaxWidth()
              .defaultMinSize(minHeight = 90.dp),
            label = { Text("正文 (${draftContent.length}/$MAX_POST_CHARS)") },
            shape = RoundedCornerShape(10.dp),
          )
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = draftVisibility == SoliloVisibility.PUBLIC,
              onClick = { draftVisibility = SoliloVisibility.PUBLIC },
              label = { Text("公开") },
            )
            FilterChip(
              selected = draftVisibility == SoliloVisibility.PRIVATE,
              onClick = { draftVisibility = SoliloVisibility.PRIVATE },
              label = { Text("私密") },
            )
          }
          if (!editError.isNullOrBlank()) {
            Text(
              text = editError!!,
              color = MaterialTheme.colorScheme.error,
              style = MaterialTheme.typography.bodySmall,
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            TextButton(onClick = { editing = false }) {
              Text("取消")
            }
            SoliloPrimaryButton(
              onClick = {
                if (draftContent.isBlank() && post.media.isEmpty()) {
                  editError = "无配图的动态正文不能为空。"
                  return@SoliloPrimaryButton
                }
                scope.launch {
                  saving = true
                  editError = null
                  try {
                    onUpdate(
                      post.id,
                      draftContent.trim(),
                      draftCw.trim().takeIf { it.isNotEmpty() },
                      draftVisibility,
                    )
                    editing = false
                  } catch (e: Exception) {
                    editError = e.message ?: "保存失败。"
                  } finally {
                    saving = false
                  }
                }
              },
              enabled = !saving,
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            ) {
              Text(if (saving) "保存中…" else "保存修改")
            }
          }
        }
      } else {
        if (!post.contentWarning.isNullOrBlank()) {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(10.dp))
              .border(1.dp, soliloColors.border, RoundedCornerShape(10.dp))
              .clickable { cwExpanded = !cwExpanded }
              .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = "${if (cwExpanded) "▾" else "▸"} ${post.contentWarning}",
              style = MaterialTheme.typography.labelLarge,
              color = soliloColors.muted,
              fontWeight = FontWeight.Medium,
            )
            if (cwExpanded) {
              if (post.content.isNotBlank()) {
                Text(text = post.content, style = MaterialTheme.typography.bodyLarge)
              }
              PostMediaGrid(media = post.media, onOpenMedia = onOpenMedia)
            }
          }
        } else {
          if (post.content.isNotBlank()) {
            Text(text = post.content, style = MaterialTheme.typography.bodyLarge)
          }
          PostMediaGrid(media = post.media, onOpenMedia = onOpenMedia)
        }

        if (post.deliveries.isNotEmpty() || showEngagement) {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            if (mastodonDeliveries.isNotEmpty()) {
              DeliveryPlatformDropdownButton(
                postId = post.id,
                platform = FediversePlatform.MASTODON,
                deliveries = mastodonDeliveries,
                onRetryDelivery = onRetryDelivery,
              )
            }
            if (misskeyDeliveries.isNotEmpty()) {
              DeliveryPlatformDropdownButton(
                postId = post.id,
                platform = FediversePlatform.MISSKEY,
                deliveries = misskeyDeliveries,
                onRetryDelivery = onRetryDelivery,
              )
            }
            if (showEngagement) {
              Surface(
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, soliloColors.border),
                color = MaterialTheme.colorScheme.background,
              ) {
                Text(
                  text = "♥ ${post.likesCount}  ·  收藏 ${post.bookmarksCount}",
                  style = MaterialTheme.typography.labelMedium,
                  color = soliloColors.muted,
                  modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                )
              }
              if (hasPublishedDelivery) {
                OutlinedButton(
                  onClick = {
                    if (syncingStats) return@OutlinedButton
                    scope.launch {
                      syncingStats = true
                      try {
                        onSyncStats(post.id)
                      } catch (_: Exception) {
                        // Ignore transient sync errors; previous totals remain visible
                      } finally {
                        syncingStats = false
                      }
                    }
                  },
                  enabled = !syncingStats,
                  shape = RoundedCornerShape(999.dp),
                  contentPadding = PaddingValues(horizontal = 11.dp, vertical = 6.dp),
                ) {
                  Text(
                    text = if (syncingStats) "同步中…" else "↻ 更新互动",
                    style = MaterialTheme.typography.labelMedium,
                    color = soliloColors.muted,
                  )
                }
              }
            }
          }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TextButton(
            onClick = {
              draftContent = post.content
              draftCw = post.contentWarning.orEmpty()
              draftVisibility = post.visibility
              editError = null
              editing = true
            },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
          ) {
            Text("编辑", color = soliloColors.muted, style = MaterialTheme.typography.labelMedium)
          }
          TextButton(
            onClick = { onRequestDelete(post) },
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
          ) {
            Text("删除", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelMedium)
          }
        }
      }
    }
  }
}

@Composable
private fun PostMediaGrid(
  media: List<PostMedia>,
  onOpenMedia: (List<PostMedia>, Int) -> Unit,
) {
  if (media.isEmpty()) return
  val items = media.take(4)
  val soliloColors = LocalSoliloColors.current

  @Composable
  fun MediaCell(index: Int, modifier: Modifier = Modifier, aspect: Float = 16f / 10f) {
    val item = items[index]
    Box(
      modifier = modifier
        .aspectRatio(aspect)
        .clip(RoundedCornerShape(10.dp))
        .background(soliloColors.subtleSurface)
        .clickable { onOpenMedia(items, index) },
    ) {
      AsyncImage(
        model = item.url,
        contentDescription = item.alt.orEmpty(),
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
      if (!item.alt.isNullOrBlank()) {
        Surface(
          modifier = Modifier
            .align(Alignment.BottomStart)
            .padding(6.dp),
          shape = RoundedCornerShape(4.dp),
          color = Color.Black.copy(alpha = 0.72f),
        ) {
          Text(
            text = "ALT",
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
          )
        }
      }
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    when (items.size) {
      1 -> MediaCell(index = 0, modifier = Modifier.fillMaxWidth(), aspect = 16f / 10f)
      2 -> Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        MediaCell(index = 0, modifier = Modifier.weight(1f))
        MediaCell(index = 1, modifier = Modifier.weight(1f))
      }
      3 -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          MediaCell(index = 0, modifier = Modifier.weight(1f))
          MediaCell(index = 1, modifier = Modifier.weight(1f))
        }
        MediaCell(index = 2, modifier = Modifier.fillMaxWidth(), aspect = 2.2f)
      }
      else -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          MediaCell(index = 0, modifier = Modifier.weight(1f))
          MediaCell(index = 1, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          MediaCell(index = 2, modifier = Modifier.weight(1f))
          MediaCell(index = 3, modifier = Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
private fun DeliveryPlatformDropdownButton(
  postId: String,
  platform: FediversePlatform,
  deliveries: List<DeliveryReceipt>,
  onRetryDelivery: suspend (postId: String, accountId: String) -> Post,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val soliloColors = LocalSoliloColors.current

  var expanded by remember { mutableStateOf(false) }
  val retryingMap = remember { mutableStateMapOf<String, Boolean>() }
  var feedbackText by remember { mutableStateOf<String?>(null) }
  var feedbackIsError by remember { mutableStateOf(false) }

  val publishedCount = deliveries.count { it.status == DeliveryStatus.PUBLISHED && !it.remoteUrl.isNullOrBlank() }
  val hasUnsent = publishedCount < deliveries.size
  val anyRetrying = deliveries.any { retryingMap[it.accountId] == true }

  Box {
    OutlinedButton(
      onClick = { expanded = true },
      shape = RoundedCornerShape(999.dp),
      border = BorderStroke(
        1.dp,
        if (hasUnsent) MaterialTheme.colorScheme.error else soliloColors.border,
      ),
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        PlatformDot(platform = platform)
        Text(
          text = "${platform.displayLabel} (${deliveries.size})",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        if (anyRetrying) {
          Text("· 重试中", style = MaterialTheme.typography.labelSmall, color = soliloColors.muted)
        } else if (hasUnsent) {
          Text("· 待重发", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }
        Text("▾", color = soliloColors.muted)
      }
    }

    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      modifier = Modifier.widthIn(min = 270.dp, max = 330.dp),
    ) {
      Text(
        text = "${platform.displayLabel} 同步记录 ($publishedCount/${deliveries.size})",
        style = MaterialTheme.typography.labelMedium,
        color = soliloColors.muted,
        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
      )
      HorizontalDivider(color = soliloColors.border)

      deliveries.forEach { d ->
        val isSucceeded = d.status == DeliveryStatus.PUBLISHED && !d.remoteUrl.isNullOrBlank()
        val isRetrying = retryingMap[d.accountId] == true

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 8.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(
            modifier = Modifier
              .weight(1f)
              .padding(end = 8.dp),
          ) {
            Text(
              text = d.acct,
              style = MaterialTheme.typography.bodyMedium,
              fontWeight = FontWeight.Medium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            if (isSucceeded) {
              Text(
                text = "获赞 ${d.likesCount} · 收藏 ${d.bookmarksCount}",
                style = MaterialTheme.typography.labelSmall,
                color = soliloColors.muted,
              )
            } else {
              Text(
                text = if (isRetrying) "再次发送给 ${d.acct}…" else (d.error ?: "未成功送达该实例"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }

          if (isSucceeded) {
            TextButton(
              onClick = {
                expanded = false
                openUrlInBrowserOrTab(context, d.remoteUrl.orEmpty())
              },
            ) {
              Text("查看 ↗", fontWeight = FontWeight.SemiBold)
            }
          } else {
            SoliloPrimaryButton(
              onClick = {
                scope.launch {
                  retryingMap[d.accountId] = true
                  feedbackIsError = false
                  feedbackText = "正在再次发送给 ${d.acct}…"
                  try {
                    val updatedPost = onRetryDelivery(postId, d.accountId)
                    val latest = updatedPost.deliveries.firstOrNull { it.accountId == d.accountId }
                    if (latest?.status == DeliveryStatus.PUBLISHED && !latest.remoteUrl.isNullOrBlank()) {
                      feedbackIsError = false
                      feedbackText = "已成功发送给 ${d.acct}"
                    } else {
                      feedbackIsError = true
                      feedbackText = "再次发送给 ${d.acct} 未成功：${latest?.error ?: "实例暂不可用"}"
                    }
                  } catch (e: Exception) {
                    feedbackIsError = true
                    feedbackText = e.message ?: "再次发送给 ${d.acct} 失败"
                  } finally {
                    retryingMap.remove(d.accountId)
                  }
                }
              },
              enabled = !isRetrying,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
              Text(
                text = if (isRetrying) "发送中…" else "再次发送",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
              )
            }
          }
        }
      }

      if (!feedbackText.isNullOrBlank()) {
        HorizontalDivider(color = soliloColors.border)
        Text(
          text = feedbackText!!,
          style = MaterialTheme.typography.labelSmall,
          color = if (feedbackIsError) MaterialTheme.colorScheme.error else soliloColors.muted,
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
      }
    }
  }
}
