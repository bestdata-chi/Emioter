package com.scaffold.admin;

import com.scaffold.common.exception.BusinessException;
import com.scaffold.business.device.domain.dto.DeviceThingModelWriteRequest;
import com.scaffold.business.device.mapper.DeviceThingModelMapper;
import com.scaffold.business.device.service.DeviceThingModelService;
import com.scaffold.business.ingest.DeviceMetadataChanged;
import com.scaffold.business.thingmodel.mapper.ThingModelMapper;
import com.scaffold.business.thingmodel.service.ThingModelFormula;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeviceModelCacheTest {
    private final DeviceThingModelMapper mapper = mock(DeviceThingModelMapper.class);
    private final ThingModelMapper models = mock(ThingModelMapper.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final DeviceThingModelService service = new DeviceThingModelService(mapper, models, events,
            new ThingModelFormula());

    @Test
    void changingBoundModelsInvalidatesDeviceMetadata() {
        when(mapper.selectDevice(8L)).thenReturn(Map.of("id", 8L, "deviceCode", "D-8"));
        when(models.selectRootId(3L)).thenReturn(3L);
        when(mapper.selectInboundFields(8L)).thenReturn(List.of());

        service.save(8L, new DeviceThingModelWriteRequest(List.of(3L)));

        verify(events).publishEvent(new DeviceMetadataChanged(List.of("D-8")));
    }

    @Test
    void rejectsCalculatedModelWhenAReportDependencyIsNotBound() {
        when(mapper.selectDevice(8L)).thenReturn(Map.of("id", 8L, "deviceCode", "D-8"));
        when(models.selectRootId(9L)).thenReturn(9L);
        when(mapper.selectInboundFields(8L)).thenReturn(List.of(
                Map.of("id", 10L, "parentId", 0L, "code", "total", "name", "合计",
                        "dataType", "number", "sourceType", "calculated", "formula", "a + b"),
                Map.of("id", 11L, "parentId", 0L, "code", "a", "name", "A",
                        "dataType", "number", "sourceType", "report")));

        assertThatThrownBy(() -> service.save(8L, new DeviceThingModelWriteRequest(List.of(9L))))
                .isInstanceOf(BusinessException.class).hasMessageContaining("依赖的物模型「b」也需绑定");
        verify(events, never()).publishEvent(DeviceMetadataChanged.class);
    }
}
