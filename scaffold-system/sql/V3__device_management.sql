-- 请先核对目标库中 sys_menu 的占用 ID、路径和权限码，再由管理员手工执行。
-- 预检查（发现冲突时先停止，调整下方菜单 ID 或路径后再执行）：
-- SELECT id, menu_name, path, permission FROM sys_menu WHERE id IN (400, 401, 4011, 4012, 4013)
--    OR path IN ('/data-monitor', '/data-monitor/device')
--    OR permission IN ('data:device:list', 'data:device:add', 'data:device:edit', 'data:device:remove');
CREATE TABLE IF NOT EXISTS czy_device (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '设备 ID',
    device_code VARCHAR(64) NOT NULL COMMENT '设备编号，唯一业务标识',
    device_name VARCHAR(100) NOT NULL COMMENT '设备名称',
    category VARCHAR(64) NOT NULL COMMENT '设备类型',
    model VARCHAR(100) DEFAULT NULL COMMENT '设备型号',
    manufacturer VARCHAR(100) DEFAULT NULL COMMENT '生产厂商',
    serial_number VARCHAR(100) DEFAULT NULL COMMENT '出厂序列号',
    location VARCHAR(200) DEFAULT NULL COMMENT '安装位置',
    install_date DATE DEFAULT NULL COMMENT '安装日期',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '设备状态：1 正常，0 停用',
    remark VARCHAR(500) DEFAULT NULL COMMENT '备注',
    qr_token CHAR(36) NOT NULL COMMENT '扫码详情随机访问标识',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '删除标记：0 未删除，1 已删除',
    create_by VARCHAR(64) DEFAULT NULL COMMENT '创建人',
    update_by VARCHAR(64) DEFAULT NULL COMMENT '更新人',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_czy_device_code (device_code),
    UNIQUE KEY uk_czy_device_qr_token (qr_token),
    KEY idx_czy_device_category_status (category, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据监测设备表';

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 400, 0, '数据监测系统', 'dir', 'monitor', '/data-monitor', '', '', 5, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 400);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 401, 400, '设备管理', 'menu', 'database', '/data-monitor/device', 'data-monitor/device/index', 'data:device:list', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 401);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4011, 401, '新增设备', 'btn', '', '', '', 'data:device:add', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4011);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4012, 401, '编辑设备', 'btn', '', '', '', 'data:device:edit', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4012);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4013, 401, '删除设备', 'btn', '', '', '', 'data:device:remove', 3, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4013);

-- 超级管理员可自动识别新权限；此关联使角色菜单勾选状态也同步显示。
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT 1, id FROM sys_menu WHERE id IN (400, 401, 4011, 4012, 4013);
