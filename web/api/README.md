# Solilo Backend API (`web/api`)

TypeScript + **Hono** + **Zod OpenAPI 3.1** + **Firebase Admin (Auth, Cloud Firestore & Cloud Storage)** backend for Solilo.

## Features Included

- **Subpath-ready routing**: Defaults to `BASE_PATH=/apps/solilo/api` so it works identically in local development and behind https://kate0115.cc/apps/solilo/api.
- **Interactive OpenAPI 3.1 Docs**:
  - Scalar UI: http://localhost:8787/apps/solilo/api/docs
  - OpenAPI JSON: http://localhost:8787/apps/solilo/api/openapi.json
- **Unified Multi-Platform Endpoints** (Web, Android, iOS):
  - `GET /posts`, `POST /posts` (up to 500 chars + up to 4 photos), `PATCH /posts/{id}`, `DELETE /posts/{id}`
  - `POST /posts/{id}/deliveries/{accountId}/retry`: Single-instance retry when a remote Mastodon/Misskey server was down
  - `POST /posts/{id}/sync-stats`: Live refresh & aggregation of cross-platform `likesCount` and `bookmarksCount` across all connected Mastodon & Misskey instances
  - `GET /profile`, `PATCH /profile`, `POST /profile/avatar`, `DELETE /profile/avatar`: User display name and custom avatar (`<= 5MB`, magic-byte validated)
  - `POST /media` & `GET /media/{id}`: Magic-byte validated image upload to Firebase Cloud Storage & HMAC-signed immutable streaming
- **Dynamic Multi-Instance Fediverse Integration**:
  - **Mastodon**: Per-instance dynamic OAuth 2.0 app registration (`/api/v1/apps`), media upload (`/api/v2/media`), token encryption (`AES-256-GCM`), and status publishing (`/api/v1/statuses`).
  - **Misskey**: Per-instance MiAuth flow, Drive upload (`/api/drive/files/create`), token encryption (`AES-256-GCM`), and note publishing (`/api/notes/create`).
  - Supports both web redirects and mobile deep-link callbacks (`solilo://oauth-callback` when `client: "android"`).
- **Permanent Per-User Read-Only API Key & Public Timeline**:
  - `GET /api-keys` initializes once and returns the user's permanent read-only key (`slk_...`); `PATCH /api-keys` updates optional `allowedOrigins`.
  - `GET /public/timeline` & `GET /public/profile` serve public updates along with the author's `displayName`, `avatarUrl`, and aggregated cross-platform `likesCount` & `bookmarksCount` (auto-syncing stale engagement counts on read, or immediately when `?refreshStats=true` is passed).

## Quick Start

```bash
cd web/api
cp .env.example .env
npm install
npm run dev
```

Open http://localhost:8787/apps/solilo/api/docs to explore and test all endpoints interactively.
