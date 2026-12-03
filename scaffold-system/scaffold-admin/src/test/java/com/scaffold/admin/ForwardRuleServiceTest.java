package com.scaffold.admin;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.device.mapper.DeviceMapper;
import com.scaffold.business.forward.domain.dto.ForwardRuleWriteRequest;
import com.scaffold.business.forward.engine.ForwardConfigChanged;
import com.scaffold.business.forward.mapper.ForwardMapper;
import com.scaffold.business.forward.service.ForwardRuleService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ForwardRuleServiceTest {
    private final ForwardMapper mapper = mock(ForwardMapper.class);
    private final DeviceMapper devices = mock(DeviceMapper.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ForwardRuleService service = new ForwardRuleService(mapper, devices, new ObjectMapper(), events);

    @Test
    void createsUuidAndMixedThirtyTwoCharacterCode() {
        service.create(new ForwardRuleWriteRequest("市平台上报", 0, null, List.of(), List.of()));

        ArgumentCaptor<Map<String, Object>> row = ArgumentCaptor.forClass(Map.class);
        verify(mapper).insertRule(row.capture(), eq("system"));
        assertThat(row.getValue().get("id")).asString().matches("[0-9a-f-]{36}");
        assertThat(row.getValue().get("code")).asString()
                .matches("[A-Za-z0-9]{32}").containsPattern("[A-Za-z]").containsPattern("[0-9]");
        assertThat(row.getValue().get("deviceIds")).isEqualTo("[]");
        assertThat(row.getValue().get("targetIds")).isEqualTo("[]");
    }

    @Test
    void deletingDeviceBindingEvictsAffectedRoute() {
        when(mapper.selectRulesByDevice(1L)).thenReturn(List.of(Map.of("id", "rule-1", "deviceIds", "[1, 2]")));

        service.removeDevice(1L);

        verify(mapper).updateRuleDevices("rule-1", "[2]", "system");
        ArgumentCaptor<ForwardConfigChanged> event = ArgumentCaptor.forClass(ForwardConfigChanged.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().deviceIds()).containsExactly(1L);
    }
}
