# Kafka Topics (Event-Driven Architecture)

The full list below is the plan. The **contract** section describes what is implemented.

## Contract (implemented)

Every message is JSON with the same envelope. The record key is the `documentId` (or the
`userId` for `user.*`), so events about one document stay in order.

```json
{
  "eventId": "6f1c…",                 // UUID, unique per event: consumers use it to drop duplicates
  "type": "comment.created",          // same as the topic
  "version": 1,                       // bumped only for breaking changes to `data`
  "occurredAt": "2026-12-22T07:00:00Z",
  "actorId": "2b9e…",                 // who caused it (null for system events)
  "data": { }
}
```

| Topic | Producer | `data` (v1) |
|---|---|---|
| `user.registered` | user-service | `userId`, `username`, `email` |
| `user.updated` | user-service | `userId`, `username`, `email` (the current values, sent when either changes) |
| `user.blocked` | user-service | `userId` (actor is the admin) |
| `user.unblocked` | user-service | `userId` (actor is the admin) |
| `user.role.updated` | user-service | `userId`, `oldRole`, `newRole` (`USER`/`ADMIN`; actor is the admin) |
| `document.created` | document-service | `documentId`, `ownerId`, `title`, `type` |
| `document.updated` | document-service | `documentId`, `title` (renames only, not every edit) |
| `document.shared` | document-service | `documentId`, `userId`, `access` (`READER`/`EDITOR`), `title` |
| `document.access.revoked` | document-service | `documentId`, `userId` |
| `document.deleted` | document-service | `documentId` |
| `comment.created` | comment-service | `documentId`, `commentId`, `commenterId`, `type`, `targetUserId` (who it's addressed to, or null), `excerpt`, `mentions` (lower-cased usernames) |
| `comment.replied` | comment-service | `documentId`, `commentId`, `parentId`, `parentAuthorId`, `commenterId`, `type`, `excerpt`, `mentions` |

Rules:

- **Delivery is at least once.** Producers use a transactional outbox: the event is saved
  in the same database transaction as the change, then a relay publishes it and retries
  until Kafka accepts it. Consumers must be idempotent (they drop repeated `eventId`s).
- **Keep data small.** Comments carry an `excerpt` (up to 280 characters) and the
  `@usernames` they mention, never the whole text. Document content is never sent.
  `user.registered` and `user.updated` carry an email address because notifications need
  it; only notification-service reads those topics.
- **Additive changes are fine** (consumers ignore unknown fields). Removing or renaming a
  field means a new `version`.
- Topics have 3 partitions locally. The service that owns a topic creates it on start-up
  (the broker doesn't auto-create topics). Consumers send messages they can't process to
  `<topic>.DLT`.
- notification-service consumes every topic above (group `notification-service`) and creates the
  `.DLT` topics for them.
- audit-service also consumes every topic (group `audit-service`), stores each event once with
  `email` and `excerpt` removed, and parks failures on its own `audit-service.DLT`.
- Local Kafka requires SASL/PLAIN as `doculab` with `KAFKA_PASSWORD` (see `compose.yaml`).

## User Service
- user.registered
- user.updated
- user.blocked
- user.unblocked
- user.role.updated

## Document Service
- document.created
- document.updated
- document.deleted
- document.version.created
- document.segment.updated
- document.shared
- document.access.revoked
- document.access.requested
- document.access.granted

## Comment Service
- comment.created
- comment.replied
- comment.deleted

## Notification Service
- notification.send
- notification.retry
- notification.failed

## Audit Trail
- (none of its own: audit-service records every topic above)

## Search Indexing
- search.index.update
- search.index.delete

## RAG Service
- rag.query.requested
- rag.query.processed
- rag.cache.updated

## Optional Additional Events
### Conflict Resolution
- document.segment.conflict.detected
- document.segment.conflict.resolved

### Real-time collaboration
- collab.cursor.position
- collab.presence.update
- collab.typing.event