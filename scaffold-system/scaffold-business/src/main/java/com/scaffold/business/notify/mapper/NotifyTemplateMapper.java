package com.scaffold.business.notify.mapper;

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
public interface NotifyTemplateMapper {

    @Select("""
            SELECT COUNT(*) FROM czy_notify_template
            WHERE deleted = 0
              AND (#{keyword} IS NULL OR #{keyword} = '' OR name LIKE CONCAT('%', #{keyword}, '%') OR template_id LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{type} IS NULL OR type = #{type})
              AND (#{platform} IS NULL OR #{platform} = '' OR platform = #{platform})
              AND (#{status} IS NULL OR status = #{status})
            """)
    long count(@Param("keyword") String keyword, @Param("type") Integer type,
            @Param("platform") String platform, @Param("status") Integer status);

    @Select("""
            SELECT id, name, type, platform, template_id AS templateId, sign_name AS signName,
                   subject, content, params, status, remark,
                   DATE_FORMAT(create_time, '%Y-%m-%d %H:%i') AS createTime
            FROM czy_notify_template
            WHERE deleted = 0
              AND (#{keyword} IS NULL OR #{keyword} = '' OR name LIKE CONCAT('%', #{keyword}, '%') OR template_id LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{type} IS NULL OR type = #{type})
              AND (#{platform} IS NULL OR #{platform} = '' OR platform = #{platform})
              AND (#{status} IS NULL OR status = #{status})
            ORDER BY id DESC LIMIT #{offset}, #{pageSize}
            """)
    List<Map<String, Object>> selectPage(@Param("keyword") String keyword, @Param("type") Integer type,
            @Param("platform") String platform, @Param("status") Integer status,
            @Param("offset") int offset, @Param("pageSize") int pageSize);

    @Select("""
            SELECT id, name, type, platform, template_id AS templateId, sign_name AS signName,
                   subject, content, params, status, remark,
                   DATE_FORMAT(create_time, '%Y-%m-%d %H:%i') AS createTime
            FROM czy_notify_template WHERE id = #{id} AND deleted = 0
            """)
    Map<String, Object> selectById(@Param("id") Long id);

    @Insert("""
            INSERT INTO czy_notify_template (name, type, platform, template_id, sign_name, subject, content, params, status, remark, create_by, update_by)
            VALUES (#{row.name}, #{row.type}, #{row.platform}, #{row.templateId}, #{row.signName}, #{row.subject},
                    #{row.content}, #{row.params}, #{row.status}, #{row.remark}, #{operator}, #{operator})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "row.id")
    int insert(@Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("""
            UPDATE czy_notify_template
            SET name = #{row.name}, type = #{row.type}, platform = #{row.platform}, template_id = #{row.templateId},
                sign_name = #{row.signName}, subject = #{row.subject}, content = #{row.content},
                params = #{row.params}, status = #{row.status}, remark = #{row.remark}, update_by = #{operator}
            WHERE id = #{id} AND deleted = 0
            """)
    int update(@Param("id") Long id, @Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("UPDATE czy_notify_template SET deleted = 1, update_by = #{operator} WHERE id = #{id} AND deleted = 0")
    int softDelete(@Param("id") Long id, @Param("operator") String operator);
}
