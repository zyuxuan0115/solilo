package cc.kate0115.solilo.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.kate0115.solilo.R
import cc.kate0115.solilo.model.FediversePlatform
import cc.kate0115.solilo.model.Post
import cc.kate0115.solilo.model.PostMedia
import cc.kate0115.solilo.model.SoliloVisibility
import cc.kate0115.solilo.ui.components.AccountsDialog
import cc.kate0115.solilo.ui.components.ComposerCard
import cc.kate0115.solilo.ui.components.ConfirmDeleteDialog
import cc.kate0115.solilo.ui.components.ImageLightboxDialog
import cc.kate0115.solilo.ui.components.SettingsDialog
import cc.kate0115.solilo.ui.components.TimelinePostCard
import cc.kate0115.solilo.ui.components.UserAvatarBadge
import cc.kate0115.solilo.ui.theme.LocalSoliloColors
import cc.kate0115.solilo.util.formatDayHeading
import cc.kate0115.solilo.util.getLocalDayKey
import kotlinx.coroutines.launch

private data class DayGroup(
  val dayKey: String,
  val heading: String,
  val items: List<Post>,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TimelineWorkspaceScreen(
  state: SoliloUiState,
  viewModel: SoliloViewModel,
) {
  val context = androidx.compose.ui.platform.LocalContext.current
  val scope = rememberCoroutineScope()
  val soliloColors = LocalSoliloColors.current

  var accountsDialogOpen by remember { mutableStateOf(false) }
  var preferredAccountPlatform by remember { mutableStateOf(FediversePlatform.MASTODON) }
  var settingsDialogOpen by remember { mutableStateOf(false) }
  var postPendingDelete by remember { mutableStateOf<Post?>(null) }
  var deletingPost by remember { mutableStateOf(false) }
  var lightboxMedia by remember { mutableStateOf<List<PostMedia>?>(null) }
  var lightboxIndex by remember { mutableIntStateOf(0) }

  val filteredPosts = remember(state.posts, state.filter) {
    when (state.filter) {
      VisibilityFilter.ALL -> state.posts
      VisibilityFilter.PUBLIC -> state.posts.filter { it.visibility == SoliloVisibility.PUBLIC }
      VisibilityFilter.PRIVATE -> state.posts.filter { it.visibility == SoliloVisibility.PRIVATE }
    }
  }

  val groupedDays = remember(filteredPosts) {
    val groups = mutableListOf<DayGroup>()
    for (post in filteredPosts) {
      val key = getLocalDayKey(post.createdAt)
      val last = groups.lastOrNull()
      if (last != null && last.dayKey == key) {
        groups[groups.lastIndex] = last.copy(items = last.items + post)
      } else {
        groups.add(
          DayGroup(
            dayKey = key,
            heading = formatDayHeading(post.createdAt),
            items = listOf(post),
          ),
        )
      }
    }
    groups
  }

  Scaffold(
    topBar = {
      Column {
        TopAppBar(
          colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.background,
          ),
          title = {
            val headerName = state.profile?.displayName?.takeIf { it.isNotBlank() }
              ?: state.userEmail?.takeIf { it.isNotBlank() }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
              Image(
                painter = painterResource(id = R.drawable.solilo_app_icon),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                  .size(26.dp)
                  .clip(RoundedCornerShape(7.dp))
                  .border(1.dp, soliloColors.border, RoundedCornerShape(7.dp)),
              )
              Text("Solilo", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
              if (state.isSandbox) {
                Surface(
                  shape = RoundedCornerShape(999.dp),
                  border = BorderStroke(1.dp, soliloColors.border),
                  color = soliloColors.subtleSurface,
                ) {
                  Text(
                    text = "本地预览",
                    style = MaterialTheme.typography.labelSmall,
                    color = soliloColors.muted,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                  )
                }
              }
              if (headerName != null) {
                Row(
                  modifier = Modifier
                    .clickable { settingsDialogOpen = true }
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  UserAvatarBadge(
                    avatarUrl = state.profile?.avatarUrl,
                    displayName = headerName,
                    size = 24.dp,
                  )
                  Text(
                    text = headerName,
                    style = MaterialTheme.typography.labelSmall,
                    color = soliloColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          },
          actions = {
            TextButton(onClick = { accountsDialogOpen = true }) {
              Text("联邦 (${state.accounts.size})")
            }
            TextButton(onClick = { settingsDialogOpen = true }) {
              Text("设置")
            }
            TextButton(onClick = { viewModel.signOut() }) {
              Text(if (state.isSandbox) "退出预览" else "退出", color = soliloColors.muted)
            }
          },
        )
        HorizontalDivider(color = soliloColors.border)
      }
    },
  ) { innerPadding ->
    LazyColumn(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      if (state.banner != null) {
        item(key = "banner") {
          Surface(
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(
              1.dp,
              if (state.banner.isError) MaterialTheme.colorScheme.error else soliloColors.border,
            ),
            color = MaterialTheme.colorScheme.surface,
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = state.banner.message,
                color = if (state.banner.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
              )
              TextButton(onClick = { viewModel.clearBanner() }) {
                Text("关闭")
              }
            }
          }
        }
      }

      item(key = "composer") {
        ComposerCard(
          accounts = state.accounts,
          onUploadPhoto = { photo -> viewModel.uploadSinglePhoto(context, photo) },
          onPublish = { content, cw, vis, fediVis, media, accIds ->
            viewModel.publishPost(content, cw, vis, fediVis, media, accIds)
          },
          onRequestOpenAccounts = { plat ->
            preferredAccountPlatform = plat
            accountsDialogOpen = true
          },
        )
      }

      item(key = "filter_bar") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "过往记录",
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
            TextButton(onClick = { viewModel.refreshWorkspace(forceRefreshStats = true) }) {
              Text(if (state.loadingWorkspace) "刷新中…" else "刷新")
            }
          }
          FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
              selected = state.filter == VisibilityFilter.ALL,
              onClick = { viewModel.setVisibilityFilter(VisibilityFilter.ALL) },
              label = { Text("全部 (${state.posts.size})") },
            )
            FilterChip(
              selected = state.filter == VisibilityFilter.PUBLIC,
              onClick = { viewModel.setVisibilityFilter(VisibilityFilter.PUBLIC) },
              label = { Text("公开 (${state.posts.count { it.visibility == SoliloVisibility.PUBLIC }})") },
            )
            FilterChip(
              selected = state.filter == VisibilityFilter.PRIVATE,
              onClick = { viewModel.setVisibilityFilter(VisibilityFilter.PRIVATE) },
              label = { Text("私密 (${state.posts.count { it.visibility == SoliloVisibility.PRIVATE }})") },
            )
          }
        }
      }

      if (state.loadingWorkspace && state.posts.isEmpty()) {
        item(key = "loading") {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 36.dp),
            contentAlignment = Alignment.Center,
          ) {
            Text("正在读取你的过往时间线…", color = soliloColors.muted)
          }
        }
      } else if (groupedDays.isEmpty()) {
        item(key = "empty") {
          Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, soliloColors.border),
            color = ColorTransparentOrSurface(),
          ) {
            Box(
              modifier = Modifier.padding(vertical = 36.dp, horizontal = 16.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text("这里还很安静。写下第一句喃喃自语吧。", color = soliloColors.muted)
            }
          }
        }
      } else {
        groupedDays.forEach { group ->
          item(key = "day_${group.dayKey}") {
            Text(
              text = group.heading,
              style = MaterialTheme.typography.labelLarge,
              color = soliloColors.muted,
              fontWeight = FontWeight.SemiBold,
              modifier = Modifier.padding(top = 6.dp),
            )
          }
          items(items = group.items, key = { it.id }) { post ->
            TimelinePostCard(
              post = post,
              onUpdate = { id, content, cw, vis -> viewModel.updatePost(id, content, cw, vis) },
              onRetryDelivery = { postId, accountId -> viewModel.retryDelivery(postId, accountId) },
              onSyncStats = { postId -> viewModel.syncPostStats(postId) },
              onRequestDelete = { postPendingDelete = it },
              onOpenMedia = { list, idx ->
                lightboxMedia = list
                lightboxIndex = idx
              },
            )
          }
        }
      }

      if (state.nextCursor != null) {
        item(key = "load_more") {
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center,
          ) {
            OutlinedButton(
              onClick = { viewModel.loadMorePosts() },
              enabled = !state.loadingMore,
            ) {
              Text(if (state.loadingMore) "载入中…" else "载入更早的记录")
            }
          }
        }
      }
    }
  }

  AccountsDialog(
    open = accountsDialogOpen,
    isSandbox = state.isSandbox,
    initialPlatform = preferredAccountPlatform,
    accounts = state.accounts,
    onDismiss = { accountsDialogOpen = false },
    onConnect = { plat, inst -> viewModel.startConnectAccount(plat, inst) },
    onDisconnect = { accId -> viewModel.disconnectAccount(accId) },
  )

  SettingsDialog(
    open = settingsDialogOpen,
    profile = state.profile,
    userEmail = state.userEmail,
    readApiKey = state.readApiKey,
    apiBaseUrl = state.apiBaseUrl,
    themePreference = state.themePreference,
    onDismiss = { settingsDialogOpen = false },
    onUpdateDisplayName = { name -> viewModel.updateDisplayName(name) },
    onUploadAvatar = { ctx, uri -> viewModel.uploadAvatar(ctx, uri) },
    onDeleteAvatar = { viewModel.deleteAvatar() },
    onUpdateOrigins = { origins -> viewModel.updateReadApiKeyOrigins(origins) },
    onUpdateApiBaseUrl = { url -> viewModel.updateApiBaseUrl(url) },
    onChangeTheme = { pref -> viewModel.updateThemePreference(pref) },
  )

  ImageLightboxDialog(
    mediaList = lightboxMedia,
    activeIndex = lightboxIndex,
    onChangeIndex = { lightboxIndex = it },
    onDismiss = { lightboxMedia = null },
  )

  ConfirmDeleteDialog(
    open = postPendingDelete != null,
    busy = deletingPost,
    onConfirm = {
      val target = postPendingDelete ?: return@ConfirmDeleteDialog
      scope.launch {
        deletingPost = true
        try {
          viewModel.deletePost(target.id)
          postPendingDelete = null
        } finally {
          deletingPost = false
        }
      }
    },
    onDismiss = { postPendingDelete = null },
  )
}

@Composable
private fun ColorTransparentOrSurface() = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)
