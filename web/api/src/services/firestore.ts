import { randomBytes, randomUUID } from 'node:crypto'
import { env } from '../config/env.js'
import { getDb, getFirebaseAuth, getStorageBucket } from '../config/firebase.js'
import type { ConnectedAccount, FediversePlatform } from '../schemas/account.js'
import type { UserReadApiKey } from '../schemas/apiKey.js'
import type { PublicAuthor, UserProfile } from '../schemas/profile.js'
import type {
  DeliveryReceipt,
  FediverseVisibility,
  Post,
  PostMedia,
  PublicPost,
  SoliloVisibility,
} from '../schemas/post.js'
import {
  refreshDeliveriesEngagement,
  sumDeliveryEngagement,
} from './fediverse/dispatcher.js'
import {
  decryptSecret,
  encryptSecret,
  generateApiKey,
  hashApiKey,
  signMediaAccess,
} from '../utils/crypto.js'
import type { SupportedImageMime } from '../utils/image.js'

export interface StoredConnectedAccount extends ConnectedAccount {
  encryptedAccessToken: string
}

export interface StoredMastodonInstanceApp {
  instanceOrigin: string
  instanceHost: string
  clientId: string
  encryptedClientSecret: string
  redirectUri: string
  scopes?: string
  updatedAt: string
}

export interface OAuthStateRecord {
  state: string
  uid: string
  platform: FediversePlatform
  instanceOrigin: string
  instanceHost: string
  client?: 'web' | 'android'
  createdAt: string
  expiresAt: string
}

export interface StoredMediaRecord extends PostMedia {
  uid: string
  storagePath: string
  createdAt: string
}

interface StoredUserProfileField {
  displayName: string
  avatarMediaId: string | null
  updatedAt: string
}

interface StoredUserReadApiKeyField {
  encryptedRawKey: string
  keyHash: string
  allowedOrigins: string[]
  createdAt: string
}

interface StoredApiKeyRecord {
  uid: string
  keyHash: string
  prefix: string
  allowedOrigins: string[]
  createdAt: string
  lastUsedAt: string | null
}

function userDoc(uid: string) {
  return getDb().collection('users').doc(uid)
}

function normalizeStoredPost(raw: Post): Post {
  const deliveries: DeliveryReceipt[] = Array.isArray(raw.deliveries)
    ? raw.deliveries.map((d) => ({
        ...d,
        likesCount: typeof d.likesCount === 'number' && d.likesCount > 0 ? Math.trunc(d.likesCount) : 0,
        bookmarksCount:
          typeof d.bookmarksCount === 'number' && d.bookmarksCount > 0 ? Math.trunc(d.bookmarksCount) : 0,
        statsUpdatedAt: d.statsUpdatedAt ?? null,
      }))
    : []
  const computed = sumDeliveryEngagement(deliveries)

  return {
    ...raw,
    media: Array.isArray(raw.media) ? raw.media : [],
    deliveries,
    likesCount:
      typeof raw.likesCount === 'number' && raw.likesCount >= 0
        ? Math.trunc(raw.likesCount)
        : computed.likesCount,
    bookmarksCount:
      typeof raw.bookmarksCount === 'number' && raw.bookmarksCount >= 0
        ? Math.trunc(raw.bookmarksCount)
        : computed.bookmarksCount,
    statsUpdatedAt: raw.statsUpdatedAt ?? computed.statsUpdatedAt,
  }
}

// ---------------------------------------------------------------------------
// User Profile (Display Name & Custom Avatar)
// ---------------------------------------------------------------------------

async function deriveFallbackDisplayName(
  uid: string,
  fallbackEmail?: string | null,
): Promise<string> {
  if (fallbackEmail && fallbackEmail.includes('@')) {
    const prefix = fallbackEmail.split('@')[0]?.trim()
    if (prefix) return prefix.slice(0, 50)
  }
  try {
    const record = await getFirebaseAuth().getUser(uid)
    if (record.displayName?.trim()) return record.displayName.trim().slice(0, 50)
    if (record.email && record.email.includes('@')) {
      const prefix = record.email.split('@')[0]?.trim()
      if (prefix) return prefix.slice(0, 50)
    }
  } catch {
    // Fall back to default label if user record lookup fails
  }
  return 'Solilo'
}

