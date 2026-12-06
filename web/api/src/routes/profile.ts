import { OpenAPIHono, createRoute, z } from '@hono/zod-openapi'
import { requireFirebaseAuth } from '../middleware/auth.js'
import { ErrorResponseSchema } from '../schemas/common.js'
import { UpdateProfileRequestSchema, UserProfileSchema } from '../schemas/profile.js'
import {
  deleteUserAvatar,
  getUserProfile,
  updateUserDisplayName,
  uploadUserAvatar,
} from '../services/firestore.js'
import type { AppEnv } from '../types.js'
import { publicTimelineCache } from '../utils/cache.js'
import { detectImageType } from '../utils/image.js'

const MAX_AVATAR_BYTES = 5 * 1024 * 1024

const UploadAvatarSchema = z.object({
  file: z.any().openapi({
    type: 'string',
    format: 'binary',
    description: 'Custom avatar image (JPEG, PNG, WebP, or GIF, up to 5 MB).',
  }),
})

const getProfileRoute = createRoute({
  method: 'get',
  path: '/',
  tags: ['Profile'],
  summary: 'Get your Solilo user profile (display name & custom avatar URL)',
  security: [{ FirebaseBearer: [] }],
  middleware: [requireFirebaseAuth] as const,
  responses: {
    200: {
      description: 'Current user profile',
      content: { 'application/json': { schema: UserProfileSchema } },
    },
    401: {
      description: 'Unauthorized',
      content: { 'application/json': { schema: ErrorResponseSchema } },
    },
  },
})

const updateProfileRoute = createRoute({
  method: 'patch',
  path: '/',
  tags: ['Profile'],
  summary: 'Update your Solilo display name / username',
  security: [{ FirebaseBearer: [] }],
  middleware: [requireFirebaseAuth] as const,
  request: {
    body: {
      required: true,
      content: { 'application/json': { schema: UpdateProfileRequestSchema } },
    },
  },
  responses: {
    200: {
      description: 'Updated user profile',
      content: { 'application/json': { schema: UserProfileSchema } },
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

const uploadAvatarRoute = createRoute({
  method: 'post',
  path: '/avatar',
  tags: ['Profile'],
  summary: 'Upload or replace your custom avatar image',
  security: [{ FirebaseBearer: [] }],
  middleware: [requireFirebaseAuth] as const,
  request: {
    body: {
      required: true,
      content: {
        'multipart/form-data': {
          schema: UploadAvatarSchema,
        },
      },
    },
  },
  responses: {
    200: {
      description: 'Updated user profile with new signed avatar URL',
      content: { 'application/json': { schema: UserProfileSchema } },
    },
    400: {
      description: 'Invalid image format or size exceeded',
      content: { 'application/json': { schema: ErrorResponseSchema } },
    },
    401: {
      description: 'Unauthorized',
      content: { 'application/json': { schema: ErrorResponseSchema } },
    },
  },
})

const deleteAvatarRoute = createRoute({
  method: 'delete',
  path: '/avatar',
  tags: ['Profile'],
  summary: 'Remove your custom avatar image',
  security: [{ FirebaseBearer: [] }],
  middleware: [requireFirebaseAuth] as const,
  responses: {
    200: {
      description: 'Updated user profile with avatar cleared',
      content: { 'application/json': { schema: UserProfileSchema } },
    },
    401: {
      description: 'Unauthorized',
      content: { 'application/json': { schema: ErrorResponseSchema } },
    },
  },
})

export const profileRouter = new OpenAPIHono<AppEnv>()
  .openapi(getProfileRoute, async (c) => {
    const { uid, email } = c.get('authUser')
    const profile = await getUserProfile(uid, email)
    return c.json(profile, 200)
  })
  .openapi(updateProfileRoute, async (c) => {
    const { uid, email } = c.get('authUser')
    const { displayName } = c.req.valid('json')
    const updated = await updateUserDisplayName(uid, displayName, email)
    publicTimelineCache.invalidateUser(uid)
    return c.json(updated, 200)
  })
  .openapi(uploadAvatarRoute, async (c) => {
    const { uid, email } = c.get('authUser')
    const formData = await c.req.formData()
    const fileField = formData.get('file')

    if (!(fileField instanceof File)) {
      return c.json(
        {
          error: {
            code: 'MISSING_FILE',
            message: '请选择要上传的头像图片文件。',
          },
        },
        400,
      )
    }

    if (fileField.size === 0 || fileField.size > MAX_AVATAR_BYTES) {
      return c.json(
        {
          error: {
            code: 'FILE_SIZE_INVALID',
            message: '头像图片大小需在 1B 到 5MB 之间。',
          },
        },
        400,
      )
    }

    const buffer = Buffer.from(await fileField.arrayBuffer())
    const detected = detectImageType(buffer)
    if (!detected) {
      return c.json(
        {
          error: {
            code: 'UNSUPPORTED_IMAGE_FORMAT',
            message: '头像仅支持 JPEG、PNG、WebP 或 GIF 格式。',
          },
        },
        400,
      )
    }

    const updated = await uploadUserAvatar(uid, {
      buffer,
      mimeType: detected.mimeType,
      extension: detected.extension,
      fallbackEmail: email,
    })
    publicTimelineCache.invalidateUser(uid)
    return c.json(updated, 200)
  })
  .openapi(deleteAvatarRoute, async (c) => {
    const { uid, email } = c.get('authUser')
    const updated = await deleteUserAvatar(uid, email)
    publicTimelineCache.invalidateUser(uid)
    return c.json(updated, 200)
  })
