package com.scaffold.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.device.mapper.DeviceMapper;
import com.scaffold.business.device.mapper.DeviceThingModelMapper;
import com.scaffold.business.ingest.DeviceMetadataChanged;
import com.scaffold.business.ingest.InboundMetadataCache;
import com.scaffold.business.network.mapper.NetworkMapper;
import com.scaffold.business.network.service.NetworkChanged;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class InboundInvalidationTest {
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final InboundMetadataCache cache = new InboundMetadataCache(mock(NetworkMapper.class),
            mock(DeviceMapper.class), mock(DeviceThingModelMapper.class), redis, new ObjectMapper());

    @Test
    void evictsOldAndNewNetworkPortsAfterChange() {
        cache.onNetworkChange(new NetworkChanged(1L, "tcp", 5001, "udp", 5002));
        verify(redis).delete("scaffold:ingest:network:tcp:5001");
        verify(redis).delete("scaffold:ingest:network:udp:5002");
    }

    @Test
    void evictsEveryAffectedDeviceCode() {
        cache.onDeviceChange(new DeviceMetadataChanged(List.of("OLD", "NEW")));
        verify(redis).delete("scaffold:ingest:device:OLD");
        verify(redis).delete("scaffold:ingest:device:NEW");
    }
}