export async function getUserProfile(
  uid: string,
  fallbackEmail?: string | null,
): Promise<UserProfile> {
  const snap = await userDoc(uid).get()
  const stored = (snap.data() as { profile?: StoredUserProfileField } | undefined)?.profile
  const displayName =
    stored?.displayName?.trim() || (await deriveFallbackDisplayName(uid, fallbackEmail))
  const avatarUrl = stored?.avatarMediaId ? buildMediaPublicUrl(uid, stored.avatarMediaId) : null

  return {
    displayName,
    avatarUrl,
    updatedAt: stored?.updatedAt ?? null,
  }
}

export async function updateUserDisplayName(
  uid: string,
  displayName: string,
  fallbackEmail?: string | null,
): Promise<UserProfile> {
  const trimmed = displayName.trim().slice(0, 50)
  const now = new Date().toISOString()
  const uRef = userDoc(uid)

  const avatarMediaId = await getDb().runTransaction(async (tx) => {
    const snap = await tx.get(uRef)
    const existing = (snap.data() as { profile?: StoredUserProfileField } | undefined)?.profile
    const nextField: StoredUserProfileField = {
      displayName: trimmed,
      avatarMediaId: existing?.avatarMediaId ?? null,
      updatedAt: now,
    }
    tx.set(uRef, { profile: nextField }, { merge: true })
    return nextField.avatarMediaId
  })

  void fallbackEmail
  return {
    displayName: trimmed,
    avatarUrl: avatarMediaId ? buildMediaPublicUrl(uid, avatarMediaId) : null,
    updatedAt: now,
  }
}

export async function uploadUserAvatar(
  uid: string,
  input: {
    buffer: Buffer
    mimeType: SupportedImageMime
    extension: 'jpg' | 'png' | 'webp' | 'gif'
    fallbackEmail?: string | null
  },
): Promise<UserProfile> {
  const avatarMediaId = `avt_${Date.now().toString(36)}_${randomBytes(6).toString('hex')}.${input.extension}`
  const storagePath = getMediaStoragePath(uid, avatarMediaId)
  const bucket = getStorageBucket()

  await bucket.file(storagePath).save(input.buffer, {
    resumable: false,
    contentType: input.mimeType,
    metadata: {
      cacheControl: 'public, max-age=31536000, immutable',
    },
  })

  const uRef = userDoc(uid)
  const fallbackName = await deriveFallbackDisplayName(uid, input.fallbackEmail)
  const now = new Date().toISOString()

  const { displayName, previousAvatarMediaId } = await getDb().runTransaction(async (tx) => {
    const snap = await tx.get(uRef)
    const existing = (snap.data() as { profile?: StoredUserProfileField } | undefined)?.profile
    const resolvedName = existing?.displayName?.trim() || fallbackName
    const nextField: StoredUserProfileField = {
      displayName: resolvedName,
      avatarMediaId,
      updatedAt: now,
    }
    tx.set(uRef, { profile: nextField }, { merge: true })
    return {
      displayName: resolvedName,
      previousAvatarMediaId: existing?.avatarMediaId ?? null,
    }
  })

  if (previousAvatarMediaId && previousAvatarMediaId !== avatarMediaId) {
    await bucket
      .file(getMediaStoragePath(uid, previousAvatarMediaId))
      .delete({ ignoreNotFound: true })
      .catch(() => {})
  }

  return {
    displayName,
    avatarUrl: buildMediaPublicUrl(uid, avatarMediaId),
    updatedAt: now,
  }
}

export async function deleteUserAvatar(
  uid: string,
  fallbackEmail?: string | null,
): Promise<UserProfile> {
  const uRef = userDoc(uid)
  const fallbackName = await deriveFallbackDisplayName(uid, fallbackEmail)
  const now = new Date().toISOString()

  const { displayName, previousAvatarMediaId } = await getDb().runTransaction(async (tx) => {
    const snap = await tx.get(uRef)
    const existing = (snap.data() as { profile?: StoredUserProfileField } | undefined)?.profile
    const resolvedName = existing?.displayName?.trim() || fallbackName
    const nextField: StoredUserProfileField = {
      displayName: resolvedName,
      avatarMediaId: null,
      updatedAt: now,
    }
    tx.set(uRef, { profile: nextField }, { merge: true })
    return {
      displayName: resolvedName,
      previousAvatarMediaId: existing?.avatarMediaId ?? null,
    }
  })

  if (previousAvatarMediaId) {
    await getStorageBucket()
      .file(getMediaStoragePath(uid, previousAvatarMediaId))
      .delete({ ignoreNotFound: true })
      .catch(() => {})
  }

  return {
    displayName,
    avatarUrl: null,
    updatedAt: now,
  }
}

