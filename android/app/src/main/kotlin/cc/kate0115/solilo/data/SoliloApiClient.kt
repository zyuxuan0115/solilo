package cc.kate0115.solilo.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import cc.kate0115.solilo.model.AccountListResponse
import cc.kate0115.solilo.model.ApiErrorEnvelope
import cc.kate0115.solilo.model.ConnectAccountStartRequest
import cc.kate0115.solilo.model.ConnectAccountStartResponse
import cc.kate0115.solilo.model.ConnectedAccount
import cc.kate0115.solilo.model.CreatePostRequest
import cc.kate0115.solilo.model.DeliveryReceipt
import cc.kate0115.solilo.model.DeliveryStatus
import cc.kate0115.solilo.model.FediversePlatform
import cc.kate0115.solilo.model.Post
import cc.kate0115.solilo.model.PostListResponse
import cc.kate0115.solilo.model.PostMedia
import cc.kate0115.solilo.model.SoliloVisibility
import cc.kate0115.solilo.model.UpdatePostRequest
import cc.kate0115.solilo.model.UpdateProfileRequest
import cc.kate0115.solilo.model.UpdateReadApiKeyRequest
import cc.kate0115.solilo.model.UserProfile
import cc.kate0115.solilo.model.UserReadApiKey
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.io.IOException
import java.net.URLEncoder
import java.time.Instant
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

const val MAX_PHOTOS_PER_POST = 4
const val MAX_PHOTO_BYTES = 10L * 1024L * 1024L
const val MAX_AVATAR_BYTES = 5L * 1024L * 1024L
const val MAX_POST_CHARS = 500

data class ConnectAccountOutcome(
  val authorizeUrl: String? = null,
  val sandboxAccount: ConnectedAccount? = null,
)

interface SoliloRepository {
  val isSandbox: Boolean
  suspend fun getProfile(): UserProfile
  suspend fun updateDisplayName(displayName: String): UserProfile
  suspend fun uploadAvatar(context: Context, uri: Uri): UserProfile
  suspend fun deleteAvatar(): UserProfile
  suspend fun listPosts(
    limit: Int = 25,
    cursor: String? = null,
    refreshStats: Boolean = false,
  ): PostListResponse
  suspend fun uploadMedia(context: Context, uri: Uri, alt: String?): PostMedia
  suspend fun createPost(input: CreatePostRequest): Post
  suspend fun retryDelivery(postId: String, accountId: String): Post
  suspend fun syncPostStats(postId: String): Post
  suspend fun updatePost(postId: String, patch: UpdatePostRequest): Post
  suspend fun deletePost(postId: String)
  suspend fun listAccounts(): List<ConnectedAccount>
  suspend fun startConnectAccount(platform: FediversePlatform, instance: String): ConnectAccountOutcome
  suspend fun deleteAccount(accountId: String)
  suspend fun getReadApiKey(): UserReadApiKey
  suspend fun updateReadApiKeyOrigins(allowedOrigins: List<String>): UserReadApiKey
}

private val sharedJson = Json {
  ignoreUnknownKeys = true
  encodeDefaults = true
  explicitNulls = false
}

private val sharedHttpClient = OkHttpClient.Builder()
  .connectTimeout(15, TimeUnit.SECONDS)
  .readTimeout(35, TimeUnit.SECONDS)
  .writeTimeout(35, TimeUnit.SECONDS)
  .build()

