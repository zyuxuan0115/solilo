import { OpenAPIHono, createRoute } from '@hono/zod-openapi'
import { requireFirebaseAuth } from '../middleware/auth.js'
import {
  UpdateReadApiKeyRequestSchema,
  UserReadApiKeySchema,
} from '../schemas/apiKey.js'
import { ErrorResponseSchema } from '../schemas/common.js'
import {
  getOrCreateUserReadApiKey,
  updateUserReadApiKeyOrigins,
} from '../services/firestore.js'
import type { AppEnv } from '../types.js'

const getReadApiKeyRoute = createRoute({
  method: 'get',
  path: '/',
  tags: ['Public API Keys'],
  summary: 'Get (or initialize once) your permanent personal read-only API key',
  security: [{ FirebaseBearer: [] }],
  middleware: [requireFirebaseAuth] as const,
  responses: {
    200: {
      description: 'Your fixed read-only API key and allowed origins',
      content: { 'application/json': { schema: UserReadApiKeySchema } },
    },
    401: {
      description: 'Unauthorized',
      content: { 'application/json': { schema: ErrorResponseSchema } },
    },
  },
})

const updateReadApiKeyOriginsRoute = createRoute({
  method: 'patch',
  path: '/',
  tags: ['Public API Keys'],
  summary: 'Update optional allowed CORS origins for your permanent read-only API key',
  security: [{ FirebaseBearer: [] }],
  middleware: [requireFirebaseAuth] as const,
  request: {
    body: {
      required: true,
      content: { 'application/json': { schema: UpdateReadApiKeyRequestSchema } },
    },
  },
  responses: {
    200: {
      description: 'Updated read-only API key settings',
      content: { 'application/json': { schema: UserReadApiKeySchema } },
    },
    400: {
      description: 'Validation error',
      content: { 'application/json': { schema: ErrorResponseSchema } },
    },
    401: {
      description: 'Unauthorized',
      content: { 'application/json': { schema: ErrorResponseSchema } },
    },
  },
})

export const apiKeysRouter = new OpenAPIHono<AppEnv>()
  .openapi(getReadApiKeyRoute, async (c) => {
    const { uid } = c.get('authUser')
    const apiKey = await getOrCreateUserReadApiKey(uid)
    return c.json(apiKey, 200)
  })
  .openapi(updateReadApiKeyOriginsRoute, async (c) => {
    const { uid } = c.get('authUser')
    const { allowedOrigins } = c.req.valid('json')
    const updated = await updateUserReadApiKeyOrigins(uid, allowedOrigins)
    return c.json(updated, 200)
  })