// ---------------------------------------------------------------------------
// Media (Firebase Cloud Storage + Firestore Metadata)
// ---------------------------------------------------------------------------

export function buildMediaPublicUrl(uid: string, mediaId: string): string {
  const sig = signMediaAccess(uid, mediaId)
  const url = new URL(`${env.publicApiBaseUrl}/media/${encodeURIComponent(mediaId)}`)
  url.searchParams.set('u', uid)
  url.searchParams.set('sig', sig)
  return url.toString()
}

export function getMediaStoragePath(uid: string, mediaId: string): string {
  return `users/${uid}/media/${mediaId}`
}

export async function uploadUserMedia(
  uid: string,
  input: {
    buffer: Buffer
    mimeType: SupportedImageMime
    extension: 'jpg' | 'png' | 'webp' | 'gif'
    alt: string | null
  },
): Promise<PostMedia> {
  const mediaId = `med_${Date.now().toString(36)}_${randomBytes(6).toString('hex')}.${input.extension}`
  const storagePath = getMediaStoragePath(uid, mediaId)
  const bucket = getStorageBucket()

  await bucket.file(storagePath).save(input.buffer, {
    resumable: false,
    contentType: input.mimeType,
    metadata: {
      cacheControl: 'public, max-age=31536000, immutable',
    },
  })

  const url = buildMediaPublicUrl(uid, mediaId)
  const now = new Date().toISOString()

  const stored: StoredMediaRecord = {
    id: mediaId,
    uid,
    storagePath,
    url,
    mimeType: input.mimeType,
    sizeBytes: input.buffer.byteLength,
    alt: input.alt,
    createdAt: now,
  }

  await userDoc(uid).collection('media').doc(mediaId).set(stored)

  return {
    id: stored.id,
    url: stored.url,
    mimeType: stored.mimeType,
    sizeBytes: stored.sizeBytes,
    alt: stored.alt,
  }
}

export async function downloadMediaFromStorage(
  uid: string,
  mediaId: string,
): Promise<{ buffer: Buffer; contentType: string } | null> {
  const storagePath = getMediaStoragePath(uid, mediaId)
  const file = getStorageBucket().file(storagePath)
  const [exists] = await file.exists()
  if (!exists) return null

  const [metadata] = await file.getMetadata()
  const [buffer] = await file.download()
  return {
    buffer,
    contentType: metadata.contentType || 'application/octet-stream',
  }
}

export async function resolveUserMediaForPost(
  uid: string,
  attachments: Array<{ id: string; alt?: string | null }>,
): Promise<{
  media: PostMedia[]
  storageRecords: StoredMediaRecord[]
} | null> {
  if (attachments.length === 0) {
    return { media: [], storageRecords: [] }
  }

  const refs = attachments.map((item) => userDoc(uid).collection('media').doc(item.id))
  const snaps = await getDb().getAll(...refs)

  const media: PostMedia[] = []
  const storageRecords: StoredMediaRecord[] = []

  for (let i = 0; i < snaps.length; i++) {
    const snap = snaps[i]!
    const inputItem = attachments[i]!
    if (!snap.exists) return null

    const record = snap.data() as StoredMediaRecord
    const resolvedAlt = inputItem.alt !== undefined ? (inputItem.alt ?? null) : record.alt
    const freshUrl = buildMediaPublicUrl(uid, record.id)

    if (resolvedAlt !== record.alt) {
      await snap.ref.update({ alt: resolvedAlt })
    }

    const mediaItem: PostMedia = {
      id: record.id,
      url: freshUrl,
      mimeType: record.mimeType,
      sizeBytes: record.sizeBytes,
      alt: resolvedAlt,
    }
    media.push(mediaItem)
    storageRecords.push({
      ...record,
      url: freshUrl,
      alt: resolvedAlt,
    })
  }

  return { media, storageRecords }
}

