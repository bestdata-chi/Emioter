-- V11 消息模板：场景联动通知使用的短信与邮件模板配置。
-- 执行前核对目标库：ID 500/501/5011-5013 与路径、权限标识不得被其他菜单占用。
-- SELECT id, menu_name, path, permission FROM sys_menu WHERE id IN (500, 501, 5011, 5012, 5013)
--    OR path = '/notify' OR path = '/notify/message-template' OR permission LIKE 'notify:template:%';

CREATE TABLE IF NOT EXISTS czy_notify_template (
    id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '模板 ID',
    name         VARCHAR(100) NOT NULL COMMENT '模板名称',
    type         TINYINT      NOT NULL COMMENT '模板类型：1 短信、2 邮件',
    platform     VARCHAR(32)  NOT NULL COMMENT '发送平台：aliyun 阿里云短信、tencent 腾讯云短信、mail_163 网易163邮箱、mail_qq QQ邮箱',
    template_id  VARCHAR(100) NULL COMMENT '平台模板 ID：阿里云如 SMS_123456，腾讯云为数字模板 ID；邮件为空',
    sign_name    VARCHAR(100) NULL COMMENT '短信签名；邮件为空',
    subject      VARCHAR(200) NULL COMMENT '邮件主题；短信为空',
    content      TEXT         NOT NULL COMMENT '模板内容，占位符格式 ${key}',
    params       VARCHAR(1000) NULL COMMENT '参数说明 JSON 数组：[{"key":"code","label":"验证码","example":"123456"}]',
    status       TINYINT      NOT NULL DEFAULT 1 COMMENT '状态：1 启用、0 停用',
    remark       VARCHAR(500) NULL COMMENT '备注',
    deleted      TINYINT      NOT NULL DEFAULT 0 COMMENT '删除标记：0 正常、1 已删除',
    create_by    VARCHAR(64)  NULL COMMENT '创建人',
    update_by    VARCHAR(64)  NULL COMMENT '更新人',
    create_time  DATETIME     NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time  DATETIME     NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_notify_template_type_platform (type, platform)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '消息模板：短信与邮件通知模板';

-- 一级目录：消息中心（icon bell）
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 500, 0, '消息中心', 'dir', 'bell', '/notify', '', '', 6, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 500 OR path = '/notify');

-- 二级菜单：消息模版
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 501, 500, '消息模版', 'menu', 'mail', '/notify/message-template', 'notify/message-template/index', 'notify:template:list', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 501 OR path = '/notify/message-template');

-- 按钮：新增 / 编辑 / 删除
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 5011, 501, '新增模板', 'btn', '', '', '', 'notify:template:add', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 5011);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 5012, 501, '编辑模板', 'btn', '', '', '', 'notify:template:edit', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 5012);

INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 5013, 501, '删除模板', 'btn', '', '', '', 'notify:template:remove', 3, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 5013);

-- 授权：拥有设备管理菜单的角色获得消息中心目录、消息模版菜单及按钮
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT role_id, 500 FROM sys_role_menu WHERE menu_id = 401;
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT role_id, 501 FROM sys_role_menu WHERE menu_id = 401;
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT role_id, 5011 FROM sys_role_menu WHERE menu_id = 401;
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT role_id, 5012 FROM sys_role_menu WHERE menu_id = 401;
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT role_id, 5013 FROM sys_role_menu WHERE menu_id = 401;
