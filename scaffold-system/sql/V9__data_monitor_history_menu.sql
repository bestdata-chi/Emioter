-- 执行前核对目标库 sys_menu：ID 404、路径和权限标识均不得被其他菜单占用。
-- SELECT id, menu_name, path, permission FROM sys_menu WHERE id = 404
--    OR path = '/data-monitor/history' OR permission = 'data:device:list';
-- 复用设备查看权限：数据监测只读取该权限已有的设备及历史数据接口。
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 404, 400, '数据监测', 'menu', 'activity', '/data-monitor/history', 'data-monitor/history/index', 'data:device:list', 4, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 404 OR path = '/data-monitor/history');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT role_id, 404 FROM sys_role_menu WHERE menu_id = 401;