export async function downloadStoredMediaPayloads(
  records: StoredMediaRecord[],
): Promise<Array<{ buffer: Buffer; mimeType: SupportedImageMime; filename: string; alt: string | null }>> {
  if (records.length === 0) return []
  const bucket = getStorageBucket()

  return Promise.all(
    records.map(async (rec) => {
      const [buffer] = await bucket.file(rec.storagePath).download()
      return {
        buffer,
        mimeType: rec.mimeType,
        filename: rec.id,
        alt: rec.alt,
      }
    }),
  )
}

export async function downloadPostMediaPayloads(
  uid: string,
  media: PostMedia[],
): Promise<Array<{ buffer: Buffer; mimeType: SupportedImageMime; filename: string; alt: string | null }>> {
  if (media.length === 0) return []
  const bucket = getStorageBucket()

  return Promise.all(
    media.map(async (item) => {
      const storagePath = getMediaStoragePath(uid, item.id)
      const [buffer] = await bucket.file(storagePath).download()
      return {
        buffer,
        mimeType: item.mimeType,
        filename: item.id,
        alt: item.alt,
      }
    }),
  )
}

// ---------------------------------------------------------------------------
// Posts (Timeline Updates)
// ---------------------------------------------------------------------------

const DEFAULT_STATS_STALE_MS = 2 * 60 * 1000

function postNeedsStatsSync(post: Post, force: boolean, maxStaleMs: number): boolean {
  const published = post.deliveries.filter((d) => d.status === 'published' && Boolean(d.remotePostId))
  if (published.length === 0) return false
  if (force) return true

  const nowMs = Date.now()
  return published.some((d) => {
    if (!d.statsUpdatedAt) return true
    const parsed = Date.parse(d.statsUpdatedAt)
    return Number.isNaN(parsed) || nowMs - parsed >= maxStaleMs
  })
}

export async function syncPostsEngagementIfStale(
  uid: string,
  posts: Post[],
  options?: { force?: boolean; maxStaleMs?: number },
): Promise<Post[]> {
  if (posts.length === 0) return posts
  const force = Boolean(options?.force)
  const maxStaleMs = options?.maxStaleMs ?? DEFAULT_STATS_STALE_MS

  const candidateIndices: number[] = []
  const accountIdSet = new Set<string>()

  posts.forEach((post, idx) => {
    if (postNeedsStatsSync(post, force, maxStaleMs)) {
      candidateIndices.push(idx)
      for (const d of post.deliveries) {
        if (d.status === 'published' && d.remotePostId) {
          accountIdSet.add(d.accountId)
        }
      }
    }
  })

  if (candidateIndices.length === 0) {
    return posts
  }

  let accountMap = new Map<string, { instanceOrigin: string; accessToken: string }>()
  if (accountIdSet.size > 0) {
    try {
      const connected = await getConnectedAccountsForDispatch(uid, Array.from(accountIdSet))
      accountMap = new Map(
        connected.map((acc) => [
          acc.id,
          { instanceOrigin: acc.instanceOrigin, accessToken: acc.accessToken },
        ]),
      )
    } catch {
      // Proceed with public URL origin fallback if account lookup fails
    }
  }

  const nextPosts = [...posts]
  const batch = getDb().batch()
  let batchWrites = 0

  await Promise.all(
    candidateIndices.map(async (idx) => {
      const post = posts[idx]!
      const refreshed = await refreshDeliveriesEngagement({
        deliveries: post.deliveries,
        accountMap,
      })

      const updatedPost: Post = {
        ...post,
        deliveries: refreshed.deliveries,
        likesCount: refreshed.likesCount,
        bookmarksCount: refreshed.bookmarksCount,
        statsUpdatedAt: refreshed.statsUpdatedAt,
      }
      nextPosts[idx] = updatedPost

      if (refreshed.refreshedAny) {
        const ref = userDoc(uid).collection('posts').doc(post.id)
        batch.update(ref, {
          deliveries: refreshed.deliveries,
          likesCount: refreshed.likesCount,
          bookmarksCount: refreshed.bookmarksCount,
          statsUpdatedAt: refreshed.statsUpdatedAt,
        })
        batchWrites++
      }
    }),
  )

  if (batchWrites > 0) {
    await batch.commit().catch(() => {})
  }

  return nextPosts
}

export async function syncSinglePostEngagement(
  uid: string,
  postId: string,
): Promise<Post | null> {
  const existing = await getPost(uid, postId)
  if (!existing) return null
  const [synced] = await syncPostsEngagementIfStale(uid, [existing], { force: true })
  return synced ?? existing
}