class CloudSoliloRepository(
  private val baseUrlProvider: () -> String,
) : SoliloRepository {
  override val isSandbox: Boolean = false

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  private suspend fun fetchIdToken(): String {
    val user = Firebase.auth.currentUser
      ?: throw IllegalStateException("登录状态已失效，请重新登录。")
    val tokenResult = user.getIdToken(false).await()
    return tokenResult.token ?: throw IllegalStateException("无法获取登录凭证，请重新登录。")
  }

  private fun normalizePostMedia(post: Post, apiBase: String): Post =
    post.copy(
      media = post.media.map { item ->
        item.copy(url = rewriteMediaUrlForDevice(item.url, apiBase))
      },
    )

  private suspend inline fun <reified T> executeJsonRequest(
    path: String,
    method: String = "GET",
    jsonBody: String? = null,
  ): T {
    val token = fetchIdToken()
    val apiBase = baseUrlProvider().trimEnd('/')
    val url = "$apiBase$path"

    return withContext(Dispatchers.IO) {
      val builder = Request.Builder()
        .url(url)
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/json")

      when (method) {
        "GET" -> builder.get()
        "DELETE" -> builder.delete()
        "POST" -> builder.post((jsonBody ?: "{}").toRequestBody(jsonMediaType))
        "PATCH" -> builder.patch((jsonBody ?: "{}").toRequestBody(jsonMediaType))
        else -> error("Unsupported HTTP method: $method")
      }

      try {
        sharedHttpClient.newCall(builder.build()).execute().use { response ->
          val bodyText = response.body?.string().orEmpty()
          if (!response.isSuccessful) {
            val apiMsg = runCatching {
              sharedJson.decodeFromString<ApiErrorEnvelope>(bodyText).error?.message
            }.getOrNull()
            throw IOException(apiMsg ?: "请求失败 (HTTP ${response.code})")
          }
          sharedJson.decodeFromString<T>(bodyText)
        }
      } catch (e: IOException) {
        if (e.message?.contains("Failed to connect") == true || e.message?.contains("Cleartext") == true) {
          throw IOException("无法连接后端服务 ($apiBase)，请确认服务已启动或在设置中切换服务器地址。", e)
        }
        throw e
      }
    }
  }

  private fun normalizeProfile(profile: UserProfile, apiBase: String): UserProfile =
    profile.copy(
      avatarUrl = profile.avatarUrl?.let { rewriteMediaUrlForDevice(it, apiBase) },
    )

  override suspend fun getProfile(): UserProfile {
    val apiBase = baseUrlProvider().trimEnd('/')
    return normalizeProfile(executeJsonRequest("/profile"), apiBase)
  }

  override suspend fun updateDisplayName(displayName: String): UserProfile {
    val apiBase = baseUrlProvider().trimEnd('/')
    val updated = executeJsonRequest<UserProfile>(
      path = "/profile",
      method = "PATCH",
      jsonBody = sharedJson.encodeToString(UpdateProfileRequest(displayName = displayName)),
    )
    return normalizeProfile(updated, apiBase)
  }

  override suspend fun uploadAvatar(context: Context, uri: Uri): UserProfile {
    val token = fetchIdToken()
    val apiBase = baseUrlProvider().trimEnd('/')

    return withContext(Dispatchers.IO) {
      val resolver = context.contentResolver
      val rawMime = resolver.getType(uri)?.lowercase() ?: "image/jpeg"
      val mimeType = when (rawMime) {
        "image/jpg" -> "image/jpeg"
        "image/jpeg", "image/png", "image/webp", "image/gif" -> rawMime
        else -> throw IOException("头像仅支持 JPEG、PNG、WebP 或 GIF 格式。")
      }

      val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
        ?: throw IOException("无法读取所选头像文件。")

      if (bytes.isEmpty() || bytes.size > MAX_AVATAR_BYTES) {
        throw IOException("头像图片大小需在 1B 到 5MB 之间。")
      }

      val filename = queryDisplayName(context, uri) ?: "avatar.${mimeType.substringAfter('/')}"
      val multipartBody = MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart("file", filename, bytes.toRequestBody(mimeType.toMediaType()))
        .build()

      val request = Request.Builder()
        .url("$apiBase/profile/avatar")
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/json")
        .post(multipartBody)
        .build()

      sharedHttpClient.newCall(request).execute().use { response ->
        val bodyText = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          val apiMsg = runCatching {
            sharedJson.decodeFromString<ApiErrorEnvelope>(bodyText).error?.message
          }.getOrNull()
          throw IOException(apiMsg ?: "上传头像失败 (HTTP ${response.code})")
        }
        val parsed = sharedJson.decodeFromString<UserProfile>(bodyText)
        normalizeProfile(parsed, apiBase)
      }
    }
  }

  override suspend fun deleteAvatar(): UserProfile {
    val apiBase = baseUrlProvider().trimEnd('/')
    val updated = executeJsonRequest<UserProfile>(path = "/profile/avatar", method = "DELETE")
    return normalizeProfile(updated, apiBase)
  }

  override suspend fun listPosts(
    limit: Int,
    cursor: String?,
    refreshStats: Boolean,
  ): PostListResponse {
    val apiBase = baseUrlProvider().trimEnd('/')
    val qs = buildList {
      add("limit=$limit")
      if (!cursor.isNullOrBlank()) {
        add("cursor=${URLEncoder.encode(cursor, Charsets.UTF_8.name())}")
      }
      if (refreshStats) {
        add("refreshStats=true")
      }
    }.joinToString("&")
    val raw = executeJsonRequest<PostListResponse>("/posts?$qs")
    return raw.copy(items = raw.items.map { normalizePostMedia(it, apiBase) })
  }

  override suspend fun uploadMedia(context: Context, uri: Uri, alt: String?): PostMedia {
    val token = fetchIdToken()
    val apiBase = baseUrlProvider().trimEnd('/')

    return withContext(Dispatchers.IO) {
      val resolver = context.contentResolver
      val rawMime = resolver.getType(uri)?.lowercase() ?: "image/jpeg"
      val mimeType = when (rawMime) {
        "image/jpg" -> "image/jpeg"
        "image/jpeg", "image/png", "image/webp", "image/gif" -> rawMime
        else -> throw IOException("仅支持上传 JPEG、PNG、WebP 或 GIF 格式的图片。")
      }

      val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
        ?: throw IOException("无法读取所选照片文件。")

      if (bytes.isEmpty() || bytes.size > MAX_PHOTO_BYTES) {
        throw IOException("每张照片大小需在 1B 到 10MB 之间。")
      }

      val filename = queryDisplayName(context, uri) ?: "photo.${mimeType.substringAfter('/')}"
      val multipartBuilder = MultipartBody.Builder()
        .setType(MultipartBody.FORM)
        .addFormDataPart(
          "file",
          filename,
          bytes.toRequestBody(mimeType.toMediaType()),
        )

      val trimmedAlt = alt?.trim().orEmpty()
      if (trimmedAlt.isNotEmpty()) {
        multipartBuilder.addFormDataPart("alt", trimmedAlt.take(1500))
      }

      val request = Request.Builder()
        .url("$apiBase/media")
        .header("Authorization", "Bearer $token")
        .header("Accept", "application/json")
        .post(multipartBuilder.build())
        .build()

      sharedHttpClient.newCall(request).execute().use { response ->
        val bodyText = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
          val apiMsg = runCatching {
            sharedJson.decodeFromString<ApiErrorEnvelope>(bodyText).error?.message
          }.getOrNull()
          throw IOException(apiMsg ?: "上传照片失败 (HTTP ${response.code})")
        }
        val parsed = sharedJson.decodeFromString<PostMedia>(bodyText)
        parsed.copy(url = rewriteMediaUrlForDevice(parsed.url, apiBase))
      }
    }
  }

  override suspend fun createPost(input: CreatePostRequest): Post {
    val apiBase = baseUrlProvider().trimEnd('/')
    val created = executeJsonRequest<Post>(
      path = "/posts",
      method = "POST",
      jsonBody = sharedJson.encodeToString(input),
    )
    return normalizePostMedia(created, apiBase)
  }

  override suspend fun retryDelivery(postId: String, accountId: String): Post {
    val apiBase = baseUrlProvider().trimEnd('/')
    val encodedPostId = URLEncoder.encode(postId, Charsets.UTF_8.name())
    val encodedAccountId = URLEncoder.encode(accountId, Charsets.UTF_8.name())
    val updated = executeJsonRequest<Post>(
      path = "/posts/$encodedPostId/deliveries/$encodedAccountId/retry",
      method = "POST",
      jsonBody = "{}",
    )
    return normalizePostMedia(updated, apiBase)
  }

  override suspend fun syncPostStats(postId: String): Post {
    val apiBase = baseUrlProvider().trimEnd('/')
    val encodedPostId = URLEncoder.encode(postId, Charsets.UTF_8.name())
    val updated = executeJsonRequest<Post>(
      path = "/posts/$encodedPostId/sync-stats",
      method = "POST",
      jsonBody = "{}",
    )
    return normalizePostMedia(updated, apiBase)
  }

  override suspend fun updatePost(postId: String, patch: UpdatePostRequest): Post {
    val apiBase = baseUrlProvider().trimEnd('/')
    val encodedId = URLEncoder.encode(postId, Charsets.UTF_8.name())
    val updated = executeJsonRequest<Post>(
      path = "/posts/$encodedId",
      method = "PATCH",
      jsonBody = sharedJson.encodeToString(patch),
    )
    return normalizePostMedia(updated, apiBase)
  }

  override suspend fun deletePost(postId: String) {
    val encodedId = URLEncoder.encode(postId, Charsets.UTF_8.name())
    executeJsonRequest<Map<String, Boolean>>(path = "/posts/$encodedId", method = "DELETE")
  }

  override suspend fun listAccounts(): List<ConnectedAccount> =
    executeJsonRequest<AccountListResponse>("/accounts").items

  override suspend fun startConnectAccount(
    platform: FediversePlatform,
    instance: String,
  ): ConnectAccountOutcome {
    val res = executeJsonRequest<ConnectAccountStartResponse>(
      path = "/accounts/${platform.wireName}/connect",
      method = "POST",
      jsonBody = sharedJson.encodeToString(ConnectAccountStartRequest(instance = instance, client = "android")),
    )
    return ConnectAccountOutcome(authorizeUrl = res.authorizeUrl)
  }

  override suspend fun deleteAccount(accountId: String) {
    val encodedId = URLEncoder.encode(accountId, Charsets.UTF_8.name())
    executeJsonRequest<Map<String, Boolean>>(path = "/accounts/$encodedId", method = "DELETE")
  }

  override suspend fun getReadApiKey(): UserReadApiKey =
    executeJsonRequest("/api-keys")

  override suspend fun updateReadApiKeyOrigins(allowedOrigins: List<String>): UserReadApiKey =
    executeJsonRequest(
      path = "/api-keys",
      method = "PATCH",
      jsonBody = sharedJson.encodeToString(UpdateReadApiKeyRequest(allowedOrigins = allowedOrigins)),
    )

  private fun queryDisplayName(context: Context, uri: Uri): String? {
    return runCatching {
      context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
  }
}

