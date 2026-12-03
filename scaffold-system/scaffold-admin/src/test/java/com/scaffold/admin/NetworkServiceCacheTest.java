package com.scaffold.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.network.domain.dto.NetworkWriteRequest;
import com.scaffold.business.network.mapper.NetworkMapper;
import com.scaffold.business.network.service.NetworkChanged;
import com.scaffold.business.network.service.NetworkService;
import com.scaffold.common.exception.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.env.MockEnvironment;

import java.net.ServerSocket;
import java.util.HashMap;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NetworkServiceCacheTest {
    private final NetworkMapper mapper = mock(NetworkMapper.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ObjectMapper json = new ObjectMapper();
    private final NetworkService service = new NetworkService(mapper, json, events, new MockEnvironment());

    @Test
    void editingExistingListenerPortEvictsTheOldAndNewKey() throws Exception {
        try (ServerSocket occupied = new ServerSocket(0)) {
            int port = occupied.getLocalPort();
            Map<String, Object> old = new HashMap<>();
            old.put("type", "tcp");
            old.put("listenPort", port);
            old.put("status", 1);
            when(mapper.selectById(7L)).thenReturn(old);
            when(mapper.update(eq(7L), any(), any())).thenReturn(1);

            service.update(7L, new NetworkWriteRequest("listener", "tcp", "json_passthrough",
                    json.readTree("{\"port\":" + port + ",\"framing\":{\"mode\":\"none\"}}"), 1, null));

            verify(events).publishEvent(new NetworkChanged(7L, "tcp", port, "tcp", port));
        }
    }

    @Test
    void enablingDisabledListenerChecksItsConfiguredPort() throws Exception {
        try (ServerSocket occupied = new ServerSocket(0)) {
            int port = occupied.getLocalPort();
            Map<String, Object> old = new HashMap<>();
            old.put("type", "tcp");
            old.put("listenPort", port);
            old.put("status", 0);
            when(mapper.selectById(7L)).thenReturn(old);
            when(mapper.update(eq(7L), any(), any())).thenReturn(1);

            assertThatThrownBy(() -> service.update(7L, new NetworkWriteRequest("listener", "tcp",
                    "json_passthrough", json.readTree("{\"port\":" + port + "}"), 1, null)))
                    .isInstanceOf(BusinessException.class).hasMessageContaining("端口");
        }
    }

    @Test
    void disablingListenerDoesNotRequireThePortToBeFree() throws Exception {
        try (ServerSocket occupied = new ServerSocket(0)) {
            int port = occupied.getLocalPort();
            Map<String, Object> old = new HashMap<>();
            old.put("type", "tcp");
            old.put("listenPort", port);
            old.put("status", 1);
            when(mapper.selectById(7L)).thenReturn(old);
            when(mapper.update(eq(7L), any(), any())).thenReturn(1);

            service.update(7L, new NetworkWriteRequest("listener", "tcp", "json_passthrough",
                    json.readTree("{\"port\":" + port + "}"), 0, null));

            verify(events).publishEvent(new NetworkChanged(7L, "tcp", port, "tcp", port));
        }
    }
}
