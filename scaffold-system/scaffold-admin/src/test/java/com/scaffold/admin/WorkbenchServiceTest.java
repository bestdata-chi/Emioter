package com.scaffold.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.dashboard.service.WorkbenchService;
import com.scaffold.business.device.mapper.DeviceMapper;
import com.scaffold.business.device.mapper.DeviceThingModelMapper;
import com.scaffold.business.device.service.DeviceService;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WorkbenchServiceTest {
    private final DeviceMapper devices = mock(DeviceMapper.class);
    private final DeviceThingModelMapper fields = mock(DeviceThingModelMapper.class);
    private final DeviceService deviceService = mock(DeviceService.class);
    @SuppressWarnings("unchecked")
    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final WorkbenchService service = new WorkbenchService(devices, fields, deviceService, redis,
            new ObjectMapper());

    @Test
    void classifiesReadingAgainstRange() {
        BigDecimal min = new BigDecimal("2");
        BigDecimal max = new BigDecimal("10");
        assertThat(WorkbenchService.state(null, min, max)).isEqualTo("off");
        assertThat(WorkbenchService.state("11", min, max)).isEqualTo("bad");
        assertThat(WorkbenchService.state("1", min, max)).isEqualTo("bad");
        assertThat(WorkbenchService.state("9.5", min, max)).isEqualTo("warn");
        assertThat(WorkbenchService.state("5", min, max)).isEqualTo("ok");
        assertThat(WorkbenchService.state("abc", min, max)).isEqualTo("off");
    }

    @Test
    void returnsDeviceRowsWhenTimeSeriesUnavailable() {
        when(devices.selectPage(null, null, null, null, 0, 50))
                .thenReturn(List.of(Map.of("id", 1L, "deviceCode", "WL-01", "deviceName", "水位计")));
        when(fields.selectWorkbenchFields(1L)).thenReturn(List.of(field()));
        when(deviceService.getThingModelNowData(1L)).thenThrow(new IllegalStateException("tsdb down"));
        when(redis.opsForValue()).thenReturn(values);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) service.measurements().get("rows");

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("deviceName")).isEqualTo("水位计");
        @SuppressWarnings("unchecked")
        Map<String, Object> field = (Map<String, Object>) rows.get(0).get("field");
        assertThat(field.get("state")).isEqualTo("off");
        assertThat(field.get("value")).isNull();
        verify(values).set(eq("scaffold:workbench:measurements"), any(), any(Duration.class));
    }

    @Test
    void usesCachedSnapshotWithoutQueryingDatabase() {
        when(redis.opsForValue()).thenReturn(values);
        when(values.get("scaffold:workbench:measurements")).thenReturn("{\"rows\":[],\"cachedAt\":1}");

        assertThat(service.measurements().get("cachedAt")).isEqualTo(1);
        verify(devices, never()).selectPage(any(), any(), any(), any(), anyInt(), anyInt());
    }

    private Map<String, Object> field() {
        return Map.of("id", 5L, "parentId", 0L, "code", "high", "name", "水深", "dataType", "number",
                "sourceType", "report", "unit", "mm", "minValue", new BigDecimal("2"),
                "maxValue", new BigDecimal("10"), "stepValue", new BigDecimal("0.01"));
    }
}
