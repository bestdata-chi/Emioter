package com.scaffold.admin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.ingest.InboundMetadataCache.DeviceInfo;
import com.scaffold.business.ingest.InboundMetadataCache.MeasurementField;
import com.scaffold.business.ingest.JsonReportParser;
import com.scaffold.business.thingmodel.service.ThingModelFormula;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JsonReportParserTest {
    private final ObjectMapper json = new ObjectMapper();
    private final JsonReportParser parser = new JsonReportParser(json, new ThingModelFormula());
    private final DeviceInfo device = new DeviceInfo(9L, "D-1", 7L, 1, List.of(
            new MeasurementField(List.of("weather", "rain", "hourly"), "report", null, null),
            new MeasurementField(List.of("weather", "offset"), "fixed", new BigDecimal("2.50"), null)));

    @Test
    void readsNestedNumericValuesAndConfiguredFixedValuesOnly() throws Exception {
        JsonNode payload = json.readTree("""
                {"deviceCode":"D-1","weather":{"rain":{"hourly":3.33},"unused":99},"unbound":42}
                """);

        assertThat(parser.deviceCode(payload)).isEqualTo("D-1");
        JsonNode parsed = parser.measurements(payload, device);
        assertThat(parsed.path("deviceCode").asText()).isEqualTo("D-1");
        assertThat(parsed.at("/weather/rain/hourly").decimalValue()).isEqualByComparingTo("3.33");
        assertThat(parsed.at("/weather/offset").decimalValue()).isEqualByComparingTo("2.50");
        assertThat(parsed.has("unbound")).isFalse();
        assertThat(parsed.at("/weather/unused").isMissingNode()).isTrue();
    }

    @Test
    void skipsMissingOptionalMeasurements() throws Exception {
        JsonNode payload = json.readTree("{\"deviceCode\":\"D-1\"}");
        JsonNode parsed = parser.measurements(payload, device);
        assertThat(parsed.at("/weather/offset").decimalValue()).isEqualByComparingTo("2.50");
        assertThat(parsed.at("/weather/rain/hourly").isMissingNode()).isTrue();
    }

    @Test
    void acceptsNumericStringsAndKeepsOtherFields() throws Exception {
        JsonNode quoted = json.readTree("""
                {"deviceCode":"D-1","weather":{"rain":{"hourly":" 3.33 "}}}
                """);
        assertThat(parser.measurements(quoted, device).at("/weather/rain/hourly").decimalValue())
                .isEqualByComparingTo("3.33");

        JsonNode broken = json.readTree("""
                {"deviceCode":"D-1","weather":{"rain":{"hourly":"abc"},"wind":7}}
                """);
        JsonNode parsed = parser.measurements(broken, new DeviceInfo(9L, "D-1", 7L, 1, List.of(
                new MeasurementField(List.of("weather", "rain", "hourly"), "report", null, null),
                new MeasurementField(List.of("weather", "wind"), "report", null, null))));
        assertThat(parsed.at("/weather/rain/hourly").isMissingNode()).isTrue();
        assertThat(parsed.at("/weather/wind").decimalValue()).isEqualByComparingTo("7");
    }

    @Test
    void calculatesOnlyWhenAllReportDependenciesArePresent() throws Exception {
        DeviceInfo calculated = new DeviceInfo(9L, "D-1", 7L, 1, List.of(
                new MeasurementField(List.of("a"), "report", null, null),
                new MeasurementField(List.of("b"), "report", null, null),
                new MeasurementField(List.of("c"), "report", null, null),
                new MeasurementField(List.of("coefficient"), "fixed", new BigDecimal("2.50"), null),
                new MeasurementField(List.of("total"), "calculated", null, "a + b + c + coefficient")));

        JsonNode complete = parser.measurements(json.readTree(
                "{\"deviceCode\":\"D-1\",\"a\":1,\"b\":2,\"c\":3}"), calculated);
        assertThat(complete.at("/total").decimalValue()).isEqualByComparingTo("8.50");

        JsonNode missing = parser.measurements(json.readTree(
                "{\"deviceCode\":\"D-1\",\"a\":1,\"c\":3}"), calculated);
        assertThat(missing.at("/total").isMissingNode()).isTrue();
        assertThat(missing.at("/a").decimalValue()).isEqualByComparingTo("1");
    }

    @Test
    void roundsMeasurementsAndCalculatedValuesByStep() throws Exception {
        DeviceInfo stepped = new DeviceInfo(9L, "D-1", 7L, 1, List.of(
                new MeasurementField(List.of("high"), "report", null, null, new BigDecimal("0.01")),
                new MeasurementField(List.of("high2"), "calculated", null, "high * high", new BigDecimal("0.001"))));

        JsonNode parsed = parser.measurements(json.readTree(
                "{\"deviceCode\":\"D-1\",\"high\":24.9849}"), stepped);
        // 上报值先按自己的步长 0.01 取整，计算值再用取整后的入参按 0.001 取整
        assertThat(parsed.at("/high").decimalValue().toPlainString()).isEqualTo("24.98");
        assertThat(parsed.at("/high2").decimalValue().toPlainString()).isEqualTo("624.000");
    }

    @Test
    void rejectsMissingOrMismatchedDeviceCode() throws Exception {
        assertThatThrownBy(() -> parser.deviceCode(json.readTree("{}")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("deviceCode");
        assertThatThrownBy(() -> parser.measurements(json.readTree("""
                {"deviceCode":"D-2","weather":{"rain":{"hourly":3.33}}}
                """), device))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("deviceCode does not match");
    }
}
