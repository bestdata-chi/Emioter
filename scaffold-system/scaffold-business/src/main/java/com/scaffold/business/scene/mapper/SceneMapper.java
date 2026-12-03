package com.scaffold.business.scene.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

@Mapper
public interface SceneMapper {

    @Select("""
            SELECT COUNT(*) FROM czy_scene
            WHERE deleted = 0
              AND (#{keyword} IS NULL OR #{keyword} = '' OR name LIKE CONCAT('%', #{keyword}, '%') OR description LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{enabled} IS NULL OR enabled = #{enabled})
            """)
    long count(@Param("keyword") String keyword, @Param("enabled") Integer enabled);

    @Select("""
            SELECT s.id, s.name, s.description, s.trigger_mode AS triggerMode, s.enabled,
                   DATE_FORMAT(s.effective_start_time, '%H:%i') AS effectiveStartTime,
                   DATE_FORMAT(s.effective_end_time, '%H:%i') AS effectiveEndTime,
                   s.silent_seconds AS silentSeconds, s.last_triggered_at AS lastTriggeredAt,
                   (SELECT COUNT(*) FROM czy_scene_condition c WHERE c.scene_id = s.id) AS conditionCount,
                   (SELECT COUNT(*) FROM czy_scene_action a WHERE a.scene_id = s.id) AS actionCount,
                   DATE_FORMAT(s.create_time, '%Y-%m-%d %H:%i') AS createTime
            FROM czy_scene s WHERE s.deleted = 0
              AND (#{keyword} IS NULL OR #{keyword} = '' OR s.name LIKE CONCAT('%', #{keyword}, '%') OR s.description LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{enabled} IS NULL OR s.enabled = #{enabled})
            ORDER BY s.id DESC LIMIT #{offset}, #{pageSize}
            """)
    List<Map<String, Object>> selectPage(@Param("keyword") String keyword, @Param("enabled") Integer enabled,
            @Param("offset") int offset, @Param("pageSize") int pageSize);

    @Select("""
            SELECT id, name, description, trigger_mode AS triggerMode, enabled,
                   DATE_FORMAT(effective_start_time, '%H:%i') AS effectiveStartTime,
                   DATE_FORMAT(effective_end_time, '%H:%i') AS effectiveEndTime,
                   silent_seconds AS silentSeconds
            FROM czy_scene WHERE id = #{id} AND deleted = 0
            """)
    Map<String, Object> selectById(@Param("id") Long id);

    @Select("""
            SELECT id, condition_type AS conditionType, device_id AS deviceId, thing_model_id AS thingModelId,
                   operator, threshold_value AS thresholdValue, threshold_value2 AS thresholdValue2,
                   duration_seconds AS durationSeconds, timer_cron AS timerCron, sort
            FROM czy_scene_condition WHERE scene_id = #{sceneId} ORDER BY sort, id
            """)
    List<Map<String, Object>> selectConditions(@Param("sceneId") Long sceneId);

    @Select("""
            SELECT id, action_type AS actionType, delay_seconds AS delaySeconds, template_id AS templateId,
                   recipient, content_vars AS contentVars, device_id AS deviceId,
                   command_payload AS commandPayload, alarm_level AS alarmLevel, content, sort
            FROM czy_scene_action WHERE scene_id = #{sceneId} ORDER BY sort, id
            """)
    List<Map<String, Object>> selectActions(@Param("sceneId") Long sceneId);