export async function listPosts(
  uid: string,
  options: { limit: number; cursor?: string; refreshStats?: boolean },
): Promise<{ items: Post[]; nextCursor: string | null }> {
  let query = userDoc(uid).collection('posts').orderBy('createdAt', 'desc')

  if (options.cursor) {
    query = query.startAfter(options.cursor)
  }

  const snapshot = await query.limit(options.limit + 1).get()
  const docs = snapshot.docs.map((doc) => normalizeStoredPost(doc.data() as Post))

  const hasMore = docs.length > options.limit
  const rawItems = hasMore ? docs.slice(0, options.limit) : docs
  const items = await syncPostsEngagementIfStale(uid, rawItems, {
    force: Boolean(options.refreshStats),
  })
  const lastItem = items[items.length - 1]

  return {
    items,
    nextCursor: hasMore && lastItem ? lastItem.createdAt : null,
  }
}

export async function listPublicPosts(
  uid: string,
  options: { limit: number; cursor?: string; refreshStats?: boolean },
): Promise<{ profile: PublicAuthor; items: PublicPost[]; nextCursor: string | null }> {
  let query = userDoc(uid)
    .collection('posts')
    .where('visibility', '==', 'public')
    .orderBy('createdAt', 'desc')

  if (options.cursor) {
    query = query.startAfter(options.cursor)
  }

  const [snapshot, userProfile] = await Promise.all([
    query.limit(options.limit + 1).get(),
    getUserProfile(uid),
  ])
  const rawPosts = snapshot.docs.map((doc) => normalizeStoredPost(doc.data() as Post))

  const hasMore = rawPosts.length > options.limit
  const rawSlice = hasMore ? rawPosts.slice(0, options.limit) : rawPosts
  const slice = await syncPostsEngagementIfStale(uid, rawSlice, {
    force: Boolean(options.refreshStats),
  })
  const lastItem = slice[slice.length - 1]

  const author: PublicAuthor = {
    displayName: userProfile.displayName,
    avatarUrl: userProfile.avatarUrl,
  }

  const items: PublicPost[] = slice.map((post) => ({
    id: post.id,
    author,
    content: post.content,
    contentWarning: post.contentWarning,
    media: post.media,
    syndications: post.deliveries
      .filter((d) => d.status === 'published' && Boolean(d.remoteUrl))
      .map((d) => ({
        platform: d.platform,
        acct: d.acct,
        url: d.remoteUrl as string,
        likesCount: d.likesCount ?? 0,
        bookmarksCount: d.bookmarksCount ?? 0,
      })),
    likesCount: post.likesCount,
    bookmarksCount: post.bookmarksCount,
    statsUpdatedAt: post.statsUpdatedAt,
    createdAt: post.createdAt,
    updatedAt: post.updatedAt,
  }))

  return {
    profile: author,
    items,
    nextCursor: hasMore && lastItem ? lastItem.createdAt : null,
  }
}

export async function getPost(uid: string, postId: string): Promise<Post | null> {
  const snap = await userDoc(uid).collection('posts').doc(postId).get()
  if (!snap.exists) return null
  return normalizeStoredPost(snap.data() as Post)
}

export async function createPostRecord(
  uid: string,
  input: {
    content: string
    contentWarning: string | null
    visibility: SoliloVisibility
    fediverseVisibility: FediverseVisibility
    media: PostMedia[]
    deliveries: DeliveryReceipt[]
  },
): Promise<Post> {
  const now = new Date().toISOString()
  const id = `pst_${Date.now().toString(36)}_${randomBytes(5).toString('hex')}`

  const totals = sumDeliveryEngagement(input.deliveries)
  const post: Post = {
    id,
    content: input.content,
    contentWarning: input.contentWarning,
    visibility: input.visibility,
    fediverseVisibility: input.fediverseVisibility,
    media: input.media,
    deliveries: input.deliveries,
    likesCount: totals.likesCount,
    bookmarksCount: totals.bookmarksCount,
    statsUpdatedAt: totals.statsUpdatedAt,
    createdAt: now,
    updatedAt: now,
  }

  await userDoc(uid).collection('posts').doc(id).set(post)
  return post
}

