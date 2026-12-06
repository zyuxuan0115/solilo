import { OpenAPIHono, createRoute, z } from '@hono/zod-openapi'
import { requirePublicApiKey } from '../middleware/apiKey.js'
import { ErrorResponseSchema, TimelineQuerySchema } from '../schemas/common.js'
import { PublicTimelineResponseSchema, type PublicTimelineResponse } from '../schemas/post.js'
import { PublicAuthorSchema, type PublicAuthor } from '../schemas/profile.js'
import { getUserProfile, listPublicPosts } from '../services/firestore.js'
import type { AppEnv } from '../types.js'
import { publicTimelineCache } from '../utils/cache.js'

const PublicApiKeyQueryOnlySchema = z.object({
  key: z
    .string()
    .optional()
    .openapi({
      param: { name: 'key', in: 'query' },
      example: 'slk_9a8b7c6d5e4f...',
      description:
        'Read-only Solilo API key (can also be sent via Authorization: Bearer slk_... or X-Solilo-Key header).',
    }),
})

const PublicTimelineQuerySchema = TimelineQuerySchema.merge(PublicApiKeyQueryOnlySchema)

const getPublicProfileRoute = createRoute({
  method: 'get',
  path: '/profile',
  tags: ['Public & Website Embed'],
  summary: 'Fetch public author profile (display name & custom avatar URL) via read-only API key',
  security: [{ SoliloApiKey: [] }],
  middleware: [requirePublicApiKey] as const,
  request: {
    query: PublicApiKeyQueryOnlySchema,
  },
  responses: {
    200: {
      description: 'Public author profile',
      content: { 'application/json': { schema: PublicAuthorSchema } },
    },
    401: {
      description: 'Missing or invalid API key',
      content: { 'application/json': { schema: ErrorResponseSchema } },
    },
    403: {
      description: 'Origin not allowed for this API key',
      content: { 'application/json': { schema: ErrorResponseSchema } },
    },
  },
})

const getPublicTimelineRoute = createRoute({
  method: 'get',
  path: '/timeline',
  tags: ['Public & Website Embed'],
  summary:
    'Fetch public timeline updates (including author username & avatar URL) for website embedding or external scripts',
  security: [{ SoliloApiKey: [] }],
  middleware: [requirePublicApiKey] as const,
  request: {
    query: PublicTimelineQuerySchema,
  },
  responses: {
    200: {
      description: 'Cached public timeline entries with author profile',
      content: { 'application/json': { schema: PublicTimelineResponseSchema } },
    },
    401: {
      description: 'Missing or invalid API key',
      content: { 'application/json': { schema: ErrorResponseSchema } },
    },
    403: {
      description: 'Origin not allowed for this API key',
      content: { 'application/json': { schema: ErrorResponseSchema } },
    },
  },
})

export const publicTimelineRouter = new OpenAPIHono<AppEnv>()
  .openapi(getPublicProfileRoute, async (c) => {
    const uid = c.get('apiKeyUid')
    const cacheKey = 'public_profile'
    const cached = publicTimelineCache.get<PublicAuthor>(uid, cacheKey)
    if (cached) {
      c.header('Cache-Control', 'public, max-age=60, stale-while-revalidate=300')
      c.header('X-Solilo-Cache', 'HIT')
      return c.json(cached, 200)
    }

    const full = await getUserProfile(uid)
    const publicProfile: PublicAuthor = {
      displayName: full.displayName,
      avatarUrl: full.avatarUrl,
    }
    publicTimelineCache.set(uid, cacheKey, publicProfile)

    c.header('Cache-Control', 'public, max-age=60, stale-while-revalidate=300')
    c.header('X-Solilo-Cache', 'MISS')
    return c.json(publicProfile, 200)
  })
  .openapi(getPublicTimelineRoute, async (c) => {
    const uid = c.get('apiKeyUid')
    const { limit, cursor, refreshStats } = c.req.valid('query')
    const forceRefresh = refreshStats === 'true' || refreshStats === '1'
    const cacheKey = `limit=${limit}&cursor=${cursor ?? ''}`

    if (!forceRefresh) {
      const cached = publicTimelineCache.get<PublicTimelineResponse>(uid, cacheKey)
      if (cached) {
        c.header('Cache-Control', 'public, max-age=60, stale-while-revalidate=300')
        c.header('X-Solilo-Cache', 'HIT')
        return c.json(cached, 200)
      }
    }

    const fresh = await listPublicPosts(uid, { limit, cursor, refreshStats: forceRefresh })
    publicTimelineCache.set(uid, cacheKey, fresh)

    c.header('Cache-Control', 'public, max-age=60, stale-while-revalidate=300')
    c.header('X-Solilo-Cache', forceRefresh ? 'REFRESHED' : 'MISS')
    return c.json(fresh, 200)
  })
