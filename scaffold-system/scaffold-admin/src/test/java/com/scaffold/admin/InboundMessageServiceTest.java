package com.scaffold.admin;

import com.bestdata.em.tsoss.api.DataPoint;
import com.bestdata.em.tsoss.api.TimeSeriesClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.forward.engine.ForwardEngine;
import com.scaffold.business.forward.engine.ForwardPayloadFilter;
import com.scaffold.business.ingest.InboundMessageService;
import com.scaffold.business.ingest.InboundMetadataCache;
import com.scaffold.business.ingest.InboundMetadataCache.DeviceInfo;
import com.scaffold.business.ingest.InboundMetadataCache.MeasurementField;
import com.scaffold.business.ingest.InboundMetadataCache.NetworkInfo;
import com.scaffold.business.ingest.JsonReportParser;
import com.scaffold.business.scene.engine.SceneRuleEngine;
import com.scaffold.business.thingmodel.service.ThingModelFormula;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** 真实报文形态（数值被包成字符串）必须落到时序库，单个测点异常不能拖垮整包。 */
class InboundMessageServiceTest {
    private final InboundMetadataCache cache = mock(InboundMetadataCache.class);
    private final TimeSeriesClient timeSeries = mock(TimeSeriesClient.class);
    private final SceneRuleEngine scenes = mock(SceneRuleEngine.class);
    private final ForwardEngine forward = mock(ForwardEngine.class);
    private final InboundMessageService service =
            new InboundMessageService(cache, new JsonReportParser(new ObjectMapper(), new ThingModelFormula()),
                    new ObjectMapper(), timeSeries, scenes, forward, new ForwardPayloadFilter());

    private void bind(String... codes) {
        List<MeasurementField> fields = Arrays.stream(codes)
                .map(code -> new MeasurementField(List.of(code), "report", null, null)).toList();
        when(cache.findNetwork("tcp", 5520)).thenReturn(new NetworkInfo(1L, "TCP 采集", "tcp", 5520, "json_passthrough"));
        when(cache.findDevice("DXXW-002151")).thenReturn(new DeviceInfo(1L, "DXXW-002151", 1L, 1, fields));
    }

    @Test
    @SuppressWarnings("unchecked")
    void writesStringEncodedMeasurementToTimeSeries() {
        bind("high", "xMove");

        Long deviceId = service.process("tcp", 5520,
                "{\"deviceCode\":\"DXXW-002151\",\"high\":\"2.25\"}".getBytes(StandardCharsets.UTF_8));

        assertThat(deviceId).isEqualTo(1L);
        ArgumentCaptor<List<DataPoint>> captor = ArgumentCaptor.forClass(List.class);
        verify(timeSeries).batchWrite(captor.capture());
        assertThat(captor.getValue()).singleElement().satisfies(point -> {
            assertThat(point.getSid()).isEqualTo("high");
            assertThat(point.getDeviceId()).isEqualTo("1");
            assertThat(point.getValue()).isEqualTo(2.25f);
        });
        verify(scenes).onMeasurements(eq(1L), anyMap());
    }

    @Test
    @SuppressWarnings("unchecked")
    void keepsOtherMeasurementsWhenOneFieldIsNotNumeric() {
        bind("high", "xMove");

        service.process("tcp", 5520,
                "{\"deviceCode\":\"DXXW-002151\",\"high\":\"abc\",\"xMove\":3}".getBytes(StandardCharsets.UTF_8));

        ArgumentCaptor<List<DataPoint>> captor = ArgumentCaptor.forClass(List.class);
        verify(timeSeries).batchWrite(captor.capture());
        assertThat(captor.getValue()).singleElement()
                .satisfies(point -> assertThat(point.getSid()).isEqualTo("xMove"));
    }

    /** 转发出去的内容只包含物模型建模过的 code，报文里的其它字段不能外泄。 */
    @Test
    void forwardsOnlyModelledCodes() {
        bind("high");

        service.process("tcp", 5520, "{\"deviceCode\":\"DXXW-002151\",\"high\":\"2.25\",\"debugField\":\"x\"}"
                .getBytes(StandardCharsets.UTF_8));

        ArgumentCaptor<com.fasterxml.jackson.databind.JsonNode> captor =
                ArgumentCaptor.forClass(com.fasterxml.jackson.databind.JsonNode.class);
        verify(forward).onMessage(eq(1L), eq("DXXW-002151"), captor.capture());
        assertThat(captor.getValue().toString()).isEqualTo("{\"deviceCode\":\"DXXW-002151\",\"high\":\"2.25\"}");
    }

    @Test
    void skipsTimeSeriesWriteWhenNothingIsUsable() {
        bind("high");

        assertThat(service.process("tcp", 5520,
                "{\"deviceCode\":\"DXXW-002151\",\"high\":\"n/a\"}".getBytes(StandardCharsets.UTF_8))).isEqualTo(1L);

        verify(timeSeries, never()).batchWrite(anyList());
        verify(scenes, never()).onMeasurements(anyLong(), anyMap());
    }
}
