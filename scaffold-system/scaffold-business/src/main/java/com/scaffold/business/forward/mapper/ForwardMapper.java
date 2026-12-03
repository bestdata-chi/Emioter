package com.scaffold.business.forward.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

@Mapper
public interface ForwardMapper {
    // ── 转发规则 ────────────────────────────────────────────────
    @Select("""
            SELECT COUNT(*) FROM czy_forward_rule WHERE deleted = 0
              AND (#{keyword} IS NULL OR #{keyword} = '' OR name LIKE CONCAT('%', #{keyword}, '%') OR code LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{enabled} IS NULL OR enabled = #{enabled})
            """)
    long countRules(@Param("keyword") String keyword, @Param("enabled") Integer enabled);

    @Select("""
            SELECT id, name, code, enabled, target_ids AS targetIds, device_ids AS deviceIds, remark,
                   JSON_LENGTH(target_ids) AS targetCount, JSON_LENGTH(device_ids) AS deviceCount,
                   DATE_FORMAT(last_forwarded_at, '%Y-%m-%d %H:%i:%s') AS lastForwardedAt,
                   DATE_FORMAT(create_time, '%Y-%m-%d %H:%i') AS createTime
            FROM czy_forward_rule WHERE deleted = 0
              AND (#{keyword} IS NULL OR #{keyword} = '' OR name LIKE CONCAT('%', #{keyword}, '%') OR code LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{enabled} IS NULL OR enabled = #{enabled})
            ORDER BY create_time DESC, id LIMIT #{offset}, #{pageSize}
            """)
    List<Map<String, Object>> selectRulePage(@Param("keyword") String keyword, @Param("enabled") Integer enabled,
            @Param("offset") int offset, @Param("pageSize") int pageSize);

    @Select("""
            SELECT id, name, code, enabled, target_ids AS targetIds, device_ids AS deviceIds, remark,
                   DATE_FORMAT(last_forwarded_at, '%Y-%m-%d %H:%i:%s') AS lastForwardedAt,
                   DATE_FORMAT(create_time, '%Y-%m-%d %H:%i') AS createTime
            FROM czy_forward_rule WHERE id = #{id} AND deleted = 0
            """)
    Map<String, Object> selectRuleById(@Param("id") String id);

    @Select("""
            SELECT id, name, code, enabled, target_ids AS targetIds, device_ids AS deviceIds
            FROM czy_forward_rule WHERE deleted = 0 ORDER BY create_time DESC, id
            """)
    List<Map<String, Object>> selectRuleOptions();

    @Select("""
            SELECT id, name, code, target_ids AS targetIds, device_ids AS deviceIds
            FROM czy_forward_rule WHERE deleted = 0 AND enabled = 1 AND JSON_CONTAINS(device_ids, CAST(#{deviceId} AS JSON))
            ORDER BY create_time, id
            """)
    List<Map<String, Object>> selectEnabledRulesByDevice(@Param("deviceId") Long deviceId);

    @Select("""
            SELECT id, name, code, enabled, target_ids AS targetIds, device_ids AS deviceIds
            FROM czy_forward_rule WHERE deleted = 0 AND JSON_CONTAINS(device_ids, CAST(#{deviceId} AS JSON))
            ORDER BY create_time, id
            """)
    List<Map<String, Object>> selectRulesByDevice(@Param("deviceId") Long deviceId);

    @Select("""
            SELECT id, name, code, enabled, target_ids AS targetIds, device_ids AS deviceIds
            FROM czy_forward_rule WHERE deleted = 0 AND JSON_CONTAINS(target_ids, CAST(#{targetId} AS JSON))
            ORDER BY create_time, id
            """)
    List<Map<String, Object>> selectRulesByTarget(@Param("targetId") Long targetId);

