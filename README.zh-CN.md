# ◌ Solilo

[English](./README.md) | **简体中文**

> 独自一人的时间线，喃喃自语，或顺手吹向联邦宇宙的风里。

**Solilo** 是一个面向个人独白的轻量时间线系统：平时可以安静地把想法与照片记在只属于自己的时间线里，想对外分享时一键同步到多个 **Mastodon** 与 **Misskey** 实例，同时支持通过固定只读密钥把「公开」动态嵌入个人博客或主页。

---

## 核心特性

- **独自一人的时间线**：
  - 单条最多 **500 字**（也支持不写文字纯发图片），支持可选的 **折叠提示（CW）**。
  - 每条记录可设为 **公开**（允许个人网站只读 API 调取）或 **私密**（仅在自己登录的 Web / Android / iOS 客户端可见），支持行内编辑、按可见范围筛选与按日期归档浏览。
- **最多 4 张照片上传（遵循 Mastodon 规则）**：
  - 支持点击选择、`Cmd+V` 粘贴截图或拖拽上传最多 4 张图片（`JPEG` / `PNG` / `WebP` / `GIF`，单张上限 10MB，后端校验文件头 Magic Bytes 拦截伪造格式），可为每张图填写最多 1500 字的无障碍描述 **Alt**。
  - 原图私有保存在 **Firebase Cloud Storage**，通过 HMAC-SHA256 签名的不可变缓存地址（`GET /media/{id}`）安全读取；勾选外部平台时会同步将原图与 Alt 描述上传至 **Mastodon**（`/api/v2/media`）和 **Misskey Drive**（`/api/drive/files/create`）。
- **Mastodon & Misskey 多账号同步 + 宕机单实例重发**：
  - 支持同时绑定任意数量的 Mastodon（OAuth 2.0 动态应用注册）与 Misskey（MiAuth）实例账号，Access Token 使用 **AES-256-GCM** 加密存储。
  - **双平台分体多选下拉框**：直接勾选 **Mastodon** 或 **Misskey** 外框即可一键全选该平台下所有账号；点击右侧箭头可单独勾选部分账号或新增绑定。
  - **异常追踪与单独重发**：过往记录的同步状态同样收纳为 **Mastodon / Misskey** 两个下拉框。若某个实例因服务器宕机或超时未能送达，后端会持久化记录异常状态，下拉框内该实例旁会显示 **「再次发送」**（点击后提示 `正在再次发送给 @xxx…`），直到真正发送成功后才会变为 **「查看 ↗」**。
  - **全平台获赞与收藏次数自动汇总**：自动拉取并汇总每条动态在所有已同步社交网站上的 **获赞总和（`likesCount`：Mastodon `favourites_count` + Misskey `reactions`）** 与 **被收藏总和（`bookmarksCount`：Misskey `clippedCount` 收藏夹数 + 支持公开书签数的实例 `bookmarks_count`）**，支持在卡片上一键点击「更新互动」实时同步，并在公开只读 API 请求数据时自动返回。
- **跨端共享同一账号密码（Web + Android + iOS）**：
  - **Web 端 (`web/`)**：React 19 + Vite 6 + TypeScript，内置「浅色纸张」（暖白底色 + 樱花浅粉按钮）与「深色静夜」两套主题，并提供免配置的本地沙盒预览模式。
  - **Android 端 (`android/`)**：原生 Kotlin + Jetpack Compose 客户端（`cc.kate0115.solilo`），与 Web 共用同一套 **Firebase Authentication** 邮箱密码与后端 API，支持系统免权限选图与 `solilo://oauth-callback` 联邦授权自动跳回。
- **自定义个人资料（用户名与头像）**：
  - 在 Web 或 Android 端的「设置」中可随时修改 **用户名（`displayName`）** 并上传 **自定义头像**（支持 `JPEG` / `PNG` / `WebP` / `GIF`，上限 5MB，后端校验文件头 Magic Bytes）。
  - 头像与用户名会自动展示在时间线顶栏与 `<solilo-timeline>` 网页嵌入组件中，并在调用公开只读 API 时一并返回（顶层 `profile`、单条 `author` 以及独立接口 `GET /public/profile`）。
- **唯一固定只读 API Key 与个人网站嵌入组件**：
  - 每个用户拥有一把**永久固定的只读密钥（`slk_...`）**，打开「设置」即可随时查看、复制并可选配置跨域白名单，无需反复生成新密钥。
  - 构建产物自带零依赖的原生 Shadow DOM 组件 `embed.js`（`<solilo-timeline>`，gzip 仅约 4 KB），两行代码即可嵌入个人网站且不污染宿主样式。

---

## 目录结构与架构

