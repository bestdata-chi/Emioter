package com.scaffold.business.thingmodel.mapper;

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
public interface ThingModelMapper {
    @Select("""
            SELECT COUNT(*) FROM czy_thing_model
            WHERE parent_id = 0
              AND (#{keyword} IS NULL OR #{keyword} = '' OR code LIKE CONCAT('%', #{keyword}, '%') OR name LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{dataType} IS NULL OR #{dataType} = '' OR data_type = #{dataType})
            """)
    long countRoots(@Param("keyword") String keyword, @Param("dataType") String dataType);

    @Select("""
            SELECT id, code, name, data_type AS dataType, number_type AS numberType,
                   source_type AS sourceType, unit, access_mode AS accessMode, sort,
                   (SELECT COUNT(*) FROM czy_thing_model c WHERE c.root_id = t.id AND c.id <> t.id) AS childCount,
                   DATE_FORMAT(create_time, '%Y-%m-%d %H:%i') AS createTime
            FROM czy_thing_model t WHERE parent_id = 0
              AND (#{keyword} IS NULL OR #{keyword} = '' OR code LIKE CONCAT('%', #{keyword}, '%') OR name LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{dataType} IS NULL OR #{dataType} = '' OR data_type = #{dataType})
            ORDER BY sort, id LIMIT #{offset}, #{pageSize}
            """)
    List<Map<String, Object>> selectRoots(@Param("keyword") String keyword, @Param("dataType") String dataType,
            @Param("offset") int offset, @Param("pageSize") int pageSize);

    @Select("""
            SELECT id, code, name, data_type AS dataType, source_type AS sourceType, formula, unit, sort,
                   (SELECT COUNT(*) FROM czy_thing_model c WHERE c.root_id = t.id AND c.id <> t.id) AS childCount
            FROM czy_thing_model t WHERE parent_id = 0 ORDER BY sort, id LIMIT 10000
            """)
    List<Map<String, Object>> selectConfigPool();

    @Select("SELECT id FROM czy_thing_model WHERE id = #{id} AND parent_id = 0")
    Long selectRootId(@Param("id") Long id);

    @Select("SELECT code FROM czy_thing_model WHERE id = #{id}")
    String selectCodeById(@Param("id") Long id);

    @Select("SELECT name FROM czy_thing_model WHERE id = #{id}")
    String selectNameById(@Param("id") Long id);

    @Select("""
            SELECT id, parent_id AS parentId, code, name, data_type AS dataType, number_type AS numberType,
                   source_type AS sourceType, fixed_value AS fixedValue, formula, unit, unit_name AS unitName,
                   min_value AS minValue, max_value AS `maxValue`, step_value AS stepValue,
                   access_mode AS accessMode, is_required AS `required`, sort, remark
            FROM czy_thing_model WHERE root_id = #{rootId} ORDER BY parent_id, sort, id
            """)
    List<Map<String, Object>> selectTreeRows(@Param("rootId") Long rootId);

    @Select("""
            SELECT id, root_id AS rootId, parent_id AS parentId, code, name, data_type AS dataType,
                   source_type AS sourceType, fixed_value AS fixedValue, unit,
                   min_value AS minValue, max_value AS `maxValue`, step_value AS stepValue
            FROM czy_thing_model ORDER BY root_id, parent_id, sort, id
            """)
    List<Map<String, Object>> selectCalculationRows();

    @Select("SELECT COUNT(*) FROM czy_thing_model WHERE parent_id = 0 AND code = #{code} AND (#{excludeId} IS NULL OR id <> #{excludeId})")
    long countRootCode(@Param("code") String code, @Param("excludeId") Long excludeId);

    @Insert("""
            INSERT INTO czy_thing_model (root_id, parent_id, code, name, data_type, number_type, source_type,
                fixed_value, formula, unit, unit_name, min_value, max_value, step_value, access_mode, is_required, sort,
                remark, create_by, update_by)
            VALUES (#{rootId}, #{parentId}, #{row.code}, #{row.name}, #{row.dataType}, #{row.numberType},
                #{row.sourceType}, #{row.fixedValue}, #{row.formula}, #{row.unit}, #{row.unitName}, #{row.minValue},
                #{row.maxValue}, #{row.stepValue}, #{row.accessMode}, #{row.required}, #{row.sort},
                #{row.remark}, #{operator}, #{operator})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "row.id")
    int insert(@Param("rootId") Long rootId, @Param("parentId") Long parentId,
            @Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("UPDATE czy_thing_model SET root_id = #{id} WHERE id = #{id} AND parent_id = 0")
    int setRootId(@Param("id") Long id);

    @Update("""
            UPDATE czy_thing_model SET code = #{row.code}, name = #{row.name}, data_type = #{row.dataType},
                number_type = #{row.numberType}, source_type = #{row.sourceType}, fixed_value = #{row.fixedValue},
                formula = #{row.formula}, unit = #{row.unit}, unit_name = #{row.unitName}, min_value = #{row.minValue}, max_value = #{row.maxValue},
                step_value = #{row.stepValue}, access_mode = #{row.accessMode}, is_required = #{row.required},
                sort = #{row.sort}, remark = #{row.remark}, update_by = #{operator}
            WHERE id = #{id} AND parent_id = 0
            """)
    int updateRoot(@Param("id") Long id, @Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Delete("DELETE FROM czy_thing_model WHERE root_id = #{rootId} AND id <> #{rootId}")
    int deleteDescendants(@Param("rootId") Long rootId);

    @Delete("DELETE FROM czy_thing_model WHERE id = #{id} AND parent_id = 0")
    int deleteRoot(@Param("id") Long id);
}
