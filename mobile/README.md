# mobile

Doc-u-lab for iOS and Android (Flutter 3.50 / Dart 3.14, Riverpod, go_router, dio). The same
services as the web UI: sign in, your documents, reading a document, its comments (add,
reply), and notifications (a bell with the unread count, and an inbox). Live co-editing stays in the web app for now; documents are read-only here.

## Run

The app talks to one base URL, by default the web dev server (`http://127.0.0.1:5173`), which
proxies every service. Start the stack and `npm run dev` in `frontend/` first.

```sh
flutter pub get
flutter run                                                    # iOS simulator: 127.0.0.1 works
flutter run --dart-define=DOCULAB_API_URL=http://10.0.2.2:5173  # Android emulator (host alias)
```

A real phone needs an https URL: plain http is allowed only for `127.0.0.1`, `localhost` and
`10.0.2.2` (Android `network_security_config.xml`, iOS `NSAllowsLocalNetworking`). Nothing else
is configurable at build time, and no secret belongs in `--dart-define` (it ships inside the app).

## Notifications

The bell in the documents screen shows the unread count. It is refreshed every 30 s while the app
is in the foreground and stops when it is in the background (no push notifications yet). The inbox
lists the latest 20; opening one marks it read and opens its document. If notification-service is
down, the bell is hidden.

## Offline

- The documents list, each opened document and its comments are kept on the phone
  (`lib/shared/offline`: JSON files under the app support directory, which isn't backed up).
  Without a network the app shows that copy under an "Offline · showing the copy saved …"
  banner. A document that is refused (403/404) is deleted from the phone.
- Opening the app without a network keeps you signed in on the cached content. The profile is
  stored next to the refresh token, and the first call that reaches the server refreshes the
  token as usual. A refresh the server rejects still signs you out.
- Comments and replies written offline wait in a queue (with "Try now" and "Discard") and are
  posted in order when the app returns to the foreground, every 30 s, or when the thread is
  opened. Each has its own `Idempotency-Key`, so a retry never posts twice; a comment refused later
  keeps the reason until it's discarded.
- Everything kept on the phone belongs to the signed-in user: it's deleted on sign-out, and
  signing in as someone else deletes the previous user's copy.

## How sign-in works

- The access token (15 min) is kept in memory only.
- The refresh token is kept in the Keychain (iOS, this device only, after first unlock) or
  Keystore-backed storage (Android, `allowBackup=false`). It is replaced on every refresh and
  deleted on sign-out.
- Expiring tokens are refreshed before a call, and a 401 triggers one refresh and one retry.
  Concurrent calls share a single refresh. A refresh the server rejects signs you out; if the
  server can't be reached, the token is kept for next time.
- The user's profile (id, name, email, role) is stored next to it so the app can open offline;
  it is deleted on sign-out too.
- Tokens, messages and user input are never logged (`toString` hides them).

## Layout

| Path | What |
|---|---|
| `lib/app` | app, router (sign-in redirects), theme (the web's "lab notebook" colours, light and dark) |
| `lib/shared` | config, HTTP client and errors, paging, formatting, widgets, offline cache; never imports a feature |
| `lib/features/<name>` | one feature each; other code imports only its barrel `<name>.dart` |

`test/architecture_test.dart` enforces the import rules.

## Test

```sh
flutter analyze
flutter test
DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer flutter build ios --simulator --debug --no-codesign
```
