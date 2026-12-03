-- V13 场景联动：场景主表、条件表、动作表、告警记录表、触发日志表，及「场景联动」菜单与按钮。
-- 执行前核对目标库：ID 405、4051-4054 与路径、权限标识不得被其他菜单占用。
-- SELECT id, menu_name, path, permission FROM sys_menu WHERE id IN (405, 4051, 4052, 4053, 4054)
--    OR path = '/data-monitor/scene' OR permission LIKE 'data:scene:%';

CREATE TABLE IF NOT EXISTS czy_scene (
    id                  BIGINT       NOT NULL AUTO_INCREMENT COMMENT '场景 ID',
    name                VARCHAR(100) NOT NULL COMMENT '场景名称',
    description         VARCHAR(500) NULL COMMENT '场景描述',
    trigger_mode        VARCHAR(8)   NOT NULL DEFAULT 'any' COMMENT '触发逻辑：any 任一条件满足、all 全部条件满足',
    enabled             TINYINT      NOT NULL DEFAULT 0 COMMENT '启停：1 启用、0 停用',
    effective_start_time TIME        NULL COMMENT '生效开始时刻 HH:mm:ss，空为全天',
    effective_end_time  TIME         NULL COMMENT '生效结束时刻 HH:mm:ss，空为全天',
    silent_seconds      INT          NOT NULL DEFAULT 0 COMMENT '触发静默期秒数，0 不静默',
    last_triggered_at   DATETIME     NULL COMMENT '最近触发时间',
    deleted             TINYINT      NOT NULL DEFAULT 0 COMMENT '删除标记：0 正常、1 已删除',
    create_by           VARCHAR(64)  NULL COMMENT '创建人',
    update_by           VARCHAR(64)  NULL COMMENT '更新人',
    create_time         DATETIME     NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time         DATETIME     NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_scene_enabled (enabled)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '场景主表：场景联动配置';

CREATE TABLE IF NOT EXISTS czy_scene_condition (
    id               BIGINT        NOT NULL AUTO_INCREMENT COMMENT '条件 ID',
    scene_id         BIGINT        NOT NULL COMMENT '所属场景 ID',
    condition_type   VARCHAR(24)   NOT NULL COMMENT '条件类型：DEVICE_ONLINE 设备上线、DEVICE_OFFLINE 设备离线、PROPERTY_REPORT 物模型上报、PROPERTY_VALUE 测值比较、TIMER 定时',
    device_id        BIGINT        NULL COMMENT '设备 ID（设备与测值类条件必填）',
    thing_model_id   BIGINT        NULL COMMENT '顶级物模型 ID（测值类条件必填）',
    operator         VARCHAR(16)   NULL COMMENT '比较操作符：gt 大于、gte 大于等于、lt 小于、lte 小于等于、eq 等于、ne 不等于、between 区间内、between_out 区间外',
    threshold_value  DECIMAL(18,4) NULL COMMENT '比较阈值；区间条件为下限',
    threshold_value2 DECIMAL(18,4) NULL COMMENT '区间条件上限（between/between_out 时必填）',
    duration_seconds INT           NULL COMMENT '持续满足时长秒（预留，0/空为立即）',
    timer_cron       VARCHAR(64)   NULL COMMENT '定时条件 cron 表达式',
    sort             INT           NOT NULL DEFAULT 0 COMMENT '显示顺序',
    create_by        VARCHAR(64)   NULL COMMENT '创建人',
    update_by        VARCHAR(64)   NULL COMMENT '更新人',
    create_time      DATETIME      NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time      DATETIME      NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_condition_scene (scene_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '场景条件表：触发条件配置';

CREATE TABLE IF NOT EXISTS czy_scene_action (
    id             BIGINT        NOT NULL AUTO_INCREMENT COMMENT '动作 ID',
    scene_id       BIGINT        NOT NULL COMMENT '所属场景 ID',
    action_type    VARCHAR(24)   NOT NULL COMMENT '动作类型：NOTIFY_SMS 发短信、NOTIFY_EMAIL 发邮件、NOTIFY_WS 站内推送、CREATE_ALARM 产生告警、DEVICE_DOWNLINK 设备下行',
    delay_seconds  INT           NOT NULL DEFAULT 0 COMMENT '延时执行秒数，0 立即执行',
    template_id    BIGINT        NULL COMMENT '引用的消息模板 ID（短信/邮件动作必填）',
    recipient      VARCHAR(200)  NULL COMMENT '收件人：手机号或邮箱（短信/邮件动作必填）',
    content_vars   VARCHAR(1000) NULL COMMENT '模板参数值 JSON：{"key":"value"}',
    device_id      BIGINT        NULL COMMENT '下行目标设备 ID（下行动作必填）',
    command_payload VARCHAR(1000) NULL COMMENT '下行命令内容（下行动作必填，阶段 6 实现发送）',
    alarm_level    TINYINT       NULL COMMENT '告警等级：1 提示、2 一般、3 重要（告警动作必填）',
    content        VARCHAR(500)  NULL COMMENT '内容模板，支持 ${key} 占位符（站内推送/告警动作必填）',
    sort           INT           NOT NULL DEFAULT 0 COMMENT '执行顺序',
    create_by      VARCHAR(64)   NULL COMMENT '创建人',
    update_by      VARCHAR(64)   NULL COMMENT '更新人',
    create_time    DATETIME      NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time    DATETIME      NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_action_scene (scene_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '场景动作表：触发后执行的动作';

CREATE TABLE IF NOT EXISTS czy_alarm_record (
    id             BIGINT       NOT NULL AUTO_INCREMENT COMMENT '告警 ID',
    scene_id       BIGINT       NOT NULL COMMENT '来源场景 ID',
    device_id      BIGINT       NULL COMMENT '关联设备 ID',
    thing_model_id BIGINT       NULL COMMENT '关联物模型 ID',
    alarm_level    TINYINT      NOT NULL DEFAULT 2 COMMENT '告警等级：1 提示、2 一般、3 重要',
    content        VARCHAR(500) NOT NULL COMMENT '告警内容',
    status         TINYINT      NOT NULL DEFAULT 1 COMMENT '处理状态：1 未处理、2 已处理',
    handle_by      VARCHAR(64)  NULL COMMENT '处理人',
    handle_time    DATETIME     NULL COMMENT '处理时间',
    handle_remark  VARCHAR(500) NULL COMMENT '处理备注',
    create_by      VARCHAR(64)  NULL COMMENT '创建人（引擎写入）',
    update_by      VARCHAR(64)  NULL COMMENT '更新人',
    create_time    DATETIME     NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time    DATETIME     NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_alarm_scene (scene_id),
    KEY idx_alarm_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '告警记录表：场景触发产生的告警';

CREATE TABLE IF NOT EXISTS czy_scene_log (
    id                 BIGINT        NOT NULL AUTO_INCREMENT COMMENT '日志 ID',
    scene_id           BIGINT        NOT NULL COMMENT '触发场景 ID',
    trigger_source     VARCHAR(32)   NOT NULL COMMENT '触发来源：DEVICE_ONLINE/DEVICE_OFFLINE/PROPERTY_REPORT/TIMER',
    condition_snapshot VARCHAR(2000) NULL COMMENT '命中条件快照 JSON',
    action_results     VARCHAR(2000) NULL COMMENT '动作执行结果 JSON',
    success            TINYINT       NOT NULL DEFAULT 1 COMMENT '整体是否成功：1 成功、0 失败',
    error_msg          VARCHAR(500)  NULL COMMENT '失败原因',
    create_time        DATETIME      NULL DEFAULT CURRENT_TIMESTAMP COMMENT '触发时间（日志表，省略审计人字段）',
    PRIMARY KEY (id),
    KEY idx_scene_log_scene (scene_id, create_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '场景触发日志表';

-- 二级菜单：场景联动（icon board）
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 405, 400, '场景联动', 'menu', 'board', '/data-monitor/scene', 'data-monitor/scene/index', 'data:scene:list', 5, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 405 OR path = '/data-monitor/scene');

-- 按钮：新增 / 编辑 / 删除 / 启停
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4051, 405, '新增场景', 'btn', '', '', '', 'data:scene:add', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4051);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4052, 405, '编辑场景', 'btn', '', '', '', 'data:scene:edit', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4052);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4053, 405, '删除场景', 'btn', '', '', '', 'data:scene:remove', 3, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4053);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 4054, 405, '启停场景', 'btn', '', '', '', 'data:scene:enable', 4, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 4054);

-- 授权：拥有设备管理菜单的角色获得场景联动菜单与按钮
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT role_id, m.menu_id FROM sys_role_menu r
JOIN (SELECT 405 AS menu_id UNION SELECT 4051 UNION SELECT 4052 UNION SELECT 4053 UNION SELECT 4054) m
WHERE r.menu_id = 401;
