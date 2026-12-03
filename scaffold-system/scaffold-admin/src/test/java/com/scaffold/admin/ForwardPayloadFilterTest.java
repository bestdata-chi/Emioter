package com.scaffold.admin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scaffold.business.forward.engine.ForwardPayloadFilter;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ForwardPayloadFilterTest {
    private final ObjectMapper json = new ObjectMapper();
    private final ForwardPayloadFilter filter = new ForwardPayloadFilter();

    private JsonNode parse(String text) throws Exception { return json.readTree(text); }

    /** 报文里有 a/b/c，物模型只建模了 a，则只转发 a。 */
    @Test
    void keepsOnlyModelledCodes() throws Exception {
        JsonNode result = filter.filter(parse("{\"deviceCode\":\"D1\",\"a\":1,\"b\":2,\"c\":3}"),
                List.of(List.of("a")));

        assertThat(result.toString()).isEqualTo("{\"deviceCode\":\"D1\",\"a\":1}");
    }

    /** struct 属性按子路径保留，未建模的子项要丢掉。 */
    @Test
    void keepsModelledChildrenOfStruct() throws Exception {
        JsonNode result = filter.filter(
                parse("{\"deviceCode\":\"D1\",\"TEMP\":{\"temp1\":1,\"temp2\":2,\"tempX\":9},\"high\":5}"),
                List.of(List.of("TEMP", "temp1"), List.of("TEMP", "temp2"), List.of("high")));

        assertThat(result.toString()).isEqualTo("{\"deviceCode\":\"D1\",\"TEMP\":{\"temp1\":1,\"temp2\":2},\"high\":5}");
    }

    /** struct 下一个建模字段都没命中时，不能留下 "TEMP":{} 转发出去。 */
    @Test
    void dropsStructWithoutModelledChildren() throws Exception {
        JsonNode result = filter.filter(parse("{\"deviceCode\":\"D1\",\"TEMP\":{\"foo\":1}}"),
                List.of(List.of("TEMP", "temp1")));

        assertThat(result.toString()).isEqualTo("{\"deviceCode\":\"D1\"}");
    }

    /** 采集端把数值包成字符串时保持原样，不在转发环节改类型。 */
    @Test
    void keepsOriginalValueType() throws Exception {
        JsonNode result = filter.filter(parse("{\"deviceCode\":\"D1\",\"high\":\"2.95\",\"other\":\"x\"}"),
                List.of(List.of("high")));

        assertThat(result.get("high").isTextual()).isTrue();
        assertThat(result.get("high").asText()).isEqualTo("2.95");
        assertThat(result.has("other")).isFalse();
    }

    /** 设备没绑定物模型时不过滤，保持原有转发行为。 */
    @Test
    void passesThroughWhenDeviceHasNoThingModel() throws Exception {
        JsonNode payload = parse("{\"deviceCode\":\"D1\",\"a\":1,\"b\":2}");

        assertThat(filter.filter(payload, List.of())).isSameAs(payload);
        assertThat(filter.filter(payload, null)).isSameAs(payload);
    }

    /** 非对象报文（数组/标量）无法按 code 过滤，原样返回。 */
    @Test
    void ignoresNonObjectPayload() throws Exception {
        JsonNode payload = parse("[1,2,3]");

        assertThat(filter.filter(payload, List.of(List.of("a")))).isSameAs(payload);
    }
}
