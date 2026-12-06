package cc.kate0115.solilo.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import cc.kate0115.solilo.data.AppPreferences
import cc.kate0115.solilo.data.CloudSoliloRepository
import cc.kate0115.solilo.data.ConnectAccountOutcome
import cc.kate0115.solilo.data.SandboxSoliloRepository
import cc.kate0115.solilo.data.SoliloRepository
import cc.kate0115.solilo.model.ConnectedAccount
import cc.kate0115.solilo.model.CreatePostRequest
import cc.kate0115.solilo.model.FediversePlatform
import cc.kate0115.solilo.model.FediverseVisibility
import cc.kate0115.solilo.model.PendingPhoto
import cc.kate0115.solilo.model.Post
import cc.kate0115.solilo.model.PostMedia
import cc.kate0115.solilo.model.PostMediaAttachmentInput
import cc.kate0115.solilo.model.SoliloVisibility
import cc.kate0115.solilo.model.ThemePreference
import cc.kate0115.solilo.model.UpdatePostRequest
import cc.kate0115.solilo.model.UserProfile
import cc.kate0115.solilo.model.UserReadApiKey
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

enum class VisibilityFilter {
  ALL,
  PUBLIC,
  PRIVATE,
}

data class StatusBanner(
  val isError: Boolean,
  val message: String,
)

data class SoliloUiState(
  val authReady: Boolean = false,
  val userEmail: String? = null,
  val isAuthenticated: Boolean = false,
  val isSandbox: Boolean = false,
  val authBusy: Boolean = false,
  val authError: String? = null,
  val apiBaseUrl: String = "",
  val themePreference: ThemePreference = ThemePreference.SYSTEM,
  val posts: List<Post> = emptyList(),
  val nextCursor: String? = null,
  val loadingWorkspace: Boolean = false,
  val loadingMore: Boolean = false,
  val accounts: List<ConnectedAccount> = emptyList(),
  val profile: UserProfile? = null,
  val readApiKey: UserReadApiKey? = null,
  val filter: VisibilityFilter = VisibilityFilter.ALL,
  val banner: StatusBanner? = null,
)

class SoliloViewModel(application: Application) : AndroidViewModel(application) {
  private val prefs = AppPreferences(application)
  private val firebaseAuth: FirebaseAuth? = runCatching { Firebase.auth }.getOrNull()

  private val cloudRepo = CloudSoliloRepository { _uiState.value.apiBaseUrl }
  private val sandboxRepo = SandboxSoliloRepository(prefs)

  private val _uiState = MutableStateFlow(
    SoliloUiState(
      apiBaseUrl = prefs.getApiBaseUrl(),
      themePreference = prefs.getThemePreference(),
    ),
  )
  val uiState: StateFlow<SoliloUiState> = _uiState.asStateFlow()

  private val authListener = FirebaseAuth.AuthStateListener { auth ->
    val currentUser = auth.currentUser
    val wasAuthed = _uiState.value.isAuthenticated
    _uiState.update { state ->
      state.copy(
        authReady = true,
        isAuthenticated = currentUser != null,
        userEmail = currentUser?.email,
        isSandbox = if (currentUser != null) false else state.isSandbox,
        authError = null,
      )
    }
    if (currentUser != null && !wasAuthed) {
      refreshWorkspace()
    } else if (currentUser == null && !_uiState.value.isSandbox) {
      _uiState.update {
        it.copy(
          posts = emptyList(),
          accounts = emptyList(),
          profile = null,
          readApiKey = null,
          nextCursor = null,
        )
      }
    }
  }

  init {
    if (firebaseAuth != null) {
      firebaseAuth.addAuthStateListener(authListener)
    } else {
      _uiState.update { it.copy(authReady = true) }
    }
  }

  override fun onCleared() {
    firebaseAuth?.removeAuthStateListener(authListener)
    super.onCleared()
  }

  private fun activeRepo(): SoliloRepository? {
    val state = _uiState.value
    return when {
      state.isAuthenticated -> cloudRepo
      state.isSandbox -> sandboxRepo
      else -> null
    }
  }

