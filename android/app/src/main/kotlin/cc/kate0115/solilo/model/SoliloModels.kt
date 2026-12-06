package cc.kate0115.solilo.model

import android.net.Uri
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class FediversePlatform {
  @SerialName("mastodon") MASTODON,
  @SerialName("misskey") MISSKEY;

  val wireName: String
    get() = if (this == MASTODON) "mastodon" else "misskey"

  val displayLabel: String
    get() = if (this == MASTODON) "Mastodon" else "Misskey"
}

@Serializable
enum class SoliloVisibility {
  @SerialName("public") PUBLIC,
  @SerialName("private") PRIVATE,
}

@Serializable
enum class FediverseVisibility {
  @SerialName("public") PUBLIC,
  @SerialName("unlisted") UNLISTED,
  @SerialName("followers") FOLLOWERS,
}

@Serializable
enum class DeliveryStatus {
  @SerialName("pending") PENDING,
  @SerialName("published") PUBLISHED,
  @SerialName("failed") FAILED,
}

@Serializable
data class ConnectedAccount(
  val id: String,
  val platform: FediversePlatform,
  val instanceOrigin: String,
  val instanceHost: String,
  val remoteAccountId: String,
  val username: String,
  val acct: String,
  val displayName: String,
  val avatarUrl: String? = null,
  val profileUrl: String? = null,
  val createdAt: String,
  val updatedAt: String,
)

@Serializable
data class PostMedia(
  val id: String,
  val url: String,
  val mimeType: String,
  val sizeBytes: Long = 0L,
  val alt: String? = null,
)

@Serializable
data class PostMediaAttachmentInput(
  val id: String,
  val alt: String? = null,
)

@Serializable
data class DeliveryReceipt(
  val accountId: String,
  val platform: FediversePlatform,
  val acct: String,
  val status: DeliveryStatus,
  val remotePostId: String? = null,
  val remoteUrl: String? = null,
  val likesCount: Int = 0,
  val bookmarksCount: Int = 0,
  val statsUpdatedAt: String? = null,
  val error: String? = null,
  val deliveredAt: String? = null,
)

@Serializable
data class Post(
  val id: String,
  val content: String,
  val contentWarning: String? = null,
  val visibility: SoliloVisibility,
  val fediverseVisibility: FediverseVisibility = FediverseVisibility.PUBLIC,
  val media: List<PostMedia> = emptyList(),
  val deliveries: List<DeliveryReceipt> = emptyList(),
  val likesCount: Int = 0,
  val bookmarksCount: Int = 0,
  val statsUpdatedAt: String? = null,
  val createdAt: String,
  val updatedAt: String,
)

@Serializable
data class CreatePostRequest(
  val content: String,
  val contentWarning: String? = null,
  val visibility: SoliloVisibility,
  val fediverseVisibility: FediverseVisibility,
  val media: List<PostMediaAttachmentInput> = emptyList(),
  val accountIds: List<String> = emptyList(),
)

@Serializable
data class UpdatePostRequest(
  val content: String? = null,
  val contentWarning: String? = null,
  val visibility: SoliloVisibility? = null,
)

@Serializable
data class PostListResponse(
  val items: List<Post>,
  val nextCursor: String? = null,
)

@Serializable
data class AccountListResponse(
  val items: List<ConnectedAccount>,
)

@Serializable
data class ConnectAccountStartRequest(
  val instance: String,
  val client: String = "android",
)

@Serializable
data class ConnectAccountStartResponse(
  val authorizeUrl: String,
  val state: String,
)

@Serializable
data class UserProfile(
  val displayName: String,
  val avatarUrl: String? = null,
  val updatedAt: String? = null,
)

@Serializable
data class UpdateProfileRequest(
  val displayName: String,
)

@Serializable
data class UserReadApiKey(
  val rawKey: String,
  val allowedOrigins: List<String> = emptyList(),
  val createdAt: String,
  val lastUsedAt: String? = null,
)

@Serializable
data class UpdateReadApiKeyRequest(
  val allowedOrigins: List<String>,
)

@Serializable
data class ApiErrorDetail(
  val code: String? = null,
  val message: String? = null,
)

@Serializable
data class ApiErrorEnvelope(
  val error: ApiErrorDetail? = null,
)

enum class ThemePreference(val storageValue: String, val label: String) {
  SYSTEM("system", "跟随系统"),
  LIGHT("light", "浅色纸张"),
  DARK("dark", "深色静夜");

  companion object {
    fun fromStorage(raw: String?): ThemePreference =
      entries.firstOrNull { it.storageValue == raw } ?: SYSTEM
  }
}

data class PendingPhoto(
  val localId: String,
  val uri: Uri,
  val alt: String = "",
  val uploadedMedia: PostMedia? = null,
)
