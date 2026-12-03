-- Apply after V5__device_thing_model.sql.
-- Verify the existing device and menu schema first; no data rows are changed by this script.
-- SELECT id, menu_name, path, permission FROM sys_menu
-- WHERE id IN (403, 4031, 4032, 4033)
--    OR path = '/data-monitor/network'
--    OR permission IN ('data:network:list', 'data:network:add', 'data:network:edit', 'data:network:remove');
-- Paste and verify the provided mqtt_user DDL before execution:
-- SHOW CREATE TABLE mqtt_user;

CREATE TABLE IF NOT EXISTS czy_network (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '网络组件 ID',
    name VARCHAR(100) NOT NULL COMMENT '网络组件名称',
    type VARCHAR(8) NOT NULL COMMENT '传输类型：tcp、udp、mqtt',
    config JSON NOT NULL COMMENT '协议配置 JSON（TCP/UDP监听与拆包配置；MQTT服务端连接配置）',
    listen_port INT DEFAULT NULL COMMENT '本机监听端口；MQTT客户端连接端口不写入此列',
    mqtt_username VARCHAR(100) DEFAULT NULL COMMENT '关联 mqtt_user.username；只保存账号标识，不保存明文密码',
    mqtt_salt VARCHAR(6) DEFAULT NULL COMMENT '关联 mqtt_user.salt；仅用于维护凭据关联',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1 启用、0 停用',
    remark VARCHAR(500) DEFAULT NULL COMMENT '备注',
    create_by VARCHAR(64) DEFAULT NULL COMMENT '创建人',
    update_by VARCHAR(64) DEFAULT NULL COMMENT '更新人',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_czy_network_name (name),
    UNIQUE KEY uk_czy_network_type_port (type, listen_port),
    UNIQUE KEY uk_czy_network_mqtt_username (mqtt_username),
    KEY idx_czy_network_status_type (status, type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='网络组件配置表';

-- MySQL 5.7 does not support ADD COLUMN IF NOT EXISTS. If this migration was partially applied,
-- inspect information_schema and apply only the missing ALTER clauses.

-- Keep existing devices migratable; application validation requires networkId for all new/edited devices.
ALTER TABLE czy_device
    ADD COLUMN network_id BIGINT DEFAULT NULL COMMENT '关联网络组件 ID' AFTER remark,
    ADD KEY idx_czy_device_network (network_id);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 403, 400, '网络组件', 'menu', 'activity', '/data-monitor/network', 'data-monitor/network/index', 'data:network:list', 3, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 403 OR path = '/data-monitor/network' OR permission = 'data:network:list');
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4031, 403, '新增网络组件', 'btn', '', '', '', 'data:network:add', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4031 OR permission = 'data:network:add');
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4032, 403, '编辑网络组件', 'btn', '', '', '', 'data:network:edit', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4032 OR permission = 'data:network:edit');
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4033, 403, '删除网络组件', 'btn', '', '', '', 'data:network:remove', 3, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4033 OR permission = 'data:network:remove');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT 1, id FROM sys_menu WHERE id IN (403, 4031, 4032, 4033);
