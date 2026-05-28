package com.example.wsdemo.wsserver;

import com.example.wsdemo.common.Sharding;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class WsHandlerTest {

    private SessionRegistry registry;
    private WsServerProperties props;
    private WsHandler handler;
    private ObjectMapper mapper;

    @BeforeEach
    void setUp() {
        registry = new SessionRegistry();
        props = new WsServerProperties();
        mapper = new ObjectMapper();
        props.setId("server1");
        props.setIndex(0);
        props.setCount(3);
        handler = new WsHandler(registry, props, mapper);
    }

    private WebSocketSession sessionFor(String userId) throws Exception {
        WebSocketSession s = mock(WebSocketSession.class);
        when(s.getUri()).thenReturn(new URI("ws://localhost/ws?userId=" + userId));
        when(s.getId()).thenReturn("session-" + userId);
        when(s.isOpen()).thenReturn(true);
        when(s.getAttributes()).thenReturn(new java.util.HashMap<>());
        return s;
    }

    private String userForIndex(int targetIdx) {
        for (int i = 0; ; i++) {
            String candidate = "user" + i;
            if (Sharding.serverIndex(candidate, 3) == targetIdx) {
                return candidate;
            }
        }
    }

    private String anotherUserForIndex(int targetIdx, String exclude) {
        for (int i = 0; ; i++) {
            String candidate = "user" + i;
            if (Sharding.serverIndex(candidate, 3) == targetIdx && !candidate.equals(exclude)) {
                return candidate;
            }
        }
    }

    @Test
    void registersUserOnConnect() throws Exception {
        String alice = userForIndex(0);
        WebSocketSession s = sessionFor(alice);

        handler.afterConnectionEstablished(s);

        assertTrue(registry.get(alice).isPresent());
    }

    @Test
    void closesConnectionWhenUserBelongsToDifferentServer() throws Exception {
        String wrongUser = userForIndex(1); // belongs to server2
        WebSocketSession s = sessionFor(wrongUser);

        handler.afterConnectionEstablished(s);

        verify(s).close(argThat(cs -> cs.getCode() == 4001));
        assertTrue(registry.get(wrongUser).isEmpty());
    }

    @Test
    void closesConnectionWhenUserIdMissing() throws Exception {
        WebSocketSession s = mock(WebSocketSession.class);
        when(s.getUri()).thenReturn(new URI("ws://localhost/ws"));
        when(s.getAttributes()).thenReturn(new java.util.HashMap<>());

        handler.afterConnectionEstablished(s);

        verify(s).close(argThat(cs -> cs.getCode() == 4000));
    }

    @Test
    void deliversMessageToLocalRecipient() throws Exception {
        String alice = userForIndex(0);
        String localOther = anotherUserForIndex(0, alice);

        WebSocketSession aliceSession = sessionFor(alice);
        WebSocketSession otherSession = sessionFor(localOther);
        handler.afterConnectionEstablished(aliceSession);
        handler.afterConnectionEstablished(otherSession);

        TextMessage msg = new TextMessage("{\"to\":\"" + localOther + "\",\"body\":\"hi\"}");
        handler.handleTextMessage(aliceSession, msg);

        ArgumentCaptor<TextMessage> captor = ArgumentCaptor.forClass(TextMessage.class);
        verify(otherSession).sendMessage(captor.capture());
        JsonNode payload = mapper.readTree(captor.getValue().getPayload());
        assertEquals(alice, payload.get("from").asText());
        assertEquals("hi", payload.get("body").asText());
    }

    @Test
    void rejectsMessageToUserOnDifferentServer() throws Exception {
        String alice = userForIndex(0);
        String remote = userForIndex(2); // belongs to server3
        WebSocketSession aliceSession = sessionFor(alice);
        handler.afterConnectionEstablished(aliceSession);

        TextMessage msg = new TextMessage("{\"to\":\"" + remote + "\",\"body\":\"hi\"}");
        handler.handleTextMessage(aliceSession, msg);

        ArgumentCaptor<TextMessage> captor = ArgumentCaptor.forClass(TextMessage.class);
        verify(aliceSession).sendMessage(captor.capture());
        JsonNode payload = mapper.readTree(captor.getValue().getPayload());
        assertEquals("recipient_on_different_server", payload.get("error").asText());
        assertEquals(remote, payload.get("to").asText());
        assertEquals("server3", payload.get("recipientServerId").asText());
    }

    @Test
    void returnsOfflineErrorWhenLocalRecipientNotConnected() throws Exception {
        String alice = userForIndex(0);
        String otherLocal = anotherUserForIndex(0, alice);
        WebSocketSession aliceSession = sessionFor(alice);
        handler.afterConnectionEstablished(aliceSession);

        TextMessage msg = new TextMessage("{\"to\":\"" + otherLocal + "\",\"body\":\"hi\"}");
        handler.handleTextMessage(aliceSession, msg);

        ArgumentCaptor<TextMessage> captor = ArgumentCaptor.forClass(TextMessage.class);
        verify(aliceSession).sendMessage(captor.capture());
        JsonNode payload = mapper.readTree(captor.getValue().getPayload());
        assertEquals("recipient_offline", payload.get("error").asText());
    }

    @Test
    void returnsBadRequestOnMalformedJson() throws Exception {
        String alice = userForIndex(0);
        WebSocketSession aliceSession = sessionFor(alice);
        handler.afterConnectionEstablished(aliceSession);

        handler.handleTextMessage(aliceSession, new TextMessage("not json"));

        ArgumentCaptor<TextMessage> captor = ArgumentCaptor.forClass(TextMessage.class);
        verify(aliceSession).sendMessage(captor.capture());
        JsonNode payload = mapper.readTree(captor.getValue().getPayload());
        assertEquals("bad_request", payload.get("error").asText());
    }

    @Test
    void removesSessionOnDisconnect() throws Exception {
        String alice = userForIndex(0);
        WebSocketSession s = sessionFor(alice);
        handler.afterConnectionEstablished(s);

        handler.afterConnectionClosed(s, CloseStatus.NORMAL);

        assertTrue(registry.get(alice).isEmpty());
    }
}
