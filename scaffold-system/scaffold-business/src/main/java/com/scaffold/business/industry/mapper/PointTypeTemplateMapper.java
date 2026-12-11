package com.scaffold.business.industry.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;
import java.util.Map;

/** 测点模版读写：所有带 projectId 的查询都按项目隔离。 */
@Mapper
public interface PointTypeTemplateMapper {

    @Select("""
            SELECT id, point_type_name AS pointTypeName, point_type_old_name AS pointTypeOldName,
                   icon, project_id AS projectId, is_base_template AS isBaseTemplate
            FROM czy_point_type_template
            WHERE project_id = #{projectId}
              AND (#{keyword} IS NULL OR #{keyword} = ''
                   OR point_type_name LIKE CONCAT('%', #{keyword}, '%')
                   OR point_type_old_name LIKE CONCAT('%', #{keyword}, '%'))
            ORDER BY is_base_template DESC, point_type_name, id
            LIMIT #{offset}, #{pageSize}
            """)
    List<Map<String, Object>> selectPage(@Param("projectId") String projectId, @Param("keyword") String keyword,
            @Param("offset") int offset, @Param("pageSize") int pageSize);

    @Select("""
            SELECT COUNT(*) FROM czy_point_type_template
            WHERE project_id = #{projectId}
              AND (#{keyword} IS NULL OR #{keyword} = ''
                   OR point_type_name LIKE CONCAT('%', #{keyword}, '%')
                   OR point_type_old_name LIKE CONCAT('%', #{keyword}, '%'))
            """)
    long count(@Param("projectId") String projectId, @Param("keyword") String keyword);

    @Select("""
            SELECT id, point_type_name AS pointTypeName, point_type_old_name AS pointTypeOldName,
                   icon, project_id AS projectId, is_base_template AS isBaseTemplate
            FROM czy_point_type_template WHERE id = #{id} AND project_id = #{projectId}
            """)
    Map<String, Object> selectById(@Param("id") String id, @Param("projectId") String projectId);

    @Select("SELECT id, point_type_name AS pointTypeName, icon FROM czy_point_type_template_base ORDER BY id")
    List<Map<String, Object>> selectBases();

    @Select("SELECT id, point_type_name AS pointTypeName, icon FROM czy_point_type_template_base WHERE id = #{id}")
    Map<String, Object> selectBaseById(@Param("id") String id);

    @Select("""
            SELECT COUNT(*) FROM czy_point_type_template
            WHERE project_id = #{projectId} AND point_type_name = #{name}
              AND (#{excludeId} IS NULL OR id <> #{excludeId})
            """)
    long countName(@Param("projectId") String projectId, @Param("name") String name, @Param("excludeId") String excludeId);

    /** 自定义测点类型编号：取现有 D 开头的最大数字，新增时在此基础上自增。 */
    @Select("SELECT COALESCE(MAX(CAST(SUBSTRING(id, 2) AS UNSIGNED)), 0) FROM czy_point_type_template WHERE id LIKE 'D%'")
    long selectMaxCustomSequence();

    @Insert("""
            INSERT INTO czy_point_type_template
                (id, point_type_name, point_type_old_name, icon, project_id, is_base_template)
            VALUES (#{row.id}, #{row.pointTypeName}, #{row.pointTypeOldName}, #{row.icon},
                    #{projectId}, #{row.isBaseTemplate})
            """)
    int insert(@Param("row") Map<String, Object> row, @Param("projectId") String projectId);

    @Update("""
            UPDATE czy_point_type_template
            SET point_type_name = #{row.pointTypeName}, point_type_old_name = #{row.pointTypeOldName},
                icon = #{row.icon}, is_base_template = #{row.isBaseTemplate}
            WHERE id = #{id} AND project_id = #{projectId}
            """)
    int update(@Param("id") String id, @Param("projectId") String projectId, @Param("row") Map<String, Object> row);

    @Delete("DELETE FROM czy_point_type_template WHERE id = #{id} AND project_id = #{projectId}")
    int delete(@Param("id") String id, @Param("projectId") String projectId);
}
