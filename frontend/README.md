# Doc-u-lab web UI

Vue 3 + Vite + TypeScript. Sign in, list and create documents, edit together in real time
(CodeMirror bound to Yjs, with everyone's cursors), share, publish and restore versions, and
comment.

```sh
npm ci
npm run dev          # http://127.0.0.1:5173 (loopback only)
npm test             # Vitest unit tests
npm run typecheck
npm run build        # dist/
npm run e2e          # two browsers co-editing against the running stack (see below)
npm run e2e:offline  # offline editing and comments (see below)
npm run e2e:audit    # the admin audit page (see below)
npm run e2e:search   # the search bar and results (see below)
```

Needs Node >= 20.19.

## Code layout

```
src/
  main.ts               app start: error reporting, router, styles
  app/                  shell: App.vue, AppHeader.vue, router.ts (auth guard, session restore)
  api/                  HTTP client and response types, one object per service area
  auth/session.ts       who is signed in; tokens (memory + sessionStorage)
  collab/               live co-editing protocol (CollabClient), presence, offline copies, test fake server
  observability/        error reporting and the CSP
  shared/               used by every feature
    ui/                 UiButton, UiAlert, UiTag, UiTabs, UiField, UiEmpty, UiAvatar
    errors.ts           errorMessage(): API error → text, with per-status/code overrides
    useAction.ts        busy + error + run() for user-triggered async work
    format.ts           dates and initials
  styles/               tokens.css (light + dark variables), base.css, fonts
  features/             one folder per feature; a feature may use shared/, api/, collab/
    auth/               sign in, sign up, safe "next" redirect
    documents/          the document list, new-document form, type/access labels
    document/           the document page: header, session status, sidebar, useDocument()
    editor/             CodeMirror + Yjs editor, languages, editor theme
    comments/ sharing/ versions/ users/
```

Rules of thumb: views fetch and own state, small components take props and emit events, and
components style themselves with scoped CSS built only from the variables in
`styles/tokens.css`. Tests sit next to the code (`*.test.ts`); the e2e uses `data-test` hooks
rather than classes, so restyling doesn't break it.

## Design

A lab notebook: warm grid paper, ink and a vermilion accent, with a dark "darkroom" theme that
follows the system setting. Headings use Fraunces, text uses IBM Plex Sans, and labels and the
editor use IBM Plex Mono. The fonts are bundled from `@fontsource` (OFL), so nothing loads from
other sites. Each document type has its own colour (the card spine and tag). Animations are
turned off when the system asks for reduced motion.

## Notifications

The bell in the header shows the unread count (refreshed every 30 s while the tab is visible) and
opens the latest 20. Opening one marks it read and goes to its document. If notification-service
isn't running, the bell is hidden rather than showing errors.

## How it talks to the services

The dev server proxies everything, so the browser only talks to `127.0.0.1:5173`:

| Path | Service |
|---|---|
| `/api/v1/auth`, `/api/v1/users`, `/api/v1/admin` | user-service (8081) |
| `/api/v1/documents/{id}/comments` | comment-service (8083) |
| `/api/v1/documents` | document-service (8082) |
| `/api/v1/notifications` | notification-service (8085) |
| `/ws` (WebSocket) | collaboration-service (8084) |

Override targets with `USER_SERVICE_URL`, `DOCUMENT_SERVICE_URL`, `COMMENT_SERVICE_URL`,
`NOTIFICATION_SERVICE_URL` and `COLLAB_SERVICE_URL`. REST calls drop the `Origin` header in the proxy, because they're
same-origin for the browser and the services use bearer tokens rather than cookies. The WebSocket
keeps it, since collaboration-service checks it.

## Sign-in and tokens

- The access token (15 min) lives in memory only. It's refreshed shortly before it expires, or
  once after a 401.
- The refresh token is in `sessionStorage`: per tab, cleared when the tab closes, and kept across
  reloads. Sign out clears it.
- Tokens are never put in URLs. The WebSocket sends the token in its first message.
- `index.html` gets a Content-Security-Policy from `vite.config.ts`: scripts and connections go
  to the app's own origin only (plus the error server's origin when error reporting is on).

## Error reporting

Uncaught errors (Vue errors, unhandled promise rejections, window errors) go to GlitchTip through
`@sentry/vue`, when the build has a DSN. It's off by default. Put the values in
`frontend/.env.local` (gitignored) or the environment of `npm run dev` / `npm run build`:

| Variable | Default | |
|---|---|---|
| `VITE_SENTRY_DSN` | empty (off) | a GlitchTip project's DSN; create a separate project for the web UI |
| `VITE_SENTRY_ENVIRONMENT` | `local` | shown on each event |

The DSN ends up in the JavaScript bundle; that's normal for browser error reporting (its key
only allows sending events). The CSP then allows that one origin, so use the same host name as
the DSN (`localhost` or `127.0.0.1`).

What's sent is kept small (`src/observability/errorReporting.ts`):

- no user, cookies, headers, request bodies, query strings, component props, tracing or replay;
- anything shaped like a JWT is replaced with `[redacted]`; console breadcrumbs are dropped;
- answers from the services below 500 (wrong password, no access, edit conflicts) aren't
  reported, like the services' own 4xx.

