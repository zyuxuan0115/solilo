export type FediversePlatform = 'mastodon' | 'misskey'
export type SoliloVisibility = 'public' | 'private'
export type FediverseVisibility = 'public' | 'unlisted' | 'followers'
export type PostMediaMimeType = 'image/jpeg' | 'image/png' | 'image/webp' | 'image/gif'

export interface ConnectedAccount {
  id: string
  platform: FediversePlatform
  instanceOrigin: string
  instanceHost: string
  remoteAccountId: string
  username: string
  acct: string
  displayName: string
  avatarUrl: string | null
  profileUrl: string | null
  createdAt: string
  updatedAt: string
}

export interface PostMedia {
  id: string
  url: string
  mimeType: PostMediaMimeType
  sizeBytes: number
  alt: string | null
}

export interface PostMediaAttachmentInput {
  id: string
  alt?: string | null
}

export interface DeliveryReceipt {
  accountId: string
  platform: FediversePlatform
  acct: string
  status: 'pending' | 'published' | 'failed'
  remotePostId: string | null
  remoteUrl: string | null
  likesCount?: number
  bookmarksCount?: number
  statsUpdatedAt?: string | null
  error: string | null
  deliveredAt: string | null
}

export interface Post {
  id: string
  content: string
  contentWarning: string | null
  visibility: SoliloVisibility
  fediverseVisibility: FediverseVisibility
  media: PostMedia[]
  deliveries: DeliveryReceipt[]
  likesCount: number
  bookmarksCount: number
  statsUpdatedAt: string | null
  createdAt: string
  updatedAt: string
}

export interface CreatePostInput {
  content: string
  contentWarning?: string | null
  visibility: SoliloVisibility
  fediverseVisibility: FediverseVisibility
  media?: PostMediaAttachmentInput[]
  accountIds: string[]
}

export interface UpdatePostInput {
  content?: string
  contentWarning?: string | null
  visibility?: SoliloVisibility
}

export interface PublicAuthor {
  displayName: string
  avatarUrl: string | null
}

export interface UserProfile extends PublicAuthor {
  updatedAt: string | null
}

export interface PublicSyndication {
  platform: FediversePlatform
  acct: string
  url: string
  likesCount?: number
  bookmarksCount?: number
}

export interface PublicPost {
  id: string
  author?: PublicAuthor
  content: string
  contentWarning: string | null
  media: PostMedia[]
  syndications: PublicSyndication[]
  likesCount: number
  bookmarksCount: number
  statsUpdatedAt?: string | null
  createdAt: string
  updatedAt: string
}

export interface PublicTimelineResponse extends PaginatedResponse<PublicPost> {
  profile?: PublicAuthor
}

export interface PaginatedResponse<T> {
  items: T[]
  nextCursor: string | null
}

export interface UserReadApiKey {
  rawKey: string
  allowedOrigins: string[]
  createdAt: string
  lastUsedAt: string | null
}
