# Solilo Android (`cc.kate0115.solilo`)

与 Solilo Web 端共用同一套 **Firebase Authentication（邮箱 + 密码）** 与 **TypeScript + Hono 后端 (`/apps/solilo/api`)** 的原生 Jetpack Compose 客户端。

## 功能特性

- **共享账号密码与时间线**：绑定同一 Firebase 项目 (`solilo-f8c49`)，用 Web 注册的邮箱与密码直接登录即可同步全部公开/私密记录、联邦宇宙绑定账号与专属固定只读密钥。
- **动态发布与最多 4 张配图**：
  - `0 / 500` 字符计数与可选折叠提示 (`CW`)
  - 调用 Android 系统照片选择器（免存储权限）上传最多 4 张图片并同步 Alt 无障碍描述至 Mastodon / Misskey
  - **Mastodon / Misskey 分体多选下拉框**：点击左侧勾选框一键全选该平台所有账号，点右侧箭头可单独勾选或跳转绑定新账号（通过 `solilo://oauth-callback` 自动跳回 App）
- **过往时间线与断连重发**：
  - 按日期分组筛选（全部 / 公开 / 私密）、点击图片大图灯箱预览、行内编辑与删除
  - 每条动态下方的 **Mastodon / Misskey** 同步下拉框：已送达显示「查看 ↗」，实例宕机未送达显示「再次发送」并实时跟踪重试状态，直至成功后变为「查看 ↗」
- **设置**：直接查看并复制你的唯一固定只读 API Key (`slk_...`)、复制网站嵌入代码、切换「跟随系统 / 浅色纸张（樱花粉按钮）/ 深色静夜」主题，以及一键切换本地模拟器后端 (`http://10.0.2.2:8787/apps/solilo/api`) 或线上正式地址 (`https://kate0115.cc/apps/solilo/api`)。

## 本地构建与运行

1. **Android Studio 打开运行**：直接使用 Android Studio 打开 `android/` 目录，选择任意 API 26+ 模拟器或真机点击 **Run**。
2. **命令行编译 APK**：
   ```bash
   ./gradlew assembleDebug
   ```
   生成的安装包位于 `app/build/outputs/apk/debug/app-debug.apk`。
