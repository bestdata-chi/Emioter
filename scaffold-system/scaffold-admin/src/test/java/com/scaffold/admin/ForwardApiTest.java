package com.scaffold.admin;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** 转发模块接口冒烟：真实 MySQL 执行 Mapper 的 JSON SQL，并校验规则/目标/记录全链路。 */
@SpringBootTest(classes = ScaffoldAdminApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ForwardApiTest {
    private static final ParameterizedTypeReference<Map<String, Object>> MAP = new ParameterizedTypeReference<>() { };

    @Autowired
    private TestRestTemplate rest;
    @Autowired
    private JdbcTemplate jdbc;

    private final List<String> ruleIds = new ArrayList<>();
    private final List<Long> targetIds = new ArrayList<>();
    private HttpHeaders headers;

    private HttpHeaders auth() {
        if (headers == null) {
            headers = new HttpHeaders();
            headers.setBearerAuth(TestAuthClient.login(rest, "admin", "admin123"));
        }
        return headers;
    }

    private ResponseEntity<Map<String, Object>> call(HttpMethod method, String path, Object body) {
        return rest.exchange("/api/data-monitor/forward" + path, method, new HttpEntity<>(body, auth()), MAP);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> data(ResponseEntity<Map<String, Object>> response) {
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).containsEntry("code", 200);
        return (Map<String, Object>) response.getBody().get("data");
    }

    @SuppressWarnings("unchecked")
    private static List<Long> ids(Object value) {
        return value == null ? List.of()
                : ((List<?>) value).stream().map(item -> ((Number) item).longValue()).toList();
    }

    @Test
    void ruleTargetAndRecordApisWorkEndToEnd() {
        assertThat(data(call(HttpMethod.GET, "/rules?pageNum=1&pageSize=5", null))).containsKey("total");

        Map<String, Object> created = data(call(HttpMethod.POST, "/rules", Map.of(
                "name", "集成测试转发规则", "enabled", 0, "deviceIds", List.of(),
                "targetIds", List.of(), "remark", "smoke")));
        String ruleId = (String) created.get("id");
        ruleIds.add(ruleId);
        assertThat(ruleId).hasSize(36);

        Map<String, Object> detail = data(call(HttpMethod.GET, "/rules/" + ruleId, null));
        assertThat((String) detail.get("code")).matches("[A-Za-z0-9]{32}");
        assertThat(detail.get("deviceIds")).asList().isEmpty();

        List<Long> devices = jdbc.queryForList("SELECT id FROM czy_device WHERE deleted = 0 LIMIT 1", Long.class);
        if (!devices.isEmpty()) {
            assertThat(call(HttpMethod.PUT, "/rules/" + ruleId + "/devices",
                    Map.of("deviceIds", devices)).getStatusCode()).isEqualTo(HttpStatus.OK);
            assertThat(ids(data(call(HttpMethod.GET, "/rules/" + ruleId, null)).get("deviceIds")))
                    .contains(devices.get(0));
        }

        Map<String, Object> target = data(call(HttpMethod.POST, "/targets", Map.of(
                "name", "集成测试目标", "organization", "集成测试单位", "contactPerson", "测试员",
                "contactPhone", "13800000000", "protocol", "tcp", "ip", "127.0.0.1", "port", 19001,
                "status", 1, "remark", "smoke")));
        long targetId = ((Number) target.get("id")).longValue();
        targetIds.add(targetId);

        assertThat(data(call(HttpMethod.GET, "/targets?pageNum=1&pageSize=5&protocol=tcp", null)))
                .containsKey("total");

        assertThat(call(HttpMethod.PUT, "/targets/" + targetId + "/rules",
                Map.of("ruleIds", List.of(ruleId))).getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ids(data(call(HttpMethod.GET, "/rules/" + ruleId, null)).get("targetIds")))
                .contains(targetId);

        assertThat(data(call(HttpMethod.GET, "/rules/graph", null))).containsKeys("rules", "targets");
        assertThat(data(call(HttpMethod.GET, "/records?pageNum=1&pageSize=5&ruleId=" + ruleId, null)))
                .containsKey("total");

        ResponseEntity<String> csv = rest.exchange("/api/data-monitor/forward/rules/export",
                HttpMethod.GET, new HttpEntity<>(auth()), String.class);
        assertThat(csv.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(csv.getBody()).isNotBlank();
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM czy_forward_record WHERE rule_id IN "
                + "(SELECT id FROM czy_forward_rule WHERE name = '集成测试转发规则')");
        for (String id : ruleIds) jdbc.update("DELETE FROM czy_forward_rule WHERE id = ?", id);
        for (Long id : targetIds) jdbc.update("DELETE FROM czy_forward_target WHERE id = ?", id);
    }
}
