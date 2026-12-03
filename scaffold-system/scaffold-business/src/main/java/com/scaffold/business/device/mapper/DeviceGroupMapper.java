package com.scaffold.business.device.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

@Mapper
public interface DeviceGroupMapper {

    @Select("""
            SELECT id, name, status, remark,
                   DATE_FORMAT(create_time, '%Y-%m-%d %H:%i') AS createTime
            FROM czy_device_group
            WHERE (#{keyword} IS NULL OR #{keyword} = '' OR name LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{status} IS NULL OR status = #{status})
            ORDER BY id DESC LIMIT #{offset}, #{pageSize}
            """)
    List<Map<String, Object>> selectPage(@Param("keyword") String keyword, @Param("status") Integer status,
            @Param("offset") int offset, @Param("pageSize") int pageSize);

    @Select("""
            SELECT COUNT(*) FROM czy_device_group
            WHERE (#{keyword} IS NULL OR #{keyword} = '' OR name LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{status} IS NULL OR status = #{status})
            """)
    long count(@Param("keyword") String keyword, @Param("status") Integer status);

    @Select("SELECT id FROM czy_device_group WHERE id = #{id}")
    Long selectById(@Param("id") Long id);

    /** 设备表单只选启用分组。 */
    @Select("SELECT id, name FROM czy_device_group WHERE status = 1 ORDER BY name, id")
    List<Map<String, Object>> selectOptions();

    @Select("SELECT id FROM czy_device_group WHERE id = #{id} AND status = 1")
    Long selectEnabledId(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM czy_device_group WHERE name = #{name} AND (#{excludeId} IS NULL OR id <> #{excludeId})")
    long countName(@Param("name") String name, @Param("excludeId") Long excludeId);

    @Select("SELECT COUNT(*) FROM czy_device WHERE group_id = #{groupId} AND deleted = 0")
    long countDevices(@Param("groupId") Long groupId);

    @Insert("""
            INSERT INTO czy_device_group (name, status, remark, create_by, update_by)
            VALUES (#{row.name}, #{row.status}, #{row.remark}, #{operator}, #{operator})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "row.id")
    int insert(@Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("""
            UPDATE czy_device_group SET name = #{row.name}, status = #{row.status},
                remark = #{row.remark}, update_by = #{operator}
            WHERE id = #{id}
            """)
    int update(@Param("id") Long id, @Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("DELETE FROM czy_device_group WHERE id = #{id}")
    int delete(@Param("id") Long id);
}
