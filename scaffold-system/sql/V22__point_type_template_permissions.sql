-- V22 测点模版按钮权限：挂在「测点模版」(601) 下，供 PermissionButton 使用。
-- 执行前核对：
--   SELECT id, parent_id, menu_name, permission FROM sys_menu WHERE id IN (601, 6011, 6012, 6013);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 6011, 601, '新增模版', 'btn', '', '', '', 'industry:measurement-template:add', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6011);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 6012, 601, '编辑模版', 'btn', '', '', '', 'industry:measurement-template:edit', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6012);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 6013, 601, '删除模版', 'btn', '', '', '', 'industry:measurement-template:remove', 3, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6013);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT 1, id FROM sys_menu WHERE id IN (6011, 6012, 6013);
