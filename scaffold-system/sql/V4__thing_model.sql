-- 在已执行 V3__device_management.sql 后执行。
-- 先检查菜单 ID、路径和权限码是否已被占用；有冲突时调整下方 ID 后再执行：
-- SELECT id, menu_name, path, permission FROM sys_menu WHERE id IN (402, 4021, 4022, 4023)
--    OR path = '/data-monitor/thing-model'
--    OR permission IN ('data:thing-model:list', 'data:thing-model:add', 'data:thing-model:edit', 'data:thing-model:remove');

CREATE TABLE IF NOT EXISTS czy_thing_model (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '物模型节点 ID',
    root_id BIGINT NOT NULL DEFAULT 0 COMMENT '所属根物模型 ID；根节点等于自身 ID',
    parent_id BIGINT NOT NULL DEFAULT 0 COMMENT '父节点 ID；0 表示顶级物模型',
    code VARCHAR(50) NOT NULL COMMENT '属性编码，对应物模型标识符；同级唯一',
    name VARCHAR(100) NOT NULL COMMENT '属性名称',
    data_type VARCHAR(16) NOT NULL COMMENT '数据类型：number 数字、struct 结构体',
    number_type VARCHAR(16) DEFAULT NULL COMMENT '数字类型：int32、float、double；结构体为空',
    source_type VARCHAR(16) NOT NULL DEFAULT 'report' COMMENT '数据来源：report 设备上报、fixed 固定值；结构体为 report',
    fixed_value DECIMAL(20,6) DEFAULT NULL COMMENT '固定数值；仅来源为 fixed 的数字节点使用',
    unit VARCHAR(32) DEFAULT NULL COMMENT '单位符号，例如 ℃、% ',
    unit_name VARCHAR(64) DEFAULT NULL COMMENT '单位名称，例如摄氏度',
    min_value DECIMAL(20,6) DEFAULT NULL COMMENT '数字最小值',
    max_value DECIMAL(20,6) DEFAULT NULL COMMENT '数字最大值',
    step_value DECIMAL(20,6) DEFAULT NULL COMMENT '数字步长，必须大于零',
    access_mode VARCHAR(2) NOT NULL DEFAULT 'r' COMMENT '读写模式：r 只读、rw 读写',
    is_required TINYINT NOT NULL DEFAULT 0 COMMENT '是否必填：1 是、0 否',
    sort INT NOT NULL DEFAULT 0 COMMENT '同级显示顺序',
    remark VARCHAR(500) DEFAULT NULL COMMENT '属性说明',
    create_by VARCHAR(64) DEFAULT NULL COMMENT '创建人',
    update_by VARCHAR(64) DEFAULT NULL COMMENT '更新人',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_czy_thing_model_sibling_code (parent_id, code),
    KEY idx_czy_thing_model_root (root_id),
    KEY idx_czy_thing_model_parent_sort (parent_id, sort)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='物模型属性节点表（父子层级）';

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 402, 400, '物模型', 'menu', 'layers', '/data-monitor/thing-model', 'data-monitor/thing-model/index', 'data:thing-model:list', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 402);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4021, 402, '新增物模型', 'btn', '', '', '', 'data:thing-model:add', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4021);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4022, 402, '编辑物模型', 'btn', '', '', '', 'data:thing-model:edit', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4022);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4023, 402, '删除物模型', 'btn', '', '', '', 'data:thing-model:remove', 3, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4023);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT 1, id FROM sys_menu WHERE id IN (402, 4021, 4022, 4023);
