package com.scaffold.business.scene.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

/** 告警记录查询与处理（引擎写入，消息中心读取）。 */
@Mapper
public interface AlarmRecordMapper {

    String FILTERS = """
            FROM czy_alarm_record a
            LEFT JOIN czy_scene s ON s.id = a.scene_id
            LEFT JOIN czy_device d ON d.id = a.device_id
            WHERE (#{keyword} IS NULL OR #{keyword} = ''
                   OR a.content LIKE CONCAT('%', #{keyword}, '%')
                   OR s.name LIKE CONCAT('%', #{keyword}, '%')
                   OR d.device_name LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{alarmLevel} IS NULL OR a.alarm_level = #{alarmLevel})
              AND (#{status} IS NULL OR a.status = #{status})
              AND (#{readStatus} IS NULL OR a.read_status = #{readStatus})
              AND (#{startTime} IS NULL OR a.create_time >= #{startTime})
              AND (#{endTime} IS NULL OR a.create_time <= #{endTime})
            """;

    @Select("SELECT COUNT(*) " + FILTERS)
    long count(@Param("keyword") String keyword, @Param("alarmLevel") Integer alarmLevel,
            @Param("status") Integer status, @Param("readStatus") Integer readStatus,
            @Param("startTime") String startTime, @Param("endTime") String endTime);

    @Select("""
            SELECT a.id, a.alarm_level AS alarmLevel, a.content, a.status, a.read_status AS readStatus,
                   a.scene_id AS sceneId, s.name AS sceneName, a.device_id AS deviceId,
                   d.device_name AS deviceName, d.device_code AS deviceCode,
                   a.thing_model_id AS thingModelId, a.handle_by AS handleBy, a.handle_method AS handleMethod,
                   a.handle_remark AS handleRemark, DATE_FORMAT(a.handle_time, '%Y-%m-%d %H:%i') AS handleTime,
                   DATE_FORMAT(a.read_time, '%Y-%m-%d %H:%i') AS readTime,
                   DATE_FORMAT(a.create_time, '%Y-%m-%d %H:%i:%s') AS createTime
            """ + FILTERS + """
            ORDER BY a.status, a.id DESC LIMIT #{offset}, #{pageSize}
            """)
    List<Map<String, Object>> selectPage(@Param("keyword") String keyword, @Param("alarmLevel") Integer alarmLevel,
            @Param("status") Integer status, @Param("readStatus") Integer readStatus,
            @Param("startTime") String startTime, @Param("endTime") String endTime,
            @Param("offset") int offset, @Param("pageSize") int pageSize);

    @Select("""
            SELECT a.id, a.alarm_level AS alarmLevel, a.content, a.status, a.read_status AS readStatus,
                   a.scene_id AS sceneId, s.name AS sceneName, a.device_id AS deviceId,
                   d.device_name AS deviceName, d.device_code AS deviceCode,
                   a.handle_by AS handleBy, a.handle_method AS handleMethod, a.handle_remark AS handleRemark,
                   DATE_FORMAT(a.handle_time, '%Y-%m-%d %H:%i') AS handleTime,
                   DATE_FORMAT(a.create_time, '%Y-%m-%d %H:%i:%s') AS createTime
            FROM czy_alarm_record a
            LEFT JOIN czy_scene s ON s.id = a.scene_id
            LEFT JOIN czy_device d ON d.id = a.device_id
            WHERE a.id = #{id}
            """)
    Map<String, Object> selectById(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM czy_alarm_record WHERE read_status = 0")
    long countUnread();

    @Update("""
            UPDATE czy_alarm_record
            SET read_status = #{readStatus}, read_time = IF(#{readStatus} = 1, COALESCE(read_time, NOW()), NULL)
            WHERE id = #{id}
            """)
    int updateRead(@Param("id") Long id, @Param("readStatus") int readStatus);

    @Update("UPDATE czy_alarm_record SET read_status = 1, read_time = COALESCE(read_time, NOW()) WHERE read_status = 0")
    int markAllRead();

    @Update("""
            UPDATE czy_alarm_record
            SET status = 2, handle_by = #{operator}, handle_time = NOW(),
                handle_method = #{handleMethod}, handle_remark = #{handleRemark},
                read_status = 1, read_time = COALESCE(read_time, NOW())
            WHERE id = #{id}
            """)
    int handle(@Param("id") Long id, @Param("operator") String operator,
            @Param("handleMethod") String handleMethod, @Param("handleRemark") String handleRemark);

    @Delete("DELETE FROM czy_alarm_record WHERE id = #{id}")
    int delete(@Param("id") Long id);
}
