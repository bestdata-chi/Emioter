package com.scaffold.business.network.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.ingest.InboundMessageService;
import com.scaffold.business.ingest.DeviceConnectionTracker;
import com.scaffold.business.network.mapper.NetworkMapper;
import io.netty.bootstrap.Bootstrap;
import io.netty.bootstrap.ServerBootstrap;
import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOption;
import io.netty.channel.group.ChannelGroup;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.channel.EventLoopGroup;
import io.netty.util.concurrent.DefaultEventExecutorGroup;
import io.netty.channel.FixedRecvByteBufAllocator;
import io.netty.channel.SimpleChannelInboundHandler;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.DatagramPacket;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.channel.socket.nio.NioServerSocketChannel;
import io.netty.handler.codec.DelimiterBasedFrameDecoder;
import io.netty.handler.codec.FixedLengthFrameDecoder;
import io.netty.handler.codec.LengthFieldBasedFrameDecoder;
import io.netty.util.CharsetUtil;
import io.netty.util.concurrent.GlobalEventExecutor;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.stereotype.Component;

import java.net.InetSocketAddress;
import java.util.HashMap;
import java.util.Map;

@Component
public class NetworkListenerLifecycle {
    private static final Logger log = LoggerFactory.getLogger(NetworkListenerLifecycle.class);
    private static final int MAX_TCP_FRAME_BYTES = 1024 * 1024;
    private final NetworkMapper mapper;
    private final ObjectMapper objectMapper;
    private final InboundMessageService inboundMessages;
    private final DeviceConnectionTracker connections;
    private final EventLoopGroup boss = new NioEventLoopGroup(1);
    private final EventLoopGroup workers = new NioEventLoopGroup();
    private final DefaultEventExecutorGroup messageWorkers = new DefaultEventExecutorGroup(4);
    private final Map<Long, Channel> channels = new HashMap<>();
    private final Map<Long, ChannelGroup> acceptedConnections = new HashMap<>();

