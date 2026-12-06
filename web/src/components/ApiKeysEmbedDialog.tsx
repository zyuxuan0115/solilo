import { useEffect, useId, useRef, useState, type ChangeEvent, type FormEvent } from 'react'
import type { SoliloTimelineElement } from '../embed/solilo-timeline'
import {
  MAX_AVATAR_BYTES,
  SUPPORTED_IMAGE_MIME_TYPES,
  toPublicPosts,
} from '../lib/api'
import { webEnv } from '../lib/env'
import { type ThemeChoice } from '../lib/theme'
import type { Post, UserProfile, UserReadApiKey } from '../types/solilo'
import { ModalDialog } from './ModalDialog'

declare module 'react' {
  namespace JSX {
    interface IntrinsicElements {
      'solilo-timeline': React.DetailedHTMLProps<
        React.HTMLAttributes<HTMLElement>,
        HTMLElement
      > & {
        'api-url'?: string
        'api-key'?: string
        limit?: string | number
      }
    }
  }
}

// ---------------------------------------------------------------------------
// Declarative Invoker Command (--copy) + Fallback Copy Wiring
// ---------------------------------------------------------------------------

const copyTimers = new WeakMap<HTMLButtonElement, number>()
let lastCopyAnnouncement = ''
let copyListenerRegistered = false

function legacyExecCopy(text: string): boolean {
  const field = Object.assign(document.createElement('textarea'), { value: text })
  field.setAttribute('readonly', '')
  field.style.cssText = 'position:fixed;inset-block-start:0;opacity:0'
  document.body.append(field)
  field.select()
  try {
    return document.execCommand('copy')
  } finally {
    field.remove()
  }
}

function reportCopyResult(button: HTMLButtonElement, ok: boolean) {
  const tip = button.nextElementSibling as HTMLElement | null
  window.clearTimeout(copyTimers.get(button))
  button.removeAttribute('data-copied')
  button.removeAttribute('data-failed')

  let message = ok ? '已复制' : '复制失败'
  if (message === lastCopyAnnouncement) {
    message += '\u00A0'
  }
  lastCopyAnnouncement = message

  if (tip) tip.textContent = ''
  void button.offsetWidth
  button.setAttribute(ok ? 'data-copied' : 'data-failed', '')
  window.requestAnimationFrame(() => {
    if (tip) tip.textContent = message
  })

  copyTimers.set(
    button,
    window.setTimeout(() => {
      button.removeAttribute('data-copied')
      button.removeAttribute('data-failed')
      if (tip) tip.textContent = ''
    }, 2000),
  )
}

async function performCopy(button: HTMLButtonElement, target: HTMLElement) {
  const text = target.matches('input, textarea')
    ? (target as HTMLInputElement | HTMLTextAreaElement).value
    : target.innerText.trim()
  if (!text) return

  try {
    await navigator.clipboard.writeText(text)
    reportCopyResult(button, true)
  } catch {
    if (legacyExecCopy(text)) {
      reportCopyResult(button, true)
    } else {
      reportCopyResult(button, false)
    }
  }
}

function ensureGlobalCopyListener() {
  if (copyListenerRegistered || typeof window === 'undefined') return
  copyListenerRegistered = true

  if ('CommandEvent' in window) {
    document.addEventListener(
      'command',
      (event) => {
        const cmdEvent = event as Event & {
          command?: string
          source?: Element | null
        }
        if (
          cmdEvent.command === '--copy' &&
          cmdEvent.source instanceof HTMLButtonElement &&
          event.target instanceof HTMLElement
        ) {
          void performCopy(cmdEvent.source, event.target)
        }
      },
      true,
    )
  } else {
    document.addEventListener('click', (event) => {
      const btn = (event.target as Element | null)?.closest?.(
        'button[command="--copy"]',
      ) as HTMLButtonElement | null
      if (!btn) return
      const targetId = btn.getAttribute('commandfor')
      const target = targetId ? document.getElementById(targetId) : null
      if (target) {
        void performCopy(btn, target)
      }
    })
  }
}