    @Insert("""
            INSERT INTO czy_scene (name, description, trigger_mode, enabled, effective_start_time,
                                   effective_end_time, silent_seconds, create_by, update_by)
            VALUES (#{row.name}, #{row.description}, #{row.triggerMode}, #{row.enabled},
                    #{row.effectiveStartTime}, #{row.effectiveEndTime}, #{row.silentSeconds},
                    #{operator}, #{operator})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "row.id")
    int insert(@Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("""
            UPDATE czy_scene
            SET name = #{row.name}, description = #{row.description}, trigger_mode = #{row.triggerMode},
                enabled = #{row.enabled}, effective_start_time = #{row.effectiveStartTime},
                effective_end_time = #{row.effectiveEndTime}, silent_seconds = #{row.silentSeconds},
                update_by = #{operator}
            WHERE id = #{id} AND deleted = 0
            """)
    int update(@Param("id") Long id, @Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("UPDATE czy_scene SET enabled = #{enabled}, update_by = #{operator} WHERE id = #{id} AND deleted = 0")
    int updateEnabled(@Param("id") Long id, @Param("enabled") int enabled, @Param("operator") String operator);

    @Update("UPDATE czy_scene SET deleted = 1, enabled = 0, update_by = #{operator} WHERE id = #{id} AND deleted = 0")
    int softDelete(@Param("id") Long id, @Param("operator") String operator);

    @Delete("DELETE FROM czy_scene_condition WHERE scene_id = #{sceneId}")
    int deleteConditions(@Param("sceneId") Long sceneId);

    @Delete("DELETE FROM czy_scene_action WHERE scene_id = #{sceneId}")
    int deleteActions(@Param("sceneId") Long sceneId);

    @Insert("""
            INSERT INTO czy_scene_condition (scene_id, condition_type, device_id, thing_model_id, operator,
                                             threshold_value, threshold_value2, duration_seconds, timer_cron, sort, create_by, update_by)
            VALUES (#{row.sceneId}, #{row.conditionType}, #{row.deviceId}, #{row.thingModelId}, #{row.operator},
                    #{row.thresholdValue}, #{row.thresholdValue2}, #{row.durationSeconds}, #{row.timerCron},
                    #{row.sort}, #{operator}, #{operator})
            """)
    int insertCondition(@Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Insert("""
            INSERT INTO czy_scene_action (scene_id, action_type, delay_seconds, template_id, recipient,
                                          content_vars, device_id, command_payload, alarm_level, content, sort, create_by, update_by)
            VALUES (#{row.sceneId}, #{row.actionType}, #{row.delaySeconds}, #{row.templateId}, #{row.recipient},
                    #{row.contentVars}, #{row.deviceId}, #{row.commandPayload}, #{row.alarmLevel}, #{row.content},
                    #{row.sort}, #{operator}, #{operator})
            """)
    int insertAction(@Param("row") Map<String, Object> row, @Param("operator") String operator);

    // ── 触发引擎使用 ─────────────────────────────────────────────

    /** 启用中的场景主信息（引擎规则缓存来源）。 */
    @Select("""
            SELECT id, name, trigger_mode AS triggerMode, silent_seconds AS silentSeconds,
                   DATE_FORMAT(effective_start_time, '%H:%i') AS effectiveStartTime,
                   DATE_FORMAT(effective_end_time, '%H:%i') AS effectiveEndTime
            FROM czy_scene WHERE deleted = 0 AND enabled = 1 ORDER BY id
            """)
    List<Map<String, Object>> selectEnabled();

    /** 延时队列到期后按动作 ID 取回动作配置。 */
    @Select("""
            SELECT id, action_type AS actionType, delay_seconds AS delaySeconds, template_id AS templateId,
                   recipient, content_vars AS contentVars, device_id AS deviceId,
                   command_payload AS commandPayload, alarm_level AS alarmLevel, content, sort
            FROM czy_scene_action WHERE id = #{id}
            """)
    Map<String, Object> selectAction(@Param("id") Long id);

    @Update("UPDATE czy_scene SET last_triggered_at = NOW() WHERE id = #{id}")
    int touchTriggered(@Param("id") Long id);

    @Insert("""
            INSERT INTO czy_scene_log (scene_id, trigger_source, condition_snapshot, action_results, success, error_msg)
            VALUES (#{row.sceneId}, #{row.triggerSource}, #{row.conditionSnapshot}, #{row.actionResults},
                    #{row.success}, #{row.errorMsg})
            """)
    int insertLog(@Param("row") Map<String, Object> row);

    @Insert("""
            INSERT INTO czy_alarm_record (scene_id, device_id, thing_model_id, alarm_level, content, status, create_by)
            VALUES (#{row.sceneId}, #{row.deviceId}, #{row.thingModelId}, #{row.alarmLevel}, #{row.content}, 1, #{row.createBy})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "row.id")
    int insertAlarm(@Param("row") Map<String, Object> row);
}
