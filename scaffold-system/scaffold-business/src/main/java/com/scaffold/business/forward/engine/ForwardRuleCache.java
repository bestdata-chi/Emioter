package com.scaffold.business.forward.engine;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.forward.mapper.ForwardMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Duration;
import java.util.List;

/** 设备到启用转发路由的 Redis 缓存，TTL 3600 秒；空路由也缓存，避免空库查询。 */
@Service
public class ForwardRuleCache {
    private static final Logger log = LoggerFactory.getLogger(ForwardRuleCache.class);
    private static final Duration TTL = Duration.ofSeconds(3600);
    /**
     * key 带结构版本：快照是 Target/Rule 的 JSON，字段增删后旧快照反序列化只会把新字段留成 null，
     * 不会报错，导致配置静默失效（suffix 就是这样丢过一轮）。改字段定义时必须同步升 vN。
     */
    private static final String KEY = "scaffold:forward:device:v2:";
    private final ForwardMapper mapper;
    private final StringRedisTemplate redis;
    private final ObjectMapper json;

    public ForwardRuleCache(ForwardMapper mapper, StringRedisTemplate redis, ObjectMapper json) {
        this.mapper = mapper;
        this.redis = redis;
        this.json = json;
    }

    public List<ForwardFlow.Rule> findEnabled(long deviceId) {
        String key = KEY + deviceId;
        try {
            String cached = redis.opsForValue().get(key);
            if (cached != null) return List.of(json.readValue(cached, ForwardFlow.Rule[].class));
        } catch (DataAccessException | JsonProcessingException ex) {
            log.warn("Forward route cache read failed for device {}: {}", deviceId, ex.toString());
        }
        List<ForwardFlow.Rule> plans = ForwardFlow.plans(json, mapper.selectEnabledRulesByDevice(deviceId),
                mapper.selectEnabledTargets());
        try {
            redis.opsForValue().set(key, json.writeValueAsString(plans), TTL);
        } catch (DataAccessException | JsonProcessingException ex) {
            log.warn("Forward route cache write failed for device {}: {}", deviceId, ex.toString());
        }
        return plans;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onChanged(ForwardConfigChanged change) {
        for (Long deviceId : change.deviceIds()) {
            try {
                redis.delete(KEY + deviceId);
            } catch (DataAccessException ex) {
                log.warn("Forward route cache eviction failed for device {}: {}", deviceId, ex.toString());
            }
        }
    }
}
