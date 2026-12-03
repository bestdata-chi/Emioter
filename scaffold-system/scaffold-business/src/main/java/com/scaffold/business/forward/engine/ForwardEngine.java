package com.scaffold.business.forward.engine;

import com.fasterxml.jackson.databind.JsonNode;
import com.scaffold.business.forward.mapper.ForwardMapper;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;

/** 收包线程只解析路由并入队；forward-dispatch 单线程逐规则、逐目标发送并记录结果。 */
@Service
public class ForwardEngine {
    private static final Logger log = LoggerFactory.getLogger(ForwardEngine.class);
    private final ForwardRuleCache cache;
    private final ForwardSender sender;
    private final ForwardMapper mapper;
    private final LinkedBlockingQueue<Message> queue = new LinkedBlockingQueue<>(10000);
    private final Thread worker;

    public ForwardEngine(ForwardRuleCache cache, ForwardSender sender, ForwardMapper mapper) {
        this.cache = cache;
        this.sender = sender;
        this.mapper = mapper;
        this.worker = new Thread(this::consume, "forward-dispatch");
        this.worker.setDaemon(true);
        this.worker.start();
    }

    public void onMessage(long deviceId, String deviceCode, JsonNode payload) {
        try {
            List<ForwardFlow.Rule> rules = cache.findEnabled(deviceId);
            if (rules.isEmpty()) return;
            Message message = new Message(deviceId, deviceCode, payload.toString(), rules);
            if (!queue.offer(message)) log.error("Forward queue full; device {} report was not forwarded", deviceId);
        } catch (RuntimeException ex) {
            log.error("Could not enqueue forward report for device {}", deviceId, ex);
        }
    }

    private void consume() {
        while (!Thread.currentThread().isInterrupted()) {
            try {
                dispatch(queue.take());
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException ex) {
                log.error("Forward dispatch failed", ex);
            }
        }
    }

    private void dispatch(Message message) {
        byte[] body = message.payload().getBytes(StandardCharsets.UTF_8);
        for (ForwardFlow.Rule rule : message.rules()) {
            boolean touched = false;
            for (ForwardFlow.Target target : rule.targets()) {
                long started = System.nanoTime();
                String error = null;
                byte[] payload = ForwardFlow.withSuffix(body, target.suffix());
                try {
                    sender.send(target, payload);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    error = "转发线程已停止";
                } catch (Exception ex) {
                    error = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                }
                long duration = (System.nanoTime() - started) / 1_000_000;
                writeRecord(message, rule, target, error, duration);
                touched = true;
                if (Thread.currentThread().isInterrupted()) return;
            }
            if (touched) {
                try {
                    mapper.touchRule(rule.id());
                } catch (RuntimeException ex) {
                    log.warn("Could not update last forwarding time for rule {}", rule.id(), ex);
                }
            }
        }
    }

    private void writeRecord(Message message, ForwardFlow.Rule rule, ForwardFlow.Target target,
            String error, long duration) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("ruleId", rule.id());
        row.put("ruleName", rule.name());
        row.put("ruleCode", rule.code());
        row.put("deviceId", message.deviceId());
        row.put("deviceCode", message.deviceCode());
        row.put("targetId", target.id());
        row.put("targetName", target.name());
        row.put("protocol", target.protocol());
        row.put("targetAddress", ForwardSender.address(target));
        row.put("payload", message.payload());
        row.put("status", error == null ? 1 : 0);
        row.put("errorMsg", error == null ? null : error.substring(0, Math.min(error.length(), 1000)));
        row.put("durationMs", duration);
        try {
            mapper.insertRecord(row);
        } catch (RuntimeException ex) {
            log.error("Could not write forward record: rule={} target={}", rule.id(), target.id(), ex);
        }
    }

    @PreDestroy
    public void shutdown() {
        worker.interrupt();
    }

    private record Message(long deviceId, String deviceCode, String payload, List<ForwardFlow.Rule> rules) { }
}
