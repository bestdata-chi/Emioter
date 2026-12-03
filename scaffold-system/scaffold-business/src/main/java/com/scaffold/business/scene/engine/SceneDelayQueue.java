package com.scaffold.business.scene.engine;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 延时动作队列：动作投递到 Redis ZSet（score = 到期时间戳），由调度器每秒取到期项执行。
 * 队列在 Redis 中持久化，应用重启后未到期/未执行的动作不会丢。
 */
@Component
public class SceneDelayQueue {
    private static final Logger log = LoggerFactory.getLogger(SceneDelayQueue.class);
    private static final String KEY = "scaffold:scene:delay";
    private static final int BATCH = 20;

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private Consumer<Task> runner;

    public SceneDelayQueue(StringRedisTemplate redis, ObjectMapper json) {
        this.redis = redis;
        this.json = json;
    }

    /** 到期任务：动作 + 触发时的运行时变量快照（重启后仍能还原告警/通知内容）。 */
    public record Task(String id, long sceneId, long actionId, Map<String, String> vars, long dueAt, String source) {
    }

    /** 由引擎注册执行回调，避免引擎与队列互相构造依赖。 */
    public void setRunner(Consumer<Task> runner) {
        this.runner = runner;
    }

    public void schedule(long sceneId, long actionId, Map<String, String> vars, int delaySeconds, String source) {
        Task task = new Task(UUID.randomUUID().toString(), sceneId, actionId, Map.copyOf(vars),
                System.currentTimeMillis() + delaySeconds * 1000L, source);
        try {
            redis.opsForZSet().add(KEY, json.writeValueAsString(task), task.dueAt());
        } catch (DataAccessException | IllegalArgumentException ex) {
            log.error("Scene delay action enqueue failed: scene={} action={}", sceneId, actionId, ex);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            log.error("Scene delay action serialization failed: scene={} action={}", sceneId, actionId, ex);
        }
    }

    /** 取到期任务并执行；同一成员只允许一个线程移除成功，避免重复执行。 */
    public void drain() {
        if (runner == null) return;
        Set<String> due;
        try {
            due = redis.opsForZSet().rangeByScore(KEY, 0, System.currentTimeMillis(), 0, BATCH);
        } catch (DataAccessException ex) {
            log.warn("Scene delay queue read failed: {}", ex.toString());
            return;
        }
        if (due == null || due.isEmpty()) return;
        for (String member : due) {
            Long removed;
            try {
                removed = redis.opsForZSet().remove(KEY, member);
            } catch (DataAccessException ex) {
                log.warn("Scene delay queue pop failed: {}", ex.toString());
                return;
            }
            if (removed == null || removed == 0) continue;
            try {
                runner.accept(json.readValue(member, Task.class));
            } catch (Exception ex) {
                log.error("Scene delay action execution failed: {}", ex.toString(), ex);
            }
        }
    }

    /** 队列积压量，便于排障。 */
    public long size() {
        try {
            Long size = redis.opsForZSet().zCard(KEY);
            return size == null ? 0 : size;
        } catch (DataAccessException ex) {
            return -1;
        }
    }
}
