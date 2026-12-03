package com.scaffold.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.forward.engine.ForwardRuleCache;
import com.scaffold.business.forward.mapper.ForwardMapper;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.notNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ForwardRuleCacheTest {
    private final ForwardMapper mapper = mock(ForwardMapper.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final ForwardRuleCache cache = new ForwardRuleCache(mapper, redis, new ObjectMapper());

    @Test
    void cachesEmptyRouteForOneHour() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get("scaffold:forward:device:v2:9")).thenReturn(null, "[]");
        when(mapper.selectEnabledRulesByDevice(9L)).thenReturn(List.of());
        when(mapper.selectEnabledTargets()).thenReturn(List.of());

        assertThat(cache.findEnabled(9L)).isEmpty();
        assertThat(cache.findEnabled(9L)).isEmpty();

        verify(mapper, times(1)).selectEnabledRulesByDevice(9L);
        verify(values).set(eq("scaffold:forward:device:v2:9"), eq("[]"), eq(Duration.ofSeconds(3600)));
    }

    @Test
    void routeContainsOnlyBoundEnabledTargets() {
        when(redis.opsForValue()).thenReturn(values);
        when(mapper.selectEnabledRulesByDevice(9L)).thenReturn(List.of(Map.of(
                "id", "rule-1", "name", "规则", "code", "code-1", "targetIds", "[1]")));
        when(mapper.selectEnabledTargets()).thenReturn(List.of(Map.of(
                "id", 1L, "name", "目标", "protocol", "udp", "ip", "127.0.0.1", "port", 9000)));

        assertThat(cache.findEnabled(9L)).singleElement().satisfies(rule -> {
            assertThat(rule.id()).isEqualTo("rule-1");
            assertThat(rule.targets()).singleElement().satisfies(target -> assertThat(target.port()).isEqualTo(9000));
        });
        verify(values).set(eq("scaffold:forward:device:v2:9"), notNull(), eq(Duration.ofSeconds(3600)));
    }

    /** 报文结尾符必须随快照一起缓存，否则命中缓存时会静默退回「不追加换行」。 */
    @Test
    void keepsSuffixInCachedSnapshot() throws Exception {
        when(redis.opsForValue()).thenReturn(values);
        when(mapper.selectEnabledRulesByDevice(9L)).thenReturn(List.of(Map.of(
                "id", "rule-3", "name", "规则", "code", "code-3", "targetIds", "[5]")));
        when(mapper.selectEnabledTargets()).thenReturn(List.of(Map.of(
                "id", 5L, "name", "目标", "protocol", "tcp", "ip", "10.21.135.52", "port", 5511,
                "suffix", "lf")));

        assertThat(cache.findEnabled(9L)).singleElement()
                .satisfies(rule -> assertThat(rule.targets()).singleElement()
                        .satisfies(target -> assertThat(target.suffix()).isEqualTo("lf")));
        verify(values).set(eq("scaffold:forward:device:v2:9"), argThat(s -> s.contains("\"suffix\":\"lf\"")),
                eq(Duration.ofSeconds(3600)));
    }

    /** JSON 列经驱动可能返回字符串，端口与 ID 都要能解析，不能强转 Number。 */
    @Test
    void acceptsStringValuesFromJsonColumns() {
        when(redis.opsForValue()).thenReturn(values);
        when(mapper.selectEnabledRulesByDevice(9L)).thenReturn(List.of(Map.of(
                "id", "rule-2", "name", "规则", "code", "code-2", "targetIds", "[\"7\"]")));
        when(mapper.selectEnabledTargets()).thenReturn(List.of(Map.of(
                "id", "7", "name", "目标", "protocol", "tcp", "ip", "127.0.0.1", "port", "9000")));

        assertThat(cache.findEnabled(9L)).singleElement().satisfies(rule ->
                assertThat(rule.targets()).singleElement().satisfies(target -> {
                    assertThat(target.id()).isEqualTo(7L);
                    assertThat(target.port()).isEqualTo(9000);
                }));
    }
}
