-- V21 新增一级目录「行业模板」(600) 及其下二级页面「测点模版」(601)。
-- 执行前核对：
--   SELECT id, parent_id, menu_name, path, component FROM sys_menu
--   WHERE id IN (600, 601) OR path IN ('/industry-template', '/industry-template/measurement-template');
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 600, 0, '行业模板', 'dir', 'layers', '/industry-template', NULL, NULL, 8, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 600 OR path = '/industry-template');

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 601, 600, '测点模版', 'menu', 'grid', '/industry-template/measurement-template', 'industry-template/measurement-template/index', 'industry:measurement-template:list', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 601 OR path = '/industry-template/measurement-template');

-- 超级管理员授权；其他角色在角色管理中按需勾选
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT 1, id FROM sys_menu WHERE id IN (600, 601);
