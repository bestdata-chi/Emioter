-- 在 V3__device_management.sql 与 V4__thing_model.sql 后执行。
-- 关联对象为设备与顶级物模型（parent_id = 0）；物模型属性树仍保存在 czy_thing_model。
-- 预检查关联表是否已存在，若存在先核对结构：
-- SELECT table_name FROM information_schema.tables
-- WHERE table_schema = DATABASE() AND table_name = 'czy_device_thing_model';
-- 菜单权限冲突检查：
-- SELECT id, menu_name, parent_id, permission FROM sys_menu
-- WHERE id = 4014 OR permission = 'data:device:thing-model:config';

CREATE TABLE IF NOT EXISTS czy_device_thing_model (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '关联记录 ID',
    device_id BIGINT NOT NULL COMMENT '设备 ID，对应 czy_device.id',
    thing_model_id BIGINT NOT NULL COMMENT '顶级物模型 ID，对应 czy_thing_model.id',
    sort INT NOT NULL DEFAULT 0 COMMENT '该设备下物模型显示顺序',
    create_by VARCHAR(64) DEFAULT NULL COMMENT '创建人',
    update_by VARCHAR(64) DEFAULT NULL COMMENT '更新人',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_czy_device_thing_model (device_id, thing_model_id),
    KEY idx_czy_device_thing_model_model (thing_model_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备与顶级物模型关联表';

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4014, 401, '配置物模型', 'btn', '', '', '', 'data:device:thing-model:config', 4, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4014 OR permission = 'data:device:thing-model:config');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT 1, id FROM sys_menu WHERE permission = 'data:device:thing-model:config';
