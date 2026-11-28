# ◌ Solilo

**English** | [简体中文](./README.zh-CN.md)

> A quiet solo timeline for personal monologues — keep thoughts to yourself, selectively cross-post to Mastodon & Misskey, and embed public notes on your personal website.

---

## Highlights

- **Solo-First Monologue Stream**: Write up to **500 characters** per update (or post photos without text), add optional **Content Warnings (`CW`)**, and mark each entry as **Public** or **Private** (`private` entries stay strictly inside your signed-in Web / Android / iOS clients and never appear on public embeds).
- **Up to 4 Photos per Post (Mastodon Rule)**:
  - Upload up to 4 images (`JPEG`, `PNG`, `WebP`, `GIF`, up to 10 MB each, validated via server-side magic bytes) with optional **Alt text** (up to 1,500 chars) via file picker, clipboard paste, or drag-and-drop.
  - Stored privately in **Firebase Cloud Storage** and served via HMAC-SHA256 signed immutable URLs (`GET /media/{id}`), while simultaneously uploading original media + Alt descriptions to selected **Mastodon** (`/api/v2/media`) and **Misskey** (`/api/drive/files/create`) accounts.
- **Multi-Account Mastodon & Misskey Cross-Posting + Per-Instance Retry**:
  - Connect any number of Mastodon (dynamic OAuth 2.0 app registration) and Misskey (MiAuth) instances; OAuth/MiAuth tokens are encrypted at rest with **AES-256-GCM**.
  - **Split Platform Dropdowns**: Check the **Mastodon** or **Misskey** box directly to select *all* connected accounts on that platform, or expand the dropdown to toggle individual accounts.
  - **Fault-Tolerant Retry Tracking**: If a remote Fediverse server is down or times out, Solilo records the per-instance failure receipt and displays a **Retry (`再次发送`)** button next to that instance until delivery succeeds (`查看 ↗`).
- **Shared Account Across Web & Native Mobile**:
  - **Web (`web/`)**: React 19 + Vite 6 + TypeScript (`Warm Paper` light theme with sakura-pink primary buttons & `Quiet Night` dark theme, plus an offline Local Sandbox preview mode).
  - **Android (`android/`)**: Native Kotlin + Jetpack Compose app (`cc.kate0115.solilo`) sharing the exact same **Firebase Authentication** Email/Password account, timeline, Fediverse bindings (`solilo://oauth-callback` deep-link return), and visual palette.
- **Permanent Read-Only API Key & Website Embed Widget**:
  - Every user automatically gets **one fixed read-only key (`slk_...`)** visible anytime in **Settings**, with optional CORS origin allowlisting.
  - Drop the zero-dependency `<solilo-timeline>` Shadow DOM Web Component (`embed.js`, ~4 KB gzipped) into any blog or static site without CSS collisions.

---

## Architecture & Repository Layout

```text
solilo/
├── web/                  # React 19 + Vite 6 Web App & <solilo-timeline> Web Component (embed.js)
│   └── api/              # Self-hosted TypeScript + Hono + Zod OpenAPI 3.1 Backend (/apps/solilo/api)
├── android/              # Native Android Client (Kotlin + Jetpack Compose, cc.kate0115.solilo)
├── ios/                  # Native iOS Client directory (SwiftUI)
├── firestore.rules       # Cloud Firestore rules (denies direct client SDK access; mediated by Admin SDK)
├── firestore.indexes.json# Composite index for public timeline queries
├── storage.rules         # Cloud Storage rules (denies direct client SDK access)
└── firebase.json         # Firebase CLI configuration
```

**Security Model**: Web, Android, and iOS clients authenticate with **Firebase Authentication** and send Bearer ID Tokens to the self-hosted `web/api` Hono server. Direct client-SDK reads/writes to Cloud Firestore and Cloud Storage are unconditionally denied (`allow read, write: if false;`); all database, media signing, and encrypted Fediverse token operations are mediated by `firebase-admin` on your server.

---

## Quick Start

### 1. Firebase Project Setup

1. In the Firebase Console, enable:
   - **Authentication** → Sign-in method → **Email/Password**
   - **Cloud Firestore** → Create database
   - **Storage** → Get started (initializes default bucket)
