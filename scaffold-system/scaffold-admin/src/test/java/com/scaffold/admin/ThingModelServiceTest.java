package com.scaffold.admin;

import com.scaffold.common.exception.BusinessException;
import com.scaffold.business.thingmodel.domain.dto.CalculationValidateRequest;
import com.scaffold.business.thingmodel.domain.dto.ThingModelWriteRequest;
import com.scaffold.business.thingmodel.mapper.ThingModelMapper;
import com.scaffold.business.device.mapper.DeviceThingModelMapper;
import com.scaffold.business.thingmodel.service.ThingModelFormula;
import com.scaffold.business.thingmodel.service.ThingModelService;
import com.scaffold.business.ingest.DeviceMetadataChanged;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ThingModelServiceTest {
    private final ThingModelMapper mapper = mock(ThingModelMapper.class);
    private final DeviceThingModelMapper deviceThingModelMapper = mock(DeviceThingModelMapper.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final ThingModelService service = new ThingModelService(mapper, deviceThingModelMapper,
            events, new ThingModelFormula());

    @BeforeEach
    void noCalculationOptionsByDefault() {
        when(mapper.selectCalculationRows()).thenReturn(List.of());
    }

    @Test
    void updatingBoundModelInvalidatesAffectedDevices() {
        when(mapper.selectRootId(1L)).thenReturn(1L);
        when(mapper.updateRoot(eq(1L), any(), eq("system"))).thenReturn(1);
        when(deviceThingModelMapper.selectDeviceCodesByRoot(1L)).thenReturn(List.of("D-1", "D-2"));

        service.update(1L, number("rain"));

        verify(events).publishEvent(new DeviceMetadataChanged(List.of("D-1", "D-2")));
    }

    @Test
    void savesNestedStructuresWithNumericLeaves() {
        AtomicLong ids = new AtomicLong(10);
        doAnswer(call -> {
            @SuppressWarnings("unchecked")
            Map<String, Object> row = call.getArgument(2);
            row.put("id", ids.incrementAndGet());
            return 1;
        }).when(mapper).insert(anyLong(), anyLong(), any(), eq("system"));

        ThingModelWriteRequest tree = struct("environment", List.of(
                struct("climate", List.of(number("temperature"), number("humidity")))));
        assertThat(service.create(tree).id()).isEqualTo(11L);
        verify(mapper).setRootId(11L);
        verify(mapper, times(4)).insert(anyLong(), anyLong(), any(), eq("system"));
    }

    @Test
    void rejectsEmptyStructureAndDuplicateSiblingCode() {
        assertThatThrownBy(() -> service.create(struct("empty", List.of())))
                .isInstanceOf(BusinessException.class).hasMessageContaining("至少需要一个数字叶子节点");
        assertThatThrownBy(() -> service.create(struct("root", List.of(number("voltage"), number("VOLTAGE")))))
                .isInstanceOf(BusinessException.class).hasMessageContaining("同级编码重复");
    }

    @Test
    void rejectsNonNumericTerminalAndInvalidFixedValue() {
        ThingModelWriteRequest invalid = new ThingModelWriteRequest("text", "文本", "string", null, "report", null,
                null, null, null, null, null, null, "r", false, 0, null, List.of());
        assertThatThrownBy(() -> service.create(struct("root", List.of(invalid))))
                .isInstanceOf(BusinessException.class).hasMessageContaining("仅支持数字或结构体");
        ThingModelWriteRequest fixed = new ThingModelWriteRequest("pressure", "压力", "number", "double", "fixed",
                new BigDecimal("12"), null, "Pa", "帕", BigDecimal.ZERO, new BigDecimal("10"), null,
                "r", false, 0, null, List.of());
        assertThatThrownBy(() -> service.create(fixed)).isInstanceOf(BusinessException.class)
                .hasMessageContaining("固定值超出取值范围");
    }

    @Test
    void evaluatesCalculationWithConfiguredModelReferences() {
        when(mapper.selectCalculationRows()).thenReturn(List.of(
                Map.of("id", 1L, "rootId", 1L, "parentId", 0L, "code", "a", "name", "A",
                        "dataType", "number", "sourceType", "report"),
                Map.of("id", 2L, "rootId", 2L, "parentId", 0L, "code", "b", "name", "B",
                        "dataType", "number", "sourceType", "report")));
        Map<String, Object> result = service.validateCalculation(
                new CalculationValidateRequest("square(a) + b", Map.of("a", new BigDecimal("3"), "b", BigDecimal.ONE)));
        assertThat((BigDecimal) result.get("result")).isEqualByComparingTo("10");
        assertThatThrownBy(() -> service.validateCalculation(
                new CalculationValidateRequest("a + 2", Map.of("a", BigDecimal.ONE))))
                .isInstanceOf(BusinessException.class).hasMessageContaining("固定系数");
    }

    @Test
    void listsCreatedReportAndFixedModelsAsCalculationOptions() {
        when(mapper.selectCalculationRows()).thenReturn(List.of(
                Map.of("id", 1L, "rootId", 1L, "parentId", 0L, "code", "weather", "name", "气象",
                        "dataType", "struct", "sourceType", "report"),
                Map.of("id", 2L, "rootId", 1L, "parentId", 1L, "code", "rain", "name", "降雨",
                        "dataType", "struct", "sourceType", "report"),
                Map.of("id", 3L, "rootId", 1L, "parentId", 2L, "code", "hourly", "name", "小时雨量",
                        "dataType", "number", "sourceType", "report", "unit", "mm"),
                Map.of("id", 4L, "rootId", 1L, "parentId", 1L, "code", "offset", "name", "修正系数",
                        "dataType", "number", "sourceType", "fixed", "fixedValue", new BigDecimal("2.5")),
                Map.of("id", 5L, "rootId", 1L, "parentId", 1L, "code", "avg", "name", "平均雨量",
                        "dataType", "number", "sourceType", "calculated")));

        List<Map<String, Object>> options = service.calculationOptions();

        assertThat(options).extracting(option -> option.get("key"))
                .containsExactly("weather.rain.hourly", "weather.offset");
        assertThat(options.get(0).get("pathName")).isEqualTo("气象 / 降雨 / 小时雨量");
        assertThat(options.get(0).get("sensorCode")).isEqualTo("weather_rain_hourly");
        assertThat(options.get(1).get("fixedValue")).isEqualTo(new BigDecimal("2.5"));
    }

    @Test
    void returnsNestedDetailFromParentChildRows() {
        when(mapper.selectRootId(1L)).thenReturn(1L);
        when(mapper.selectTreeRows(1L)).thenReturn(List.of(
                Map.of("id", 1L, "parentId", 0L, "code", "root"),
                Map.of("id", 2L, "parentId", 1L, "code", "child")));
        Map<String, Object> root = service.detail(1L);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> children = (List<Map<String, Object>>) root.get("children");
        assertThat(children).hasSize(1);
        assertThat(children.get(0).get("code")).isEqualTo("child");
    }

    private ThingModelWriteRequest number(String code) {
        return new ThingModelWriteRequest(code, code, "number", "double", "report", null,
                null, null, null, null, null, null, "r", false, 0, null, List.of());
    }

    private ThingModelWriteRequest struct(String code, List<ThingModelWriteRequest> children) {
        return new ThingModelWriteRequest(code, code, "struct", null, "report", null,
                null, null, null, null, null, null, "r", false, 0, null, children);
    }
}