    public NetworkListenerLifecycle(NetworkMapper mapper, ObjectMapper objectMapper,
            InboundMessageService inboundMessages, DeviceConnectionTracker connections) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.inboundMessages = inboundMessages;
        this.connections = connections;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void startConfiguredListeners() {
        connections.resetStaleConnections();
        for (Map<String, Object> row : mapper.selectEnabledTcpUdpListeners()) {
            refresh(row);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void refreshAfterNetworkChange(NetworkChanged change) {
        Long networkId = change.id();
        Map<String, Object> row = mapper.selectListenerById(networkId);
        if (row == null || !Integer.valueOf(1).equals(((Number) row.get("status")).intValue())
                || !("tcp".equals(row.get("type")) || "udp".equals(row.get("type")))) {
            stopListener(networkId);
            return;
        }
        refresh(row);
    }

    private synchronized void refresh(Map<String, Object> row) {
        Long id = ((Number) row.get("id")).longValue();
        stopListener(id);
        try {
            String type = String.valueOf(row.get("type"));
            int port = ((Number) row.get("listenPort")).intValue();
            JsonNode config = parse(row.get("config"));
            ChannelGroup clients = "tcp".equals(type) ? new DefaultChannelGroup(GlobalEventExecutor.INSTANCE) : null;
            Channel channel = "tcp".equals(type)
                    ? startTcp(row, config, port, clients)
                    : startUdp(row, config, port);
            channels.put(id, channel);
            if (clients != null) acceptedConnections.put(id, clients);
            log.info("Started {} network component '{}' (id={}) on port {}", type, row.get("name"), id, port);
        } catch (Exception ex) {
            log.error("Failed to start network component '{}' (id={})", row.get("name"), id, ex);
        }
    }

    private synchronized void stopListener(Long id) {
        Channel channel = channels.remove(id);
        if (channel != null) channel.close().syncUninterruptibly();
        ChannelGroup clients = acceptedConnections.remove(id);
        if (clients != null) clients.close().syncUninterruptibly();
    }

    private Channel startTcp(Map<String, Object> row, JsonNode config, int port, ChannelGroup clients) throws InterruptedException {
        return new ServerBootstrap().group(boss, workers).channel(NioServerSocketChannel.class)
                .childOption(ChannelOption.SO_KEEPALIVE, true)
                .childHandler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel channel) {
                        clients.add(channel);
                        addFrameDecoder(channel, config.path("framing"));
                        channel.pipeline().addLast(messageWorkers, new InboundHandler(row));
                    }
                }).bind(port).sync().channel();
    }

    private Channel startUdp(Map<String, Object> row, JsonNode config, int port) throws InterruptedException {
        int maxBytes = config.path("maxDatagramBytes").asInt(65507);
        Bootstrap bootstrap = new Bootstrap().group(workers).channel(NioDatagramChannel.class)
                .option(ChannelOption.SO_BROADCAST, false)
                .option(ChannelOption.RCVBUF_ALLOCATOR, new FixedRecvByteBufAllocator(maxBytes + 1))
                .handler(new ChannelInitializer<NioDatagramChannel>() {
                    @Override
                    protected void initChannel(NioDatagramChannel channel) {
                        channel.pipeline().addLast(messageWorkers, new SimpleChannelInboundHandler<DatagramPacket>() {
                            @Override
                            protected void channelRead0(ChannelHandlerContext context, DatagramPacket packet) {
                                int size = packet.content().readableBytes();
                                if (size > maxBytes) {
                                    log.warn("Dropped oversized UDP datagram for network component '{}' (id={}): {} > {} bytes",
                                            row.get("name"), row.get("id"), size, maxBytes);
                                    return;
                                }
                                int localPort = ((InetSocketAddress) context.channel().localAddress()).getPort();
                                byte[] bytes = new byte[size];
                                packet.content().getBytes(packet.content().readerIndex(), bytes);
                                inboundMessages.process("udp", localPort, bytes);
                            }
                        });
                    }
                });
        return bootstrap.bind(new InetSocketAddress(port)).sync().channel();
    }

    private void addFrameDecoder(SocketChannel channel, JsonNode framing) {
        String mode = framing.path("mode").asText("none");
        switch (mode) {
            case "delimiter" -> channel.pipeline().addLast(new DelimiterBasedFrameDecoder(
                    MAX_TCP_FRAME_BYTES, delimiter(framing.path("delimiter").asText())));
            case "fixed_length" -> channel.pipeline().addLast(
                    new FixedLengthFrameDecoder(framing.path("frameLength").asInt()));
            case "length_field" -> channel.pipeline().addLast(new LengthFieldBasedFrameDecoder(
                    MAX_TCP_FRAME_BYTES, framing.path("lengthFieldOffset").asInt(),
                    framing.path("lengthFieldLength").asInt(), 0, 0));
            case "none" -> { }
            default -> throw new IllegalArgumentException("Unsupported TCP framing mode: " + mode);
        }
    }

    private ByteBuf delimiter(String value) {
        String decoded = value.replace("\\r", "\r").replace("\\n", "\n").replace("\\t", "\t");
        return io.netty.buffer.Unpooled.copiedBuffer(decoded, CharsetUtil.UTF_8);
    }

    private JsonNode parse(Object raw) throws Exception {
        return raw instanceof JsonNode node ? node : objectMapper.readTree(String.valueOf(raw));
    }

    @PreDestroy
    public void stop() {
        for (Long id : channels.keySet().toArray(Long[]::new)) stopListener(id);
        messageWorkers.shutdownGracefully().syncUninterruptibly();
        workers.shutdownGracefully().syncUninterruptibly();
        boss.shutdownGracefully().syncUninterruptibly();
    }

    private final class InboundHandler extends SimpleChannelInboundHandler<ByteBuf> {
        private final Map<String, Object> network;

        private InboundHandler(Map<String, Object> network) { this.network = network; }

        @Override
        public void channelActive(ChannelHandlerContext context) throws Exception {
            String connectionId = context.channel().id().asLongText();
            long networkId = ((Number) network.get("id")).longValue();
            Map<String, Object> record = new HashMap<>();
            record.put("networkId", networkId);
            record.put("remoteIp", ((InetSocketAddress) context.channel().remoteAddress()).getAddress().getHostAddress());
            mapper.insertTcpConnection(record);
            connections.connected(connectionId, networkId, ((Number) record.get("id")).longValue());
            super.channelActive(context);
        }

        @Override
        protected void channelRead0(ChannelHandlerContext context, ByteBuf frame) {
            int localPort = ((InetSocketAddress) context.channel().localAddress()).getPort();
            byte[] bytes = new byte[frame.readableBytes()];
            frame.getBytes(frame.readerIndex(), bytes);
            connections.deviceReported(inboundMessages.identifyDevice("tcp", localPort, bytes));
            inboundMessages.process("tcp", localPort, bytes);
        }

        @Override
        public void channelInactive(ChannelHandlerContext context) throws Exception {
            connections.disconnected(context.channel().id().asLongText());
            super.channelInactive(context);
        }

        @Override
        public void exceptionCaught(ChannelHandlerContext context, Throwable cause) {
            log.warn("TCP connection error for network component '{}' (id={}): {}",
                    network.get("name"), network.get("id"), cause.toString());
            context.close();
        }
    }

}