export async function updatePostDeliveries(
  uid: string,
  postId: string,
  deliveries: DeliveryReceipt[],
): Promise<Post | null> {
  const ref = userDoc(uid).collection('posts').doc(postId)
  const updatedAt = new Date().toISOString()
  const totals = sumDeliveryEngagement(deliveries)
  await ref.update({
    deliveries,
    likesCount: totals.likesCount,
    bookmarksCount: totals.bookmarksCount,
    statsUpdatedAt: totals.statsUpdatedAt,
    updatedAt,
  })
  const snap = await ref.get()
  return snap.exists ? normalizeStoredPost(snap.data() as Post) : null
}

export async function updateSinglePostDelivery(
  uid: string,
  postId: string,
  receipt: DeliveryReceipt,
): Promise<Post | null> {
  const ref = userDoc(uid).collection('posts').doc(postId)

  return getDb().runTransaction(async (tx) => {
    const snap = await tx.get(ref)
    if (!snap.exists) return null

    const current = normalizeStoredPost(snap.data() as Post)
    const updatedAt = new Date().toISOString()
    const hasExisting = current.deliveries.some((d) => d.accountId === receipt.accountId)
    const nextDeliveries = hasExisting
      ? current.deliveries.map((d) => (d.accountId === receipt.accountId ? receipt : d))
      : [...current.deliveries, receipt]
    const totals = sumDeliveryEngagement(nextDeliveries)

    tx.update(ref, {
      deliveries: nextDeliveries,
      likesCount: totals.likesCount,
      bookmarksCount: totals.bookmarksCount,
      statsUpdatedAt: totals.statsUpdatedAt,
      updatedAt,
    })
    return {
      ...current,
      deliveries: nextDeliveries,
      likesCount: totals.likesCount,
      bookmarksCount: totals.bookmarksCount,
      statsUpdatedAt: totals.statsUpdatedAt,
      updatedAt,
    }
  })
}

export async function updatePostRecord(
  uid: string,
  postId: string,
  patch: {
    content?: string
    contentWarning?: string | null
    visibility?: SoliloVisibility
  },
): Promise<Post | null> {
  const ref = userDoc(uid).collection('posts').doc(postId)
  const existing = await ref.get()
  if (!existing.exists) return null
  const current = normalizeStoredPost(existing.data() as Post)

  const nextContent = patch.content !== undefined ? patch.content : current.content
  if (nextContent.trim().length === 0 && current.media.length === 0) {
    throw new Error('无配图的动态正文不能为空。')
  }

  const updates: Record<string, unknown> = {
    updatedAt: new Date().toISOString(),
  }
  if (patch.content !== undefined) updates.content = patch.content
  if (patch.contentWarning !== undefined) updates.contentWarning = patch.contentWarning
  if (patch.visibility !== undefined) updates.visibility = patch.visibility

  await ref.update(updates)
  const updated = await ref.get()
  return normalizeStoredPost(updated.data() as Post)
}

export async function deletePostRecord(uid: string, postId: string): Promise<boolean> {
  const ref = userDoc(uid).collection('posts').doc(postId)
  const existing = await ref.get()
  if (!existing.exists) return false

  const post = normalizeStoredPost(existing.data() as Post)
  await ref.delete()

  // Best-effort cleanup of associated Cloud Storage objects & media docs
  if (post.media.length > 0) {
    const bucket = getStorageBucket()
    await Promise.allSettled(
      post.media.map(async (m) => {
        const storagePath = getMediaStoragePath(uid, m.id)
        await Promise.allSettled([
          bucket.file(storagePath).delete({ ignoreNotFound: true }),
          userDoc(uid).collection('media').doc(m.id).delete(),
        ])
      }),
    )
  }

  return true
}

// ---------------------------------------------------------------------------
// Connected Mastodon & Misskey Accounts
// ---------------------------------------------------------------------------

function stripAccountSecret(stored: StoredConnectedAccount): ConnectedAccount {
  const { encryptedAccessToken: _ignored, ...safe } = stored
  return safe
}

export async function listConnectedAccounts(uid: string): Promise<ConnectedAccount[]> {
  const snap = await userDoc(uid).collection('accounts').orderBy('createdAt', 'asc').get()
  return snap.docs.map((doc) => stripAccountSecret(doc.data() as StoredConnectedAccount))
}

