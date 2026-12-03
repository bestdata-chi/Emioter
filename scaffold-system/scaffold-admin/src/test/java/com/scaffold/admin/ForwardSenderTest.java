package com.scaffold.admin;

import com.scaffold.business.forward.engine.ForwardFlow;
import com.scaffold.business.forward.engine.ForwardSender;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class ForwardSenderTest {
    private final ForwardSender sender = new ForwardSender();
    private final byte[] payload = "{\"deviceCode\":\"D-1\",\"value\":3.2}".getBytes(StandardCharsets.UTF_8);

    @Test
    void sendsOriginalJsonOverTcp() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 10, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(3000);
            sender.send(new ForwardFlow.Target(1L, "TCP目标", "tcp", "127.0.0.1", server.getLocalPort(), null, null), payload);
            try (Socket socket = server.accept()) {
                assertThat(socket.getInputStream().readAllBytes()).isEqualTo(payload);
            }
        }
    }

    @Test
    void sendsOriginalJsonOverUdp() throws Exception {
        try (DatagramSocket socket = new DatagramSocket(0, InetAddress.getLoopbackAddress())) {
            socket.setSoTimeout(3000);
            sender.send(new ForwardFlow.Target(1L, "UDP目标", "udp", "127.0.0.1", socket.getLocalPort(), null, null), payload);
            DatagramPacket packet = new DatagramPacket(new byte[256], 256);
            socket.receive(packet);
            assertThat(java.util.Arrays.copyOf(packet.getData(), packet.getLength())).isEqualTo(payload);
        }
    }

    @Test
    void postsOriginalJsonToHttpTarget() throws Exception {
        AtomicReference<String> received = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ingest", exchange -> {
            received.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/ingest";
            sender.send(new ForwardFlow.Target(1L, "HTTP目标", "http", null, null, url, null), payload);
            assertThat(received.get()).isEqualTo(new String(payload, StandardCharsets.UTF_8));
        } finally {
            server.stop(0);
        }
    }
}