2. Generate a Service Account key (**Project Settings → Service accounts → Generate new private key**) and save it as `web/api/service-account.json` (gitignored).
3. Deploy Firestore & Storage security rules and composite indexes from the repo root:
   ```bash
   npx -y firebase-tools@latest deploy --only storage,firestore:rules,firestore:indexes
   ```

### 2. Backend API (`web/api`)

```bash
cd web/api
cp .env.example .env
# Set TOKEN_ENCRYPTION_KEY=$(openssl rand -hex 32) and GOOGLE_APPLICATION_CREDENTIALS=./service-account.json in .env
npm install
npm run dev
```

- Health check: http://localhost:8787/apps/solilo/api/health
- Interactive Scalar OpenAPI 3.1 docs: http://localhost:8787/apps/solilo/api/docs

### 3. Web App & Embed Script (`web`)

```bash
cd web
cp .env.example .env
# Fill in VITE_FIREBASE_API_KEY, VITE_FIREBASE_AUTH_DOMAIN, VITE_FIREBASE_PROJECT_ID, VITE_FIREBASE_APP_ID
npm install
npm run dev
```

- Open http://localhost:5173/apps/solilo/ (Vite proxies `/apps/solilo/api/*` to `http://localhost:8787`).
- You can also click **进入本地预览 (Local Sandbox)** before configuring Firebase to try out all UI features locally.
- Production build (`dist/` + `dist/embed.js`):
  ```bash
  npm run build
  ```

### 4. Android App (`android`)

1. Register the Android package (`cc.kate0115.solilo`) in the **same** Firebase project and fetch `app/google-services.json`:
   ```bash
   npx -y firebase-tools@latest apps:sdkconfig ANDROID <YOUR_ANDROID_APP_ID> --project <YOUR_PROJECT_ID> --out android/app/google-services.json
   ```
2. Open `android/` in **Android Studio** and run on an API 26+ emulator or device, or build the APK from the CLI:
   ```bash
   cd android
   ./gradlew assembleDebug
   ```
3. Sign in with the **same Email & Password** as the Web app. In **Settings**, you can switch between the Android Emulator local backend (`http://10.0.2.2:8787/apps/solilo/api`) and your production server (`https://kate0115.cc/apps/solilo/api`).

---

## Embedding on Your Personal Website

Open **Settings (`设置`)** in Solilo to view your permanent read-only API key (`slk_...`) and copy the pre-filled snippet:

```html
<script type="module" src="https://kate0115.cc/apps/solilo/embed.js"></script>
<solilo-timeline
  api-url="https://kate0115.cc/apps/solilo/api"
  api-key="slk_your_permanent_readonly_key"
  limit="10"
></solilo-timeline>
```

Or pull JSON directly over HTTP:

```bash
curl "https://kate0115.cc/apps/solilo/api/public/timeline?limit=10" \
  -H "X-Solilo-Key: slk_your_permanent_readonly_key"
```

Optional CSS custom properties on `solilo-timeline`:
`--solilo-fg`, `--solilo-muted`, `--solilo-surface`, `--solilo-menu-bg`, `--solilo-border`, `--solilo-accent`, `--solilo-radius`.

---

## Subpath Reverse Proxy Example (Nginx)

Solilo is pre-configured for subpath hosting under `/apps/solilo`:

```nginx
location /apps/solilo/api/ {
    proxy_pass http://127.0.0.1:8787/apps/solilo/api/;
    proxy_http_version 1.1;
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
    client_max_body_size 15m;
}

location /apps/solilo/ {
    alias /var/www/solilo/web/dist/;
    try_files $uri $uri/ /apps/solilo/index.html;
}
```

---

## Verification & Tests

```bash
# Backend OpenAPI, auth, crypto & magic-byte unit tests + TypeScript build
npm --prefix web/api test && npm --prefix web/api run build

# Web TypeScript check + Vite app & embed.js production bundle
npm --prefix web run build

# Android Debug APK + JUnit unit tests
./android/gradlew -p android assembleDebug testDebugUnitTest
```
