package com.scaffold.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.ingest.InboundMessageService;
import com.scaffold.business.ingest.DeviceConnectionTracker;
import com.scaffold.business.network.mapper.NetworkMapper;
import com.scaffold.business.network.service.NetworkListenerLifecycle;
import com.scaffold.business.network.service.NetworkChanged;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;
import static org.assertj.core.api.Assertions.assertThat;

class NetworkListenerLifecycleTest {
    private final NetworkMapper mapper = mock(NetworkMapper.class);
    private final InboundMessageService messages = mock(InboundMessageService.class);
    private final DeviceConnectionTracker connections = mock(DeviceConnectionTracker.class);
    private final NetworkListenerLifecycle lifecycle = new NetworkListenerLifecycle(mapper, new ObjectMapper(), messages, connections);

    @AfterEach
    void stop() { lifecycle.stop(); }

    @Test
    void forwardsDelimitedTcpFrameWithLocalPort() throws Exception {
        int port;
        try (ServerSocket reservation = new ServerSocket(0)) { port = reservation.getLocalPort(); }
        when(mapper.selectEnabledTcpUdpListeners()).thenReturn(List.of(Map.of(
                "id", 1L, "name", "tcp-test", "type", "tcp", "listenPort", port,
                "config", "{\"framing\":{\"mode\":\"delimiter\",\"delimiter\":\"\\n\"}}")));
        when(messages.process(eq("tcp"), eq(port), aryEq("hello".getBytes(StandardCharsets.UTF_8)))).thenReturn(7L);
        lifecycle.startConfiguredListeners();

        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            socket.getOutputStream().write("hello\n".getBytes(StandardCharsets.UTF_8));
            socket.getOutputStream().flush();
        }
        verify(messages, timeout(3000)).process(eq("tcp"), eq(port), aryEq("hello".getBytes(StandardCharsets.UTF_8)));
        verify(connections, timeout(3000)).connected(anyString(), eq(1L), any());
        verify(connections, timeout(3000)).disconnected(anyString());
    }

    @Test
    void forwardsUdpDatagramWithLocalPort() throws Exception {
        int port;
        try (DatagramSocket reservation = new DatagramSocket(0)) { port = reservation.getLocalPort(); }
        when(mapper.selectEnabledTcpUdpListeners()).thenReturn(List.of(Map.of(
                "id", 2L, "name", "udp-test", "type", "udp", "listenPort", port,
                "config", "{\"maxDatagramBytes\":1024}")));
        lifecycle.startConfiguredListeners();

        byte[] bytes = "hello".getBytes(StandardCharsets.UTF_8);
        try (DatagramSocket sender = new DatagramSocket()) {
            sender.send(new DatagramPacket(bytes, bytes.length, InetAddress.getLoopbackAddress(), port));
        }
        verify(messages, timeout(3000)).process(eq("udp"), eq(port), aryEq(bytes));
        verify(connections, never()).connected(anyString(), eq(2L), any());
    }

    @Test
    void stoppingListenerClosesConnectedTcpConnections() throws Exception {
        int port;
        try (ServerSocket reservation = new ServerSocket(0)) { port = reservation.getLocalPort(); }
        byte[] bytes = "hello".getBytes(StandardCharsets.UTF_8);
        when(mapper.selectEnabledTcpUdpListeners()).thenReturn(List.of(Map.of(
                "id", 3L, "name", "tcp-test", "type", "tcp", "listenPort", port,
                "config", "{\"framing\":{\"mode\":\"delimiter\",\"delimiter\":\"\\n\"}}")));
        when(messages.process(eq("tcp"), eq(port), aryEq(bytes))).thenReturn(7L);
        lifecycle.startConfiguredListeners();

        try (Socket socket = new Socket(InetAddress.getLoopbackAddress(), port)) {
            socket.setSoTimeout(3000);
            socket.getOutputStream().write("hello\n".getBytes(StandardCharsets.UTF_8));
            socket.getOutputStream().flush();
            verify(messages, timeout(3000)).process(eq("tcp"), eq(port), aryEq(bytes));
            verify(connections, timeout(3000)).connected(anyString(), eq(3L), any());

            when(mapper.selectListenerById(3L)).thenReturn(null);
            lifecycle.refreshAfterNetworkChange(new NetworkChanged(3L, "tcp", port, null, null));

            assertThat(socket.getInputStream().read()).isEqualTo(-1);
            verify(connections, timeout(3000)).disconnected(anyString());
        }
    }

    @Test
    void statusAndPortChangesOpenAndCloseListeners() throws Exception {
        int firstPort;
        int secondPort;
        try (ServerSocket reservation = new ServerSocket(0)) { firstPort = reservation.getLocalPort(); }
        try (ServerSocket reservation = new ServerSocket(0)) { secondPort = reservation.getLocalPort(); }
        Map<String, Object> enabled = Map.of("id", 4L, "name", "tcp-test", "type", "tcp",
                "listenPort", firstPort, "status", 1, "config", "{\"port\":" + firstPort + "}");
        Map<String, Object> disabled = Map.of("id", 4L, "name", "tcp-test", "type", "tcp",
                "listenPort", firstPort, "status", 0, "config", "{\"port\":" + firstPort + "}");
        Map<String, Object> moved = Map.of("id", 4L, "name", "tcp-test", "type", "tcp",
                "listenPort", secondPort, "status", 1, "config", "{\"port\":" + secondPort + "}");
        when(mapper.selectListenerById(4L)).thenReturn(enabled, disabled, enabled, moved, null);

        lifecycle.refreshAfterNetworkChange(new NetworkChanged(4L, null, null, "tcp", firstPort));
        try (Socket ignored = new Socket(InetAddress.getLoopbackAddress(), firstPort)) { }

        lifecycle.refreshAfterNetworkChange(new NetworkChanged(4L, "tcp", firstPort, "tcp", firstPort));
        try (ServerSocket released = new ServerSocket(firstPort)) { }

        lifecycle.refreshAfterNetworkChange(new NetworkChanged(4L, "tcp", firstPort, "tcp", firstPort));
        lifecycle.refreshAfterNetworkChange(new NetworkChanged(4L, "tcp", firstPort, "tcp", secondPort));
        try (ServerSocket released = new ServerSocket(firstPort);
             Socket ignored = new Socket(InetAddress.getLoopbackAddress(), secondPort)) { }

        lifecycle.refreshAfterNetworkChange(new NetworkChanged(4L, "tcp", secondPort, null, null));
        try (ServerSocket released = new ServerSocket(secondPort)) { }
    }
}
