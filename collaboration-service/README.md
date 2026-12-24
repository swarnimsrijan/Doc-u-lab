# collaboration-service

Real-time co-editing for Doc-u-lab documents. Browsers edit a [Yjs](https://yjs.dev) document; this
service relays Yjs updates and presence between everyone on the same document and saves the
merged text to document-service. Port `8084`, bound to `127.0.0.1`.

```sh
./mvnw spring-boot:run        # needs .env (JWT_SECRET, POSTGRES_PASSWORD), Postgres and document-service on :8082
./mvnw verify                 # unit + integration tests (Postgres via Testcontainers, needs Docker)
```

## How it works

- Rooms are **stored in Postgres** (`collaboration_service` database: `collab_rooms` and
  `collab_updates`). Each update is written before it's relayed and acknowledged, so an `ack`
  means the edit is durable. Unloading an idle room or restarting the service loses nothing:
  the next join restores the same `roomId`, base text and log.

- The server doesn't parse Yjs. Each document has a **room** holding an ordered log of the opaque
  updates clients send (numbered by `seq`). New joiners get the log and replay it.
- Every client seeds its Yjs document the same way from the room's `baseContent`: a Yjs doc with
  `clientID = 0` inserts the content into `Y.Text("content")`. That yields identical structs on
  every client, so seeding twice merges into one copy.
- Editors send a **save** (debounced) with the text, a merged snapshot
  (`Y.encodeStateAsUpdate`) and the last `seq` they've applied. The server replaces the log up to
  that `seq` with the snapshot (compaction) and saves the text to document-service as the working
  copy, **using that editor's own token** (`PUT /api/v1/documents/{id}/content` with the room's
  last saved revision).
- Access is decided by document-service with each user's own token, on join and every
  `access-recheck` (60 s). Losing edit access is announced; losing all access closes the socket.

## Protocol (`ws://127.0.0.1:8084/ws/documents/{documentId}`)

Text frames, JSON. Binary payloads (`data`, `snapshot`) are base64.

| Client → server | |
|---|---|
| `{"type":"auth","token"}` | must be first, within 5 s; send again with a fresh token when asked (`reauth`) |
| `{"type":"update","data"}` | a Yjs update (editors only) |
| `{"type":"awareness","clientId","data"}` | a y-protocols awareness update (presence, cursors) |
| `{"type":"save","text","snapshot"?,"upToSeq"}` | save the text; optional snapshot compacts the log (editors only) |
| `{"type":"ping"}` | keep-alive (every 30 s; idle sockets close after 90 s) |

| Server → client | |
|---|---|
| `init` | `roomId`, `baseContent`, `updates[{seq,data}]`, `seq`, `canEdit`, `user` |
| `update` / `ack` | someone's update with its `seq` / the `seq` given to yours |
| `awareness`, `leave` | relayed presence; `leave` carries the departed `clientId` |
| `saved` | `revision`, `seq`, sent to everyone |
| `save-status` | `rejected` (e.g. half-typed JSON; `code`, `message`) or `retry` |
| `compact` | the log is long; please send a save with a snapshot |
| `reauth`, `auth-ok`, `access` | token about to expire / accepted / edit access changed (`canEdit`) |
| `notice`, `error`, `pong` | |

If `roomId` changes between connections, the client must start a fresh Yjs document; its old
state was seeded from a different base. That only happens when the document was replaced outside
the session (REST edit or version restore) while no stored edits were unsaved, or when a fully
saved room hasn't been used for 30 days (`stored-room-ttl`).

Close codes: `4400` bad path, `4401` not authenticated, `4403` access revoked, `4404` no access or
no such document, `4413` too large, `4429` room full, `1011` document-service or the store
unavailable (fails closed; an update that couldn't be stored is neither relayed nor acked).

## Security

- The token travels in the first message, not the URL, so it isn't in access logs. It is never
  logged or sent to other clients.
- The handshake only accepts the exact origins in `CORS_ALLOWED_ORIGINS`, so a page on another site
  can't open a socket on a user's behalf.
- Limits: updates and saves up to 1 MiB, awareness up to 16 KiB, 50 connections per document.

## Limits and trade-offs

- **Single instance.** Live rooms are in memory (and stored). Running several instances would need
  sticky routing by document; not needed yet.
- If an edit is made **outside** the session (REST API) while a room is open, the next save from
  the room replaces it and everyone gets a `notice`. The live session holds everyone's newer edits.
- Text that doesn't validate for the document type (e.g. half-typed JSON) stays in the live
  session and is saved once it's valid. An empty room stays in memory for 10 minutes; after that
  it's unloaded and its unsaved edits wait in the store until someone opens the document again.
- A stored room whose document changed outside the session is kept if it has unsaved edits (the
  session wins on its next save, as it does live); otherwise a new lineage starts from the new text.
- Fully saved rooms unused for 30 days are purged hourly; rooms with unsaved edits never are.

## Configuration

| Variable | Default |
|---|---|
| `JWT_SECRET` | required (shared with user-service) |
| `DOCUMENT_SERVICE_URL` | `http://127.0.0.1:8082` |
| `POSTGRES_PASSWORD` | required (repo-root `.env`) |
| `DB_URL`, `DB_USER` | `jdbc:postgresql://127.0.0.1:5432/collaboration_service`, `doculab` |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://127.0.0.1:5173` |
| `SERVER_PORT`, `SERVER_ADDRESS` | `8084`, `127.0.0.1` |
| `METRICS_EXPORT_ENABLED`, `SENTRY_DSN` | off; see `observability/README.md` |

Metrics: `collab_rooms`, `collab_connections`, `collab_updates_total`, `collab_saves_total`.