```text
solilo/
├── web/                  # React 19 + Vite 6 前端应用与 <solilo-timeline> 网页嵌入脚本 (embed.js)
│   └── api/              # 自托管 TypeScript + Hono + Zod OpenAPI 3.1 后端服务 (/apps/solilo/api)
├── android/              # 原生 Android 客户端 (Kotlin + Jetpack Compose, cc.kate0115.solilo)
├── ios/                  # 原生 iOS 客户端目录 (SwiftUI)
├── firestore.rules       # Cloud Firestore 安全规则（禁止客户端直连，统一由服务端 Admin SDK 读写）
├── firestore.indexes.json# 公开时间线复合索引配置
├── storage.rules         # Cloud Storage 安全规则（禁止客户端直连读写）
└── firebase.json         # Firebase CLI 配置文件
```

**安全边界**：Web / Android / iOS 客户端仅通过 **Firebase Authentication** 完成身份登录并获取 ID Token，所有数据库读写、图片签名流式输出及联邦宇宙加密 Token 调度均由自托管服务器上的 `web/api`（`firebase-admin`）统一代理；`firestore.rules` 与 `storage.rules` 默认拒绝一切客户端 SDK 直接访问。

---

## 快速开始

### 1. 配置 Firebase 项目

1. 在 Firebase Console 中依次开启：
   - **Authentication** → Sign-in method → 开启 **Email/Password（邮箱/密码）**
   - **Cloud Firestore** → 创建数据库
   - **Storage** → 点击 **Get started** 初始化默认存储桶
2. 在 **Project Settings → Service accounts → Generate new private key** 下载服务账号私钥，保存为 `web/api/service-account.json`（已被 `.gitignore` 忽略）。
3. 在仓库根目录部署安全规则与索引：
   ```bash
   npx -y firebase-tools@latest deploy --only storage,firestore:rules,firestore:indexes
   ```

### 2. 启动后端 API (`web/api`)

```bash
cd web/api
cp .env.example .env
# 在 .env 中填入 TOKEN_ENCRYPTION_KEY（可用 openssl rand -hex 32 生成）并确认 GOOGLE_APPLICATION_CREDENTIALS=./service-account.json
npm install
npm run dev
```

- 健康检查：http://localhost:8787/apps/solilo/api/health
- 在线交互式接口文档（Scalar OpenAPI 3.1）：http://localhost:8787/apps/solilo/api/docs

### 3. 启动 Web 前端与打包嵌入脚本 (`web`)

```bash
cd web
cp .env.example .env
# 在 .env 中填入 Firebase Web 配置 (VITE_FIREBASE_API_KEY / AUTH_DOMAIN / PROJECT_ID / APP_ID)
npm install
npm run dev
```

- 浏览器访问：http://localhost:5173/apps/solilo/ （开发模式下自动将 `/apps/solilo/api/*` 代理至 `localhost:8787`）。
- 未配置 Firebase 前也可直接点击登录页的 **进入本地预览** 体验完整交互。
- 生产构建（同时产出 Web 应用与 `dist/embed.js`）：
  ```bash
  npm run build
  ```

### 4. 构建与运行 Android 客户端 (`android`)

1. 将 Android 包名（`cc.kate0115.solilo`）注册到**同一个** Firebase 项目并拉取配置文件：
   ```bash
   npx -y firebase-tools@latest apps:sdkconfig ANDROID <你的_ANDROID_APP_ID> --project <你的_PROJECT_ID> --out android/app/google-services.json
   ```
2. 使用 **Android Studio** 打开 `android/` 目录运行，或通过命令行编译 Debug APK：
   ```bash
   cd android
   ./gradlew assembleDebug
   ```
3. 直接使用你在 Web 端注册的**同一邮箱与密码**登录即可。在登录页底部或「设置」中可一键切换模拟器本地后端（`http://10.0.2.2:8787/apps/solilo/api`）与线上服务器地址（`https://kate0115.cc/apps/solilo/api`）。

---

## 嵌入个人网站

打开 Solilo 右上角的 **「设置」**，即可直接复制已自动填入你专属固定只读密钥（`slk_...`）的 HTML 代码：

```html
<script type="module" src="https://kate0115.cc/apps/solilo/embed.js"></script>
<solilo-timeline
  api-url="https://kate0115.cc/apps/solilo/api"
  api-key="slk_你的固定只读密钥"
  limit="10"
></solilo-timeline>
```

可选属性与 CSS 变量（默认自动继承宿主网页字体与深浅色模式）：
- 若宿主网页已有作者栏，可添加 `hide-profile` 属性（`<solilo-timeline hide-profile ...>`）隐藏组件顶部的头像与用户名。
- CSS 变量：`--solilo-fg`、`--solilo-muted`、`--solilo-surface`、`--solilo-menu-bg`、`--solilo-border`、`--solilo-accent`、`--solilo-radius`。

---

## 公开时间线与作者资料只读 API（类 Mastodon 调用方式）

你可以使用「设置」里展示的专属固定只读密钥（`slk_...`），在任意脚本、静态博客或前端页面中直接拉取所有设为 **「公开」** 的动态以及你的 **用户名与自定义头像地址**（设为「私密」的动态绝不会被返回）。