// ---------------------------------------------------------------------------
// Local Sandbox Repository (offline instant preview matching Web Sandbox)
// ---------------------------------------------------------------------------

@Serializable
private data class SandboxPersistedState(
  val profile: UserProfile = UserProfile(displayName = "Kate"),
  val posts: List<Post> = emptyList(),
  val accounts: List<ConnectedAccount> = emptyList(),
  val readApiKey: UserReadApiKey,
)

class SandboxSoliloRepository(
  private val appPreferences: AppPreferences,
) : SoliloRepository {
  override val isSandbox: Boolean = true

  private val pendingSandboxMedia = LinkedHashMap<String, PostMedia>()

  private fun loadState(): SandboxPersistedState {
    val raw = appPreferences.getSandboxJson()
    if (!raw.isNullOrBlank()) {
      runCatching { sharedJson.decodeFromString<SandboxPersistedState>(raw) }
        .getOrNull()
        ?.let { return it }
    }
    val seeded = defaultState()
    saveState(seeded)
    return seeded
  }

  private fun saveState(state: SandboxPersistedState) {
    appPreferences.setSandboxJson(sharedJson.encodeToString(state))
  }

  private fun defaultState(): SandboxPersistedState {
    val now = Instant.now()
    val earlier = now.minusSeconds(3 * 3600).toString()
    val yesterday = now.minusSeconds(26 * 3600).toString()
    val token = UUID.randomUUID().toString().replace("-", "")

    return SandboxPersistedState(
      profile = UserProfile(displayName = "Kate", avatarUrl = null, updatedAt = yesterday),
      accounts = listOf(
        ConnectedAccount(
          id = "mastodon_mastodon.social_demo",
          platform = FediversePlatform.MASTODON,
          instanceOrigin = "https://mastodon.social",
          instanceHost = "mastodon.social",
          remoteAccountId = "demo_1",
          username = "kate",
          acct = "@kate@mastodon.social",
          displayName = "Kate",
          profileUrl = "https://mastodon.social/@kate",
          createdAt = yesterday,
          updatedAt = yesterday,
        ),
        ConnectedAccount(
          id = "misskey_misskey.io_demo",
          platform = FediversePlatform.MISSKEY,
          instanceOrigin = "https://misskey.io",
          instanceHost = "misskey.io",
          remoteAccountId = "demo_2",
          username = "kate",
          acct = "@kate@misskey.io",
          displayName = "Kate",
          profileUrl = "https://misskey.io/@kate",
          createdAt = yesterday,
          updatedAt = yesterday,
        ),
      ),
      posts = listOf(
        Post(
          id = "pst_seed_2",
          content = "把零碎的想法记在只属于自己的时间线里，想对外说的时候再顺手同步出去。",
          visibility = SoliloVisibility.PUBLIC,
          deliveries = listOf(
            DeliveryReceipt(
              accountId = "mastodon_mastodon.social_demo",
              platform = FediversePlatform.MASTODON,
              acct = "@kate@mastodon.social",
              status = DeliveryStatus.PUBLISHED,
              remotePostId = "113480001",
              remoteUrl = "https://mastodon.social/@kate",
              likesCount = 6,
              bookmarksCount = 1,
              statsUpdatedAt = earlier,
              deliveredAt = earlier,
            ),
            DeliveryReceipt(
              accountId = "misskey_misskey.io_demo",
              platform = FediversePlatform.MISSKEY,
              acct = "@kate@misskey.io",
              status = DeliveryStatus.FAILED,
              error = "实例响应超时，服务器可能暂时不可用",
            ),
          ),
          likesCount = 6,
          bookmarksCount = 1,
          statsUpdatedAt = earlier,
          createdAt = earlier,
          updatedAt = earlier,
        ),
        Post(
          id = "pst_seed_1",
          content = "这一条设为「仅自己可见」，只会出现在我的 Web / iOS / Android 里，不会被外部博客嵌入接口读取。",
          visibility = SoliloVisibility.PRIVATE,
          createdAt = yesterday,
          updatedAt = yesterday,
        ),
      ),
      readApiKey = UserReadApiKey(
        rawKey = "slk_preview_$token",
        allowedOrigins = emptyList(),
        createdAt = yesterday,
        lastUsedAt = null,
      ),
    )
  }

  override suspend fun getProfile(): UserProfile = loadState().profile

  override suspend fun updateDisplayName(displayName: String): UserProfile {
    val trimmed = displayName.trim().take(50)
    if (trimmed.isEmpty()) throw IllegalArgumentException("用户名不能为空。")
    val state = loadState()
    val updated = state.profile.copy(displayName = trimmed, updatedAt = Instant.now().toString())
    saveState(state.copy(profile = updated))
    return updated
  }

  override suspend fun uploadAvatar(context: Context, uri: Uri): UserProfile {
    val state = loadState()
    val updated = state.profile.copy(avatarUrl = uri.toString(), updatedAt = Instant.now().toString())
    saveState(state.copy(profile = updated))
    return updated
  }

  override suspend fun deleteAvatar(): UserProfile {
    val state = loadState()
    val updated = state.profile.copy(avatarUrl = null, updatedAt = Instant.now().toString())
    saveState(state.copy(profile = updated))
    return updated
  }

  override suspend fun listPosts(
    limit: Int,
    cursor: String?,
    refreshStats: Boolean,
  ): PostListResponse {
    val sorted = loadState().posts.sortedByDescending { it.createdAt }
    val startIdx = if (cursor != null) sorted.indexOfFirst { it.createdAt < cursor } else 0
    if (startIdx < 0) return PostListResponse(items = emptyList(), nextCursor = null)
    val slice = sorted.drop(startIdx).take(limit)
    val hasMore = startIdx + limit < sorted.size
    return PostListResponse(
      items = slice,
      nextCursor = if (hasMore) slice.lastOrNull()?.createdAt else null,
    )
  }

  override suspend fun uploadMedia(context: Context, uri: Uri, alt: String?): PostMedia {
    val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
    val id = "med_sim_${UUID.randomUUID().toString().take(8)}"
    val media = PostMedia(
      id = id,
      url = uri.toString(),
      mimeType = mimeType,
      sizeBytes = 0L,
      alt = alt?.trim()?.takeIf { it.isNotEmpty() }?.take(1500),
    )
    pendingSandboxMedia[id] = media
    return media
  }

  override suspend fun createPost(input: CreatePostRequest): Post {
    val state = loadState()
    val now = Instant.now().toString()
    val selected = state.accounts.filter { it.id in input.accountIds }
    val resolvedMedia = input.media.take(MAX_PHOTOS_PER_POST).mapNotNull { item ->
      pendingSandboxMedia.remove(item.id)?.copy(
        alt = item.alt?.trim()?.takeIf { it.isNotEmpty() },
      )
    }

    if (input.content.isBlank() && resolvedMedia.isEmpty()) {
      throw IllegalArgumentException("动态正文与照片不能同时为空。")
    }

    val downRegex = Regex("(^|[.-])(down|offline)([.-]|$)", RegexOption.IGNORE_CASE)
    val post = Post(
      id = "pst_${System.currentTimeMillis().toString(36)}",
      content = input.content.trim().take(MAX_POST_CHARS),
      contentWarning = input.contentWarning?.trim()?.takeIf { it.isNotEmpty() },
      visibility = input.visibility,
      fediverseVisibility = input.fediverseVisibility,
      media = resolvedMedia,
      deliveries = selected.map { acc ->
        if (downRegex.containsMatchIn(acc.instanceHost)) {
          DeliveryReceipt(
            accountId = acc.id,
            platform = acc.platform,
            acct = acc.acct,
            status = DeliveryStatus.FAILED,
            error = "无法连接到实例服务器",
          )
        } else {
          DeliveryReceipt(
            accountId = acc.id,
            platform = acc.platform,
            acct = acc.acct,
            status = DeliveryStatus.PUBLISHED,
            remotePostId = "sim_${System.currentTimeMillis()}",
            remoteUrl = if (acc.platform == FediversePlatform.MASTODON) {
              "${acc.instanceOrigin}/@${acc.username}"
            } else {
              "${acc.instanceOrigin}/notes/demo"
            },
            deliveredAt = now,
          )
        }
      },
      createdAt = now,
      updatedAt = now,
    )

    saveState(state.copy(posts = listOf(post) + state.posts))
    return post
  }

  override suspend fun retryDelivery(postId: String, accountId: String): Post {
    delay(650)
    val state = loadState()
    val post = state.posts.firstOrNull { it.id == postId }
      ?: throw IllegalArgumentException("未找到该条记录。")
    val acc = state.accounts.firstOrNull { it.id == accountId }
      ?: throw IllegalArgumentException("该联邦宇宙账号已解除绑定，请重新绑定后再试。")

    val now = Instant.now().toString()
    val staysDown = acc.instanceHost.startsWith("always-down.", ignoreCase = true)
    val updatedDeliveries = post.deliveries.map { d ->
      if (d.accountId != accountId) d
      else if (staysDown) {
        d.copy(status = DeliveryStatus.FAILED, remoteUrl = null, error = "无法连接到实例服务器")
      } else {
        d.copy(
          status = DeliveryStatus.PUBLISHED,
          remotePostId = "sim_retry_${System.currentTimeMillis()}",
          remoteUrl = if (acc.platform == FediversePlatform.MASTODON) {
            "${acc.instanceOrigin}/@${acc.username}"
          } else {
            "${acc.instanceOrigin}/notes/demo"
          },
          error = null,
          deliveredAt = now,
        )
      }
    }

    val updatedPost = post.copy(
      deliveries = updatedDeliveries,
      likesCount = updatedDeliveries.filter { it.status == DeliveryStatus.PUBLISHED }.sumOf { it.likesCount },
      bookmarksCount = updatedDeliveries.filter { it.status == DeliveryStatus.PUBLISHED }.sumOf { it.bookmarksCount },
      statsUpdatedAt = now,
      updatedAt = now,
    )
    saveState(state.copy(posts = state.posts.map { if (it.id == postId) updatedPost else it }))
    return updatedPost
  }

  override suspend fun syncPostStats(postId: String): Post {
    delay(400)
    val state = loadState()
    val post = state.posts.firstOrNull { it.id == postId }
      ?: throw IllegalArgumentException("未找到该条记录。")
    val now = Instant.now().toString()
    val updatedDeliveries = post.deliveries.map { d ->
      if (d.status == DeliveryStatus.PUBLISHED) d.copy(statsUpdatedAt = now) else d
    }
    val updatedPost = post.copy(
      deliveries = updatedDeliveries,
      likesCount = updatedDeliveries.filter { it.status == DeliveryStatus.PUBLISHED }.sumOf { it.likesCount },
      bookmarksCount = updatedDeliveries.filter { it.status == DeliveryStatus.PUBLISHED }.sumOf { it.bookmarksCount },
      statsUpdatedAt = now,
    )
    saveState(state.copy(posts = state.posts.map { if (it.id == postId) updatedPost else it }))
    return updatedPost
  }

  override suspend fun updatePost(postId: String, patch: UpdatePostRequest): Post {
    val state = loadState()
    val existing = state.posts.firstOrNull { it.id == postId }
      ?: throw IllegalArgumentException("未找到该条记录。")
    val nextContent = patch.content ?: existing.content
    if (nextContent.isBlank() && existing.media.isEmpty()) {
      throw IllegalArgumentException("动态正文与照片不能同时为空。")
    }
    val updated = existing.copy(
      content = nextContent.trim().take(MAX_POST_CHARS),
      contentWarning = patch.contentWarning?.trim()?.takeIf { it.isNotEmpty() },
      visibility = patch.visibility ?: existing.visibility,
      updatedAt = Instant.now().toString(),
    )
    saveState(state.copy(posts = state.posts.map { if (it.id == postId) updated else it }))
    return updated
  }

  override suspend fun deletePost(postId: String) {
    val state = loadState()
    saveState(state.copy(posts = state.posts.filterNot { it.id == postId }))
  }

  override suspend fun listAccounts(): List<ConnectedAccount> = loadState().accounts

  override suspend fun startConnectAccount(
    platform: FediversePlatform,
    instance: String,
  ): ConnectAccountOutcome {
    val cleaned = instance.trim()
      .replace(Regex("^https?://", RegexOption.IGNORE_CASE), "")
      .substringBefore('/')
      .lowercase()
    if (cleaned.isEmpty() || !cleaned.contains('.')) {
      throw IllegalArgumentException("请输入有效的实例域名，例如 mastodon.social 或 misskey.io")
    }
    val state = loadState()
    val now = Instant.now().toString()
    val account = ConnectedAccount(
      id = "${platform.wireName}_${cleaned}_${System.currentTimeMillis().toString(36)}",
      platform = platform,
      instanceOrigin = "https://$cleaned",
      instanceHost = cleaned,
      remoteAccountId = System.currentTimeMillis().toString(36),
      username = "kate",
      acct = "@kate@$cleaned",
      displayName = "Kate",
      profileUrl = "https://$cleaned/@kate",
      createdAt = now,
      updatedAt = now,
    )
    saveState(state.copy(accounts = state.accounts + account))
    return ConnectAccountOutcome(sandboxAccount = account)
  }

  override suspend fun deleteAccount(accountId: String) {
    val state = loadState()
    saveState(state.copy(accounts = state.accounts.filterNot { it.id == accountId }))
  }

  override suspend fun getReadApiKey(): UserReadApiKey = loadState().readApiKey

  override suspend fun updateReadApiKeyOrigins(allowedOrigins: List<String>): UserReadApiKey {
    val state = loadState()
    val updated = state.readApiKey.copy(allowedOrigins = allowedOrigins)
    saveState(state.copy(readApiKey = updated))
    return updated
  }
}