## Live co-editing

`src/collab/CollabClient.ts` implements collaboration-service's protocol (see that service's
README):

- It seeds the Yjs document from the room's base content, replays the update log, sends local
  updates and relays presence.
- It saves the text about 1 s after typing stops (at most 5 s after the first change), with a
  snapshot that compacts the server's log.
- It reconnects with backoff, and resends edits made while offline.
- Readers get a read-only editor.

Restoring a version replaces the text inside the live session, so everyone sees it. Publishing
waits until the latest typing is saved.

## Offline editing

Text typed without a network is kept and sent when the connection comes back, even if the tab
is closed in between:

- `src/collab/offlineStore.ts` keeps a copy of each open document in IndexedDB
  (`doculab-offline`), per user and per co-editing lineage (`roomId`). The copy is written about
  300 ms after each change. When the document is opened again, the copy is shown before the
  server answers.
- Every update sent is tracked until the server acks it (collaboration-service stores updates
  before acking). Anything unacked when the socket drops is resent, as the whole Yjs state, when
  the same room is joined again; Yjs ignores what the server already has.
- The status line says where edits are: `Offline · edits kept on this device`, `Syncing…` or
  `All changes saved`.
- Copies follow the account. Signing out deletes the user's copies, and first warns if some
  edits haven't reached the server. Signing in deletes copies left by any other user. Losing
  access to a document (`4403`/`4404`) deletes its copy.
- Offline edits that can't be merged are kept as a **draft** on the device, with a banner offering
  **Use my version**, **Copy my version** and **Discard**. That happens when the document was
  replaced outside the session meanwhile (a new lineage, e.g. a REST edit or a version restore
  while the room was unloaded), or when edit access was lost (readers can only copy it). The
  document itself then shows the server's version.
- **Comments** written offline wait in a queue in localStorage
  (`features/comments/commentOutbox.ts`), shown above the thread as "waiting for the network".
  They're posted in order when the browser is back online (and every 30 s while any wait), each
  with its own `Idempotency-Key`, so a retry never posts twice. A comment refused later (e.g. access
  lost) stays with the reason until it's discarded. The queue follows the account, like the
  document copies.
- The client listens to the browser's `offline`/`online` events: it drops the socket as soon as
  the network goes and reconnects as soon as it's back, instead of waiting out the backoff.

Opening the app while already offline isn't supported yet: signing in and loading the document
need the server. Edits stay on the device until the document is opened online.

## End-to-end check

### Offline

`npm run e2e:offline` checks, in a real browser with Playwright's `setOffline`, that:

- going offline drops the session at once and the status says edits are kept on the device;
- text typed offline survives closing the tab and reaches the server (and another device) when
  the document is reopened online;
- a comment written offline waits on the device and is posted exactly once when back online;
- a document replaced while offline offers the offline text as a draft, and "Use my version"
  saves it;
- sign-out leaves no copies behind;
- there are no console errors.

The draft checks need collaboration-service to unload idle rooms quickly. Start it with
`DOCULAB_COLLAB_IDLE_ROOM_TTL=PT2S DOCULAB_COLLAB_HOUSEKEEPING_INTERVAL=PT1S` and run
`E2E_SHORT_IDLE=1 npm run e2e:offline`; without that they are skipped.

### Search

The search box in the header searches the titles and text of your documents (document-service,
`GET /api/v1/documents/search`): every word must match, as the start of a word. Results show an
excerpt with the matches marked; excerpts are plain text, never HTML.

`npm run e2e:search` (user- and document-service plus `npm run dev`) registers two users and runs
12 checks: prefix and all-words matching, ranking, highlighting, other users' documents hidden
until shared, HTML in content shown as text, back navigation, and no console errors.

### Audit trail

Admins (accounts whose email is in user-service's `ADMIN_EMAILS`) get an **Audit** link in the
header, to `/admin/audit`: every event newest first, filterable by type, who did it, which user it
was about, a document, and a time range. Filters are kept in the URL. Others are sent back to their
documents, and audit-service refuses them anyway.

`npm run e2e:audit` needs user-service started with `ADMIN_EMAILS=auditroot@example.test` (or set
`E2E_ADMIN_EMAIL`; `E2E_ADMIN_PASSWORD` if that account already exists) and audit-service with
`EVENTS_ENABLED=true` (Kafka running). Its 10 checks: an admin blocks and unblocks a new user, finds
both in the trail by filtering on that user, with names and no email addresses; a non-admin has no
link, is redirected, and gets 403 from the API.

### Two editors

With Postgres and all four services running on their default ports and `npm run dev`:

```sh
npx playwright install chromium-headless-shell   # once
npm run e2e                                      # E2E_SCREENSHOTS=/some/dir to keep screenshots
```

It registers two users and walks through 18 checks with alice and bob in separate browser
sessions:

- alice creates a document and shares it with bob;
- both type at the same time and converge, and each sees the other present;
- the text survives a reload;
- bob comments and alice sees it;
- alice publishes v1, edits, and restores v1, and bob sees it;
- there are no console errors.
