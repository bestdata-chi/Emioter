-- 测点类型授权按钮权限（占位按钮，暂不接业务）
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, path, component, permission, sort, visible, status)
SELECT 6014, 601, '测点类型授权', 'btn', '', '', 'industry:measurement-template:grant', 4, 1, 1
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 6014);

INSERT INTO sys_role_menu (role_id, menu_id)
SELECT 1, 6014
WHERE NOT EXISTS (SELECT 1 FROM sys_role_menu WHERE role_id = 1 AND menu_id = 6014);
