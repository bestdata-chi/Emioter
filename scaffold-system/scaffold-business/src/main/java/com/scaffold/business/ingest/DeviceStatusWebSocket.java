package com.scaffold.business.ingest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.framework.security.JwtService;
import com.scaffold.framework.security.TokenStore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Configuration
@EnableWebSocket
public class DeviceStatusWebSocket extends TextWebSocketHandler implements WebSocketConfigurer {
    private static final Logger log = LoggerFactory.getLogger(DeviceStatusWebSocket.class);
    private final Map<WebSocketSession, String> subscribers = new ConcurrentHashMap<>();
    private final JwtService jwtService;
    private final TokenStore tokenStore;
    private final ObjectMapper objectMapper;

    public DeviceStatusWebSocket(JwtService jwtService, TokenStore tokenStore, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.tokenStore = tokenStore;
        this.objectMapper = objectMapper;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(this, "/api/data-monitor/device-communication-status/ws");
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        CompletableFuture.delayedExecutor(10, TimeUnit.SECONDS).execute(() -> {
            if (!subscribers.containsKey(session) && session.isOpen()) close(session, CloseStatus.POLICY_VIOLATION);
        });
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        if (subscribers.containsKey(session)) return;
        JsonNode request;
        try {
            request = objectMapper.readTree(message.getPayload());
        } catch (Exception ex) {
            close(session, CloseStatus.POLICY_VIOLATION);
            return;
        }
        if (request == null) {
            close(session, CloseStatus.POLICY_VIOLATION);
            return;
        }
        String token = request.path("token").asText("");
        String username = jwtService.parseUsername(token);
        if (!"auth".equals(request.path("type").asText()) || username == null
                || !tokenStore.usernameOf(token).filter(username::equals).isPresent()) {
            close(session, CloseStatus.POLICY_VIOLATION);
            return;
        }
        subscribers.put(session, token);
        send(session, "{\"type\":\"ready\"}");
    }

    public void broadcast(long networkId, int status) {
        sendToSubscribers("{\"type\":\"deviceCommunicationStatus\",\"networkId\":" + networkId
                + ",\"status\":" + status + "}");
    }

    /** 场景触发产生的告警 / 站内推送，推给所有已鉴权的订阅端。 */
    public void broadcastScene(Map<String, Object> payload) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("type", "sceneEvent");
            body.putAll(payload);
            sendToSubscribers(objectMapper.writeValueAsString(body));
        } catch (Exception ex) {
            log.warn("Scene WebSocket payload failed: {}", ex.toString());
        }
    }

    private void sendToSubscribers(String payload) {
        subscribers.forEach((session, token) -> {
            try {
                String username = jwtService.parseUsername(token);
                if (username == null || !tokenStore.usernameOf(token).filter(username::equals).isPresent()) {
                    close(session, CloseStatus.POLICY_VIOLATION);
                } else {
                    send(session, payload);
                }
            } catch (Exception ex) {
                log.warn("Device status WebSocket send failed: {}", ex.toString());
                close(session, CloseStatus.SERVER_ERROR);
            }
        });
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        subscribers.remove(session);
    }

    private void send(WebSocketSession session, String payload) throws Exception {
        synchronized (session) {
            if (session.isOpen()) session.sendMessage(new TextMessage(payload));
        }
    }

    private void close(WebSocketSession session, CloseStatus status) {
        subscribers.remove(session);
        try {
            if (session.isOpen()) session.close(status);
        } catch (Exception ex) {
            log.debug("Device status WebSocket close failed: {}", ex.toString());
        }
    }
}
