# doculab-events

The shared event contract and **transactional outbox** used by every Doc-u-lab service that
publishes events. The contract (envelope, topics, payloads) is in `../../KafkaTopics.md`.

```sh
./mvnw install        # tests need Docker (Testcontainers starts Postgres and Kafka)
```

Services depend on `com.doculab:doculab-events:0.1.0-SNAPSHOT`, so install it before building
them (CI does this in its first stage).

## Using it in a service

1. Add the dependency and copy `src/main/resources/doculab-events/outbox.sql` into the service's
   own Flyway migrations.
2. Publish inside the transaction that makes the change:

   ```java
   events.publish(DomainEvent.builder()
           .topic(EventTypes.DOCUMENT_SHARED)
           .key(documentId)            // same key = same partition = stays in order
           .actorId(user.userId())
           .data(DocumentShared.builder()...build())
           .build());
   ```

   `publish` throws if there's no read-write transaction, so an event can't be saved without
   its change, or the other way round.
3. Configure it:

   | Property | Default | |
   |---|---|---|
   | `doculab.events.enabled` | `false` | publish to Kafka and create `owned-topics`; when off, events wait in the table |
   | `doculab.events.owned-topics` | none | topics this service produces |
   | `doculab.events.partitions` / `replicas` | `3` / `1` | for created topics |
   | `doculab.events.poll-interval` | `1s` | how often the relay runs |
   | `doculab.events.batch-size` | `100` | events per round |
   | `doculab.events.send-timeout` | `10s` | wait for Kafka to acknowledge one event |
   | `doculab.events.max-backoff` | `1m` | longest pause after repeated failures |
   | `doculab.events.retention` | `7d` | published rows are deleted after this |

   The broker address and SASL settings are the service's usual `spring.kafka.*`.

## How it works

- `OutboxEventPublisher` (the `EventPublisher`) wraps the event in an `EventEnvelope` (new
  `eventId`, timestamp, version) and inserts it into `outbox_events` through `OutboxStore`
  (`JdbcOutboxStore`). It uses plain JDBC so it joins the service's JPA or JDBC transaction.
- `OutboxRelay` runs on its own thread. It locks the oldest unpublished rows
  (`FOR UPDATE SKIP LOCKED`, safe with several instances), sends each with `acks=all` and
  idempotence, and marks it published. On the first failure it records the error (type and
  message, never the payload), stops the batch so later events can't overtake it, and backs
  off 1 s, 2 s, 4 s … up to `max-backoff`.
- Delivery is **at least once**: a crash between Kafka's acknowledgement and the commit
  re-sends the event, so consumers drop repeated `eventId`s.
- Metrics (with Micrometer): `doculab.events.published` and `doculab.events.publish.failures`
  by topic, and `doculab.events.outbox.pending`.