export async function getConnectedAccountsForDispatch(
  uid: string,
  accountIds: string[],
): Promise<Array<ConnectedAccount & { accessToken: string }>> {
  if (accountIds.length === 0) return []
  const uniqueIds = Array.from(new Set(accountIds))

  const refs = uniqueIds.map((id) => userDoc(uid).collection('accounts').doc(id))
  const snaps = await getDb().getAll(...refs)

  const result: Array<ConnectedAccount & { accessToken: string }> = []
  for (const snap of snaps) {
    if (!snap.exists) continue
    const data = snap.data() as StoredConnectedAccount
    result.push({
      ...stripAccountSecret(data),
      accessToken: decryptSecret(data.encryptedAccessToken),
    })
  }
  return result
}

export async function upsertConnectedAccount(
  uid: string,
  input: {
    platform: FediversePlatform
    instanceOrigin: string
    instanceHost: string
    remoteAccountId: string
    username: string
    displayName: string
    avatarUrl: string | null
    profileUrl: string | null
    accessToken: string
  },
): Promise<ConnectedAccount> {
  const id = `${input.platform}_${input.instanceHost}_${input.remoteAccountId}`.replace(
    /[^a-zA-Z0-9._-]/g,
    '_',
  )
  const ref = userDoc(uid).collection('accounts').doc(id)
  const existing = await ref.get()
  const now = new Date().toISOString()
  const createdAt = existing.exists
    ? ((existing.data() as StoredConnectedAccount).createdAt ?? now)
    : now

  const stored: StoredConnectedAccount = {
    id,
    platform: input.platform,
    instanceOrigin: input.instanceOrigin,
    instanceHost: input.instanceHost,
    remoteAccountId: input.remoteAccountId,
    username: input.username,
    acct: `@${input.username}@${input.instanceHost}`,
    displayName: input.displayName || input.username,
    avatarUrl: input.avatarUrl,
    profileUrl: input.profileUrl,
    encryptedAccessToken: encryptSecret(input.accessToken),
    createdAt,
    updatedAt: now,
  }

  await ref.set(stored)
  return stripAccountSecret(stored)
}

export async function deleteConnectedAccount(uid: string, accountId: string): Promise<boolean> {
  const ref = userDoc(uid).collection('accounts').doc(accountId)
  const snap = await ref.get()
  if (!snap.exists) return false
  await ref.delete()
  return true
}

// ---------------------------------------------------------------------------
// Mastodon Dynamic Instance OAuth Apps & One-Time OAuth States
// ---------------------------------------------------------------------------

export async function getMastodonInstanceApp(
  instanceHost: string,
  expectedRedirectUri: string,
  expectedScopes: string,
): Promise<{ clientId: string; clientSecret: string } | null> {
  const snap = await getDb().collection('instanceApps').doc(instanceHost).get()
  if (!snap.exists) return null
  const data = snap.data() as StoredMastodonInstanceApp
  if (data.redirectUri !== expectedRedirectUri || data.scopes !== expectedScopes) {
    return null
  }
  return {
    clientId: data.clientId,
    clientSecret: decryptSecret(data.encryptedClientSecret),
  }
}

export async function saveMastodonInstanceApp(input: {
  instanceOrigin: string
  instanceHost: string
  clientId: string
  clientSecret: string
  redirectUri: string
  scopes: string
}): Promise<void> {
  const record: StoredMastodonInstanceApp = {
    instanceOrigin: input.instanceOrigin,
    instanceHost: input.instanceHost,
    clientId: input.clientId,
    encryptedClientSecret: encryptSecret(input.clientSecret),
    redirectUri: input.redirectUri,
    scopes: input.scopes,
    updatedAt: new Date().toISOString(),
  }
  await getDb().collection('instanceApps').doc(input.instanceHost).set(record)
}

export async function createOAuthState(input: {
  uid: string
  platform: FediversePlatform
  instanceOrigin: string
  instanceHost: string
  client?: 'web' | 'android'
}): Promise<OAuthStateRecord> {
  const state = randomUUID()
  const now = Date.now()
  const record: OAuthStateRecord = {
    state,
    uid: input.uid,
    platform: input.platform,
    instanceOrigin: input.instanceOrigin,
    instanceHost: input.instanceHost,
    client: input.client ?? 'web',
    createdAt: new Date(now).toISOString(),
    expiresAt: new Date(now + 10 * 60 * 1000).toISOString(),
  }
  await getDb().collection('oauthStates').doc(state).set(record)
  return record
}