- **公开时间线（含作者资料）**：`GET` https://kate0115.cc/apps/solilo/api/public/timeline （本地调试：http://localhost:8787/apps/solilo/api/public/timeline）
- **仅拉取公开作者资料**：`GET` https://kate0115.cc/apps/solilo/api/public/profile （本地调试：http://localhost:8787/apps/solilo/api/public/profile）

### 认证传参方式（任选其一）

1. **Mastodon 风格 Bearer Header**：`Authorization: Bearer slk_你的固定只读密钥`
2. **专用 Header**：`X-Solilo-Key: slk_你的固定只读密钥`
3. **URL Query 参数**：`?key=slk_你的固定只读密钥`

### 分页查询参数

| 参数名 | 类型 | 默认值 | 说明 |
| :--- | :--- | :--- | :--- |
| `limit` | `integer` (`1`–`100`) | `20` | 单页返回的公开动态条数。 |
| `cursor` | `string`（可选） | — | 翻页游标；传入上一页返回的 `nextCursor` 即可获取更早一页（为 `null` 时代表已到底）。 |
| `refreshStats` | `"true"` \| `"false"`（可选） | — | 传入 `refreshStats=true` 可跳过短缓存并立即向所有已同步的 Mastodon / Misskey 实例拉取最新获赞数与收藏数（常规调用也会在距上次同步满 2 分钟时自动刷新）。 |

### 调用示例

**命令行 `curl`：**

```bash
curl "https://kate0115.cc/apps/solilo/api/public/timeline?limit=10" \
  -H "Authorization: Bearer slk_你的固定只读密钥"
```

**前端 / Node.js `fetch`：**

```ts
const res = await fetch(
  'https://kate0115.cc/apps/solilo/api/public/timeline?limit=10',
  {
    headers: {
      Authorization: 'Bearer slk_你的固定只读密钥',
    },
  },
)

const data = await res.json()
console.log(data.profile, data.items, data.nextCursor)
```

> **跨域提示**：如果在 Solilo「设置」中填写了「允许跨域调用的网站白名单」，浏览器端 `fetch` 请求的 `Origin` 需匹配白名单域名；留空则允许任意网站跨域调用（服务端或命令行脚本不受 `Origin` 限制）。

### 返回 JSON 结构（`GET /public/timeline`）

```json
{
  "profile": {
    "displayName": "Kate",
    "avatarUrl": "https://kate0115.cc/apps/solilo/api/media/avt_m8x9a_7c6b5a4d.png?u=...&sig=..."
  },
  "items": [
    {
      "id": "pst_m8x9a_9f1e2d3c4b",
      "author": {
        "displayName": "Kate",
        "avatarUrl": "https://kate0115.cc/apps/solilo/api/media/avt_m8x9a_7c6b5a4d.png?u=...&sig=..."
      },
      "content": "深夜独自写点东西，留在自己的时间线上。",
      "contentWarning": null,
      "media": [
        {
          "id": "med_m8x9a_1f2e3d4c.jpg",
          "url": "https://kate0115.cc/apps/solilo/api/media/med_m8x9a_1f2e3d4c.jpg?u=...&sig=...",
          "mimeType": "image/jpeg",
          "sizeBytes": 245120,
          "alt": "傍晚窗边的云"
        }
      ],
      "syndications": [
        {
          "platform": "mastodon",
          "acct": "@kate@mastodon.social",
          "url": "https://mastodon.social/@kate/11348392019283",
          "likesCount": 6,
          "bookmarksCount": 0
        },
        {
          "platform": "misskey",
          "acct": "@kate@misskey.io",
          "url": "https://misskey.io/notes/9x8w7v6u5t",
          "likesCount": 4,
          "bookmarksCount": 2
        }
      ],
      "likesCount": 10,
      "bookmarksCount": 2,
      "statsUpdatedAt": "2026-12-05T21:15:00.000Z",
      "createdAt": "2026-12-05T21:00:00.000Z",
      "updatedAt": "2026-12-05T21:00:01.000Z"
    }
  ],
  "nextCursor": "2026-12-04T18:30:00.000Z"
}
```

> 使用同一把只读密钥调用 `GET /public/profile` 时，将直接返回 `{ "displayName": "Kate", "avatarUrl": "https://..." }`（未上传自定义头像时 `avatarUrl` 为 `null`）。

---

## 子路径反向代理部署示例（Nginx）

项目前后端默认适配子路径 `/apps/solilo` 部署（例如 `https://kate0115.cc/apps/solilo`）：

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

## 测试与构建校验

```bash
# 后端单元测试与 TypeScript 编译
npm --prefix web/api test && npm --prefix web/api run build

# Web 前端与 embed.js 构建检查
npm --prefix web run build

# Android Debug APK 编译与单元测试
./android/gradlew -p android assembleDebug testDebugUnitTest
```
