import type {
  PostMedia,
  PublicAuthor,
  PublicPost,
  PublicTimelineResponse,
} from '../types/solilo'

const WIDGET_CSS = `
  @layer base {
    :host {
      display: block;
      container-type: inline-size;
      color-scheme: inherit;

      /* Private shadow aliases reading unseeded public custom properties */
      --_fg: var(--solilo-fg, #22211e);
      --_muted: var(--solilo-muted, #6f6c65);
      --_surface: var(--solilo-surface, transparent);
      --_menu-bg: var(--solilo-menu-bg, #ffffff);
      --_border: var(--solilo-border, rgba(125, 120, 110, 0.22));
      --_accent: var(--solilo-accent, #5b6f5c);
      --_radius: var(--solilo-radius, 12px);
      --_icon-heart: url("data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='none' stroke='black' stroke-width='2.2' stroke-linecap='round' stroke-linejoin='round'><path d='M20.84 4.61a5.5 5.5 0 0 0-7.78 0L12 5.67l-1.06-1.06a5.5 5.5 0 0 0-7.78 7.78l1.06 1.06L12 21.23l7.78-7.78 1.06-1.06a5.5 5.5 0 0 0 0-7.78z'/></svg>");
      --_icon-bookmark: url("data:image/svg+xml;utf8,<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24' fill='none' stroke='black' stroke-width='2.2' stroke-linecap='round' stroke-linejoin='round'><path d='M19 21l-7-5-7 5V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2z'/></svg>");

      color: var(--_fg);
      background: var(--_surface);
      line-height: 1.65;
    }

    @media (prefers-color-scheme: dark) {
      :host {
        --_fg: var(--solilo-fg, #ebe8e1);
        --_muted: var(--solilo-muted, #9b978e);
        --_menu-bg: var(--solilo-menu-bg, #1e1e1b);
        --_border: var(--solilo-border, rgba(210, 205, 195, 0.16));
        --_accent: var(--solilo-accent, #93b094);
      }
    }

    @supports (color: light-dark(white, black)) {
      :host {
        --_fg: var(--solilo-fg, light-dark(#22211e, #ebe8e1));
        --_muted: var(--solilo-muted, light-dark(#6f6c65, #9b978e));
        --_menu-bg: var(--solilo-menu-bg, light-dark(#ffffff, #1e1e1b));
        --_border: var(--solilo-border, light-dark(rgba(125, 120, 110, 0.22), rgba(210, 205, 195, 0.16)));
        --_accent: var(--solilo-accent, light-dark(#5b6f5c, #93b094));
      }
    }

    .status-msg {
      margin: 0;
      padding: 1rem 0;
      font-size: 0.925rem;
      color: var(--_muted);
    }

    .profile-header {
      display: flex;
      align-items: center;
      gap: 0.65rem;
      padding-block-end: 0.75rem;
      margin-block-end: 0.25rem;
      border-block-end: 1px solid var(--_border);
    }

    .profile-header[hidden] {
      display: none;
    }

    .profile-avatar {
      width: 36px;
      height: 36px;
      border-radius: 50%;
      overflow: hidden;
      border: 1px solid var(--_border);
      background: rgba(125, 120, 110, 0.12);
      color: var(--_accent);
      font-weight: 700;
      font-size: 0.9rem;
      display: inline-grid;
      place-items: center;
      flex-shrink: 0;
    }

    .profile-avatar img {
      width: 100%;
      height: 100%;
      object-fit: cover;
      display: block;
    }

    .profile-name {
      font-weight: 600;
      font-size: 0.975rem;
    }

    .list {
      list-style: none;
      margin: 0;
      padding: 0;
      display: flex;
      flex-direction: column;
    }

    .item {
      padding: 1rem 0;
      border-block-end: 1px solid var(--_border);
      display: grid;
      gap: 0.45rem;
    }

    .item:first-child {
      padding-block-start: 0.25rem;
    }

    @container (min-width: 34rem) {
      .item {
        grid-template-columns: 9.5rem minmax(0, 1fr);
        align-items: baseline;
        gap: 1.25rem;
      }
    }

    .meta {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0.5rem;
      font-size: 0.8125rem;
      font-variant-numeric: tabular-nums;
      color: var(--_muted);
    }

    .body {
      min-inline-size: 0;
    }

    .content {
      margin: 0;
      white-space: pre-wrap;
      word-break: break-word;
      font-size: 0.975rem;
    }

    .media-grid {
      display: grid;
      gap: 0.4rem;
      margin-block-start: 0.55rem;
      border-radius: calc(var(--_radius) * 0.85);
      overflow: hidden;
    }

    .content + .media-grid {
      margin-block-start: 0.65rem;
    }

    .media-grid.count-1 {
      grid-template-columns: minmax(0, 1fr);
    }

    .media-grid.count-2,
    .media-grid.count-3,
    .media-grid.count-4 {
      grid-template-columns: repeat(2, minmax(0, 1fr));
    }

    .media-cell {
      position: relative;
      display: block;
      overflow: hidden;
      background: rgba(125, 120, 110, 0.1);
      aspect-ratio: 16 / 10;
    }

    .media-grid.count-1 .media-cell {
      aspect-ratio: auto;
      max-block-size: 22rem;
    }

    .media-grid.count-3 .media-cell:first-child {
      grid-row: span 2;
      aspect-ratio: auto;
      height: 100%;
    }

    .media-img {
      display: block;
      width: 100%;
      height: 100%;
      object-fit: cover;
    }

    .media-grid.count-1 .media-img {
      max-block-size: 22rem;
      object-fit: cover;
    }

    details.cw {
      border: 1px dashed var(--_border);
      border-radius: calc(var(--_radius) * 0.65);
      padding: 0.5rem 0.75rem;
    }

    details.cw > summary {
      cursor: pointer;
      font-size: 0.875rem;
      color: var(--_muted);
      font-weight: 500;
    }

    details.cw[open] > summary {
      margin-block-end: 0.5rem;
    }

    .syndications {
      margin-block-start: 0.55rem;
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 0.45rem;
      font-size: 0.78rem;
    }

    .engagement-pill {
      display: inline-flex;
      align-items: center;
      gap: 0.3rem;
      padding: 0.2rem 0.6rem;
      min-block-size: 32px;
      border-radius: 999px;
      border: 1px solid var(--_border);
      color: var(--_muted);
      font-variant-numeric: tabular-nums;
    }

    .stat-icon {
      display: inline-block;
      width: 0.95em;
      height: 0.95em;
      background-color: currentColor;
      mask: var(--_icon) no-repeat center / contain;
      flex: none;
      pointer-events: none;
      forced-color-adjust: none;
    }

    .stat-icon.heart {
      --_icon: var(--_icon-heart);
      color: var(--_accent);
    }

    .stat-icon.bookmark {
      --_icon: var(--_icon-bookmark);
    }

    .syn-item-meta {
      display: flex;
      flex-direction: column;
      min-inline-size: 0;
    }

    .syn-item-stats {
      font-size: 0.7rem;
      color: var(--_muted);
      font-variant-numeric: tabular-nums;
    }

    details.syn-dropdown {
      position: relative;
    }

    details.syn-dropdown > summary {
      list-style: none;
      display: inline-flex;
      align-items: center;
      gap: 0.35rem;
      padding: 0.2rem 0.65rem;
      min-block-size: 32px;
      border-radius: 999px;
      border: 1px solid var(--_border);
      color: var(--_muted);
      cursor: pointer;
      user-select: none;
    }

    details.syn-dropdown > summary::-webkit-details-marker {
      display: none;
    }

    details.syn-dropdown > summary:hover,
    details.syn-dropdown[open] > summary {
      border-color: var(--_accent);
      color: var(--_fg);
    }

    .syn-dot {
      width: 7px;
      height: 7px;
      border-radius: 50%;
      display: inline-block;
    }

    .syn-dot.mastodon {
      background-color: #6364ff;
    }

    .syn-dot.misskey {
      background-color: #86b300;
    }

    .syn-menu {
      position: absolute;
      inset-block-start: calc(100% + 0.3rem);
      inset-inline-start: 0;
      z-index: 15;
      min-inline-size: 14rem;
      max-inline-size: min(85vw, 18rem);
      padding: 0.3rem;
      border-radius: calc(var(--_radius) * 0.8);
      border: 1px solid var(--_border);
      background: var(--_menu-bg);
      box-shadow: 0 10px 28px rgba(0, 0, 0, 0.18);
      display: flex;
      flex-direction: column;
      gap: 0.15rem;
    }

    .syn-menu a {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 0.5rem;
      padding: 0.38rem 0.55rem;
      border-radius: 6px;
      color: var(--_fg);
      text-decoration: none;
    }

    .syn-menu a:hover,
    .syn-menu a:focus-visible {
      color: var(--_accent);
      background: rgba(125, 120, 110, 0.1);
    }

    .footer {
      margin-block-start: 0.85rem;
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 0.75rem;
    }

    button.action-btn {
      /* Native buttons inside Shadow DOM do not inherit font/color by default */
      font: inherit;
      color: inherit;
      font-size: 0.85rem;
      background: transparent;
      border: 1px solid var(--_border);
      border-radius: 999px;
      padding: 0.45rem 1rem;
      min-block-size: 40px;
      cursor: pointer;
    }

    button.action-btn:hover {
      border-color: var(--_accent);
      color: var(--_accent);
    }

    button.action-btn:focus-visible {
      outline: 2px solid var(--_accent);
      outline-offset: 2px;
    }

    :host(:state(busy)) button.action-btn {
      opacity: 0.6;
      pointer-events: none;
    }
  }
`

