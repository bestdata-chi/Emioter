package com.scaffold.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.device.mapper.DeviceMapper;
import com.scaffold.business.device.mapper.DeviceThingModelMapper;
import com.scaffold.business.ingest.InboundMetadataCache;
import com.scaffold.business.network.mapper.NetworkMapper;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InboundMetadataCacheTest {
    private final NetworkMapper networks = mock(NetworkMapper.class);
    private final DeviceMapper devices = mock(DeviceMapper.class);
    private final DeviceThingModelMapper models = mock(DeviceThingModelMapper.class);
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final InboundMetadataCache cache = new InboundMetadataCache(networks, devices, models, redis, new ObjectMapper());

    @Test
    void cachesUnknownPortAsNullForOneHour() {
        String key = "scaffold:ingest:network:tcp:5520";
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(key)).thenReturn(null, "null");
        when(networks.selectEnabledByPort("tcp", 5520)).thenReturn(null);

        assertThat(cache.findNetwork("tcp", 5520)).isNull();
        assertThat(cache.findNetwork("tcp", 5520)).isNull();

        verify(networks, times(1)).selectEnabledByPort("tcp", 5520);
        verify(values).set(key, "null", Duration.ofSeconds(3600));
    }

    @Test
    void cachesNetworkMetadataWithoutItsConfiguration() {
        String key = "scaffold:ingest:network:udp:5521";
        when(redis.opsForValue()).thenReturn(values);
        when(values.get(key)).thenReturn(null, "{\"id\":7,\"name\":\"rain\",\"type\":\"udp\",\"port\":5521,\"protocol\":\"json_passthrough\"}");
        when(networks.selectEnabledByPort("udp", 5521)).thenReturn(Map.of(
                "id", 7L, "name", "rain", "type", "udp", "listenPort", 5521,
                "protocol", "json_passthrough"));

        assertThat(cache.findNetwork("udp", 5521).id()).isEqualTo(7L);
        assertThat(cache.findNetwork("udp", 5521).protocol()).isEqualTo("json_passthrough");
        verify(networks, times(1)).selectEnabledByPort("udp", 5521);
        verify(values).set(org.mockito.ArgumentMatchers.eq(key), org.mockito.ArgumentMatchers.notNull(),
                org.mockito.ArgumentMatchers.eq(Duration.ofSeconds(3600)));
    }

    @Test
    void loadsOnlyBoundNumericLeavesWithFullStructPaths() {
        when(redis.opsForValue()).thenReturn(values);
        when(devices.selectInboundByCode("D-1")).thenReturn(Map.of(
                "id", 9L, "deviceCode", "D-1", "networkId", 7L, "status", 1));
        when(models.selectInboundFields(9L)).thenReturn(List.of(
                Map.of("id", 10L, "parentId", 0L, "code", "weather", "dataType", "struct", "sourceType", "report"),
                Map.of("id", 11L, "parentId", 10L, "code", "rain", "dataType", "struct", "sourceType", "report"),
                Map.of("id", 12L, "parentId", 11L, "code", "hourly", "dataType", "number", "sourceType", "report")));

        InboundMetadataCache.DeviceInfo device = cache.findDevice("D-1");

        assertThat(device.networkId()).isEqualTo(7L);
        assertThat(device.fields()).hasSize(1);
        assertThat(device.fields().get(0).path()).containsExactly("weather", "rain", "hourly");
        verify(values).set(org.mockito.ArgumentMatchers.eq("scaffold:ingest:device:D-1"),
                org.mockito.ArgumentMatchers.notNull(), org.mockito.ArgumentMatchers.eq(Duration.ofSeconds(3600)));
    }
}
