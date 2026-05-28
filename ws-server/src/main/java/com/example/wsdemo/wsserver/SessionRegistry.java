package com.example.wsdemo.wsserver;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public class SessionRegistry {

    private final ConcurrentMap<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    public void add(String userId, WebSocketSession session) {
        sessions.put(userId, session);
    }

    public void remove(String userId) {
        sessions.remove(userId);
    }

    public Optional<WebSocketSession> get(String userId) {
        return Optional.ofNullable(sessions.get(userId));
    }
}
