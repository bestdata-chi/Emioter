package com.scaffold.business.device.mapper;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

@Mapper
public interface DeviceThingModelMapper {
    @Select("""
            SELECT tm.id, tm.parent_id AS parentId, tm.code, tm.name, tm.data_type AS dataType,
                   tm.source_type AS sourceType, tm.fixed_value AS fixedValue, tm.formula,
                   tm.step_value AS stepValue
            FROM czy_device_thing_model dm
            JOIN czy_thing_model tm ON tm.root_id = dm.thing_model_id
            WHERE dm.device_id = #{deviceId}
            ORDER BY dm.sort, tm.parent_id, tm.sort, tm.id
            """)
    List<Map<String, Object>> selectInboundFields(@Param("deviceId") Long deviceId);

    @Select("""
            SELECT tm.id, tm.parent_id AS parentId, tm.code, tm.name, tm.data_type AS dataType,
                   tm.source_type AS sourceType, tm.formula, tm.unit, tm.step_value AS stepValue
            FROM czy_device_thing_model dm
            JOIN czy_thing_model tm ON tm.root_id = dm.thing_model_id
            WHERE dm.device_id = #{deviceId}
            ORDER BY dm.sort, tm.parent_id, tm.sort, tm.id
            """)
    List<Map<String, Object>> selectPublicFields(@Param("deviceId") Long deviceId);

    /** 工作台物模型读数：额外取量程上下限，供接近边界与超限着色。 */
    @Select("""
            SELECT tm.id, tm.parent_id AS parentId, tm.code, tm.name, tm.data_type AS dataType,
                   tm.source_type AS sourceType, tm.unit, tm.min_value AS minValue,
                   tm.max_value AS `maxValue`, tm.step_value AS stepValue
            FROM czy_device_thing_model dm
            JOIN czy_thing_model tm ON tm.root_id = dm.thing_model_id
            WHERE dm.device_id = #{deviceId}
            ORDER BY dm.sort, tm.parent_id, tm.sort, tm.id
            """)
    List<Map<String, Object>> selectWorkbenchFields(@Param("deviceId") Long deviceId);

    @Select("""
            SELECT d.device_code FROM czy_device_thing_model dm
            JOIN czy_device d ON d.id = dm.device_id AND d.deleted = 0
            WHERE dm.thing_model_id = #{rootId}
            """)
    List<String> selectDeviceCodesByRoot(@Param("rootId") Long rootId);

    @Select("SELECT id, device_code AS deviceCode, device_name AS deviceName FROM czy_device WHERE id = #{id} AND deleted = 0")
    Map<String, Object> selectDevice(@Param("id") Long id);

    @Select("SELECT id, device_code AS deviceCode, device_name AS deviceName FROM czy_device WHERE deleted = 0 ORDER BY device_name, id")
    List<Map<String, Object>> selectAllDevices();

    @Select("""
            SELECT tm.id, tm.code, tm.name, tm.data_type AS dataType, tm.source_type AS sourceType,
                   tm.formula, tm.unit, tm.sort, (SELECT COUNT(*) FROM czy_thing_model c WHERE c.root_id = tm.id AND c.id <> tm.id) AS childCount
            FROM czy_device_thing_model dm
            JOIN czy_thing_model tm ON tm.id = dm.thing_model_id AND tm.parent_id = 0
            JOIN czy_device d ON d.id = dm.device_id AND d.deleted = 0
            WHERE dm.device_id = #{deviceId}
            ORDER BY dm.sort, dm.id
            """)
    List<Map<String, Object>> selectBound(@Param("deviceId") Long deviceId);

    @Select("""
            SELECT d.id AS deviceId, d.device_code AS deviceCode, d.device_name AS deviceName,
                   d.category, d.model, d.manufacturer, d.serial_number AS serialNumber,
                   d.location, d.install_date AS installDate, d.status AS deviceStatus,
                   d.communication_status AS communicationStatus, d.remark,
                   d.network_id AS networkId, n.name AS networkName, n.type AS networkType, d.group_id AS groupId,
                   tm.id AS modelId, tm.code AS modelCode, tm.name AS modelName,
                   tm.data_type AS dataType, tm.source_type AS sourceType, tm.formula, tm.unit, tm.step_value AS stepValue,
                   (SELECT COUNT(*) FROM czy_thing_model c WHERE c.root_id = tm.id AND c.id <> tm.id) AS childCount
            FROM czy_device d LEFT JOIN czy_network n ON n.id = d.network_id
            LEFT JOIN czy_device_thing_model dm ON dm.device_id = d.id
            LEFT JOIN czy_thing_model tm ON tm.id = dm.thing_model_id AND tm.parent_id = 0
            WHERE d.deleted = 0
            ORDER BY d.device_name, dm.sort, dm.id
            """)
    List<Map<String, Object>> selectDeviceModelGraph();

    @Delete("DELETE FROM czy_device_thing_model WHERE device_id = #{deviceId}")
    int deleteByDevice(@Param("deviceId") Long deviceId);

    @Delete("DELETE FROM czy_device_thing_model WHERE thing_model_id = #{thingModelId}")
    int deleteByThingModel(@Param("thingModelId") Long thingModelId);

    @Insert("""
            INSERT INTO czy_device_thing_model (device_id, thing_model_id, sort, create_by, update_by)
            VALUES (#{deviceId}, #{thingModelId}, #{sort}, #{operator}, #{operator})
            """)
    int insert(@Param("deviceId") Long deviceId, @Param("thingModelId") Long thingModelId,
            @Param("sort") int sort, @Param("operator") String operator);
}
