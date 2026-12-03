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
public interface DeviceMapper {

    @Select("SELECT id, device_code AS deviceCode, network_id AS networkId, status FROM czy_device WHERE device_code = #{code} AND deleted = 0")
    Map<String, Object> selectInboundByCode(@Param("code") String code);

    @Select("SELECT id, device_code AS deviceCode, network_id AS networkId, status FROM czy_device WHERE network_id = #{networkId} AND deleted = 0")
    List<Map<String, Object>> selectInboundByNetwork(@Param("networkId") Long networkId);

    @Select("SELECT device_code AS deviceCode FROM czy_device WHERE id = #{id} AND deleted = 0")
    String selectCodeById(@Param("id") Long id);

    @Update("UPDATE czy_device SET communication_status = #{status} WHERE network_id = #{networkId} AND deleted = 0 AND communication_status <> #{status}")
    int updateNetworkCommunicationStatus(@Param("networkId") Long networkId, @Param("status") int status);

    @Select("SELECT network_id FROM czy_device WHERE device_code = #{code} AND deleted = 0")
    Long selectNetworkIdByCode(@Param("code") String code);

    @Update("UPDATE czy_device SET communication_status = #{status} WHERE device_code = #{code} AND deleted = 0 AND communication_status <> #{status} AND (#{status} = 1 OR communication_status = 1)")
    int updateCommunicationStatusByCode(@Param("code") String code, @Param("status") int status);

    /** 仅在离线转在线时命中，返回 1 表示发生了上线状态跃迁（场景引擎据此触发上线事件）。 */
    @Update("UPDATE czy_device SET communication_status = 1 WHERE id = #{id} AND deleted = 0 AND communication_status <> 1")
    int markCommunicationConnected(@Param("id") Long id);

    @Select("SELECT id, device_code AS deviceCode, device_name AS deviceName FROM czy_device WHERE id = #{id} AND deleted = 0")
    Map<String, Object> selectBriefById(@Param("id") Long id);

    @Select("SELECT communication_status FROM czy_device WHERE id = #{id} AND deleted = 0")
    Integer selectCommunicationStatus(@Param("id") Long id);

    @Select("SELECT id FROM czy_device WHERE network_id = #{networkId} AND deleted = 0 AND communication_status = 1")
    List<Long> selectOnlineDeviceIdsByNetwork(@Param("networkId") Long networkId);

    @Update("UPDATE czy_device SET communication_status = 2 WHERE communication_status = 1 AND deleted = 0")
    int resetConnectedCommunicationStatuses();

    @Select("""
            SELECT COUNT(*) FROM czy_device
            WHERE deleted = 0
              AND (#{keyword} IS NULL OR #{keyword} = '' OR device_code LIKE CONCAT('%', #{keyword}, '%') OR device_name LIKE CONCAT('%', #{keyword}, '%') OR serial_number LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{category} IS NULL OR #{category} = '' OR category = #{category})
              AND (#{status} IS NULL OR status = #{status})
              AND (#{groupId} IS NULL OR group_id = #{groupId})
            """)
    long count(@Param("keyword") String keyword, @Param("category") String category,
            @Param("status") Integer status, @Param("groupId") Long groupId);

    @Select("""
            SELECT d.id, d.device_code AS deviceCode, d.device_name AS deviceName, d.category, d.model,
                   manufacturer, serial_number AS serialNumber, location, install_date AS installDate,
                   d.status, d.communication_status AS communicationStatus, d.remark,
                   d.qr_token AS qrToken, d.network_id AS networkId, n.name AS networkName, n.type AS networkType,
                   d.group_id AS groupId, g.name AS groupName,
                   DATE_FORMAT(d.create_time, '%Y-%m-%d %H:%i') AS createTime
            FROM czy_device d
            LEFT JOIN czy_network n ON n.id = d.network_id
            LEFT JOIN czy_device_group g ON g.id = d.group_id
            WHERE d.deleted = 0
              AND (#{keyword} IS NULL OR #{keyword} = '' OR d.device_code LIKE CONCAT('%', #{keyword}, '%') OR d.device_name LIKE CONCAT('%', #{keyword}, '%') OR d.serial_number LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{category} IS NULL OR #{category} = '' OR d.category = #{category})
              AND (#{status} IS NULL OR d.status = #{status})
              AND (#{groupId} IS NULL OR d.group_id = #{groupId})
            ORDER BY d.id DESC LIMIT #{offset}, #{pageSize}
            """)
    List<Map<String, Object>> selectPage(@Param("keyword") String keyword, @Param("category") String category,
            @Param("status") Integer status, @Param("groupId") Long groupId,
            @Param("offset") int offset, @Param("pageSize") int pageSize);

    @Select("""
            SELECT id, device_code AS deviceCode, device_name AS deviceName, category, model, manufacturer,
                   serial_number AS serialNumber, location, install_date AS installDate, status
            FROM czy_device WHERE qr_token = #{token} AND deleted = 0
            """)
    Map<String, Object> selectPublic(@Param("token") String token);

    @Select("SELECT COUNT(*) FROM czy_device WHERE device_code = #{code} AND (#{excludeId} IS NULL OR id <> #{excludeId})")
    long countCode(@Param("code") String code, @Param("excludeId") Long excludeId);

    @Insert("""
            INSERT INTO czy_device (device_code, device_name, category, model, manufacturer, serial_number,
                                    location, install_date, status, communication_status, remark, qr_token, network_id,
                                    group_id, create_by, update_by)
            VALUES (#{row.deviceCode}, #{row.deviceName}, #{row.category}, #{row.model}, #{row.manufacturer},
                    #{row.serialNumber}, #{row.location}, #{row.installDate}, #{row.status}, 3, #{row.remark},
                    #{row.qrToken}, #{row.networkId}, #{row.groupId}, #{operator}, #{operator})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "row.id")
    int insert(@Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("""
            UPDATE czy_device SET device_code = #{row.deviceCode}, device_name = #{row.deviceName},
                category = #{row.category}, model = #{row.model}, manufacturer = #{row.manufacturer},
                serial_number = #{row.serialNumber}, location = #{row.location}, install_date = #{row.installDate},
                status = #{row.status}, remark = #{row.remark}, network_id = #{row.networkId},
                group_id = #{row.groupId}, update_by = #{operator}
            WHERE id = #{id} AND deleted = 0
            """)
    int update(@Param("id") Long id, @Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("UPDATE czy_device SET deleted = 1, update_by = #{operator} WHERE id = #{id} AND deleted = 0")
    int softDelete(@Param("id") Long id, @Param("operator") String operator);
}
