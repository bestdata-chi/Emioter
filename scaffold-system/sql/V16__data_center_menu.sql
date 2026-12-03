-- V16 菜单调整：新建一级目录「数据中心」（410），把数据监测、转发列表、转发目标三个页面
-- 从「数据监测系统」（400）迁入；400 保留设备管理、物模型、网络组件、场景联动。
-- 页面 path 不变（仍为 /data-monitor/*），已有收藏与分享链接不会失效。
-- 执行前核对：
--   SELECT id, parent_id, menu_name, path, sort FROM sys_menu WHERE id IN (400, 404, 406, 407, 410, 500);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 410, 0, '数据中心', 'dir', 'database', '/data-center', NULL, NULL, 5, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 410 OR path = '/data-center');

-- 一级菜单排序：数据中心(5) → 数据监测系统(6) → 消息中心(7)
UPDATE sys_menu SET sort = 5 WHERE id = 410;
UPDATE sys_menu SET sort = 6 WHERE id = 400;
UPDATE sys_menu SET sort = 7 WHERE id = 500;

-- 迁入数据中心，并重排组内顺序
UPDATE sys_menu SET parent_id = 410, sort = 1 WHERE id = 404;
UPDATE sys_menu SET parent_id = 410, sort = 2 WHERE id = 406;
UPDATE sys_menu SET parent_id = 410, sort = 3 WHERE id = 407;

-- 角色授权：拥有被迁移页面的角色一并授予新目录，
-- 否则非超管角色的子菜单会因父级缺失而变成一级菜单。
INSERT INTO sys_role_menu (role_id, menu_id)
SELECT r.role_id, 410
FROM (SELECT DISTINCT role_id FROM sys_role_menu WHERE menu_id IN (404, 406, 407)) r
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu x WHERE x.role_id = r.role_id AND x.menu_id = 410);