    @Insert("""
            INSERT INTO czy_forward_rule (id, name, code, enabled, target_ids, device_ids, remark, create_by, update_by)
            VALUES (#{row.id}, #{row.name}, #{row.code}, #{row.enabled}, #{row.targetIds}, #{row.deviceIds},
                    #{row.remark}, #{operator}, #{operator})
            """)
    int insertRule(@Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("""
            UPDATE czy_forward_rule SET name = #{row.name}, enabled = #{row.enabled}, target_ids = #{row.targetIds},
                device_ids = #{row.deviceIds}, remark = #{row.remark}, update_by = #{operator}
            WHERE id = #{id} AND deleted = 0
            """)
    int updateRule(@Param("id") String id, @Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("UPDATE czy_forward_rule SET device_ids = #{deviceIds}, update_by = #{operator} WHERE id = #{id} AND deleted = 0")
    int updateRuleDevices(@Param("id") String id, @Param("deviceIds") String deviceIds, @Param("operator") String operator);

    @Update("UPDATE czy_forward_rule SET target_ids = #{targetIds}, update_by = #{operator} WHERE id = #{id} AND deleted = 0")
    int updateRuleTargets(@Param("id") String id, @Param("targetIds") String targetIds, @Param("operator") String operator);

    @Update("UPDATE czy_forward_rule SET enabled = #{enabled}, update_by = #{operator} WHERE id = #{id} AND deleted = 0")
    int updateRuleEnabled(@Param("id") String id, @Param("enabled") int enabled, @Param("operator") String operator);

    @Update("UPDATE czy_forward_rule SET deleted = 1, enabled = 0, update_by = #{operator} WHERE id = #{id} AND deleted = 0")
    int softDeleteRule(@Param("id") String id, @Param("operator") String operator);

    @Update("UPDATE czy_forward_rule SET last_forwarded_at = NOW() WHERE id = #{id}")
    int touchRule(@Param("id") String id);

    // ── 转发目标 ────────────────────────────────────────────────
    @Select("""
            SELECT COUNT(*) FROM czy_forward_target WHERE deleted = 0
              AND (#{keyword} IS NULL OR #{keyword} = '' OR name LIKE CONCAT('%', #{keyword}, '%')
                   OR organization LIKE CONCAT('%', #{keyword}, '%') OR contact_person LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{protocol} IS NULL OR #{protocol} = '' OR protocol = #{protocol})
              AND (#{status} IS NULL OR status = #{status})
            """)
    long countTargets(@Param("keyword") String keyword, @Param("protocol") String protocol, @Param("status") Integer status);

    @Select("""
            SELECT id, name, organization, contact_person AS contactPerson, contact_phone AS contactPhone,
                   protocol, config, JSON_UNQUOTE(JSON_EXTRACT(config, '$.ip')) AS ip,
                   CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(config, '$.port')), '') AS UNSIGNED) AS port,
                   JSON_UNQUOTE(JSON_EXTRACT(config, '$.apiUrl')) AS apiUrl,
                   JSON_UNQUOTE(JSON_EXTRACT(config, '$.suffix')) AS suffix,
                   status, remark, DATE_FORMAT(create_time, '%Y-%m-%d %H:%i') AS createTime
            FROM czy_forward_target WHERE deleted = 0
              AND (#{keyword} IS NULL OR #{keyword} = '' OR name LIKE CONCAT('%', #{keyword}, '%')
                   OR organization LIKE CONCAT('%', #{keyword}, '%') OR contact_person LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{protocol} IS NULL OR #{protocol} = '' OR protocol = #{protocol})
              AND (#{status} IS NULL OR status = #{status})
            ORDER BY id DESC LIMIT #{offset}, #{pageSize}
            """)
    List<Map<String, Object>> selectTargetPage(@Param("keyword") String keyword, @Param("protocol") String protocol,
            @Param("status") Integer status, @Param("offset") int offset, @Param("pageSize") int pageSize);

    @Select("""
            SELECT id, name, organization, contact_person AS contactPerson, contact_phone AS contactPhone,
                   protocol, config, JSON_UNQUOTE(JSON_EXTRACT(config, '$.ip')) AS ip,
                   CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(config, '$.port')), '') AS UNSIGNED) AS port,
                   JSON_UNQUOTE(JSON_EXTRACT(config, '$.apiUrl')) AS apiUrl,
                   JSON_UNQUOTE(JSON_EXTRACT(config, '$.suffix')) AS suffix,
                   status, remark, DATE_FORMAT(create_time, '%Y-%m-%d %H:%i') AS createTime
            FROM czy_forward_target WHERE id = #{id} AND deleted = 0
            """)
    Map<String, Object> selectTargetById(@Param("id") Long id);

    @Select("""
            SELECT id, name, protocol, JSON_UNQUOTE(JSON_EXTRACT(config, '$.ip')) AS ip,
                   CAST(NULLIF(JSON_UNQUOTE(JSON_EXTRACT(config, '$.port')), '') AS UNSIGNED) AS port,
                   JSON_UNQUOTE(JSON_EXTRACT(config, '$.apiUrl')) AS apiUrl,
                   JSON_UNQUOTE(JSON_EXTRACT(config, '$.suffix')) AS suffix
            FROM czy_forward_target WHERE deleted = 0 AND status = 1 ORDER BY id
            """)
    List<Map<String, Object>> selectEnabledTargets();

    @Insert("""
            INSERT INTO czy_forward_target (name, organization, contact_person, contact_phone, protocol, config,
                                            status, remark, create_by, update_by)
            VALUES (#{row.name}, #{row.organization}, #{row.contactPerson}, #{row.contactPhone}, #{row.protocol},
                    #{row.config}, #{row.status}, #{row.remark}, #{operator}, #{operator})
            """)
    @org.apache.ibatis.annotations.Options(useGeneratedKeys = true, keyProperty = "row.id")
    int insertTarget(@Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("""
            UPDATE czy_forward_target SET name = #{row.name}, organization = #{row.organization},
                contact_person = #{row.contactPerson}, contact_phone = #{row.contactPhone}, protocol = #{row.protocol},
                config = #{row.config}, status = #{row.status}, remark = #{row.remark}, update_by = #{operator}
            WHERE id = #{id} AND deleted = 0
            """)
    int updateTarget(@Param("id") Long id, @Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("UPDATE czy_forward_target SET deleted = 1, status = 0, update_by = #{operator} WHERE id = #{id} AND deleted = 0")
    int softDeleteTarget(@Param("id") Long id, @Param("operator") String operator);

    // ── 转发记录 ────────────────────────────────────────────────
    @Select("""
            SELECT COUNT(*) FROM czy_forward_record
            WHERE (#{ruleId} IS NULL OR #{ruleId} = '' OR rule_id = #{ruleId})
              AND (#{targetId} IS NULL OR target_id = #{targetId})
              AND (#{status} IS NULL OR status = #{status})
              AND (#{keyword} IS NULL OR #{keyword} = '' OR rule_name LIKE CONCAT('%', #{keyword}, '%')
                   OR device_code LIKE CONCAT('%', #{keyword}, '%') OR target_name LIKE CONCAT('%', #{keyword}, '%'))
            """)
    long countRecords(@Param("ruleId") String ruleId, @Param("targetId") Long targetId,
            @Param("keyword") String keyword, @Param("status") Integer status);

    @Select("""
            SELECT id, rule_id AS ruleId, rule_name AS ruleName, rule_code AS ruleCode, device_id AS deviceId,
                   device_code AS deviceCode, target_id AS targetId, target_name AS targetName, protocol,
                   target_address AS targetAddress, payload, status, error_msg AS errorMsg, duration_ms AS durationMs,
                   DATE_FORMAT(create_time, '%Y-%m-%d %H:%i:%s') AS createTime
            FROM czy_forward_record
            WHERE (#{ruleId} IS NULL OR #{ruleId} = '' OR rule_id = #{ruleId})
              AND (#{targetId} IS NULL OR target_id = #{targetId})
              AND (#{status} IS NULL OR status = #{status})
              AND (#{keyword} IS NULL OR #{keyword} = '' OR rule_name LIKE CONCAT('%', #{keyword}, '%')
                   OR device_code LIKE CONCAT('%', #{keyword}, '%') OR target_name LIKE CONCAT('%', #{keyword}, '%'))
            ORDER BY id DESC LIMIT #{offset}, #{pageSize}
            """)
    List<Map<String, Object>> selectRecordPage(@Param("ruleId") String ruleId, @Param("targetId") Long targetId,
            @Param("keyword") String keyword, @Param("status") Integer status,
            @Param("offset") int offset, @Param("pageSize") int pageSize);

    @Insert("""
            INSERT INTO czy_forward_record (rule_id, rule_name, rule_code, device_id, device_code, target_id,
                                            target_name, protocol, target_address, payload, status, error_msg, duration_ms)
            VALUES (#{row.ruleId}, #{row.ruleName}, #{row.ruleCode}, #{row.deviceId}, #{row.deviceCode}, #{row.targetId},
                    #{row.targetName}, #{row.protocol}, #{row.targetAddress}, #{row.payload}, #{row.status},
                    #{row.errorMsg}, #{row.durationMs})
            """)
    int insertRecord(@Param("row") Map<String, Object> row);
}