  fun signInOrSignUp(email: String, password: String, isSignUp: Boolean) {
    val auth = firebaseAuth
    if (auth == null) {
      _uiState.update { it.copy(authError = "Firebase Auth 未初始化，请检查 app/google-services.json。") }
      return
    }
    val trimmedEmail = email.trim()
    if (trimmedEmail.isEmpty() || password.length < 6) {
      _uiState.update { it.copy(authError = "请输入有效邮箱，且密码不少于 6 位。") }
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(authBusy = true, authError = null) }
      try {
        if (isSignUp) {
          auth.createUserWithEmailAndPassword(trimmedEmail, password).await()
        } else {
          auth.signInWithEmailAndPassword(trimmedEmail, password).await()
        }
      } catch (e: Exception) {
        _uiState.update { it.copy(authError = translateFirebaseAuthError(e)) }
      } finally {
        _uiState.update { it.copy(authBusy = false) }
      }
    }
  }

  fun enterSandbox() {
    _uiState.update { it.copy(isSandbox = true, authError = null, banner = null) }
    refreshWorkspace()
  }

  fun signOut() {
    if (_uiState.value.isSandbox) {
      _uiState.update {
        it.copy(
          isSandbox = false,
          posts = emptyList(),
          accounts = emptyList(),
          profile = null,
          readApiKey = null,
          nextCursor = null,
        )
      }
      return
    }
    firebaseAuth?.signOut()
  }

  fun refreshWorkspace(forceRefreshStats: Boolean = false) {
    val repo = activeRepo() ?: return
    viewModelScope.launch {
      _uiState.update { it.copy(loadingWorkspace = true) }
      try {
        val postsRes = repo.listPosts(limit = 25, refreshStats = forceRefreshStats)
        val accountsRes = repo.listAccounts()
        val profileRes = repo.getProfile()
        val keyRes = repo.getReadApiKey()
        _uiState.update {
          it.copy(
            posts = postsRes.items,
            nextCursor = postsRes.nextCursor,
            accounts = accountsRes,
            profile = profileRes,
            readApiKey = keyRes,
          )
        }
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            banner = StatusBanner(
              isError = true,
              message = e.message ?: "加载时间线失败。",
            ),
          )
        }
      } finally {
        _uiState.update { it.copy(loadingWorkspace = false) }
      }
    }
  }

  fun loadMorePosts() {
    val repo = activeRepo() ?: return
    val cursor = _uiState.value.nextCursor ?: return
    if (_uiState.value.loadingMore) return

    viewModelScope.launch {
      _uiState.update { it.copy(loadingMore = true) }
      try {
        val page = repo.listPosts(limit = 25, cursor = cursor)
        _uiState.update {
          it.copy(
            posts = it.posts + page.items,
            nextCursor = page.nextCursor,
          )
        }
      } catch (e: Exception) {
        _uiState.update {
          it.copy(banner = StatusBanner(isError = true, message = e.message ?: "加载更多失败。"))
        }
      } finally {
        _uiState.update { it.copy(loadingMore = false) }
      }
    }
  }

  fun setVisibilityFilter(filter: VisibilityFilter) {
    _uiState.update { it.copy(filter = filter) }
  }

  fun clearBanner() {
    _uiState.update { it.copy(banner = null) }
  }

  fun updateApiBaseUrl(newUrl: String) {
    val cleaned = newUrl.trim().trimEnd('/')
    if (cleaned.isEmpty()) return
    prefs.setApiBaseUrl(cleaned)
    _uiState.update { it.copy(apiBaseUrl = cleaned) }
    if (_uiState.value.isAuthenticated) {
      refreshWorkspace()
    }
  }

  fun updateThemePreference(pref: ThemePreference) {
    prefs.setThemePreference(pref)
    _uiState.update { it.copy(themePreference = pref) }
  }

  suspend fun uploadSinglePhoto(context: Context, photo: PendingPhoto): PostMedia {
    photo.uploadedMedia?.let { return it }
    val repo = activeRepo() ?: throw IllegalStateException("未登录")
    return repo.uploadMedia(context, photo.uri, photo.alt)
  }

  suspend fun publishPost(
    content: String,
    contentWarning: String?,
    visibility: SoliloVisibility,
    fediverseVisibility: FediverseVisibility,
    mediaAttachments: List<PostMediaAttachmentInput>,
    accountIds: List<String>,
  ) {
    val repo = activeRepo() ?: throw IllegalStateException("未登录")
    val created = repo.createPost(
      CreatePostRequest(
        content = content,
        contentWarning = contentWarning,
        visibility = visibility,
        fediverseVisibility = fediverseVisibility,
        media = mediaAttachments,
        accountIds = accountIds,
      ),
    )
    _uiState.update { it.copy(posts = listOf(created) + it.posts) }
  }

  suspend fun updatePost(
    postId: String,
    content: String,
    contentWarning: String?,
    visibility: SoliloVisibility,
  ) {
    val repo = activeRepo() ?: throw IllegalStateException("未登录")
    val updated = repo.updatePost(
      postId = postId,
      patch = UpdatePostRequest(
        content = content,
        contentWarning = contentWarning,
        visibility = visibility,
      ),
    )
    _uiState.update { state ->
      state.copy(posts = state.posts.map { if (it.id == postId) updated else it })
    }
  }

  suspend fun retryDelivery(postId: String, accountId: String): Post {
    val repo = activeRepo() ?: throw IllegalStateException("未登录")
    val updated = repo.retryDelivery(postId, accountId)
    _uiState.update { state ->
      state.copy(posts = state.posts.map { if (it.id == postId) updated else it })
    }
    return updated
  }

  suspend fun syncPostStats(postId: String): Post {
    val repo = activeRepo() ?: throw IllegalStateException("未登录")
    val updated = repo.syncPostStats(postId)
    _uiState.update { state ->
      state.copy(posts = state.posts.map { if (it.id == postId) updated else it })
    }
    return updated
  }

  suspend fun deletePost(postId: String) {
    val repo = activeRepo() ?: throw IllegalStateException("未登录")
    repo.deletePost(postId)
    _uiState.update { state ->
      state.copy(posts = state.posts.filterNot { it.id == postId })
    }
  }

  suspend fun startConnectAccount(
    platform: FediversePlatform,
    instance: String,
  ): ConnectAccountOutcome {
    val repo = activeRepo() ?: throw IllegalStateException("未登录")
    val outcome = repo.startConnectAccount(platform, instance)
    outcome.sandboxAccount?.let { added ->
      _uiState.update {
        it.copy(
          accounts = it.accounts + added,
          banner = StatusBanner(isError = false, message = "已在本地预览中添加 ${added.acct}"),
        )
      }
    }
    return outcome
  }

  suspend fun disconnectAccount(accountId: String) {
    val repo = activeRepo() ?: throw IllegalStateException("未登录")
    repo.deleteAccount(accountId)
    _uiState.update { state ->
      state.copy(accounts = state.accounts.filterNot { it.id == accountId })
    }
  }

  suspend fun updateReadApiKeyOrigins(allowedOrigins: List<String>): UserReadApiKey {
    val repo = activeRepo() ?: throw IllegalStateException("未登录")
    val updated = repo.updateReadApiKeyOrigins(allowedOrigins)
    _uiState.update { it.copy(readApiKey = updated) }
    return updated
  }

  suspend fun updateDisplayName(displayName: String): UserProfile {
    val repo = activeRepo() ?: throw IllegalStateException("未登录")
    val updated = repo.updateDisplayName(displayName)
    _uiState.update { it.copy(profile = updated) }
    return updated
  }

  suspend fun uploadAvatar(context: Context, uri: Uri): UserProfile {
    val repo = activeRepo() ?: throw IllegalStateException("未登录")
    val updated = repo.uploadAvatar(context, uri)
    _uiState.update { it.copy(profile = updated) }
    return updated
  }

  suspend fun deleteAvatar(): UserProfile {
    val repo = activeRepo() ?: throw IllegalStateException("未登录")
    val updated = repo.deleteAvatar()
    _uiState.update { it.copy(profile = updated) }
    return updated
  }

  fun handleOAuthCallbackUri(uri: Uri?) {
    if (uri == null || uri.scheme != "solilo" || uri.host != "oauth-callback") return
    val connected = uri.getQueryParameter("connected") ?: return
    if (connected == "error") {
      val reason = uri.getQueryParameter("reason") ?: "授权未完成"
      _uiState.update {
        it.copy(banner = StatusBanner(isError = true, message = "账号连接失败：$reason"))
      }
    } else {
      val acct = uri.getQueryParameter("acct") ?: connected
      _uiState.update {
        it.copy(banner = StatusBanner(isError = false, message = "已成功连接联邦宇宙账号 $acct"))
      }
      refreshWorkspace()
    }
  }

  private fun translateFirebaseAuthError(err: Exception): String {
    return when (err) {
      is FirebaseAuthInvalidUserException -> "未找到该邮箱对应的账号，请检查邮箱或先创建账号。"
      is FirebaseAuthInvalidCredentialsException -> "邮箱格式或密码不正确，请重试。"
      is FirebaseAuthUserCollisionException -> "该邮箱已注册（可直接用 Web 端的同一密码登录）。"
      is FirebaseAuthWeakPasswordException -> "密码强度不足，请至少输入 6 位字符。"
      else -> err.localizedMessage ?: "认证失败，请检查网络连接。"
    }
  }
}
