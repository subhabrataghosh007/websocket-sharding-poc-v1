package com.example.wsdemo.wsserver;

import org.junit.jupiter.api.Test;
import org.springframework.web.socket.WebSocketSession;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class SessionRegistryTest {

    @Test
    void addsAndRetrievesSession() {
        SessionRegistry reg = new SessionRegistry();
        WebSocketSession s = mock(WebSocketSession.class);

        reg.add("alice", s);

        assertSame(s, reg.get("alice").orElseThrow());
    }

    @Test
    void getMissingReturnsEmpty() {
        SessionRegistry reg = new SessionRegistry();
        assertTrue(reg.get("nobody").isEmpty());
    }

    @Test
    void removeDropsSession() {
        SessionRegistry reg = new SessionRegistry();
        WebSocketSession s = mock(WebSocketSession.class);
        reg.add("alice", s);

        reg.remove("alice");

        assertTrue(reg.get("alice").isEmpty());
    }

    @Test
    void addReplacesPreviousSessionForSameUser() {
        SessionRegistry reg = new SessionRegistry();
        WebSocketSession s1 = mock(WebSocketSession.class);
        WebSocketSession s2 = mock(WebSocketSession.class);

        reg.add("alice", s1);
        reg.add("alice", s2);

        assertSame(s2, reg.get("alice").orElseThrow());
    }
}
