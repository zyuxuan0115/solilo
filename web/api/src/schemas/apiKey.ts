import { z } from '@hono/zod-openapi'

export const UserReadApiKeySchema = z
  .object({
    rawKey: z
      .string()
      .openapi({
        example: 'slk_9a8b7c6d5e4f3g2h1i0j9k8l7m6n5o4p',
        description: 'Permanent personal read-only Solilo API key for this user.',
      }),
    allowedOrigins: z
      .array(z.string())
      .openapi({ example: ['https://kate0115.cc'] }),
    createdAt: z.string().openapi({ example: '2026-11-14T21:00:00.000Z' }),
    lastUsedAt: z.string().nullable().openapi({ example: null }),
  })
  .openapi('UserReadApiKey')

export type UserReadApiKey = z.infer<typeof UserReadApiKeySchema>

export const UpdateReadApiKeyRequestSchema = z
  .object({
    allowedOrigins: z
      .array(z.string().url())
      .max(10)
      .default([])
      .openapi({
        example: ['https://kate0115.cc'],
        description:
          'Optional allowed Origin URLs for browser embeds. Empty array allows any origin.',
      }),
  })
  .openapi('UpdateReadApiKeyRequest')
