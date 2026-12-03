package com.scaffold.admin;

import com.bestdata.em.tsoss.api.TimeSeriesClient;
import com.scaffold.common.exception.BusinessException;
import com.scaffold.business.device.domain.dto.DeviceWriteRequest;
import com.scaffold.business.device.mapper.DeviceMapper;
import com.scaffold.business.device.mapper.DeviceThingModelMapper;
import com.scaffold.business.network.mapper.NetworkMapper;
import com.scaffold.business.device.service.DeviceService;
import com.scaffold.business.forward.service.ForwardRuleService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import com.scaffold.business.ingest.DeviceMetadataChanged;

import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeviceServiceTest {
    private final DeviceMapper mapper = mock(DeviceMapper.class);
    private final DeviceThingModelMapper thingModelMapper = mock(DeviceThingModelMapper.class);
    private final NetworkMapper networkMapper = mock(NetworkMapper.class);
    private final ForwardRuleService forwardRules = mock(ForwardRuleService.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final DeviceService service = new DeviceService(mapper, thingModelMapper, networkMapper,
            mock(com.scaffold.business.device.mapper.DeviceGroupMapper.class), forwardRules, events,
            mock(TimeSeriesClient.class));

    @Test
    void createsDeviceWithStableRandomQrToken() {
        when(networkMapper.selectOption(1L)).thenReturn(1L);
        doAnswer(invocation -> {
            ((Map<String, Object>) invocation.getArgument(0)).put("id", 42L);
            return 1;
        }).when(mapper).insert(any(), eq("system"));

        assertThat(service.create(request()).id()).isEqualTo(42L);
        ArgumentCaptor<Map<String, Object>> row = ArgumentCaptor.forClass(Map.class);
        verify(mapper).insert(row.capture(), eq("system"));
        assertThat(row.getValue().get("qrToken")).asString().matches("[0-9a-f-]{36}");
        assertThat(row.getValue().get("deviceCode")).isEqualTo("DEV-001");
    }

    @Test
    void rejectsDuplicateCodeBeforeWriting() {
        when(networkMapper.selectOption(1L)).thenReturn(1L);
        when(mapper.countCode("DEV-001", null)).thenReturn(1L);
        assertThatThrownBy(() -> service.create(request())).isInstanceOf(BusinessException.class)
                .hasMessage("设备编号已存在");
    }

    @Test
    void rejectsDuplicateCodeOnEditBeforeWriting() {
        when(networkMapper.selectOption(1L)).thenReturn(1L);
        when(mapper.countCode("DEV-001", 42L)).thenReturn(1L);
        assertThatThrownBy(() -> service.update(42L, request())).isInstanceOf(BusinessException.class)
                .hasMessage("设备编号已存在");
    }

    @Test
    void changingDeviceCodeEvictsBothCodes() {
        when(networkMapper.selectOption(1L)).thenReturn(1L);
        when(mapper.selectCodeById(42L)).thenReturn("OLD");
        when(mapper.update(eq(42L), any(), eq("system"))).thenReturn(1);

        service.update(42L, request());

        verify(events).publishEvent(new DeviceMetadataChanged(java.util.Arrays.asList("OLD", "DEV-001")));
    }

    @Test
    void deletingDeviceDetachesForwardingRules() {
        when(mapper.selectCodeById(42L)).thenReturn("DEV-001");
        when(mapper.softDelete(42L, "system")).thenReturn(1);

        service.delete(42L);

        verify(forwardRules).removeDevice(42L);
    }

    @Test
    void rejectsDeletedDeviceAndInvalidQrToken() {
        assertThatThrownBy(() -> service.publicDetail("bad")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.delete(7L)).isInstanceOf(BusinessException.class)
                .hasMessage("设备不存在或已删除");
    }

    private DeviceWriteRequest request() {
        return new DeviceWriteRequest(" DEV-001 ", "一号设备", "温湿度", "T-1", "厂商", "SN-1",
                "一层", LocalDate.of(2026, 11, 12), 1, null, 1L, null);
    }
}
