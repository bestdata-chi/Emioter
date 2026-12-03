package com.scaffold.business.network.mapper;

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
public interface NetworkMapper {
    @Select("SELECT id, name, type, protocol, config, listen_port AS listenPort FROM czy_network WHERE status = 1 AND type IN ('tcp', 'udp') ORDER BY id")
    List<Map<String, Object>> selectEnabledTcpUdpListeners();

    @Update("UPDATE czy_network SET connection_status = #{status} WHERE id = #{id}")
    int updateConnectionStatus(@Param("id") Long id, @Param("status") int status);

    @Update("UPDATE czy_network SET connection_status = 0")
    int resetConnectionStatuses();

    @Update("UPDATE czy_network_connection SET disconnected_at = CURRENT_TIMESTAMP WHERE transport_type = 'tcp' AND disconnected_at IS NULL")
    int closeStaleTcpConnections();

    @Insert("INSERT INTO czy_network_connection (network_id, transport_type, remote_ip, connected_at) VALUES (#{networkId}, 'tcp', #{remoteIp}, CURRENT_TIMESTAMP)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insertTcpConnection(Map<String, Object> connection);

    @Update("UPDATE czy_network_connection SET disconnected_at = CURRENT_TIMESTAMP WHERE id = #{recordId} AND disconnected_at IS NULL")
    int closeConnection(@Param("recordId") Long recordId);

    @Select("SELECT id, transport_type AS transportType, remote_ip AS remoteIp, username, client_id AS clientId, connected_at AS connectedAt, disconnected_at AS disconnectedAt FROM czy_network_connection WHERE network_id = #{networkId} AND (#{ip} IS NULL OR #{ip} = '' OR remote_ip LIKE CONCAT('%', #{ip}, '%')) AND (#{connected} IS NULL OR (#{connected} = 1 AND disconnected_at IS NULL) OR (#{connected} = 0 AND disconnected_at IS NOT NULL)) ORDER BY id DESC LIMIT #{offset}, #{pageSize}")
    List<Map<String, Object>> selectConnectionPage(@Param("networkId") Long networkId, @Param("ip") String ip, @Param("connected") Integer connected, @Param("offset") int offset, @Param("pageSize") int pageSize);

    @Select("SELECT COUNT(*) FROM czy_network_connection WHERE network_id = #{networkId} AND (#{ip} IS NULL OR #{ip} = '' OR remote_ip LIKE CONCAT('%', #{ip}, '%')) AND (#{connected} IS NULL OR (#{connected} = 1 AND disconnected_at IS NULL) OR (#{connected} = 0 AND disconnected_at IS NOT NULL))")
    long countConnections(@Param("networkId") Long networkId, @Param("ip") String ip, @Param("connected") Integer connected);

    @Select("SELECT id, name, type, protocol, listen_port AS listenPort FROM czy_network WHERE type = #{type} AND listen_port = #{port} AND status = 1")
    Map<String, Object> selectEnabledByPort(@Param("type") String type, @Param("port") int port);

    @Select("""
            SELECT n.id, n.name, n.type, n.protocol, CASE WHEN n.type = 'mqtt' THEN JSON_REMOVE(n.config, '$.password') ELSE n.config END AS config,
                   n.listen_port AS listenPort, n.status, n.remark, n.connection_status AS connectionStatus,
                   (SELECT COUNT(*) FROM czy_network_connection c WHERE c.network_id = n.id AND c.disconnected_at IS NULL) AS connectedCount,
                   DATE_FORMAT(n.create_time, '%Y-%m-%d %H:%i') AS createTime
            FROM czy_network n
            WHERE (#{keyword} IS NULL OR #{keyword} = '' OR n.name LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{type} IS NULL OR #{type} = '' OR n.type = #{type})
              AND (#{status} IS NULL OR n.status = #{status})
            ORDER BY n.id DESC LIMIT #{offset}, #{pageSize}
            """)
    List<Map<String, Object>> selectPage(@Param("keyword") String keyword, @Param("type") String type,
            @Param("status") Integer status, @Param("offset") int offset, @Param("pageSize") int pageSize);

    @Select("""
            SELECT COUNT(*) FROM czy_network
            WHERE (#{keyword} IS NULL OR #{keyword} = '' OR name LIKE CONCAT('%', #{keyword}, '%'))
              AND (#{type} IS NULL OR #{type} = '' OR type = #{type})
              AND (#{status} IS NULL OR status = #{status})
            """)
    long count(@Param("keyword") String keyword, @Param("type") String type, @Param("status") Integer status);

    @Select("SELECT id, name, type, status FROM czy_network WHERE status = 1 ORDER BY name, id")
    List<Map<String, Object>> selectOptions();

    @Select("SELECT id FROM czy_network WHERE id = #{id} AND status = 1")
    Long selectOption(@Param("id") Long id);

    @Select("SELECT id, type, config, listen_port AS listenPort, status, mqtt_username AS mqttUsername, mqtt_salt AS mqttSalt FROM czy_network WHERE id = #{id}")
    Map<String, Object> selectById(@Param("id") Long id);

    @Select("SELECT id, name, type, protocol, config, listen_port AS listenPort, status FROM czy_network WHERE id = #{id}")
    Map<String, Object> selectListenerById(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM czy_network WHERE name = #{name} AND (#{excludeId} IS NULL OR id <> #{excludeId})")
    long countName(@Param("name") String name, @Param("excludeId") Long excludeId);

    @Select("SELECT COUNT(*) FROM czy_network WHERE type = #{type} AND listen_port = #{port} AND (#{excludeId} IS NULL OR id <> #{excludeId})")
    long countPort(@Param("type") String type, @Param("port") int port, @Param("excludeId") Long excludeId);

    @Select("SELECT COUNT(*) FROM czy_device WHERE network_id = #{id} AND deleted = 0")
    long countDevices(@Param("id") Long id);

    @Insert("""
            INSERT INTO czy_network (name, type, protocol, config, listen_port, mqtt_username, mqtt_salt, status, remark, create_by, update_by)
            VALUES (#{row.name}, #{row.type}, #{row.protocol}, CAST(#{row.config} AS JSON), #{row.listenPort}, #{row.mqttUsername}, #{row.salt}, #{row.status}, #{row.remark}, #{operator}, #{operator})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "row.id")
    int insert(@Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Update("""
            UPDATE czy_network SET name = #{row.name}, type = #{row.type}, protocol = #{row.protocol}, config = CAST(#{row.config} AS JSON),
                listen_port = #{row.listenPort}, mqtt_username = #{row.mqttUsername}, mqtt_salt = #{row.salt},
                status = #{row.status}, remark = #{row.remark}, update_by = #{operator}
            WHERE id = #{id}
            """)
    int update(@Param("id") Long id, @Param("row") Map<String, Object> row, @Param("operator") String operator);

    @Select("SELECT COUNT(*) FROM mqtt_user WHERE username = #{username}")
    long countMqttUsername(@Param("username") String username);

    @Insert("INSERT INTO mqtt_user (username, password_hash, salt, is_superuser, created) VALUES (#{username}, #{passwordHash}, #{salt}, 0, CURRENT_TIMESTAMP)")
    int insertMqttUser(@Param("username") String username, @Param("passwordHash") String passwordHash, @Param("salt") String salt);

    @Delete("DELETE FROM mqtt_user WHERE username = #{username} AND is_superuser = 0")
    int deleteMqttUser(@Param("username") String username);

    @Delete("DELETE FROM czy_network WHERE id = #{id}")
    int delete(@Param("id") Long id);
}
