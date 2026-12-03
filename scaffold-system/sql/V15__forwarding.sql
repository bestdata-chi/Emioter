-- V15 数据转发：转发规则、转发目标、逐目标转发记录，以及两个管理菜单。
-- 执行前核对目标库：菜单 ID 406、407、4061-4065、4071-4073 与路径、权限标识不得被占用。
-- SELECT id, menu_name, path, permission FROM sys_menu
-- WHERE id IN (406, 407, 4061, 4062, 4063, 4064, 4065, 4071, 4072, 4073)
--    OR path IN ('/data-monitor/forward', '/data-monitor/forward-target')
--    OR permission LIKE 'data:forward%';

CREATE TABLE IF NOT EXISTS czy_forward_rule (
    id              CHAR(36)     NOT NULL COMMENT '转发规则 UUID',
    name            VARCHAR(100) NOT NULL COMMENT '转发名称',
    code            CHAR(32)     NOT NULL COMMENT '转发编码：自动生成 32 位字母数字混合字符串',
    enabled         TINYINT      NOT NULL DEFAULT 0 COMMENT '是否启用：1 启用、0 停用',
    target_ids      JSON         NOT NULL COMMENT '转发目标 ID 数组，元素为 czy_forward_target.id',
    device_ids      JSON         NOT NULL COMMENT '需要转发的设备 ID 数组，元素为 czy_device.id',
    remark          VARCHAR(500) NULL COMMENT '备注',
    last_forwarded_at DATETIME   NULL COMMENT '最近转发时间',
    deleted         TINYINT      NOT NULL DEFAULT 0 COMMENT '删除标记：0 正常、1 已删除',
    create_by       VARCHAR(64)  NULL COMMENT '创建人',
    update_by       VARCHAR(64)  NULL COMMENT '更新人',
    create_time     DATETIME     NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME     NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_forward_rule_code (code),
    KEY idx_forward_rule_enabled (enabled, deleted)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '数据转发规则：设备与目标的绑定配置';

CREATE TABLE IF NOT EXISTS czy_forward_target (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '转发目标 ID',
    name            VARCHAR(100) NOT NULL COMMENT '目标名称',
    organization    VARCHAR(200) NOT NULL COMMENT '单位名称',
    contact_person  VARCHAR(64)  NOT NULL COMMENT '负责人',
    contact_phone   VARCHAR(32)  NOT NULL COMMENT '联系方式',
    protocol        VARCHAR(8)   NOT NULL COMMENT '转发方式：tcp、udp、http',
    config          JSON         NOT NULL COMMENT '转发配置：tcp/udp 为 ip 和 port；http 为 apiUrl',
    status          TINYINT      NOT NULL DEFAULT 1 COMMENT '目标状态：1 启用、0 停用',
    remark          VARCHAR(500) NULL COMMENT '备注',
    deleted         TINYINT      NOT NULL DEFAULT 0 COMMENT '删除标记：0 正常、1 已删除',
    create_by       VARCHAR(64)  NULL COMMENT '创建人',
    update_by       VARCHAR(64)  NULL COMMENT '更新人',
    create_time     DATETIME    NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME    NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_forward_target_protocol (protocol, status, deleted)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '数据转发目标：接收方与协议连接配置';

CREATE TABLE IF NOT EXISTS czy_forward_record (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '转发记录 ID',
    rule_id         CHAR(36)     NOT NULL COMMENT '转发规则 UUID',
    rule_name       VARCHAR(100) NOT NULL COMMENT '转发规则名称快照',
    rule_code       CHAR(32)     NOT NULL COMMENT '转发编码快照',
    device_id       BIGINT       NOT NULL COMMENT '来源设备 ID',
    device_code     VARCHAR(64)  NOT NULL COMMENT '来源设备编号快照',
    target_id       BIGINT       NOT NULL COMMENT '转发目标 ID',
    target_name     VARCHAR(100) NOT NULL COMMENT '目标名称快照',
    protocol        VARCHAR(8)   NOT NULL COMMENT '实际转发方式：tcp、udp、http',
    target_address  VARCHAR(1000) NOT NULL COMMENT '目标地址快照',
    payload         MEDIUMTEXT   NOT NULL COMMENT '本次转发的原始 JSON 数据',
    status          TINYINT      NOT NULL COMMENT '转发状态：1 成功、0 失败',
    error_msg       VARCHAR(1000) NULL COMMENT '失败原因',
    duration_ms     BIGINT       NOT NULL DEFAULT 0 COMMENT '发送耗时毫秒',
    create_time     DATETIME     NULL DEFAULT CURRENT_TIMESTAMP COMMENT '转发时间（日志表，省略业务审计字段）',
    PRIMARY KEY (id),
    KEY idx_forward_record_rule (rule_id, create_time),
    KEY idx_forward_record_device (device_id, create_time),
    KEY idx_forward_record_target (target_id, create_time),
    KEY idx_forward_record_status (status, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '数据转发记录：每条报文按目标分别记录结果';

-- 二级菜单：转发列表 / 转发目标
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 406, 400, '转发列表', 'menu', 'upload', '/data-monitor/forward', 'data-monitor/forward/index', 'data:forward:list', 6, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 406 OR path = '/data-monitor/forward');

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 407, 400, '转发目标', 'menu', 'link', '/data-monitor/forward-target', 'data-monitor/forward-target/index', 'data:forward-target:list', 7, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 407 OR path = '/data-monitor/forward-target');

-- 转发规则按钮：新增 / 编辑 / 配置设备 / 启停 / 删除
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4061, 406, '新增转发规则', 'btn', '', '', '', 'data:forward:add', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4061);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4062, 406, '编辑转发规则', 'btn', '', '', '', 'data:forward:edit', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4062);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4063, 406, '配置转发设备', 'btn', '', '', '', 'data:forward:config', 3, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4063);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4064, 406, '启停转发规则', 'btn', '', '', '', 'data:forward:enable', 4, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4064);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4065, 406, '删除转发规则', 'btn', '', '', '', 'data:forward:remove', 5, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4065);

-- 转发目标按钮：新增 / 编辑（含绑定规则）/ 删除
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4071, 407, '新增转发目标', 'btn', '', '', '', 'data:forward-target:add', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4071);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4072, 407, '编辑转发目标', 'btn', '', '', '', 'data:forward-target:edit', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4072);
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4073, 407, '删除转发目标', 'btn', '', '', '', 'data:forward-target:remove', 3, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4073);

-- 授权：拥有设备管理菜单的角色获得转发功能菜单与按钮。
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT role_id, m.menu_id FROM sys_role_menu r
JOIN (SELECT 406 AS menu_id UNION SELECT 407 UNION SELECT 4061 UNION SELECT 4062 UNION SELECT 4063
      UNION SELECT 4064 UNION SELECT 4065 UNION SELECT 4071 UNION SELECT 4072 UNION SELECT 4073) m
WHERE r.menu_id = 401;
