-- 历史报表：按设备与物模型测点做日/月汇总，异步导出不阻塞主线程。
-- 预检查（发现冲突先停止，调整下方菜单 ID 或路径后再执行）：
-- SELECT id, menu_name, path, permission FROM sys_menu WHERE id IN (409, 4091, 4092)
--    OR path = '/data-monitor/report' OR permission LIKE 'data:report:%';
-- 上报值与计算值（source_type='calculated'）都以相同格式写时序库，报表一并汇总，来源列区分。
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 409, 400, '历史报表', 'menu', 'chart', '/data-monitor/report', 'data-monitor/report/index', 'data:report:list', 3, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 409);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4091, 409, '查询报表', 'btn', '', '', '', 'data:report:query', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4091);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4092, 409, '导出报表', 'btn', '', '', '', 'data:report:export', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4092);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT 1, id FROM sys_menu WHERE id IN (409, 4091, 4092);
