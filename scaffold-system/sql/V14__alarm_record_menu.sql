-- V14 告警记录：补已读状态与处理方法字段，并在「消息中心」下挂告警记录菜单。
-- 执行前核对目标库：菜单 ID 503、5031-5033 与路径、权限标识不得被其他菜单占用。
-- SELECT id, menu_name, path, permission FROM sys_menu WHERE id IN (503, 5031, 5032, 5033)
--    OR path = '/notify/alarm' OR permission LIKE 'notify:alarm:%';

-- 已读状态：1 已读、0 未读；read_time 记录首次读取时间
ALTER TABLE czy_alarm_record
    ADD COLUMN read_status TINYINT NOT NULL DEFAULT 0 COMMENT '已读状态：0 未读、1 已读' AFTER status,
    ADD COLUMN read_time   DATETIME NULL COMMENT '首次标为已读的时间' AFTER read_status,
    ADD COLUMN handle_method VARCHAR(50) NULL COMMENT '处理方法：现场处理/远程复位/远程配置/误报忽略/转派他人等' AFTER read_time,
    ADD KEY idx_alarm_read (read_status);

-- 二级菜单：告警记录（消息中心下，sort 3）
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 503, 500, '告警记录', 'menu', 'alert', '/notify/alarm', 'notify/alarm/index', 'notify:alarm:list', 3, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 503 OR path = '/notify/alarm');

-- 按钮：标为已读 / 处理 / 删除
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 5031, 503, '标为已读', 'btn', '', '', '', 'notify:alarm:read', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 5031);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 5032, 503, '处理告警', 'btn', '', '', '', 'notify:alarm:handle', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 5032);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 5033, 503, '删除告警', 'btn', '', '', '', 'notify:alarm:remove', 3, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 5033);

-- 授权：已拥有「消息中心」菜单的角色同时获得告警记录菜单与按钮
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT role_id, m.menu_id FROM sys_role_menu r
JOIN (SELECT 503 AS menu_id UNION SELECT 5031 UNION SELECT 5032 UNION SELECT 5033) m
WHERE r.menu_id = 500;