function CopyActionButton({ targetId, label }: { targetId: string; label: string }) {
  return (
    <span className="copy-wrap">
      <button
        type="button"
        className="btn btn-secondary btn-sm copy-btn"
        {...({ command: '--copy', commandfor: targetId } as Record<string, string>)}
      >
        <span className="copy-icon" aria-hidden="true" />
        <span>{label}</span>
      </button>
      <span className="copy-tip" role="status" />
    </span>
  )
}

// ---------------------------------------------------------------------------
// Settings Dialog (Profile & Avatar, Read-Only Key, Website Embed & Theme)
// ---------------------------------------------------------------------------

interface ApiKeysEmbedDialogProps {
  open: boolean
  posts: Post[]
  profile: UserProfile | null
  readApiKey: UserReadApiKey | null
  themeChoice: ThemeChoice
  onChangeTheme: (choice: ThemeChoice) => void
  onClose: () => void
  onUpdateDisplayName: (displayName: string) => Promise<UserProfile>
  onUploadAvatar: (file: File) => Promise<UserProfile>
  onDeleteAvatar: () => Promise<UserProfile>
  onUpdateOrigins: (allowedOrigins: string[]) => Promise<UserReadApiKey>
}

export function ApiKeysEmbedDialog({
  open,
  posts,
  profile,
  readApiKey,
  themeChoice,
  onChangeTheme,
  onClose,
  onUpdateDisplayName,
  onUploadAvatar,
  onDeleteAvatar,
  onUpdateOrigins,
}: ApiKeysEmbedDialogProps) {
  const [nameDraft, setNameDraft] = useState('')
  const [savingName, setSavingName] = useState(false)
  const [nameSaved, setNameSaved] = useState(false)
  const [uploadingAvatar, setUploadingAvatar] = useState(false)
  const [removingAvatar, setRemovingAvatar] = useState(false)
  const [profileError, setProfileError] = useState<string | null>(null)

  const [originsText, setOriginsText] = useState('')
  const [savingOrigins, setSavingOrigins] = useState(false)
  const [savedNotice, setSavedNotice] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const previewRef = useRef<HTMLElement | null>(null)
  const avatarInputRef = useRef<HTMLInputElement>(null)

  const displayNameInputId = useId()
  const rawKeyCodeId = useId()
  const embedCodeId = useId()
  const curlCodeId = useId()
  const originsInputId = useId()
  const originsHintId = useId()
  const themeSysId = useId()
  const themeLightId = useId()
  const themeDarkId = useId()

  useEffect(() => {
    ensureGlobalCopyListener()
  }, [])

  useEffect(() => {
    if (profile) {
      setNameDraft(profile.displayName)
    }
  }, [profile, open])

  useEffect(() => {
    if (readApiKey) {
      setOriginsText(readApiKey.allowedOrigins.join(', '))
    }
  }, [readApiKey, open])

  useEffect(() => {
    const el = previewRef.current as SoliloTimelineElement | null
    if (!el) return
    const author = profile
      ? { displayName: profile.displayName, avatarUrl: profile.avatarUrl }
      : undefined
    el.previewProfile = author ?? null
    el.previewItems = toPublicPosts(posts, author)
  }, [posts, profile, open])

  async function handleSaveDisplayName(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const trimmed = nameDraft.trim()
    if (!trimmed) {
      setProfileError('用户名不能为空。')
      return
    }
    setProfileError(null)
    setNameSaved(false)
    setSavingName(true)
    try {
      await onUpdateDisplayName(trimmed)
      setNameSaved(true)
      window.setTimeout(() => setNameSaved(false), 2500)
    } catch (err) {
      setProfileError(err instanceof Error ? err.message : '保存用户名失败。')
    } finally {
      setSavingName(false)
    }
  }

  async function handleAvatarFileChange(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0]
    event.target.value = ''
    if (!file) return

    if (!SUPPORTED_IMAGE_MIME_TYPES.has(file.type)) {
      setProfileError('头像仅支持 JPEG、PNG、WebP 或 GIF 格式。')
      return
    }
    if (file.size === 0 || file.size > MAX_AVATAR_BYTES) {
      setProfileError('头像图片大小不能超过 5MB。')
      return
    }

    setProfileError(null)
    setUploadingAvatar(true)
    try {
      await onUploadAvatar(file)
    } catch (err) {
      setProfileError(err instanceof Error ? err.message : '上传头像失败。')
    } finally {
      setUploadingAvatar(false)
    }
  }

  async function handleRemoveAvatar() {
    setProfileError(null)
    setRemovingAvatar(true)
    try {
      await onDeleteAvatar()
    } catch (err) {
      setProfileError(err instanceof Error ? err.message : '移除头像失败。')
    } finally {
      setRemovingAvatar(false)
    }
  }

  async function handleSaveOrigins(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setError(null)
    setSavedNotice(false)
    setSavingOrigins(true)
    try {
      const origins = originsText
        .split(/[,\n]/)
        .map((s) => s.trim())
        .filter(Boolean)
      await onUpdateOrigins(origins)
      setSavedNotice(true)
      window.setTimeout(() => setSavedNotice(false), 2500)
    } catch (err) {
      setError(err instanceof Error ? err.message : '保存域名设置失败。')
    } finally {
      setSavingOrigins(false)
    }
  }

  const displayKey = readApiKey?.rawKey ?? '正在读取你的专属只读密钥…'
  const publicBase = `${webEnv.publicOrigin}/apps/solilo`
  const embedSnippet = `<script type="module" src="${publicBase}/embed.js"></script>
<solilo-timeline
  api-url="${publicBase}/api"
  api-key="${displayKey}"
  limit="10"
></solilo-timeline>`

  const restSnippet = `curl "${publicBase}/api/public/timeline?limit=10" \\
  -H "Authorization: Bearer ${displayKey}"`

  const avatarInitial = (profile?.displayName?.trim()?.[0] ?? '◌').toUpperCase()

  return (
    <ModalDialog
      open={open}
      onClose={onClose}
      title="设置"
      subtitle="管理个人用户名与自定义头像、固定只读密钥、网站嵌入代码及界面主题。"
      maxWidth="44rem"
    >
      <section className="dialog-section">
        <h3 className="section-heading">1. 个人资料（用户名与自定义头像）</h3>
        <p className="field-hint">
          你的用户名与头像会在顶部栏、公开时间线只读 API（<code>profile</code> / <code>author</code>）及网页嵌入组件中同步返回。
        </p>

        <div className="profile-avatar-editor">
          <div className="avatar-circle large" aria-hidden="true">
            {profile?.avatarUrl ? (
              <img src={profile.avatarUrl} alt="" className="avatar-img" />
            ) : (
              <span>{avatarInitial}</span>
            )}
          </div>

          <div className="profile-avatar-actions">
            <input
              ref={avatarInputRef}
              type="file"
              accept="image/jpeg,image/png,image/webp,image/gif"
              className="visually-hidden"
              disabled={uploadingAvatar || removingAvatar}
              onChange={(e) => void handleAvatarFileChange(e)}
            />
            <div className="profile-avatar-btn-row">
              <button
                type="button"
                className="btn btn-primary btn-sm"
                disabled={uploadingAvatar || removingAvatar}
                onClick={() => avatarInputRef.current?.click()}
              >
                {uploadingAvatar ? '上传中…' : '上传自定义头像'}
              </button>
              {profile?.avatarUrl ? (
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  disabled={uploadingAvatar || removingAvatar}
                  onClick={() => void handleRemoveAvatar()}
                >
                  {removingAvatar ? '移除中…' : '移除头像'}
                </button>
              ) : null}
            </div>
            <span className="field-hint">支持 JPEG、PNG、WebP 或 GIF，最大 5MB。</span>
          </div>
        </div>

        <form method="post" onSubmit={handleSaveDisplayName} className="origins-config-form">
          <div className="field-group compact">
            <label htmlFor={displayNameInputId}>用户名 / 显示昵称</label>
            <div className="origins-inline-row">
              <input
                id={displayNameInputId}
                name="displayName"
                type="text"
                required
                maxLength={50}
                value={nameDraft}
                onChange={(e) => {
                  setNameDraft(e.target.value)
                  if (nameSaved) setNameSaved(false)
                }}
                placeholder="例如：Kate"
              />
              <button
                type="submit"
                className="btn btn-secondary btn-sm origins-save-btn"
                disabled={savingName || !profile}
              >
                {savingName ? '保存中…' : nameSaved ? '已保存 ✓' : '保存'}
              </button>
            </div>
          </div>
          {profileError ? <p className="error-text">{profileError}</p> : null}
        </form>
      </section>

      <section className="dialog-section">
        <h3 className="section-heading">2. 你的固定只读 API Key</h3>
        <p className="field-hint">
          每个账号拥有唯一固定的只读密钥，调用公开 API 时会一并返回上面的用户名、头像地址与「公开」动态。
        </p>

        <div className="fresh-key-box">
          <div className="fresh-key-header">
            <strong>专属只读密钥：</strong>
            <CopyActionButton targetId={rawKeyCodeId} label="复制密钥" />
          </div>
          <code id={rawKeyCodeId} className="fresh-key-code">
            {displayKey}
          </code>
        </div>

        <form method="post" onSubmit={handleSaveOrigins} className="origins-config-form">
          <div className="field-group compact">
            <label htmlFor={originsInputId}>允许跨域调用的网站白名单（可选）</label>
            <div className="origins-inline-row">
              <input
                id={originsInputId}
                name="allowedOrigins"
                type="text"
                autoCorrect="off"
                autoCapitalize="none"
                spellCheck={false}
                aria-describedby={originsHintId}
                value={originsText}
                onChange={(e) => {
                  setOriginsText(e.target.value)
                  if (savedNotice) setSavedNotice(false)
                }}
                placeholder="例如 https://kate0115.cc（留空则允许任意来源调用）"
              />
              <button
                type="submit"
                className="btn btn-secondary btn-sm origins-save-btn"
                disabled={savingOrigins || !readApiKey}
              >
                {savingOrigins ? '保存中…' : savedNotice ? '已保存 ✓' : '保存'}
              </button>
            </div>
            <span id={originsHintId} className="field-hint">
              多个域名用逗号分隔；留空时不限制调用来源。
            </span>
          </div>
          {error ? <p className="error-text">{error}</p> : null}
        </form>
      </section>

      <section className="dialog-section">
        <div className="snippet-header">
          <h3 className="section-heading">3. 嵌入个人网站（已自动填入你的密钥）</h3>
          <CopyActionButton targetId={embedCodeId} label="复制 HTML 代码" />
        </div>
        <p className="field-hint">
          原生 Shadow DOM 封装，不会污染你博客的现有 CSS，同时自动继承字体与深浅色变量：
        </p>
        <pre className="code-block">
          <code id={embedCodeId}>{embedSnippet}</code>
        </pre>

        <div className="snippet-header">
          <span className="field-hint">或者像 Mastodon 一样通过 Bearer Key 拉取 JSON：</span>
          <CopyActionButton targetId={curlCodeId} label="复制 curl 示例" />
        </div>
        <pre className="code-block compact">
          <code id={curlCodeId}>{restSnippet}</code>
        </pre>
      </section>

      <section className="dialog-section">
        <h3 className="section-heading">4. 嵌入组件实时预览（仅展示「公开」状态记录）</h3>
        <div className="widget-preview-frame">
          <solilo-timeline ref={previewRef} limit="5" />
        </div>
      </section>

      <section className="dialog-section">
        <h3 className="section-heading">5. 界面主题偏好</h3>
        <fieldset className="inline-fieldset">
          <legend className="visually-hidden">选择界面浅色或深色模式</legend>
          <div className="radio-pill-group">
            <span className="radio-pill">
              <input
                type="radio"
                id={themeSysId}
                name="solilo-theme"
                value="system"
                checked={themeChoice === 'system'}
                onChange={() => onChangeTheme('system')}
              />
              <label htmlFor={themeSysId}>跟随系统</label>
            </span>
            <span className="radio-pill">
              <input
                type="radio"
                id={themeLightId}
                name="solilo-theme"
                value="light"
                checked={themeChoice === 'light'}
                onChange={() => onChangeTheme('light')}
              />
              <label htmlFor={themeLightId}>浅色纸张</label>
            </span>
            <span className="radio-pill">
              <input
                type="radio"
                id={themeDarkId}
                name="solilo-theme"
                value="dark"
                checked={themeChoice === 'dark'}
                onChange={() => onChangeTheme('dark')}
              />
              <label htmlFor={themeDarkId}>深色静夜</label>
            </span>
          </div>
        </fieldset>
      </section>
    </ModalDialog>
  )
}
