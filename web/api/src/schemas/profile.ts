import { z } from '@hono/zod-openapi'

export const PublicAuthorSchema = z
  .object({
    displayName: z
      .string()
      .openapi({
        example: 'Kate',
        description: 'User display name / username.',
      }),
    avatarUrl: z
      .string()
      .url()
      .nullable()
      .openapi({
        example:
          'https://kate0115.cc/apps/solilo/api/media/avt_m8x9a_1f2e3d4c.png?u=uid&sig=...',
        description: 'Signed URL of the custom user avatar image, or null if not set.',
      }),
  })
  .openapi('PublicAuthor')

export type PublicAuthor = z.infer<typeof PublicAuthorSchema>

export const UserProfileSchema = PublicAuthorSchema.extend({
  updatedAt: z
    .string()
    .nullable()
    .openapi({ example: '2026-12-05T22:00:00.000Z' }),
}).openapi('UserProfile')

export type UserProfile = z.infer<typeof UserProfileSchema>

export const UpdateProfileRequestSchema = z
  .object({
    displayName: z
      .string()
      .trim()
      .min(1, '用户名不能为空。')
      .max(50, '用户名最多 50 个字符。')
      .openapi({
        example: 'Kate',
        description: 'Customizable display name / username (1-50 chars).',
      }),
  })
  .openapi('UpdateProfileRequest')
