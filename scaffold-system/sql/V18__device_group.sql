-- 设备分组：单组归属，用于设备归类与列表筛选，不接角色数据权限。
-- 预检查（发现冲突先停止，调整下方菜单 ID 或路径后再执行）：
-- SELECT id, menu_name, path, permission FROM sys_menu WHERE id IN (408, 4081, 4082, 4083)
--    OR path = '/data-monitor/device-group' OR permission LIKE 'data:device-group:%';
-- SELECT id, name FROM czy_device_group;
CREATE TABLE IF NOT EXISTS czy_device_group (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '分组 ID',
    name VARCHAR(100) NOT NULL COMMENT '分组名称',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '分组状态：1 启用，0 停用',
    remark VARCHAR(500) DEFAULT NULL COMMENT '备注',
    create_by VARCHAR(64) DEFAULT NULL COMMENT '创建人',
    update_by VARCHAR(64) DEFAULT NULL COMMENT '更新人',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_czy_device_group_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备分组表';

-- 设备归属单个分组；group_id 为空表示未分组。删除分组前须确认无设备引用。
ALTER TABLE czy_device ADD COLUMN group_id BIGINT DEFAULT NULL COMMENT '设备分组 ID' AFTER location;
ALTER TABLE czy_device ADD KEY idx_czy_device_group_id (group_id);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 408, 400, '设备分组', 'menu', 'layers', '/data-monitor/device-group', 'data-monitor/device-group/index', 'data:device-group:list', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 408);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4081, 408, '新增分组', 'btn', '', '', '', 'data:device-group:add', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4081);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4082, 408, '编辑分组', 'btn', '', '', '', 'data:device-group:edit', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4082);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4083, 408, '删除分组', 'btn', '', '', '', 'data:device-group:remove', 3, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4083);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT 1, id FROM sys_menu WHERE id IN (408, 4081, 4082, 4083);
