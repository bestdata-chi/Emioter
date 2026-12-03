package com.scaffold.business.forward.engine;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/** 每次发送使用独立连接，单个目标故障不会影响其他目标。 */
@Component
public class ForwardSender {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public void send(ForwardFlow.Target target, byte[] payload) throws IOException, InterruptedException {
        switch (target.protocol()) {
            case "tcp" -> sendTcp(target, payload);
            case "udp" -> sendUdp(target, payload);
            case "http" -> sendHttp(target, payload);
            default -> throw new IOException("不支持的转发方式：" + target.protocol());
        }
    }

    private void sendTcp(ForwardFlow.Target target, byte[] payload) throws IOException {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(target.ip(), target.port()), 5000);
            socket.setSoTimeout(5000);
            socket.getOutputStream().write(payload);
            socket.getOutputStream().flush();
        }
    }

    private void sendUdp(ForwardFlow.Target target, byte[] payload) throws IOException {
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.send(new DatagramPacket(payload, payload.length,
                    new InetSocketAddress(target.ip(), target.port())));
        }
    }

    private void sendHttp(ForwardFlow.Target target, byte[] payload) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(target.apiUrl())).timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofByteArray(payload)).build();
        HttpResponse<Void> response = http.send(request, HttpResponse.BodyHandlers.discarding());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IOException("HTTP 接收方返回状态码 " + response.statusCode());
        }
    }

    public static String address(ForwardFlow.Target target) {
        if ("http".equals(target.protocol())) return target.apiUrl();
        String ip = target.ip().contains(":") ? "[" + target.ip() + "]" : target.ip();
        return ip + ":" + target.port();
    }
}
