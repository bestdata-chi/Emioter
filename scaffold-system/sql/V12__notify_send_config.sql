-- V12 发送配置：短信与邮件的密钥、账号配置（存 sys_config），及发送配置菜单、模板测试发送按钮。
-- 执行前核对目标库：ID 502、5021、5014 与路径、权限标识不得被其他菜单占用，sys_config 不得已有 notify.* 键。
-- SELECT id, menu_name, path, permission FROM sys_menu WHERE id IN (502, 5021, 5014) OR path = '/notify/send-config';
-- SELECT config_key FROM sys_config WHERE config_key LIKE 'notify.%';

-- 二级菜单：发送配置（icon sliders）
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 502, 500, '发送配置', 'menu', 'sliders', '/notify/send-config', 'notify/send-config/index', 'notify:config:list', 2, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 502 OR path = '/notify/send-config');

-- 按钮：保存配置
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 5021, 502, '保存配置', 'btn', '', '', '', 'notify:config:edit', 1, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 5021);

-- 按钮：模板测试发送
INSERT INTO sys_menu (id, parent_id, menu_name, menu_type, icon, path, component, permission, sort, visible, status, create_by, update_by)
SELECT 5014, 501, '测试发送', 'btn', '', '', '', 'notify:template:test', 4, 1, 1, 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_menu WHERE id = 5014);

-- 授权：拥有设备管理菜单的角色获得发送配置菜单、保存配置及测试发送按钮
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT role_id, 502 FROM sys_role_menu WHERE menu_id = 401;
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT role_id, 5021 FROM sys_role_menu WHERE menu_id = 401;
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT role_id, 5014 FROM sys_role_menu WHERE menu_id = 401;

-- 发送配置键：内置，值默认空，由发送配置页或环境变量填充
INSERT INTO sys_config (config_name, config_key, config_value, config_type, builtin, remark, create_by, update_by)
SELECT '阿里云短信 AccessKey ID', 'notify.sms.aliyun.access-key-id', '', 'N', 1, '阿里云短信发送账号；环境变量 NOTIFY_SMS_ALIYUN_ACCESS_KEY_ID 优先', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'notify.sms.aliyun.access-key-id');

INSERT INTO sys_config (config_name, config_key, config_value, config_type, builtin, remark, create_by, update_by)
SELECT '阿里云短信 AccessKey Secret', 'notify.sms.aliyun.access-key-secret', '', 'N', 1, '阿里云短信发送密钥；环境变量 NOTIFY_SMS_ALIYUN_ACCESS_KEY_SECRET 优先', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'notify.sms.aliyun.access-key-secret');

INSERT INTO sys_config (config_name, config_key, config_value, config_type, builtin, remark, create_by, update_by)
SELECT '腾讯云短信 SecretId', 'notify.sms.tencent.secret-id', '', 'N', 1, '腾讯云短信发送账号；环境变量 NOTIFY_SMS_TENCENT_SECRET_ID 优先', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'notify.sms.tencent.secret-id');

INSERT INTO sys_config (config_name, config_key, config_value, config_type, builtin, remark, create_by, update_by)
SELECT '腾讯云短信 SecretKey', 'notify.sms.tencent.secret-key', '', 'N', 1, '腾讯云短信发送密钥；环境变量 NOTIFY_SMS_TENCENT_SECRET_KEY 优先', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'notify.sms.tencent.secret-key');

INSERT INTO sys_config (config_name, config_key, config_value, config_type, builtin, remark, create_by, update_by)
SELECT '腾讯云短信 SmsSdkAppId', 'notify.sms.tencent.sdk-app-id', '', 'N', 1, '腾讯云短信应用 ID，短信控制台创建；环境变量 NOTIFY_SMS_TENCENT_SDK_APP_ID 优先', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'notify.sms.tencent.sdk-app-id');

INSERT INTO sys_config (config_name, config_key, config_value, config_type, builtin, remark, create_by, update_by)
SELECT '网易163邮箱账号', 'notify.mail.mail_163.username', '', 'N', 1, '发件邮箱地址；环境变量 NOTIFY_MAIL_MAIL_163_USERNAME 优先', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'notify.mail.mail_163.username');

INSERT INTO sys_config (config_name, config_key, config_value, config_type, builtin, remark, create_by, update_by)
SELECT '网易163邮箱授权码', 'notify.mail.mail_163.password', '', 'N', 1, 'SMTP 授权码而非登录密码；环境变量 NOTIFY_MAIL_MAIL_163_PASSWORD 优先', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'notify.mail.mail_163.password');

INSERT INTO sys_config (config_name, config_key, config_value, config_type, builtin, remark, create_by, update_by)
SELECT 'QQ邮箱账号', 'notify.mail.mail_qq.username', '', 'N', 1, '发件邮箱地址；环境变量 NOTIFY_MAIL_MAIL_QQ_USERNAME 优先', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'notify.mail.mail_qq.username');

INSERT INTO sys_config (config_name, config_key, config_value, config_type, builtin, remark, create_by, update_by)
SELECT 'QQ邮箱授权码', 'notify.mail.mail_qq.password', '', 'N', 1, 'SMTP 授权码而非登录密码；环境变量 NOTIFY_MAIL_MAIL_QQ_PASSWORD 优先', 'system', 'system'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'notify.mail.mail_qq.password');