const widgetTemplate = document.createElement('template')
widgetTemplate.innerHTML = `
  <div class="root" part="container">
    <header class="profile-header" part="profile" hidden></header>
    <p class="status-msg" hidden></p>
    <ol class="list" part="list"></ol>
    <div class="footer" hidden>
      <button type="button" class="action-btn" part="load-more">加载更多</button>
    </div>
  </div>
`

let sharedSheet: CSSStyleSheet | null = null
if (typeof CSSStyleSheet !== 'undefined' && 'replaceSync' in CSSStyleSheet.prototype) {
  sharedSheet = new CSSStyleSheet()
  sharedSheet.replaceSync(WIDGET_CSS)
}

function formatEmbedTimestamp(iso: string): string {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return iso
  return new Intl.DateTimeFormat(undefined, {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(date)
}

function isSafeHttpUrl(raw: string): boolean {
  try {
    const parsed = new URL(raw)
    return parsed.protocol === 'https:' || parsed.protocol === 'http:'
  } catch {
    return false
  }
}

function isSafeMediaUrl(raw: string): boolean {
  if (isSafeHttpUrl(raw)) return true
  return /^data:image\/(?:jpeg|png|webp|gif);base64,[A-Za-z0-9+/=]+$/.test(raw)
}

function buildMediaGridElement(mediaItems: PostMedia[], insideCollapsedCw: boolean): HTMLDivElement | null {
  const valid = mediaItems.filter((item) => isSafeMediaUrl(item.url)).slice(0, 4)
  if (valid.length === 0) return null

  const grid = document.createElement('div')
  grid.className = `media-grid count-${valid.length}`
  grid.setAttribute('part', 'media-grid')

  for (const media of valid) {
    const img = document.createElement('img')
    img.className = 'media-img'
    img.setAttribute('part', 'media-img')
    img.src = media.url
    img.alt = media.alt ?? ''
    img.loading = 'lazy'
    if (insideCollapsedCw) {
      img.fetchPriority = 'low'
    }

    if (isSafeHttpUrl(media.url)) {
      const link = document.createElement('a')
      link.className = 'media-cell'
      link.href = media.url
      link.target = '_blank'
      link.rel = 'noopener noreferrer'
      if (media.alt) link.title = media.alt
      link.append(img)
      grid.append(link)
    } else {
      const span = document.createElement('span')
      span.className = 'media-cell'
      span.append(img)
      grid.append(span)
    }
  }

  return grid
}

export class SoliloTimelineElement extends HTMLElement {
  static observedAttributes = ['api-url', 'api-key', 'limit', 'hide-profile'] as const

  #internals: ElementInternals | null = null
  #abortController: AbortController | null = null
  #profile: PublicAuthor | null = null
  #previewProfile: PublicAuthor | null = null
  #items: PublicPost[] = []
  #previewItems: PublicPost[] | null = null
  #nextCursor: string | null = null

  #profileEl!: HTMLElement
  #statusEl!: HTMLParagraphElement
  #listEl!: HTMLOListElement
  #footerEl!: HTMLDivElement
  #loadMoreBtn!: HTMLButtonElement

  constructor() {
    super()
    if (typeof this.attachInternals === 'function') {
      this.#internals = this.attachInternals()
    }
    const shadow = this.attachShadow({ mode: 'open' })
    if (sharedSheet && 'adoptedStyleSheets' in shadow) {
      shadow.adoptedStyleSheets = [sharedSheet]
    } else {
      const style = document.createElement('style')
      style.textContent = WIDGET_CSS
      shadow.append(style)
    }
    shadow.append(widgetTemplate.content.cloneNode(true))

    this.#profileEl = shadow.querySelector('.profile-header') as HTMLElement
    this.#statusEl = shadow.querySelector('.status-msg') as HTMLParagraphElement
    this.#listEl = shadow.querySelector('.list') as HTMLOListElement
    this.#footerEl = shadow.querySelector('.footer') as HTMLDivElement
    this.#loadMoreBtn = shadow.querySelector('.action-btn') as HTMLButtonElement

    this.#loadMoreBtn.addEventListener('click', () => {
      if (this.#nextCursor) {
        void this.#fetchPage(this.#nextCursor, true)
      }
    })
  }

  get apiUrl(): string {
    return this.getAttribute('api-url') ?? ''
  }
  set apiUrl(value: string) {
    if (value) this.setAttribute('api-url', value)
    else this.removeAttribute('api-url')
  }

  get apiKey(): string {
    return this.getAttribute('api-key') ?? ''
  }
  set apiKey(value: string) {
    if (value) this.setAttribute('api-key', value)
    else this.removeAttribute('api-key')
  }

  get limit(): number {
    const parsed = Number(this.getAttribute('limit'))
    return Number.isFinite(parsed) && parsed > 0 ? Math.min(Math.trunc(parsed), 100) : 10
  }
  set limit(value: number) {
    this.setAttribute('limit', String(Math.max(1, Math.min(Math.trunc(value) || 10, 100))))
  }

  get previewProfile(): PublicAuthor | null {
    return this.#previewProfile
  }
  set previewProfile(profile: PublicAuthor | null) {
    this.#previewProfile = profile
    if (this.isConnected && this.#previewItems !== null) {
      this.refresh()
    }
  }

  get previewItems(): PublicPost[] | null {
    return this.#previewItems
  }
  set previewItems(items: PublicPost[] | null) {
    this.#previewItems = items
    if (this.isConnected) {
      this.refresh()
    }
  }

  connectedCallback(): void {
    this.refresh()
  }

  disconnectedCallback(): void {
    this.#abortController?.abort()
    this.#abortController = null
  }

  attributeChangedCallback(name: string, oldVal: string | null, newVal: string | null): void {
    if (oldVal === newVal) return
    if (name === 'hide-profile') {
      this.#renderProfileHeader()
      return
    }
    if (this.isConnected && this.#previewItems === null) {
      this.refresh()
    }
  }

  refresh(): void {
    if (this.#previewItems !== null) {
      this.#items = [...this.#previewItems].slice(0, this.limit)
      this.#profile = this.#previewProfile ?? this.#items[0]?.author ?? null
      this.#nextCursor = null
      this.#setCustomState('busy', false)
      this.#setCustomState('error', false)
      this.#setCustomState('empty', this.#items.length === 0)
      this.#render()
      return
    }

    if (!this.apiUrl || !this.apiKey) {
      this.#profile = null
      this.#items = []
      this.#nextCursor = null
      this.#renderProfileHeader()
      this.#showStatus('请配置 api-url 与 api-key 属性以加载时间线。')
      return
    }

    void this.#fetchPage(undefined, false)
  }

  #setCustomState(state: string, active: boolean): void {
    const states = this.#internals?.states
    if (!states) return
    if (active) states.add(state)
    else states.delete(state)
  }

  #showStatus(text: string | null): void {
    if (text) {
      this.#statusEl.textContent = text
      this.#statusEl.hidden = false
    } else {
      this.#statusEl.textContent = ''
      this.#statusEl.hidden = true
    }
  }

  async #fetchPage(cursor: string | undefined, append: boolean): Promise<void> {
    this.#abortController?.abort()
    const controller = new AbortController()
    this.#abortController = controller

    this.#setCustomState('busy', true)
    this.#setCustomState('error', false)
    if (!append && this.#items.length === 0) {
      this.#showStatus('正在载入时间线…')
    }

    try {
      const base = this.apiUrl.replace(/\/+$/, '')
      const url = new URL(`${base}/public/timeline`, window.location.origin)
      url.searchParams.set('limit', String(this.limit))
      if (cursor) url.searchParams.set('cursor', cursor)

      const res = await fetch(url.toString(), {
        headers: {
          Accept: 'application/json',
          'X-Solilo-Key': this.apiKey,
        },
        signal: controller.signal,
      })

      if (!res.ok) {
        throw new Error(`HTTP ${res.status}`)
      }

      const data = (await res.json()) as PublicTimelineResponse
      if (data.profile) {
        this.#profile = data.profile
      } else if (!append && data.items[0]?.author) {
        this.#profile = data.items[0].author
      }
      this.#items = append ? [...this.#items, ...data.items] : data.items
      this.#nextCursor = data.nextCursor
      this.#setCustomState('empty', this.#items.length === 0)
      this.#render()
    } catch (err) {
      if ((err as Error).name === 'AbortError') return
      this.#setCustomState('error', true)
      this.#showStatus('暂时无法加载时间线记录。')
    } finally {
      if (this.#abortController === controller) {
        this.#setCustomState('busy', false)
      }
    }
  }

  #renderProfileHeader(): void {
    this.#profileEl.replaceChildren()
    if (!this.#profile || this.hasAttribute('hide-profile')) {
      this.#profileEl.hidden = true
      return
    }

    const avatarWrap = document.createElement('span')
    avatarWrap.className = 'profile-avatar'
    if (this.#profile.avatarUrl && isSafeMediaUrl(this.#profile.avatarUrl)) {
      const img = document.createElement('img')
      img.src = this.#profile.avatarUrl
      img.alt = this.#profile.displayName
      img.setAttribute('part', 'avatar')
      avatarWrap.append(img)
    } else {
      avatarWrap.textContent = (this.#profile.displayName.trim()[0] ?? '◌').toUpperCase()
    }

    const nameEl = document.createElement('span')
    nameEl.className = 'profile-name'
    nameEl.setAttribute('part', 'author-name')
    nameEl.textContent = this.#profile.displayName

    this.#profileEl.append(avatarWrap, nameEl)
    this.#profileEl.hidden = false
  }

  #render(): void {
    this.#renderProfileHeader()
    this.#listEl.replaceChildren()

    if (this.#items.length === 0) {
      this.#showStatus('还没有公开的喃喃自语。')
      this.#footerEl.hidden = true
      return
    }

    this.#showStatus(null)

    const fragment = document.createDocumentFragment()
    for (const post of this.#items) {
      const li = document.createElement('li')
      li.className = 'item'
      li.setAttribute('part', 'item')

      const meta = document.createElement('div')
      meta.className = 'meta'
      meta.setAttribute('part', 'meta')
      const timeEl = document.createElement('time')
      timeEl.dateTime = post.createdAt
      timeEl.textContent = formatEmbedTimestamp(post.createdAt)
      meta.append(timeEl)

      const body = document.createElement('div')
      body.className = 'body'

      const hasContent = Boolean(post.content && post.content.length > 0)
      const contentP = hasContent ? document.createElement('p') : null
      if (contentP) {
        contentP.className = 'content'
        contentP.setAttribute('part', 'content')
        contentP.textContent = post.content
      }

      const mediaGrid = buildMediaGridElement(post.media ?? [], Boolean(post.contentWarning))

      if (post.contentWarning) {
        const details = document.createElement('details')
        details.className = 'cw'
        const summary = document.createElement('summary')
        summary.textContent = post.contentWarning
        details.append(summary)
        if (contentP) details.append(contentP)
        if (mediaGrid) details.append(mediaGrid)
        body.append(details)
      } else {
        if (contentP) body.append(contentP)
        if (mediaGrid) body.append(mediaGrid)
      }

      const validSyns = (post.syndications ?? []).filter((syn) => isSafeHttpUrl(syn.url))
      const totalLikes = post.likesCount ?? 0
      const totalBookmarks = post.bookmarksCount ?? 0

      if (validSyns.length > 0 || totalLikes > 0 || totalBookmarks > 0) {
        const synWrap = document.createElement('div')
        synWrap.className = 'syndications'

        for (const platform of ['mastodon', 'misskey'] as const) {
          const group = validSyns.filter((syn) => syn.platform === platform)
          if (group.length === 0) continue

          const dropdown = document.createElement('details')
          dropdown.className = 'syn-dropdown'

          const summary = document.createElement('summary')
          const dot = document.createElement('span')
          dot.className = `syn-dot ${platform}`
          dot.setAttribute('aria-hidden', 'true')
          const text = document.createElement('span')
          text.textContent = `${platform === 'mastodon' ? 'Mastodon' : 'Misskey'} (${group.length}) ▾`
          summary.append(dot, text)

          const menu = document.createElement('div')
          menu.className = 'syn-menu'
          for (const syn of group) {
            const link = document.createElement('a')
            link.href = syn.url
            link.target = '_blank'
            link.rel = 'noopener noreferrer'
            const metaCol = document.createElement('span')
            metaCol.className = 'syn-item-meta'
            const acctSpan = document.createElement('span')
            acctSpan.textContent = syn.acct
            const statsSpan = document.createElement('span')
            statsSpan.className = 'syn-item-stats'
            statsSpan.textContent = `获赞 ${syn.likesCount ?? 0} · 收藏 ${syn.bookmarksCount ?? 0}`
            metaCol.append(acctSpan, statsSpan)
            const arrowSpan = document.createElement('span')
            arrowSpan.textContent = '↗'
            link.append(metaCol, arrowSpan)
            link.addEventListener('click', () => {
              dropdown.open = false
            })
            menu.append(link)
          }

          dropdown.append(summary, menu)
          synWrap.append(dropdown)
        }

        const likesPill = document.createElement('span')
        likesPill.className = 'engagement-pill'
        likesPill.setAttribute('part', 'likes-count')
        likesPill.title = '全平台获赞总和'
        likesPill.setAttribute('aria-label', `获赞 ${totalLikes}`)
        const heartIcon = document.createElement('span')
        heartIcon.className = 'stat-icon heart'
        heartIcon.setAttribute('aria-hidden', 'true')
        const likesNum = document.createElement('span')
        likesNum.textContent = String(totalLikes)
        likesPill.append(heartIcon, likesNum)

        const bookmarksPill = document.createElement('span')
        bookmarksPill.className = 'engagement-pill'
        bookmarksPill.setAttribute('part', 'bookmarks-count')
        bookmarksPill.title = '全平台被收藏总和'
        bookmarksPill.setAttribute('aria-label', `收藏 ${totalBookmarks}`)
        const bookmarkIcon = document.createElement('span')
        bookmarkIcon.className = 'stat-icon bookmark'
        bookmarkIcon.setAttribute('aria-hidden', 'true')
        const bookmarksNum = document.createElement('span')
        bookmarksNum.textContent = String(totalBookmarks)
        bookmarksPill.append(bookmarkIcon, bookmarksNum)

        synWrap.append(likesPill, bookmarksPill)
        body.append(synWrap)
      }

      li.append(meta, body)
      fragment.append(li)
    }

    this.#listEl.append(fragment)
    this.#footerEl.hidden = !this.#nextCursor
  }
}

if (typeof customElements !== 'undefined' && !customElements.get('solilo-timeline')) {
  customElements.define('solilo-timeline', SoliloTimelineElement)
}
