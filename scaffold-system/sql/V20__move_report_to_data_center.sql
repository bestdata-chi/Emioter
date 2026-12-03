-- 历史报表菜单从「数据监测系统」(id=400) 移到「数据中心」(id=410)，并排在第二位。
-- 数据中心原有子菜单：404 数据监测(sort=1)、406 转发列表(sort=2)、407 转发目标(sort=3)。
-- 迁移后顺序：404 数据监测(1)、409 历史报表(2)、406 转发列表(3)、407 转发目标(4)。
-- 幂等：均为固定值赋值，重复执行结果一致。前端路由按菜单 path 独立注册，不拼父级路径，访问地址不变。
UPDATE sys_menu SET parent_id = 410, sort = 2, update_by = 'system', update_time = NOW() WHERE id = 409;
UPDATE sys_menu SET sort = 3, update_by = 'system', update_time = NOW() WHERE id = 406;
UPDATE sys_menu SET sort = 4, update_by = 'system', update_time = NOW() WHERE id = 407;
