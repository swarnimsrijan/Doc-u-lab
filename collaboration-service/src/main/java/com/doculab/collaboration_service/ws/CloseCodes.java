package com.doculab.collaboration_service.ws;

import org.springframework.web.socket.CloseStatus;

/** Application close codes (4000-4999), mirroring the HTTP status they correspond to. */
public final class CloseCodes {

    private CloseCodes() {
    }

    public static final CloseStatus BAD_REQUEST = new CloseStatus(4400, "bad request");
    public static final CloseStatus UNAUTHENTICATED = new CloseStatus(4401, "authentication required");
    public static final CloseStatus FORBIDDEN = new CloseStatus(4403, "access revoked");
    public static final CloseStatus NOT_FOUND = new CloseStatus(4404, "document not found");
    public static final CloseStatus ROOM_FULL = new CloseStatus(4429, "too many editors on this document");
    public static final CloseStatus TOO_LARGE = new CloseStatus(4413, "message too large");
    public static final CloseStatus UNAVAILABLE = new CloseStatus(1011, "document service unavailable");
    public static final CloseStatus STORE_UNAVAILABLE = new CloseStatus(1011, "edits can't be stored right now");
}
