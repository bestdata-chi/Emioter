package com.scaffold.admin;

import com.scaffold.business.forward.engine.ForwardFlow;
import com.scaffold.business.forward.engine.ForwardRuleCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 路由快照走真实 MySQL：config->>'$.port' 由驱动以字符串返回，
 * 若直接强转 Number 会在收包线程抛 ClassCastException（转发全部失效）。
 */
@SpringBootTest(classes = ScaffoldAdminApplication.class)
class ForwardRoutingQueryTest {
    @Autowired
    private ForwardRuleCache cache;
    @Autowired
    private JdbcTemplate jdbc;

    private String ruleId;
    private Long targetId;

    @AfterEach
    void clean() {
        if (ruleId != null) jdbc.update("DELETE FROM czy_forward_rule WHERE id = ?", ruleId);
        if (targetId != null) jdbc.update("DELETE FROM czy_forward_target WHERE id = ?", targetId);
    }

    @Test
    void buildsRouteWithNumericPortFromJsonConfig() {
        jdbc.update("""
                INSERT INTO czy_forward_target (name, organization, contact_person, contact_phone, protocol, config, status)
                VALUES ('路由取值测试目标', '测试单位', '测试人', '13800000000', 'tcp', CAST(? AS JSON), 1)
                """, "{\"ip\":\"127.0.0.1\",\"port\":5511}");
        targetId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);

        ruleId = UUID.randomUUID().toString();
        long deviceId = ThreadLocalRandom.current().nextLong(1, 1_000_000_000L);
        jdbc.update("""
                INSERT INTO czy_forward_rule (id, name, code, enabled, target_ids, device_ids)
                VALUES (?, '路由取值测试规则', ?, 1, CAST(? AS JSON), CAST(? AS JSON))
                """, ruleId, UUID.randomUUID().toString().replace("-", ""),
                "[" + targetId + "]", "[" + deviceId + "]");

        List<ForwardFlow.Rule> rules = cache.findEnabled(deviceId);

        assertThat(rules).singleElement().satisfies(rule -> {
            assertThat(rule.id()).isEqualTo(ruleId);
            assertThat(rule.targets()).singleElement().satisfies(target -> {
                assertThat(target.id()).isEqualTo(targetId);
                assertThat(target.port()).isEqualTo(5511);
                assertThat(target.protocol()).isEqualTo("tcp");
            });
        });
    }
}
