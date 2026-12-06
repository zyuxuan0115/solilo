import type { ConnectedAccount } from '../../schemas/account.js'
import type { DeliveryReceipt, FediverseVisibility } from '../../schemas/post.js'
import { normalizeInstanceOrigin } from '../../utils/url.js'
import { fetchMastodonStatusStats, publishToMastodon } from './mastodon.js'
import { fetchMisskeyNoteStats, publishToMisskey } from './misskey.js'
import type { OutboundMediaFile } from './types.js'

function formatDeliveryError(err: unknown): string {
  if (err instanceof Error) {
    if (err.name === 'TimeoutError' || err.name === 'AbortError') {
      return '实例响应超时，服务器可能暂时不可用'
    }
    if (/fetch failed|ECONNREFUSED|ENOTFOUND|EHOSTUNREACH|ECONNRESET/i.test(err.message)) {
      return '无法连接到实例服务器'
    }
    return err.message
  }
  return 'Unknown delivery error'
}

export function sumDeliveryEngagement(deliveries: DeliveryReceipt[]): {
  likesCount: number
  bookmarksCount: number
  statsUpdatedAt: string | null
} {
  let likesCount = 0
  let bookmarksCount = 0
  let latestUpdatedAt: string | null = null

  for (const d of deliveries) {
    if (d.status !== 'published') continue
    likesCount += typeof d.likesCount === 'number' && d.likesCount > 0 ? Math.trunc(d.likesCount) : 0
    bookmarksCount +=
      typeof d.bookmarksCount === 'number' && d.bookmarksCount > 0 ? Math.trunc(d.bookmarksCount) : 0
    if (d.statsUpdatedAt && (!latestUpdatedAt || d.statsUpdatedAt > latestUpdatedAt)) {
      latestUpdatedAt = d.statsUpdatedAt
    }
  }

  return { likesCount, bookmarksCount, statsUpdatedAt: latestUpdatedAt }
}

function resolveSafeDeliveryOrigin(
  receipt: DeliveryReceipt,
  account?: { instanceOrigin: string; accessToken: string },
): string | null {
  if (account?.instanceOrigin) return account.instanceOrigin
  if (!receipt.remoteUrl) return null
  try {
    return normalizeInstanceOrigin(new URL(receipt.remoteUrl).origin).origin
  } catch {
    return null
  }
}

export async function refreshDeliveriesEngagement(params: {
  deliveries: DeliveryReceipt[]
  accountMap: ReadonlyMap<string, { instanceOrigin: string; accessToken: string }>
}): Promise<{
  deliveries: DeliveryReceipt[]
  likesCount: number
  bookmarksCount: number
  statsUpdatedAt: string | null
  refreshedAny: boolean
}> {
  const nowIso = new Date().toISOString()
  let refreshedAny = false

  const nextDeliveries = await Promise.all(
    params.deliveries.map(async (receipt): Promise<DeliveryReceipt> => {
      if (receipt.status !== 'published' || !receipt.remotePostId) {
        return {
          ...receipt,
          likesCount: receipt.likesCount ?? 0,
          bookmarksCount: receipt.bookmarksCount ?? 0,
          statsUpdatedAt: receipt.statsUpdatedAt ?? null,
        }
      }

      const account = params.accountMap.get(receipt.accountId)
      const instanceOrigin = resolveSafeDeliveryOrigin(receipt, account)
      if (!instanceOrigin) {
        return {
          ...receipt,
          likesCount: receipt.likesCount ?? 0,
          bookmarksCount: receipt.bookmarksCount ?? 0,
          statsUpdatedAt: receipt.statsUpdatedAt ?? null,
        }
      }

      try {
        const stats =
          receipt.platform === 'mastodon'
            ? await fetchMastodonStatusStats({
                instanceOrigin,
                remotePostId: receipt.remotePostId,
                accessToken: account?.accessToken ?? null,
              })
            : await fetchMisskeyNoteStats({
                instanceOrigin,
                remotePostId: receipt.remotePostId,
                accessToken: account?.accessToken ?? null,
              })

        refreshedAny = true
        return {
          ...receipt,
          likesCount: stats.likesCount,
          bookmarksCount: stats.bookmarksCount,
          statsUpdatedAt: nowIso,
        }
      } catch {
        // Keep previously cached counts if an instance is temporarily unreachable
        return {
          ...receipt,
          likesCount: receipt.likesCount ?? 0,
          bookmarksCount: receipt.bookmarksCount ?? 0,
          statsUpdatedAt: receipt.statsUpdatedAt ?? null,
        }
      }
    }),
  )

  const totals = sumDeliveryEngagement(nextDeliveries)
  return {
    deliveries: nextDeliveries,
    likesCount: totals.likesCount,
    bookmarksCount: totals.bookmarksCount,
    statsUpdatedAt: refreshedAny ? nowIso : totals.statsUpdatedAt,
    refreshedAny,
  }
}

export async function dispatchPostToAccounts(params: {
  postId: string
  content: string
  contentWarning: string | null
  fediverseVisibility: FediverseVisibility
  mediaFiles: OutboundMediaFile[]
  accounts: Array<ConnectedAccount & { accessToken: string }>
}): Promise<DeliveryReceipt[]> {
  const outcomes = await Promise.allSettled(
    params.accounts.map(async (account): Promise<DeliveryReceipt> => {
      const publishInput = {
        instanceOrigin: account.instanceOrigin,
        accessToken: account.accessToken,
        content: params.content,
        contentWarning: params.contentWarning,
        visibility: params.fediverseVisibility,
        mediaFiles: params.mediaFiles,
        idempotencyKey: `${params.postId}:${account.id}`,
      }

      try {
        const result =
          account.platform === 'mastodon'
            ? await publishToMastodon(publishInput)
            : await publishToMisskey(publishInput)

        const now = new Date().toISOString()
        return {
          accountId: account.id,
          platform: account.platform,
          acct: account.acct,
          status: 'published',
          remotePostId: result.remotePostId,
          remoteUrl: result.remoteUrl,
          likesCount: 0,
          bookmarksCount: 0,
          statsUpdatedAt: now,
          error: null,
          deliveredAt: now,
        }
      } catch (err) {
        return {
          accountId: account.id,
          platform: account.platform,
          acct: account.acct,
          status: 'failed',
          remotePostId: null,
          remoteUrl: null,
          likesCount: 0,
          bookmarksCount: 0,
          statsUpdatedAt: null,
          error: formatDeliveryError(err),
          deliveredAt: null,
        }
      }
    }),
  )

  return outcomes.map((outcome, index) => {
    if (outcome.status === 'fulfilled') {
      return outcome.value
    }
    const fallbackAccount = params.accounts[index]!
    return {
      accountId: fallbackAccount.id,
      platform: fallbackAccount.platform,
      acct: fallbackAccount.acct,
      status: 'failed',
      remotePostId: null,
      remoteUrl: null,
      likesCount: 0,
      bookmarksCount: 0,
      statsUpdatedAt: null,
      error: outcome.reason instanceof Error ? outcome.reason.message : 'Unexpected failure',
      deliveredAt: null,
    }
  })
}