export async function consumeOAuthState(
  state: string,
  expectedPlatform: FediversePlatform,
): Promise<OAuthStateRecord | null> {
  const db = getDb()
  const ref = db.collection('oauthStates').doc(state)

  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref)
    if (!snap.exists) return null
    tx.delete(ref)

    const data = snap.data() as OAuthStateRecord
    if (data.platform !== expectedPlatform) return null
    if (Date.parse(data.expiresAt) < Date.now()) return null
    return data
  })
}

// ---------------------------------------------------------------------------
// Permanent Per-User Read-Only API Key
// ---------------------------------------------------------------------------

export async function getOrCreateUserReadApiKey(uid: string): Promise<UserReadApiKey> {
  const db = getDb()
  const uRef = userDoc(uid)

  return db.runTransaction(async (tx) => {
    const uSnap = await tx.get(uRef)
    const existing = (uSnap.data() as { readApiKey?: StoredUserReadApiKeyField } | undefined)
      ?.readApiKey

    if (existing?.encryptedRawKey && existing?.keyHash) {
      const indexRef = db.collection('apiKeys').doc(existing.keyHash)
      const indexSnap = await tx.get(indexRef)
      const rawKey = decryptSecret(existing.encryptedRawKey)
      const allowedOrigins = existing.allowedOrigins ?? []

      if (!indexSnap.exists) {
        const repaired: StoredApiKeyRecord = {
          uid,
          keyHash: existing.keyHash,
          prefix: rawKey.slice(0, 12),
          allowedOrigins,
          createdAt: existing.createdAt,
          lastUsedAt: null,
        }
        tx.set(indexRef, repaired)
      }

      const lastUsedAt = indexSnap.exists
        ? ((indexSnap.data() as StoredApiKeyRecord).lastUsedAt ?? null)
        : null

      return {
        rawKey,
        allowedOrigins,
        createdAt: existing.createdAt,
        lastUsedAt,
      }
    }

    const { rawKey, keyHash, prefix } = generateApiKey()
    const now = new Date().toISOString()

    const userField: StoredUserReadApiKeyField = {
      encryptedRawKey: encryptSecret(rawKey),
      keyHash,
      allowedOrigins: [],
      createdAt: now,
    }

    const indexRecord: StoredApiKeyRecord = {
      uid,
      keyHash,
      prefix,
      allowedOrigins: [],
      createdAt: now,
      lastUsedAt: null,
    }

    tx.set(uRef, { readApiKey: userField }, { merge: true })
    tx.set(db.collection('apiKeys').doc(keyHash), indexRecord)

    return {
      rawKey,
      allowedOrigins: [],
      createdAt: now,
      lastUsedAt: null,
    }
  })
}

export async function updateUserReadApiKeyOrigins(
  uid: string,
  allowedOrigins: string[],
): Promise<UserReadApiKey> {
  const current = await getOrCreateUserReadApiKey(uid)
  const keyHash = hashApiKey(current.rawKey)
  const db = getDb()
  const uRef = userDoc(uid)
  const indexRef = db.collection('apiKeys').doc(keyHash)

  await db.runTransaction(async (tx) => {
    const uSnap = await tx.get(uRef)
    const existing = (uSnap.data() as { readApiKey?: StoredUserReadApiKeyField } | undefined)
      ?.readApiKey
    if (existing) {
      tx.set(
        uRef,
        {
          readApiKey: {
            ...existing,
            allowedOrigins,
          },
        },
        { merge: true },
      )
    }
    tx.set(indexRef, { allowedOrigins }, { merge: true })
  })

  return {
    ...current,
    allowedOrigins,
  }
}

export async function resolveApiKey(
  rawKey: string,
): Promise<{ uid: string; allowedOrigins: string[] } | null> {
  if (!rawKey.startsWith('slk_')) return null
  const keyHash = hashApiKey(rawKey)
  const ref = getDb().collection('apiKeys').doc(keyHash)
  const snap = await ref.get()
  if (!snap.exists) return null

  const data = snap.data() as StoredApiKeyRecord
  void ref.update({ lastUsedAt: new Date().toISOString() }).catch(() => {})

  return {
    uid: data.uid,
    allowedOrigins: data.allowedOrigins ?? [],
  }
}
