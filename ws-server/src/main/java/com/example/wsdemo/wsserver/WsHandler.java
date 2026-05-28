package com.example.wsdemo.wsserver;

import com.example.wsdemo.common.ErrorMessage;
import com.example.wsdemo.common.InboundMessage;
import com.example.wsdemo.common.OutboundMessage;
import com.example.wsdemo.common.Sharding;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.net.URI;
import java.util.Optional;

@Component
public class WsHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(WsHandler.class);

    private static final String USER_ATTR = "userId";

    private final SessionRegistry registry;
    private final WsServerProperties props;
    private final ObjectMapper mapper;

    public WsHandler(SessionRegistry registry, WsServerProperties props, ObjectMapper mapper) {
        this.registry = registry;
        this.props = props;
        this.mapper = mapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Optional<String> userId = extractUserId(session.getUri());
        if (userId.isEmpty()) {
            log.warn("[{}] CONNECT rejected: missing userId", props.getId());
            session.close(new CloseStatus(4000, "missing userId"));
            return;
        }
        String uid = userId.get();
        int idx = Sharding.serverIndex(uid, props.getCount());
        if (idx != props.getIndex()) {
            log.warn("[{}] CONNECT rejected: userId={} belongs to server{} (close 4001)",
                    props.getId(), uid, idx + 1);
            session.close(new CloseStatus(4001, "wrong server"));
            return;
        }
        session.getAttributes().put(USER_ATTR, uid);
        registry.add(uid, session);
        log.info("[{}] CONNECT userId={} registered", props.getId(), uid);
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String fromUser = (String) session.getAttributes().get(USER_ATTR);
        if (fromUser == null) {
            log.warn("[{}] MESSAGE rejected: session has no userId attribute", props.getId());
            sendError(session, ErrorMessage.badRequest());
            return;
        }

        OutboundMessage out;
        try {
            out = mapper.readValue(message.getPayload(), OutboundMessage.class);
        } catch (Exception e) {
            log.warn("[{}] MESSAGE from={} rejected: malformed JSON ({})",
                    props.getId(), fromUser, e.getMessage());
            sendError(session, ErrorMessage.badRequest());
            return;
        }
        if (out.to() == null || out.to().isBlank()) {
            log.warn("[{}] MESSAGE from={} rejected: missing 'to' field", props.getId(), fromUser);
            sendError(session, ErrorMessage.badRequest());
            return;
        }

        int recipientIdx = Sharding.serverIndex(out.to(), props.getCount());
        if (recipientIdx != props.getIndex()) {
            String recipientServerId = "server" + (recipientIdx + 1);
            log.info("[{}] MESSAGE from={} to={} REJECTED (recipient on {})",
                    props.getId(), fromUser, out.to(), recipientServerId);
            sendError(session, ErrorMessage.recipientOnDifferentServer(out.to(), recipientServerId));
            return;
        }

        Optional<WebSocketSession> recipient = registry.get(out.to());
        if (recipient.isEmpty() || !recipient.get().isOpen()) {
            log.info("[{}] MESSAGE from={} to={} REJECTED (recipient offline)",
                    props.getId(), fromUser, out.to());
            sendError(session, ErrorMessage.recipientOffline(out.to()));
            return;
        }

        InboundMessage delivered = new InboundMessage(fromUser, out.body());
        recipient.get().sendMessage(new TextMessage(mapper.writeValueAsString(delivered)));
        log.info("[{}] MESSAGE from={} to={} DELIVERED (body=\"{}\")",
                props.getId(), fromUser, out.to(), out.body());
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String uid = (String) session.getAttributes().get(USER_ATTR);
        if (uid != null) {
            registry.remove(uid);
            log.info("[{}] DISCONNECT userId={} (status={})", props.getId(), uid, status);
        }
    }

    private void sendError(WebSocketSession session, ErrorMessage err) throws Exception {
        if (session.isOpen()) {
            session.sendMessage(new TextMessage(mapper.writeValueAsString(err)));
        }
    }

    private Optional<String> extractUserId(URI uri) {
        if (uri == null || uri.getQuery() == null) return Optional.empty();
        for (String part : uri.getQuery().split("&")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 2 && "userId".equals(kv[0]) && !kv[1].isBlank()) {
                return Optional.of(kv[1]);
            }
        }
        return Optional.empty();
    }
}
