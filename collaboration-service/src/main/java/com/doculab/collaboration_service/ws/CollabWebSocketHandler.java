package com.doculab.collaboration_service.ws;

import com.doculab.collaboration_service.client.AccessLevel;
import com.doculab.collaboration_service.client.DocumentAccessDeniedException;
import com.doculab.collaboration_service.client.DocumentClient;
import com.doculab.collaboration_service.client.DocumentClient.DocumentState;
import com.doculab.collaboration_service.client.DocumentClient.SaveResult;
import com.doculab.collaboration_service.client.DocumentServiceUnavailableException;
import com.doculab.collaboration_service.config.CollabProperties;
import com.doculab.collaboration_service.room.Member;
import com.doculab.collaboration_service.room.Room;
import com.doculab.collaboration_service.room.RoomRegistry;
import com.doculab.collaboration_service.security.AuthenticatedUser;
import com.doculab.collaboration_service.security.JwtVerifier;
import com.doculab.collaboration_service.service.RoomPersistenceService;
import com.doculab.collaboration_service.service.RoomStoreUnavailableException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * WebSocket protocol for co-editing one document ({@code /ws/documents/{documentId}}).
 *
 * <p>The first message must be {@code {"type":"auth","token":"<access token>"}}; the token is not
 * put in the URL so it doesn't end up in logs. Access is decided by document-service with the
 * caller's own token. See README for the full message list.
 *
 * <p>Rooms are stored ({@link RoomPersistenceService}): an update is written before it's relayed
 * and acknowledged, so an {@code ack} means it survives an idle eviction or a restart.
 */
@Component
public class CollabWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(CollabWebSocketHandler.class);
    private static final Pattern PATH = Pattern.compile("^/ws/documents/([0-9a-fA-F-]{36})$");
    private static final Duration SEND_TIME_LIMIT = Duration.ofSeconds(10);
    private static final int SEND_BUFFER_LIMIT = 8 * 1024 * 1024;
    /** How long past expiry a token is tolerated before the connection is closed. */
    private static final Duration TOKEN_GRACE = Duration.ofSeconds(60);

    /** Per-connection state; {@code member} and {@code room} are set once authenticated. */
    private static final class Connection {
        final WebSocketSession session;
        final UUID documentId;
        volatile Member member;
        volatile Room room;

        Connection(WebSocketSession session, UUID documentId) {
            this.session = session;
            this.documentId = documentId;
        }
    }

    private final Map<String, Connection> connections = new ConcurrentHashMap<>();
    private final JwtVerifier jwtVerifier;
    private final DocumentClient documents;
    private final RoomRegistry rooms;
    private final RoomPersistenceService persistence;
    private final CollabProperties.Collab limits;
    private final ObjectMapper json;
    private final TaskScheduler scheduler;
    private final Clock clock;
    private final Counter updatesCounter;
    private final Counter savesCounter;

    public CollabWebSocketHandler(JwtVerifier jwtVerifier, DocumentClient documents, RoomRegistry rooms,
                                  RoomPersistenceService persistence, CollabProperties properties,
                                  ObjectMapper json, TaskScheduler scheduler, MeterRegistry meters) {
        this.jwtVerifier = jwtVerifier;
        this.documents = documents;
        this.rooms = rooms;
        this.persistence = persistence;
        this.limits = properties.collab();
        this.json = json;
        this.scheduler = scheduler;
        this.clock = Clock.systemUTC();
        this.updatesCounter = Counter.builder("collab.updates").description("Yjs updates relayed").register(meters);
        this.savesCounter = Counter.builder("collab.saves").description("working-copy saves to document-service")
                .register(meters);
    }

    // ---- connection lifecycle -------------------------------------------------------------------

    @Override
    public void afterConnectionEstablished(WebSocketSession raw) throws Exception {
        WebSocketSession session = new ConcurrentWebSocketSessionDecorator(raw, (int) SEND_TIME_LIMIT.toMillis(),
                SEND_BUFFER_LIMIT, ConcurrentWebSocketSessionDecorator.OverflowStrategy.TERMINATE);
        Matcher m = PATH.matcher(raw.getUri() == null ? "" : raw.getUri().getPath());
        UUID documentId = null;
        if (m.matches()) {
            try {
                documentId = UUID.fromString(m.group(1));
            } catch (IllegalArgumentException ignored) {
                // fall through to the close below
            }
        }
        if (documentId == null) {
            session.close(CloseCodes.BAD_REQUEST);
            return;
        }
        Connection connection = new Connection(session, documentId);
        connections.put(raw.getId(), connection);
        scheduler.schedule(() -> {
            if (connection.member == null && session.isOpen()) {
                close(session, CloseCodes.UNAUTHENTICATED);
            }
        }, clock.instant().plus(limits.authTimeout()));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession raw, CloseStatus status) {
        Connection connection = connections.remove(raw.getId());
        if (connection == null || connection.room == null) {
            return;
        }
        Room room = connection.room;
        synchronized (room) {
            Member left = room.removeMember(raw.getId(), clock.instant());
            if (left != null && left.awarenessClientId() != null) {
                ObjectNode leave = message("leave").put("clientId", left.awarenessClientId());
                broadcast(room, leave, null);
            }
        }
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        log.debug("transport error on {}: {}", session.getId(), exception.getClass().getSimpleName());
    }

    // ---- messages -------------------------------------------------------------------------------

    @Override
    protected void handleTextMessage(WebSocketSession raw, TextMessage text) throws Exception {
        Connection connection = connections.get(raw.getId());
        if (connection == null) {
            return;
        }
        JsonNode msg;
        try {
            msg = json.readTree(text.getPayload());
        } catch (IOException e) {
            sendError(connection.session, "BAD_MESSAGE", "Messages must be JSON objects.");
            return;
        }
        String type = msg.path("type").asText("");
        if (connection.member == null) {
            if ("auth".equals(type)) {
                authenticate(connection, msg.path("token").asText(null));
            } else {
                close(connection.session, CloseCodes.UNAUTHENTICATED);
            }
            return;
        }
        switch (type) {
            case "update" -> onUpdate(connection, msg);
            case "awareness" -> onAwareness(connection, msg);
            case "save" -> onSave(connection, msg);
            case "auth" -> onReauth(connection, msg.path("token").asText(null));
            case "ping" -> send(connection.session, message("pong"));
            default -> sendError(connection.session, "UNKNOWN_TYPE", "Unknown message type.");
        }
    }

    private void authenticate(Connection connection, String token) {
        AuthenticatedUser user = jwtVerifier.verify(token).orElse(null);
        if (user == null) {
            close(connection.session, CloseCodes.UNAUTHENTICATED);
            return;
        }
        DocumentState state;
        try {
            state = documents.load(connection.documentId, user.token());
        } catch (DocumentAccessDeniedException e) {
            close(connection.session, CloseCodes.NOT_FOUND);
            return;
        } catch (DocumentServiceUnavailableException e) {
            close(connection.session, CloseCodes.UNAVAILABLE);
            return;
        }
        Instant now = clock.instant();
        Member member = new Member(connection.session, user, state.access(), now);
        while (true) {
            Room room;
            try {
                room = rooms.getOrCreate(connection.documentId, () -> persistence.open(connection.documentId, state, now));
            } catch (RoomStoreUnavailableException e) {
                log.warn("Can't open room for document {}: {}", connection.documentId, e.getMessage());
                close(connection.session, CloseCodes.STORE_UNAVAILABLE);
                return;
            }
            synchronized (room) {
                if (rooms.get(connection.documentId) != room) {
                    continue; // evicted between lookup and lock; use the new one
                }
                if (room.memberCount() >= limits.maxMembers()) {
                    close(connection.session, CloseCodes.ROOM_FULL);
                    return;
                }
                room.addMember(member);
                connection.room = room;
                connection.member = member;
                send(connection.session, init(room, member));
                return;
            }
        }
    }

    private ObjectNode init(Room room, Member member) {
        ObjectNode init = message("init")
                .put("roomId", room.roomId())
                .put("documentId", room.documentId().toString())
                .put("baseContent", room.baseContent())
                .put("seq", room.seq())
                .put("canEdit", member.canEdit());
        init.putObject("user")
                .put("userId", member.user().userId().toString())
                .put("username", member.user().username());
        ArrayNode updates = init.putArray("updates");
        for (Room.Entry entry : room.log()) {
            updates.addObject().put("seq", entry.seq()).put("data", Base64.getEncoder().encodeToString(entry.data()));
        }
        return init;
    }

    private void onUpdate(Connection connection, JsonNode msg) {
        Member member = connection.member;
        if (!member.canEdit()) {
            sendError(connection.session, "READ_ONLY", "You have read access to this document.");
            return;
        }
        byte[] data = decode(connection, msg.path("data").asText(null), limits.maxUpdateBytes());
        if (data == null) {
            return;
        }
        Room room = connection.room;
        synchronized (room) {
            Room.Entry entry = room.next(data);
            try {
                persistence.recordUpdate(room, entry, clock.instant());
            } catch (RoomStoreUnavailableException e) {
                storeFailed(connection, e);
                return;
            }
            long seq = room.append(entry);
            ObjectNode update = message("update").put("seq", seq).put("data", msg.path("data").asText());
            broadcast(room, update, connection.session.getId());
            send(connection.session, message("ack").put("seq", seq));
            if (room.needsCompaction(limits.compactAfterUpdates())) {
                send(connection.session, message("compact"));
            }
        }
        updatesCounter.increment();
    }

    private void onAwareness(Connection connection, JsonNode msg) {
        byte[] data = decode(connection, msg.path("data").asText(null), limits.maxAwarenessBytes());
        if (data == null) {
            return;
        }
        if (msg.path("clientId").canConvertToLong()) {
            connection.member.awarenessClientId(msg.path("clientId").asLong());
        }
        Room room = connection.room;
        synchronized (room) {
            broadcast(room, message("awareness").put("data", msg.path("data").asText()), connection.session.getId());
        }
    }

    /**
     * {@code {"type":"save","text":"...","snapshot":"<base64 Yjs state>","upToSeq":n}}: compacts the
     * log with the snapshot and saves the text as the document's working copy.
     */
    private void onSave(Connection connection, JsonNode msg) {
        Member member = connection.member;
        if (!member.canEdit()) {
            sendError(connection.session, "READ_ONLY", "You have read access to this document.");
            return;
        }
        String text = msg.path("text").isTextual() ? msg.path("text").asText() : null;
        long upToSeq = msg.path("upToSeq").asLong(-1);
        if (text == null || text.getBytes(StandardCharsets.UTF_8).length > limits.maxUpdateBytes()) {
            sendError(connection.session, "BAD_SAVE", "A save needs the document text (at most the size limit).");
            return;
        }
        Room room = connection.room;
        if (msg.hasNonNull("snapshot")) {
            byte[] snapshot = decode(connection, msg.path("snapshot").asText(null), limits.maxUpdateBytes());
            if (snapshot == null) {
                return;
            }
            synchronized (room) {
                if (!room.canCompact(upToSeq)) {
                    sendError(connection.session, "BAD_SAVE", "upToSeq is outside the update log.");
                    return;
                }
                try {
                    persistence.recordCompaction(room, upToSeq, snapshot, clock.instant());
                } catch (RoomStoreUnavailableException e) {
                    storeFailed(connection, e);
                    return;
                }
                room.compact(upToSeq, snapshot);
            }
        }
        synchronized (room.saveLock()) {
            persist(connection, room, text, upToSeq);
        }
    }

    private void persist(Connection connection, Room room, String text, long upToSeq) {
        long baseRevision;
        synchronized (room) {
            if (text.equals(room.savedText())) {
                room.saved(room.savedRevision(), text, upToSeq);
                storeSave(room);
                send(connection.session, message("saved").put("revision", room.savedRevision()).put("seq", upToSeq));
                return;
            }
            baseRevision = room.savedRevision();
        }
        String token = connection.member.user().token();
        SaveResult result = documents.save(room.documentId(), token, text, baseRevision);
        if (result instanceof SaveResult.Conflict conflict) {
            // Edited outside this session (REST). The live session is newer and holds everyone's
            // edits, so it wins; tell the room that the outside edit was replaced.
            result = documents.save(room.documentId(), token, text, conflict.currentRevision());
            if (result instanceof SaveResult.Saved) {
                synchronized (room) {
                    broadcast(room, message("notice").put("message",
                            "The document was changed outside this session; that change was replaced by this session's text."),
                            null);
                }
            }
        }
        switch (result) {
            case SaveResult.Saved saved -> {
                savesCounter.increment();
                synchronized (room) {
                    room.saved(saved.revision(), text, upToSeq);
                    storeSave(room);
                    broadcast(room, message("saved").put("revision", saved.revision()).put("seq", upToSeq), null);
                }
            }
            case SaveResult.Rejected rejected -> send(connection.session, message("save-status")
                    .put("status", "rejected").put("code", rejected.errorCode()).put("message", rejected.message()));
            case SaveResult.Unauthorized ignored -> send(connection.session, message("reauth"));
            case SaveResult.NoAccess noAccess -> {
                if (noAccess.documentGone()) {
                    closeRoom(room, CloseCodes.NOT_FOUND);
                } else {
                    recheckAccess(connection.member, room);
                }
            }
            case SaveResult.Conflict ignored -> send(connection.session, message("save-status").put("status", "retry"));
            case SaveResult.Unavailable ignored -> send(connection.session, message("save-status").put("status", "retry"));
        }
    }

    private void onReauth(Connection connection, String token) {
        AuthenticatedUser user = jwtVerifier.verify(token).orElse(null);
        try {
            if (user == null) {
                throw new IllegalArgumentException("invalid token");
            }
            connection.member.refreshToken(user);
            send(connection.session, message("auth-ok"));
        } catch (IllegalArgumentException e) {
            close(connection.session, CloseCodes.UNAUTHENTICATED);
        }
    }

    // ---- periodic checks ------------------------------------------------------------------------

    /** Re-checks access, enforces token expiry and drops idle rooms. */
    @Scheduled(fixedDelayString = "${doculab.collab.housekeeping-interval:PT15S}")
    public void housekeeping() {
        Instant now = clock.instant();
        for (Room room : rooms.all()) {
            for (Member member : membersOf(room)) {
                Instant expiresAt = member.user().expiresAt();
                if (expiresAt.plus(TOKEN_GRACE).isBefore(now)) {
                    close(member.session(), CloseCodes.UNAUTHENTICATED);
                } else if (expiresAt.isBefore(now.plus(Duration.ofSeconds(60)))) {
                    send(member.session(), message("reauth"));
                }
                if (member.accessCheckedAt().plus(limits.accessRecheck()).isBefore(now)) {
                    recheckAccess(member, room);
                }
            }
        }
        rooms.evictIdle(now, limits.idleRoomTtl());
    }

    private void recheckAccess(Member member, Room room) {
        try {
            AccessLevel access = documents.load(room.documentId(), member.user().token()).access();
            boolean couldEdit = member.canEdit();
            member.access(access, clock.instant());
            if (couldEdit != access.canEdit()) {
                send(member.session(), message("access").put("canEdit", access.canEdit()));
            }
        } catch (DocumentAccessDeniedException e) {
            close(member.session(), CloseCodes.FORBIDDEN);
        } catch (DocumentServiceUnavailableException e) {
            // keep the last known access; try again next round
        }
    }

    private void closeRoom(Room room, CloseStatus status) {
        rooms.remove(room);
        if (status == CloseCodes.NOT_FOUND) {
            try {
                persistence.discard(room.documentId());
            } catch (RoomStoreUnavailableException e) {
                log.warn("Couldn't discard stored room of deleted document {}: {}", room.documentId(), e.getMessage());
            }
        }
        for (Member member : membersOf(room)) {
            close(member.session(), status);
        }
    }

    /** The edit wasn't stored, so it isn't relayed or acked; the client reconnects and resends. */
    private void storeFailed(Connection connection, RoomStoreUnavailableException e) {
        log.warn("Store failed for document {}: {}", connection.documentId, e.getMessage());
        close(connection.session, CloseCodes.STORE_UNAVAILABLE);
    }

    /**
     * Records the save position. The text is already in document-service, so a failure here only
     * means a restored room may re-save the same text later. Caller holds the room monitor.
     */
    private void storeSave(Room room) {
        try {
            persistence.recordSave(room, clock.instant());
        } catch (RoomStoreUnavailableException e) {
            log.warn("Couldn't store the save position of document {}: {}", room.documentId(), e.getMessage());
        }
    }

    private static java.util.Collection<Member> membersOf(Room room) {
        synchronized (room) {
            return room.members();
        }
    }

    // ---- helpers --------------------------------------------------------------------------------

    private byte[] decode(Connection connection, String base64, int maxBytes) {
        if (base64 == null || base64.length() > (maxBytes / 3 + 1) * 4) {
            sendError(connection.session, base64 == null ? "BAD_MESSAGE" : "TOO_LARGE",
                    base64 == null ? "Missing data." : "The payload is larger than allowed.");
            return null;
        }
        try {
            return Base64.getDecoder().decode(base64);
        } catch (IllegalArgumentException e) {
            sendError(connection.session, "BAD_MESSAGE", "data must be base64.");
            return null;
        }
    }

    private ObjectNode message(String type) {
        return json.createObjectNode().put("type", type);
    }

    /** Sends to every member except {@code exceptSessionId}. Caller holds the room monitor. */
    private void broadcast(Room room, ObjectNode message, String exceptSessionId) {
        TextMessage text = new TextMessage(message.toString());
        for (Member member : room.members()) {
            if (!member.session().getId().equals(exceptSessionId)) {
                send(member.session(), text);
            }
        }
    }

    private void send(WebSocketSession session, ObjectNode message) {
        send(session, new TextMessage(message.toString()));
    }

    private void send(WebSocketSession session, TextMessage message) {
        if (!session.isOpen()) {
            return;
        }
        try {
            session.sendMessage(message);
        } catch (IOException | IllegalStateException e) {
            log.debug("send failed on {}: {}", session.getId(), e.getClass().getSimpleName());
        }
    }

    private void sendError(WebSocketSession session, String code, String text) {
        send(session, message("error").put("code", code).put("message", text));
    }

    private void close(WebSocketSession session, CloseStatus status) {
        try {
            session.close(status);
        } catch (IOException e) {
            log.debug("close failed on {}", session.getId());
        }
    }
}
