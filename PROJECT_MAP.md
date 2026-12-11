# 通用后台管理脚手架项目地图

> 用于后续业务开发和排障；“已确认”表示代码链路已核对。`czy_*` 表结构已于 2026-11-13 通过 MySQL 只读连接核验；`czy_notify_template` 与消息中心菜单（V11）、发送配置键与菜单（V12）、场景五表与场景联动菜单（V13）、告警已读/处理字段与告警记录菜单（V14）已于 2026-11-24 应用后核验；数据转发三表、转发列表/转发目标菜单与按钮权限（V15）已于 2026-12-01 应用后核验；新增一级目录「数据中心」并迁入数据监测、转发列表、转发目标（V16）已于 2026-12-02 应用后核验；物模型计算值与公式字段（V17）已于 2026-12-02 应用后核验；设备分组表、设备归属字段与菜单权限（V18）已于 2026-12-03 应用后核验；历史报表菜单与查询/导出权限（V19）已于 2026-12-03 应用后核验；历史报表菜单迁入数据中心并排第二位（V20）已于 2026-12-03 应用后核验；新增一级目录「行业模板」与二级页面「测点模版」（V21）、测点模版按钮权限（V22）已于 2026-12-11 应用后核验；测点模版业务表 `czy_point_type_template` / `czy_point_type_template_base` 由用户建表，前后端 CRUD 已接好并按项目 ID 隔离；基础模版表新增图标字段（V23）已于 2026-12-11 应用后核验；测点类型授权按钮权限（V24）已于 2026-12-11 应用后核验，按钮暂为占位。

## 一、项目总览

| 端 | 路径 | 技术栈 | 本地入口 | 来源 |
| --- | --- | --- | --- | --- |
| 后端 | `scaffold-system` | Java 17+、Spring Boot 3.5、MyBatis、MySQL、Redis、JWT | `8080`，接口前缀 `/api` | 已确认 |
| 管理后台 | `scaffold-vue` | Vue 3、TypeScript、Vite、Vue Router、GSAP，自有组件 | `5173`，开发代理 `/api` | 已确认 |

- Maven 模块：`scaffold-common`、`scaffold-framework`、`scaffold-system`、`scaffold-business`、`scaffold-generator`、`scaffold-admin`。
- 包名前缀：`com.scaffold`；启动类：`scaffold-system/scaffold-admin/src/main/java/com/scaffold/admin/ScaffoldAdminApplication.java`。
- 配置：`scaffold-system/scaffold-admin/src/main/resources/application.yml`、`application-dev.yml`；前端代理：`scaffold-vue/vite.config.ts`。
- 数据库初始化与增量：`scaffold-system/sql/V1__init_schema.sql` 至 `V20__move_report_to_data_center.sql`；开发工具：`scaffold-admin/src/main/java/com/scaffold/admin/util/DbInit.java`。
- 入口规范：`README.md`、`AGENTS.md`、`DESIGN.md`；建筑与工作流已移除。

## 二、业务术语词典

| 业务说法 | 代码 / 表 | 字段及中文含义 | 来源 |
| --- | --- | --- | --- |
| 后台账号 | `AuthUserRow`、`sys_user` | `username` 登录账号；`nickname` 姓名；`status` 启用状态；`deleted` 删除标记 | 已确认 |
| 角色 | `sys_role`、`sys_user_role` | `role_code` 角色编码；`builtin` 内置标记；`data_scope` 数据范围 | 已确认 |
| 菜单 / 按钮 | `MenuRow`、`sys_menu`、`sys_role_menu` | `menu_type` 为 `dir` 目录 / `menu` 页面 / `btn` 操作；`permission` 权限码 | 已确认 |
| 组织与岗位 | `sys_dept`、`sys_post`、`sys_user_post` | `parent_id` 上级部门；`ancestors` 上级链；`post_code` 岗位编码 | 已确认 |
| 字典 | `sys_dict_type`、`sys_dict_data` | `dict_type` 字典类型；`dict_label` 显示名称；`dict_value` 存储值 | 已确认 |
| 参数 | `sys_config` | `config_key` 参数键；`config_value` 参数值；`builtin` 内置标记 | 已确认 |
| 登录 / 操作审计 | `sys_login_log`、`sys_oper_log` | `login_time` 登录事件时间；`oper_time` 操作时间；`request_params` 脱敏参数 | 已确认 |
| 生成配置 | `gen_table`、`gen_table_column` | `table_name` 表名；`java_field` 属性名；`synced` 配置确认标记 | 已确认 |
| 审计字段 | 业务表公共列 | `create_by` 创建人；`update_by` 更新人；`create_time` 创建时间；`update_time` 更新时间 | 已确认 |
| 监测设备 | `czy_device` | `device_code` 设备编号；`device_name` 名称；`category` 类型；`model` 型号；`manufacturer` 厂商；`serial_number` 出厂序列号；`location` 安装位置；`install_date` 安装日期；`status` 设备启停状态；`communication_status` 通信状态（1 已连接、2 未连接、3 未激活）；`remark` 备注；`qr_token` 扫码随机标识；`deleted` 删除标记 | 本地 MySQL 已执行 V8 并只读核验 |
| 设备-物模型关联 | `czy_device_thing_model` | `device_id` 设备 ID；`thing_model_id` 顶级物模型 ID；`sort` 该设备下的显示顺序 | 本地 MySQL 只读核验 |
| 网络组件 | `czy_network` | `type` 传输类型；`protocol` 应用层协议（`json_passthrough`=JSON透传）；`config` 传输配置；`listen_port` 监听端口；`status` 启用状态 | 本地 MySQL 只读核验 |
| 物模型属性 | `czy_thing_model` | `code` 编码；`name` 名称；`data_type` 数字/结构体；`number_type` 数字精度；`source_type` 设备上报/固定值/计算值（report/fixed/calculated）；`fixed_value` 固定数值；`formula` 计算公式（仅计算值，引用格式 `root.child`）；`unit`/`unit_name` 单位；`min_value`/`max_value`/`step_value` 数值规格；`access_mode` 读写模式；`is_required` 必填；`parent_id` 父节点；`root_id` 根模型；`sort` 顺序；`remark` 说明；四个审计字段 | 本地 MySQL 已执行 V17 并核验 |
| 消息模板 | `czy_notify_template` | `name` 模板名称；`type` 类型（1 短信、2 邮件）；`platform` 发送平台（aliyun 阿里云、tencent 腾讯云、mail_163 网易163、mail_qq QQ邮箱）；`template_id` 平台模板 ID；`sign_name` 短信签名；`subject` 邮件主题；`content` 模板内容（占位符 `${key}`）；`params` 参数说明 JSON；`status` 启停；`deleted` 删除标记；四个审计字段 | 本地 MySQL 已执行 V11 并核验 |
| 场景 | `czy_scene` | `name` 名称；`description` 描述；`trigger_mode` 触发逻辑（any 任一/all 全部）；`enabled` 启停；`effective_start_time`/`effective_end_time` 生效时段；`silent_seconds` 静默期秒；`last_triggered_at` 最近触发；`deleted` 删除标记；审计四字段 | 本地 MySQL 已执行 V13 并核验 |
| 场景条件 | `czy_scene_condition` | `scene_id` 场景；`condition_type`（DEVICE_ONLINE/DEVICE_OFFLINE/PROPERTY_REPORT/PROPERTY_VALUE/TIMER）；`device_id`/`thing_model_id` 顶级物模型；`operator` 操作符（gt/gte/lt/lte/eq/ne/between/between_out）；`threshold_value`/`threshold_value2` 阈值；`duration_seconds` 持续时长；`timer_cron` 定时表达式；`sort` 顺序 | 本地 MySQL 已执行 V13 并核验 |
| 场景动作 | `czy_scene_action` | `scene_id`；`action_type`（NOTIFY_SMS/NOTIFY_EMAIL/NOTIFY_WS/CREATE_ALARM/DEVICE_DOWNLINK）；`delay_seconds` 延时秒；`template_id` 消息模板；`recipient` 收件人；`content_vars` 模板参数值 JSON；`device_id`/`command_payload` 下行；`alarm_level` 告警等级；`content` 内容模板；`sort` 顺序 | 本地 MySQL 已执行 V13 并核验 |
| 告警记录 | `czy_alarm_record` | `scene_id`/`device_id`/`thing_model_id` 关联；`alarm_level` 等级（1 提示/2 一般/3 重要）；`content` 内容；`status`（1 未处理/2 已处理）；`read_status`/`read_time` 阅读状态（V14）；`handle_by`/`handle_time`/`handle_method`/`handle_remark` 处理人、时间、方法与意见 | 本地 MySQL 已执行 V13/V14 并核验 |
| 场景触发日志 | `czy_scene_log` | `scene_id`；`trigger_source` 触发来源；`condition_snapshot` 命中条件 JSON；`action_results` 动作结果 JSON；`success`/`error_msg`；日志表省略审计人字段（已说明） | 本地 MySQL 已执行 V13 并核验，阶段 4 启用 |
| 发送配置 | `sys_config` 键 `notify.*` | `notify.sms.aliyun.access-key-id`/`access-key-secret` 阿里云密钥；`notify.sms.tencent.secret-id`/`secret-key`/`sdk-app-id` 腾讯云；`notify.mail.mail_163.username`/`password`、`notify.mail.mail_qq.username`/`password` 发件邮箱与授权码；环境变量（键名大写点转下划线，如 `NOTIFY_SMS_ALIYUN_ACCESS_KEY_ID`）优先于库值且页面不可改 | 本地 MySQL 已执行 V12 并核验 |
| 转发规则 | `czy_forward_rule` | `id` UUID；`name` 转发名称；`code` 系统生成 32 位字母数字混合编码（唯一）；`enabled` 启停；`target_ids`/`device_ids` 目标与设备 ID 的 JSON 数组；`last_forwarded_at` 最近转发；`deleted` 软删除；审计四字段 | 本地 MySQL 已执行 V15 并核验 |
| 转发目标 | `czy_forward_target` | `name` 目标名称；`organization` 单位；`contact_person`/`contact_phone` 负责人与联系方式；`protocol` 转发方式（tcp/udp/http）；`config` JSON 连接配置（tcp/udp 为 ip+port，http 为 apiUrl）；`status` 启停；`deleted` 软删除；审计四字段 | 本地 MySQL 已执行 V15 并核验 |
| 转发记录 | `czy_forward_record` | 规则、设备、目标名称/编码/地址快照；`payload` 原始 JSON；`protocol` 实际转发方式；`status`（1 成功 / 0 失败）；`error_msg` 失败原因；`duration_ms` 耗时；`create_time` 转发时间（日志表省略审计人字段） | 本地 MySQL 已执行 V15 并核验 |

## 三、模块文件地图

下列后端业务路径均相对于 `scaffold-system`，前端路径均相对于 `scaffold-vue/src`。

| 后端模块 | Controller | Service | Mapper / 表 | 来源 |
| --- | --- | --- | --- | --- |
| 认证与路由 | `scaffold-system/src/main/java/com/scaffold/system/controller/AuthController.java` | 同包域 `service/AuthService.java`、`SystemPermissionResolver.java` | `mapper/AuthMapper.java`；用户、角色、菜单及关联表、登录日志 | 已确认 |
| 用户、角色、组织、菜单、字典、参数 | `scaffold-system/src/main/java/com/scaffold/system/controller/SystemManagementController.java` | `service/SystemManagementService.java` | `mapper/SystemManagementMapper.java`；各 `sys_*` 管理表 | 已确认 |
| 工作台概览 | `scaffold-system/src/main/java/com/scaffold/system/controller/DashboardController.java` | `service/DashboardService.java` | `mapper/DashboardMapper.java`；用户、角色、两类日志 | 已确认 |
| 工作台监测读数 | `scaffold-business/src/main/java/com/scaffold/business/dashboard/controller/WorkbenchController.java` | `business.dashboard.service.WorkbenchService`（Redis 15 秒快照、量程状态判定） | `DeviceMapper.selectPage`、`DeviceThingModelMapper.selectWorkbenchFields`、`DeviceService.getThingModelNowData`（时序库） | 代码已实现，单测通过 |
| 日志查询、导出与清理 | `scaffold-system/src/main/java/com/scaffold/system/controller/MonitorController.java` | `service/SystemManagementService.java` | `mapper/SystemManagementMapper.java`；两类日志 | 已确认 |
| 日志统计与当日泳道 | 同上 | `service/MonitorStatsService.java` | `mapper/MonitorStatsMapper.java`；两类日志（只读） | 已确认 |
| 代码生成 | `scaffold-generator/src/main/java/com/scaffold/generator/controller/GeneratorController.java` | `service/GeneratorService.java` | `mapper/GeneratorMapper.java`；`information_schema`、两张生成配置表 | 已确认 |
| 健康检查 | `scaffold-admin/src/main/java/com/scaffold/admin/controller/HealthController.java` | 无独立业务服务 | 无数据库写入 | 已确认 |
| 设备管理 | `scaffold-business/src/main/java/com/scaffold/business/device/controller/DeviceController.java` | `business.device.service.DeviceService` | `business.device.mapper.DeviceMapper`；`czy_device`（`group_id` 为设备分组 ID） | 代码与本地表结构已核验；V18 已执行 |
| 设备分组 | `scaffold-business/src/main/java/com/scaffold/business/device/controller/DeviceGroupController.java` | `business.device.service.DeviceGroupService` | `business.device.mapper.DeviceGroupMapper`；`czy_device_group` | 代码已实现；单测通过；V18 已执行 |
| 历史报表 | `scaffold-business/src/main/java/com/scaffold/business/device/controller/HistoryReportController.java` | `business.device.service.HistoryReportService` | 复用 `DeviceService.history` 与 `DeviceThingModelMapper`；时序库测值 | 代码已实现；单测通过；V19 已执行，时序数据待联调 |
| TCP/UDP 网络接入 | 无独立 HTTP 接口；应用启动加载，网络组件事务提交后刷新 | `business.network.service.NetworkListenerLifecycle`、`business.ingest.InboundMessageService`、`InboundMetadataCache` | `NetworkMapper`、`DeviceMapper`、`DeviceThingModelMapper`；启用的网络组件、设备及绑定物模型 | 本地 TCP/UDP 收包测试已核验；真实设备联调待验收 |
| 物模型 | `scaffold-business/src/main/java/com/scaffold/business/thingmodel/controller/ThingModelController.java` | `business.thingmodel.service.ThingModelService`；`ThingModelFormula` 安全公式解析与求值 | `business.thingmodel.mapper.ThingModelMapper`；`czy_thing_model`、`czy_device_thing_model` | 本地表结构已核验；公式校验、计算链路单测通过 |
| 消息模板 | `scaffold-business/src/main/java/com/scaffold/business/notify/controller/NotifyTemplateController.java` | `business.notify.service.NotifyTemplateService`；发送见 `NotifyService`、密钥见 `NotifyConfigService` | `business.notify.mapper.NotifyTemplateMapper`、`NotifyConfigMapper`；`czy_notify_template`、`sys_config` | 本地表结构已核验；发送链路编译通过，真机待联调 |
| 告警记录 | `scaffold-business/src/main/java/com/scaffold/business/scene/controller/AlarmRecordController.java` | `business.scene.service.AlarmRecordService`（已读/处理/删除与导出） | `business.scene.mapper.AlarmRecordMapper`；`czy_alarm_record`（联 `czy_scene`、`czy_device` 取名） | 接口冒烟通过：筛选/已读/批量已读/处理/导出/删除 |
| 发送配置 | `scaffold-business/src/main/java/com/scaffold/business/notify/controller/NotifyConfigController.java` | `business.notify.service.NotifyConfigService` | `business.notify.mapper.NotifyConfigMapper`；`sys_config`（notify.* 键） | 本地表结构已核验，接口待启动联调 |
| 短信发送器 | `business.notify.sender.AliyunSmsSender`（RPC HMAC-SHA1 签名）、`TencentSmsSender`（TC3-HMAC-SHA256 签名） | 无 SDK 依赖，JDK HttpClient 实现 | 无数据库写入 | 编译通过，真机待联调 |
| 场景联动 | `scaffold-business/src/main/java/com/scaffold/business/scene/controller/SceneController.java` | `business.scene.service.SceneService`（整树提交与校验；设备/物模型/模板跨模块校验复用各自 Mapper） | `business.scene.mapper.SceneMapper`；`czy_scene`、`czy_scene_condition`、`czy_scene_action`、`czy_alarm_record`、`czy_scene_log` | CRUD 接口冒烟已通过；触发引擎已接入 |
| 场景触发引擎 | 无独立 HTTP 接口：`InboundMessageService.process`（测值）、`DeviceConnectionTracker.deviceReported`/`disconnected`（上下线）、`SceneScheduler`（每秒定时与延时） | `business.scene.engine.SceneRuleEngine`（规则缓存/条件评估/静默期/生效时段/定时/写日志）、`SceneActionExecutor`（告警/WS/短信/邮件）、`SceneDelayQueue`（Redis ZSet 延时）、`SceneScheduler` | `SceneMapper.selectEnabled/selectAction/insertLog/insertAlarm/touchTriggered`；`czy_scene*`、`czy_alarm_record`、`czy_scene_log` | 真机 TCP 上报冒烟通过：测值触发、all 模式正反例、静默期去重、cron 秒级、延时 5 秒动作 |
| 数据转发 | `scaffold-business/src/main/java/com/scaffold/business/forward/controller/ForwardController.java` | `business.forward.service.ForwardRuleService`/`ForwardTargetService`/`ForwardRecordService`（规则 UUID + 32 位编码、设备/目标 JSON 绑定、软删除、导出）；`engine.ForwardEngine`（进程内队列 + `forward-dispatch` 单线程消费）、`ForwardSender`（TCP/UDP/HTTP 独立连接）、`ForwardRuleCache`（Redis 路由快照，TTL 3600 秒） | `business.forward.mapper.ForwardMapper`；`czy_forward_rule`、`czy_forward_target`、`czy_forward_record` | 本地表结构已核验；8 个转发测试（7 单元 + 1 真实 MySQL 接口冒烟）及修改后的 `DeviceServiceTest` 全部通过；修复 `JSON_CONTAINS` 参数类型；真实接收方待联调 |

| 前端功能 | 路由 | 页面文件 | API 文件 / 后端模块 | 来源 |
| --- | --- | --- | --- | --- |
| 登录（全幅画布、神经网络背景、时钟、服务健康） | `/login` | `views/Login.vue` + `components/NeuralNet.vue` | `api/auth.ts`、`portal.ts` 的 `health`；认证 | 已确认 |
| 工作台（设备统计、实时监测表、趋势、设备物模型 3D、连接状态、异常聚焦、常用入口与物模型） | `/dashboard` | `views/Dashboard.vue` + `components/business/ThingModel3dCard.vue` | `api/portal.ts` 聚合概览与监测读数；`api/device.ts` 取选中测点历史；`composables/deviceStatus.ts` 订阅通信状态；`composables/menuUsage.ts` 排序入口 | 代码已实现，浏览器截图核对 |
| 用户（列表 / 看板） | `/system/user` | `views/system/Users.vue` | `api/system.ts`；系统管理 | 已确认 |
| 角色（列表 / 权限矩阵 / 溯源·图谱舞台） | `/system/role` | `views/system/Roles.vue` + `components/business/PermissionTrace.vue` | 同上 + `permissions/graph` | 已确认 |
| 菜单（表格 / 导航星系·图谱舞台 + 侧栏预览） | `/system/menu` | `views/system/Menus.vue` + `components/business/MenuStarMap.vue` | 同上 | 已确认 |
| 部门（组织画布 / 表格，选中路径脉冲） | `/system/dept` | `views/system/Depts.vue` | 同上 | 已确认 |
| 岗位（列表 / 阶梯·图谱舞台） | `/system/post` | `views/system/Posts.vue` + `components/business/PostLadder.vue` | 同上；阶梯成员经 `users?postId=` | 已确认 |
| 字典（表格 / 样本册） | `/system/dict` | `views/system/Dict.vue` + `components/business/DictSwatchbook.vue` | 同上 | 已确认 |
| 参数（设置面板 / 表格） | `/system/config` | `views/system/Configs.vue` | 同上 | 已确认 |
| 操作日志（横带：概览 / 趋势或泳道 / 明细，抽屉级联） | `/monitor/oper-log` | `views/monitor/OperLog.vue` | `api/system.ts`；日志与统计 | 已确认 |
| 登录日志（横带：概览 / 趋势或热力 / 异常 / 明细） | `/monitor/login-log` | `views/monitor/LoginLog.vue` | 同上 + `login-logs/heatmap` | 已确认 |
| 代码生成（三步流水线抽屉） | `/tool/generator` | `views/tool/Generator.vue` + `components/business/GeneratorPipeline.vue` | `api/portal.ts`；生成器 | 已确认 |
| 设备管理（列表 / 表单 / 二维码） | `/data-monitor/device` | `views/data-monitor/Devices.vue` + `components/business/QrCode.vue` | `api/device.ts`；设备管理 | 代码已实现，待数据库执行 V3 验证 |
| 设备分组（列表 / 表单 / 筛选） | `/data-monitor/device-group` | `views/data-monitor/DeviceGroups.vue` | `api/deviceGroup.ts`；分组接口；设备管理页与星图编辑保留 `groupId`，列表与导出按分组筛选 | 代码已实现，V18 已执行 |
| 历史报表（日/月汇总 + 异步导出） | `/data-monitor/report` | `views/data-monitor/HistoryReport.vue` | `api/report.ts`；报表查询/导出接口（`deviceId` 可空=全部设备）；V19 建菜单、V20 迁入「数据中心」排第二位，权限 `data:report:list/query/export` | 前端类型检查通过；时序数据待联调 |
| 数据监测（设备物模型历史数据） | `/data-monitor/history` | `views/data-monitor/DataHistory.vue` | `api/device.ts`；设备物模型图与历史测值接口；V9 菜单脚本复用 `data:device:list`（设备查看权限）；「数据导出」按钮按当前设备/时间范围/选中物模型导出 CSV（复用 `utils/csv.ts`） | 前端构建已通过，菜单脚本待目标库核对并执行，时序数据待联调 |
| 设备扫码详情（公开） | `/device/view/:token` | `views/data-monitor/DevicePublic.vue` | `api/device.ts`；公开设备接口 | 代码已实现，待扫码验收 |
| 物模型（列表 / 星图 / 多层结构编辑 / 计算值编排） | `/data-monitor/thing-model` | `views/data-monitor/ThingModels.vue`、`components/business/ThingModelStarMap.vue`、`ThingModelNodeEditor.vue`、`ThingModelNodeView.vue`、`ThingModelFormulaDialog.vue` | `api/thingModel.ts`；物模型接口 | 星图加载全部根物模型，支持名称/编码查询、画布及点位拖拽，选中后右侧递归展示配置；计算值在独立弹窗中编排：公式框按引用物模型着色并支持按光标插入，右侧可搜索物模型库，已引用标签可移除，支持手填或随机试算；设备与星图回显公式并悬停显示全文 |
| 告警记录（列表 / 已读 / 处理） | `/notify/alarm` | `views/notify/AlarmRecords.vue` | `api/alarm.ts`；告警记录接口 | 未读红点 + 加粗、等级色标、阅读与处理双状态标签；行内标为已读、处理（处理方法 + 处理意见）、删除，顶部「全部标为已读」与未读计数；按等级/阅读/处理/日期筛选 |
| 消息模版（列表 / 平台徽标 / 参数说明编辑） | `/notify/message-template` | `views/notify/MessageTemplates.vue` | `api/notify.ts`；消息模板接口 | 平台徽标：阿里云橙 / 腾讯云蓝 / 163 红 / QQ 天蓝；短信与邮件表单按类型切换；参数键与内容占位符前后端双重校验；行操作含测试发送 |
| 场景联动（列表 / 米家式配置器） | `/data-monitor/scene` | `views/data-monitor/Scenes.vue` | `api/scene.ts`；场景接口 | 「当→就执行」卡片流：条件（设备上下线/物模型上报/测值比较/定时）与动作（短信/邮件/WS/告警/下行）增删改，任一/全部逻辑、生效时段、静默期；物模型选项按设备绑定懒加载；启停走行操作 |
| 发送配置（分组表单） | `/notify/send-config` | `views/notify/SendConfigs.vue` | `api/notify.ts`；发送配置接口 | 密钥掩码展示，留空保持原值；环境变量来源字段只读并标注 |
| 转发列表（星图 / 表格 / 记录抽屉） | `/data-monitor/forward` | `views/data-monitor/ForwardRules.vue` + `components/business/ForwardRuleStarMap.vue` | `api/forward.ts`；转发接口 | 新增走三步向导（基本信息 → 选择设备 → 转发目标，一次提交）；星图参考物模型但不显示中心点，环形排布规则（节点只显示名称），点击规则展开绑定目标、点击目标反查引用它的规则；右侧详情用「转发目标 / 已绑定设备」两张带分类色与激活动画的统计卡，默认目标，设备列表取已加载设备；支持名称/编码查询，启停不单独占筛选项——查询框内输入「启用 / 停用」即按启停过滤（`utils/search.ts` 解析，表格与星图同一套规则，只有整串正好是状态词才转换）；支持画布拖拽；行内配置设备、编辑、启停、删除、转发记录抽屉（查询/导出/分页） |
| 转发目标（方块卡片 / 详情分栏） | `/data-monitor/forward-target` | `views/data-monitor/ForwardTargets.vue` | `api/forward.ts`；转发接口 | 协议色条 + 级联落位动画的方块卡片，按 tcp/udp/http 配色；TCP/UDP 填 IP+端口、HTTP 填完整 API 地址；新增后弹规则绑定，修改规则 `target_ids`；查询、导出、分页复用 `ListPage`。卡片整块可点（Enter/Space 等效）进入详情态：左侧目标档案（面包屑返回、协议色图标、地址铭牌、负责人/联系方式/转发方式/创建时间/备注、绑定规则/编辑/删除），右侧该目标的转发记录（关键词与状态筛选、刷新、导出、分页，列宽等分不横向滚动，空态/无 `data:forward:list` 权限分别提示）；`Esc` 或面包屑返回列表，详情态隐藏卡片列表分页（`ListPage` 新增 `hide-pagination`） |
| 测点模版（列表 / 基础模版生成 / 增删改 / 导出） | `/industry-template/measurement-template` | `views/industry-template/MeasurementTemplate.vue`（单根节点，弹窗放 `ListPage` 默认插槽）、`views/industry-template/TemplateCreateDialog.vue` | `api/pointTypeTemplate.ts`；`PointTypeTemplateController` → `PointTypeTemplateService` → `PointTypeTemplateMapper`；V21 建菜单、V22 建按钮权限 `industry:measurement-template:list/add/edit/remove`、V23 给基础表加 `icon`、V24 建 `industry:measurement-template:grant`（占位按钮）；新增先选「从基础模版中选 / 自定义」，基础模版弹窗左侧可拖入右侧改名换图标并一次批量生成，批量接口单事务校验；打开弹窗时按原始名称反查本项目已生成的基础模版并回显到右侧，左侧隐藏已选项，右侧改动走 `update` 保留原记录 id、新选项走批量新增；基础表 icon 在左侧目录（蓝色图标徽标）与右侧下拉都以图标+编码回显，每次打开新增都重拉基础表避免缓存旧图标；新增按钮从页头移到查询区，顺序为「查询」（蓝）/「重置」/「新增测点类型」（蓝）/「测点类型授权」（占位）；（`SearchForm` 增加可替换的 `#actions` 插槽，`ListPage` 转发为 `#search-actions`，其他页面默认布局不变）；全部请求由 API 层统一带 `projectId`（来源 `APP.projectId` / `VITE_PROJECT_ID`） | 前端 44 项单测、类型检查、后端服务 9 项单测通过；浏览器视觉走查与真机联调待做 |
| 无菜单 / 无匹配页面 | `/no-access` / 通配路径 | `views/NoAccess.vue`、`views/NotFound.vue` | 路由与会话状态 | 已确认 |

| 公共能力 | 文件入口 | 用途 |
| --- | --- | --- |
| 列表模板与数据状态 | `components/business/ListPage.vue`、`composables/list.ts` | 查询、重置、分页、导出、勾选、底部批量浮条及树列表；`altView` + `#alt` 换成画布 / 看板 / 矩阵 |
| 版式组件 | `components/business/OrgCanvas.vue`、`BoardView.vue`、`PermissionMatrix.vue`、`PostLadder.vue`、`PermissionTrace.vue`、`MenuStarMap.vue`、`DictSwatchbook.vue`、`GeneratorPipeline.vue`、`composables/view.ts` | 组织画布、看板分列（拖拽 + 键盘移动）、角色权限矩阵、岗位阶梯、权限溯源（三层下钻）、导航星系（三层下钻）、字典样本册、生成流水线、按页面记忆视图 |
| 图谱与问答 | `components/charts/RelationGraph.vue`、`composables/neural.ts`、`components/business/InsightPanel.vue`、`AskDock.vue`、`composables/ask.ts`、`composables/viewport.ts`、`components/NeuralNet.vue` | 通用关系图（弹簧布局变形、脉冲、扇形触须；`variant="stage"` 为珍珠玻璃图谱舞台）、舞台 Canvas 绘制件（珍珠球、玻璃刻度表盘、连线与脉冲、背景网络、轨道、台阶光柱）、分析栏、问答坞、本地规则问答引擎、共享视口平移缩放、登录神经网络背景 |
| 仪器化组件 | `components/ui/Metric.vue`、`Odometer.vue`、`SectionLabel.vue`、`SpecPlate.vue`、`DeltaPill.vue`、`Ruler.vue`、`HoverCard.vue` | 显示级读数、逐位滚动、编号眉标、规格铭牌、环比、刻度尺、悬停名片 |
| 图表 | `components/charts/TrendChart.vue`、`BarChart.vue`、`TickRing.vue`、`Swimlane.vue` | 自绘 SVG：形变折线与准星（稀疏数据茎叶点）、柱状、刻度环、时间轴泳道（默认聚焦有操作时段）；工作台数据权限为页内占比条 |
| 表单与引用选项 | `components/business/FormDialog.vue`、`DictSelect.vue`、`DeptTree.vue`、`DeptSelect.vue`、`UserSelect.vue` | 统一表单、字典、部门、用户选择 |
| 权限 | `components/business/PermissionButton.vue`、`directives/permission.ts` | 以当前用户权限控制操作显示 |
| 外壳 | `components/layout/AppShell.vue`、`Sidebar.vue`、`Topbar.vue`、`CommandPalette.vue` | 导航、移动侧栏、滚动凝结顶栏、命令面板（最近访问 / 页面 / 用户 / 动作）与账号操作 |
| 请求与会话 | `api/http.ts`、`api/session.ts`、`composables/auth.ts`、`router/index.ts` | 响应解包、存储、401 处理、动态路由与会话清理 |
| 外观与动效 | `composables/appearance.ts`、`motion.ts`、`focus.ts` | 主题、密度、GSAP、浮层层级与焦点 |
| 样式 | `styles/tokens.css`、`base.css`、`materials.css`、`components.css`、`instruments.css`、`layout.css`、`pages.css` | 顺序加载的七层样式 |
| 全局配置 | `.env.example`（模板）/ `.env`（本地生效）的 `VITE_PROJECT_ID`，经 `src/data/index.ts` 的 `APP.projectId` 暴露 | 品牌信息与 `projectId`（当前 `A2001012100001`）；项目 ID 唯一配置源是 env，业务代码统一读 `APP.projectId`，不在业务代码写死。Vite 不加载 `.env.example`，新人需 `cp .env.example .env` 后才会生效；Node 测试无 `import.meta.env`，取值回退空串 |
| 测点模版 | `business/industry` 的 `PointTypeTemplateController/Service/Mapper`；`czy_point_type_template`、`czy_point_type_template_base` | 按 `project_id` 隔离的增删改查与 CSV 导出；基础模版表提供 `point_type_name` / `icon`，新建时批量生成，`point_type_old_name` 由服务端按基础表回填、`is_base_template` 由服务端判定（1 基础 / 0 自定义），前端可改写名称与图标但不信任其原始名称与来源；批量新增先校验全部再单事务落库；`id` 规则：基础模版直接沿用 `czy_point_type_template_base.id`（B 开头），自定义用 `D` + 全表 D 开头最大数字自增（事务内按条递增）。两张业务表无审计四字段，属用户给定结构的例外 |

## 四、场景剧本

**登录与切换账号**：`Login.vue` → `authApi.login` → `AuthController.login` → `AuthService.login` → `AuthMapper` 校验账号、写登录日志 → `JwtService` 生成独立 token、`TokenStore` 写 Redis → `/auth/me` 取角色和权限 → `/auth/routes` 取菜单 → `router/index.ts` 注册页面；退出同步清除会话、菜单、路由和引用缓存，旧请求以会话版本判定是否仍可写回。

**菜单分组**：一级菜单为 工作台 / 数据中心 / 数据监测系统 / 消息中心 / 行业模板 / 系统管理。V21 新增一级目录「行业模板」（600，`/industry-template`）及其下「测点模版」（601，`/industry-template/measurement-template`，页面组件 `industry-template/measurement-template/index`，权限 `industry:measurement-template:list`），排序 8 位于消息中心之后、系统管理之前，超管已授权。V22 在 601 下补「新增 / 编辑 / 删除模版」按钮权限（6011-6013，权限码 `industry:measurement-template:add/edit/remove`），超管已授权。V16 新建一级目录「数据中心」（410，`/data-center`），把数据监测（404）、转发列表（406）、转发目标（407）从「数据监测系统」（400）迁入；400 保留设备管理、物模型、网络组件、场景联动。只改 `parent_id` 与 `sort`，页面 `path` 仍为 `/data-monitor/*`，已有链接不受影响；新目录同时补授给持有被迁页面的角色，避免非超管账号的子菜单脱离父级。侧栏一级分组可在 `Sidebar.vue` 内点击标题收起 / 展开，默认全部收起、自动展开当前页所在分组，状态存 `scaffold.nav.collapsed`，图标栏模式下不生效。

**新增用户**：`Users.vue` → `/system/users/options` 取引用选项 → `FormDialog` 校验 → `systemApi.users.create` → `SystemManagementController.createUser` → `SystemManagementService.createUser` → 用户表与角色、岗位关联表 → 列表重载；操作日志由公共切面记录。

**分配权限**：`Roles.vue` → 菜单树与角色菜单接口 → `PermissionTree` 勾选菜单 / 按钮、选择数据范围 → `PUT /system/roles/{id}` → 更新角色及关联表 → 重新登录加载新权限；停用或删除角色不能提供菜单与操作权限。

**工作台数据台**：`Dashboard.vue` 并行取 `portalApi.dashboard.summary`（5 项设备读数、常用物模型）与 `portalApi.dashboard.measurements`（工作台监测读数）→ `WorkbenchService` 从 `czy_device` 取前 50 台设备（含停用，按设备 ID 倒序），用 `selectWorkbenchFields` 拼父链测点编码，逐台调 `DeviceService.getThingModelNowData` 读时序库最新值，按 `min_value`/`max_value` 判定 `ok`/`warn`（接近边界 10%）/`bad`（超限）/`off`（无测值），有值测点排前；聚合快照写 Redis `scaffold:workbench:measurements`（TTL 15 秒），时序库单台失败只让该行读数为空。点表格行 → `ThingModel3dCard.vue` 按 `category` 切换等距 3D 设备本体（水位尺 / 管道转子 / 流速三叶 / 测斜管曲线 / GNSS 三脚架 / 通用传感器）并刷新悬浮属性牌；趋势复用 `GET /data-monitor/devices/{id}/history`，本地时序库历史为空时显示空态并给「打开历史数据」入口。不新建 MySQL 表，测值不落 MySQL。

**泳道定位明细**：`Dashboard.vue` / `OperLog.vue` 的 `Swimlane` → `GET /monitor/oper-logs/timeline` → `MonitorStatsService.operTimeline` 按模块聚合 → 点击时间块以模块名写入操作日志关键词并滚到明细；工作台跳转通过 `pathOf('monitor/operlog/index')` 取当前账号可访问路径。

**看板改状态 / 矩阵改授权**：`BoardView` 拖到「停用」列 → 确认 → `PUT /system/users/{id}/status` → 重载；`PermissionMatrix` 本地累计改动 → 浮条「保存变更」→ 逐个角色 `PUT /system/roles/{id}`（仅带 `menuIds`）→ 重载矩阵；内置角色只读。

**字典维护**：`Dict.vue` → 类型表单 / 数据抽屉 → 类型与数据 CRUD → 两张字典表 → `invalidateDict` 更新公共下拉缓存；业务下拉仅请求启用选项接口。

**代码生成**：`Generator.vue` → 查询当前库 `information_schema` → 导入表与列信息 → 保存说明 / 确认标记 → 预览 7 个文件 → 生成并下载 ZIP；业务 CRUD 实现与代码接入仍由开发者完成。

**设备管理与扫码**：V3 添加 `数据监测系统 → 设备管理` 菜单及 `data:device:list/add/edit/remove` 权限 → `Devices.vue` 通过 `deviceApi` 调用 `DeviceController` → `DeviceService` / `DeviceMapper` 读写 `czy_device`；二维码指向 `/device/view/:token`，公开接口按随机 token 返回限定字段，软删除后失效。

**设备分组**：V18 新增 `czy_device_group`（分组 ID、名称、状态、备注与四审计字段）并给 `czy_device` 增加 `group_id`（设备分组 ID，空表示未分组），菜单 408 挂在「数据监测系统」下，权限 `data:device-group:list/add/edit/remove`。`DeviceGroups.vue` 通过 `deviceGroupApi` 完成查询、重置、分页、导出与增删改；`DeviceGroupService` 校验名称唯一、删除前检查设备引用（有设备则拒绝），停用分组不出现在设备表单选项中。设备页与星图编辑均回传 `groupId`，避免编辑设备时丢失分组；设备列表按组精确筛选，导出 CSV 增加「分组」列。分组只做归类与筛选，不接角色数据权限。

**历史报表**：V19 新增菜单 409 与权限 `data:report:list/query/export` → `HistoryReport.vue` 默认按全部设备、近 30 天与日粒度自动查询，可选设备（下拉可搜索，清空即全部）、时间区间与粒度（日/月）后调 `reportApi.query` → `HistoryReportController` → `HistoryReportService`。`deviceId` 为 null 表示全部设备：`DeviceThingModelMapper.selectAllDevices` 列出未删除设备后，逐台复用 `DeviceService.history`（已按物模型步长还原精度，时序库查询强制要求设备 ID 故须逐台查），各行携带设备 ID/名称，多设备同名测点按「设备+周期+测点编码」分桶；Java 侧按本地时区的日/月分桶算最大/最小/均值，再按显示精度取整；计算值（`source_type=calculated`）由 `JsonReportParser` 按公式算出后，与上报值以相同格式（扁平编码、同一时间戳、float 值）一起写入时序库，报表同样参与聚合，来源列标注「计算值」；依赖缺失导致计算值未入库时自然没有汇总行。导出提交后立即返回任务号，后台单线程池汇总并用 POI（`poi-ooxml`）生成带样式的 `.xlsx`：首行石板蓝标题、次行元信息（设备/编号/粒度/查询区间/生成时间）、青蓝表头、隔行浅灰蓝底色、数值右对齐、来源列区分设备上报（青蓝）与计算值（琥珀），冻结前三行并开启自动筛选；前端轮询状态后下载。表格与 Excel 均含「设备名称」列，「测点名称」统一为「物模型名称」。任务表在进程内，单实例部署下重启即清空，多实例需换共享队列。其余模块导出仍走 `CsvExport` 保持 CSV 不变。

**物模型配置**：V4 在数据监测系统下添加物模型菜单及 `data:thing-model:list/add/edit/remove` 权限 → `ThingModels.vue` 用递归编辑器一次提交整棵树 → `ThingModelService` 递归校验并事务写入 `czy_thing_model`；结构体必须有子节点，任何末端只能是数字。`parent_id` 表示直接父节点，`root_id` 便于读取整棵树；更新保留根 ID、重建子节点，删除整棵树。物模型是全局元数据，当前没有部门数据权限字段。`source_type=calculated` 时必填 `formula`；`ThingModelFormula` 用白名单递归下降解析引用、四则运算、幂、取余、平方/开方/三角函数及常用函数，不使用脚本执行，拒绝数字常量和未知引用。设备绑定计算值时，服务会检查公式依赖也已在同一设备绑定，绑定弹窗在物模型条目上回显公式，列表中长公式单行省略并悬停显示全文。

**TCP/UDP JSON 上报**：`NetworkListenerLifecycle` 在启动时加载启用的 TCP/UDP 网络组件，按 `config.framing` 处理 TCP 报文边界，UDP 按数据报接收；专用执行线程调用 `InboundMessageService`。服务按传输类型和本机端口读取 `czy_network` 的协议，`SL651` 仅记错误日志；`json_passthrough` 要求报文是含 `deviceCode`（设备编号）的 JSON 对象，再从 `czy_device` 和 `czy_device_thing_model`/`czy_thing_model` 读取设备与绑定物模型，逐层提取数字测值。测值可以是 JSON 数字，也可以是被引号包起来的数字字符串（现场设备常见 `{"high":"2.25"}`）；单个测点无法解析时只跳过该测点并记 warn，不丢弃整包，保证同报文其它测点照常写库。数字测值整理为一个以物模型编码为键、测值为值的 `Map`，如 `{"high":23,"xMove":36}`；结构体末端编码由各级编码以 `_` 连接，如 `{"parent_child":3.23}`。逐项记录物模型编码和测值，并将整个 Map 以 JSON 格式记日志；未绑定的上报字段、缺失的上报测值不进入 Map，固定值按配置进入。计算值在设备上报与固定值解析完成后执行：公式只引用来源为设备上报或固定值的数字节点，所有被引用的设备上报测点必须在本报文齐全且可解析，否则只跳过该计算值并记 WARN；固定系数通过固定值物模型进入公式，公式内数字常量在保存时被拒绝。所有数字测值在解析阶段按所属物模型的 `step_value` 四舍五入（`MeasurementPrecision`：0.01 → 2 位、0.1 → 1 位、1 → 0 位，未配置按 2 位），计算值使用取整后的依赖值参与运算，入库、场景、转发与日志共用同一份数值；读接口再按步长把时序库的 float 还原为带小数位的数值，前端用同一换算补足尾零。设备须启用且绑定入站网络组件。Redis 键 `scaffold:ingest:network:<type>:<port>` 与 `scaffold:ingest:device:<deviceCode>` 均缓存 3600 秒，未查到时缓存字面量 `null`；网络组件、设备、设备绑定物模型及被绑定物模型变更后，在事务提交时删除受影响的键。当前不持久化测值，未配置 TCP 拆包规则时仍需设备端自行保证报文边界。

**场景联动触发**：`InboundMessageService` 解析完测值、`DeviceConnectionTracker` 判定设备上线或网络最后一条 TCP 断开时，把事件投递给 `SceneRuleEngine` 的单线程队列；引擎按内存规则缓存（启用场景 + 条件 + 动作）逐场景评估：先看生效时段，再按 `any`（命中任一相关条件）或 `all`（命中一条后用当前状态复核其余条件）判定，命中后过静默期（Redis `scaffold:scene:silent:<id>`），再按 `sort` 依次执行动作——`CREATE_ALARM` 写 `czy_alarm_record` 并 WS 推送、`NOTIFY_WS` 推送、短信/邮件走 `NotifyService`，`delay_seconds > 0` 的动作投 Redis ZSet 由 `SceneScheduler` 每秒消费并单独记 DELAY 日志；`DEVICE_DOWNLINK` 目前记 SKIPPED（阶段 6 补通道）。每次触发写一条 `czy_scene_log`（条件快照 + 动作结果）并更新 `last_triggered_at`。

**数据转发**：V15 新增转发列表（406）与转发目标（407）菜单及按钮权限（V16 起移入一级目录「数据中心」）。`InboundMessageService.process` 识别到设备后、解析测值前调用 `ForwardEngine.onMessage(deviceId, deviceCode, payload)`，把原始 JSON 与 `ForwardRuleCache` 解析出的启用路由一起放入容量 10000 的 `LinkedBlockingQueue`；`forward-dispatch` 守护线程逐规则、逐目标按 tcp/udp/http 发送（`ForwardSender` 每次独立连接，5 秒连接 / 10 秒 HTTP 超时，单目标故障隔离），每个目标写一条 `czy_forward_record`（含数据、地址、状态、耗时、失败原因）并更新规则 `last_forwarded_at`。Redis 键 `scaffold:forward:device:<deviceId>` 缓存设备到启用规则的路由快照，TTL 3600 秒，空路由也缓存 `[]`；规则/目标/绑定关系变更或设备删除时，以 `ForwardConfigChanged` 事件（事务提交后）删除受影响设备键。设备软删除由 `DeviceService.delete` 调用 `ForwardRuleService.removeDevice` 解除全部规则中的该设备绑定。转发记录从规则行「转发记录」抽屉进入，不单独设菜单。

**设备通信状态**：V8 为 `czy_device` 增加 `communication_status`（通信状态，默认 3 未激活），与 `status`（设备启停状态）分开。TCP 的状态按网络组件端口判定：该组件有任意一条 TCP 连接时，所有绑定设备标记 1 已连接；最后一条连接断开时标记 2 未连接，无需设备发数。此状态表示组件端口有连接，不表示每台设备均独立建立连接。设备新增或改绑后按当前连接情况同步状态；监听器停用或重配时关闭已接入连接，应用启动时将遗留的 1 复位为 2。`DeviceConnectionTracker` 在首条连接建立和最后一条断开时，经 `/api/data-monitor/device-communication-status/ws` 推送 `deviceCommunicationStatus` 消息（`networkId`：网络组件 ID；`status`：通信状态，1 已连接、2 未连接）。浏览器建连后须先发送 `{ "type": "auth", "token": "JWT" }`，收到 `ready` 后可接收通知；设备页收到通知或重连后重新查询当前列表和星图。停用设备的 JSON 报文仍可进入设备识别流程，但不解析测值、不记录该设备的收包日志；不属于当前网络组件的停用设备报文静默丢弃。`DeviceMapper.selectPage` 和 `DeviceThingModelMapper.selectDeviceModelGraph` 返回 `communicationStatus`（通信状态）与 `networkType`（网络传输类型）；列表、星图和详情仅对启用的 TCP 设备展示通信状态，停用设备及 UDP/MQTT 设备不展示。SL651 尚未解析，但 TCP 连接仍按端口更新通信状态。

**设备星图查询**：`DeviceStarMap.vue` 在全景画布左下角按设备名称、设备编号、启停状态、TCP 通信状态及物模型编码（含子属性）即时筛选已加载节点，提示文字位于查询框上方；进入单设备视图后隐藏查询框。全景视图支持单独拖动设备节点及其连线、物模型背景点，位置仅在当前页面内有效，刷新后重新自动排布。设备中心在全景视图中每 5 秒播放一次蓝绿细环脉冲；暂停动效、系统减少动态效果或进入单设备视图时停止周期脉冲。

**设备星图数据联动**：单设备视图点击物模型节点后，`DeviceStarMap.vue` 将根物模型 ID 传给 `DeviceDataPanel.vue`；右侧实时数据只展示该模型，结构体递归展示其子属性；历史数据只绘制该范围内的数值测点。点击设备中心恢复整台设备的数据。

## 五、API 快速索引

所有路径都以前缀 `/api` 开始；`{id}` 表示记录 ID，`{dictType}` 表示字典类型。

| 功能 | 方法与路径 | Controller | 来源 |
| --- | --- | --- | --- |
| 设备管理 | `GET/POST /data-monitor/devices`（`groupId` 按分组筛选）、`PUT/DELETE /data-monitor/devices/{id}`、`GET /data-monitor/devices/export`（含分组列）、`GET /data-monitor/devices/{id}/real-time-data`（实时测值）、`GET /data-monitor/devices/{id}/history`（历史过程线） | `DeviceController` | 代码已实现，时序数据待联调 |
| 设备分组 | `GET/POST /data-monitor/device-groups`（`keyword`/`status` 筛选）、`GET /data-monitor/device-groups/options`（启用分组，供设备表单）、`GET /data-monitor/device-groups/export`、`PUT/DELETE /data-monitor/device-groups/{id}` | `DeviceGroupController` | 代码已实现；单测通过；V18 已执行 |
| 历史报表 | `GET /data-monitor/report`（`deviceId` 可空表示全部设备/`startTime`/`endTime`/`granularity`=day\|month 汇总）、`POST /data-monitor/report/export`（提交异步任务）、`GET /data-monitor/report/export/{taskId}`（轮询状态）、`GET /data-monitor/report/export/{taskId}/download`（下载带样式的 XLSX） | `HistoryReportController` | 代码已实现；单测通过（含样式断言）；时序数据待联调 |
| 扫码详情 | `GET /public/devices/{token}`（匿名，设备档案及绑定物模型）、`GET /public/devices/{token}/real-time-data`（匿名，仅绑定测点的最新测值） | `DeviceController` | 代码已实现，待扫码验收 |
| 物模型 | `GET/POST /data-monitor/thing-models`、`GET/PUT/DELETE /data-monitor/thing-models/{id}`、`GET /data-monitor/thing-models/export`、`GET /data-monitor/thing-models/calculation-options`（可引用数字节点）、`POST /data-monitor/thing-models/calculation/validate`（公式试算） | `ThingModelController` | V17 已执行；计算与试算单测通过 |
| 告警记录 | `GET /notify/alarms`、`GET /notify/alarms/export`、`GET /notify/alarms/unread-count`、`PUT /notify/alarms/{id}/read`、`PUT /notify/alarms/read-all`、`PUT /notify/alarms/{id}/handle`、`DELETE /notify/alarms/{id}` | `AlarmRecordController` | 接口冒烟已通过（筛选、已读、批量已读、处理校验、导出、删除） |
| 消息模板 | `GET/POST /notify/templates`、`GET /notify/templates/export`、`PUT/DELETE /notify/templates/{id}`、`POST /notify/templates/{id}/test`（测试发送） | `NotifyTemplateController` | 本地表结构已核验；测试发送真机待联调 |
| 场景联动 | `GET/POST /data-monitor/scenes`、`GET /data-monitor/scenes/{id}`（详情含条件动作）、`GET /data-monitor/scenes/export`、`PUT/DELETE /data-monitor/scenes/{id}`、`PUT /data-monitor/scenes/{id}/enabled` | `SceneController` | CRUD 已冒烟验证；条件命中后由引擎自动产生告警与推送（无新增接口） |
| 发送配置 | `GET/PUT /notify/config`（读取掩码 / 保存，环境变量优先） | `NotifyConfigController` | 本地表结构已核验，接口待启动联调 |
| 数据转发 | `GET/POST /data-monitor/forward/rules`、`GET /rules/options|/graph|/export`、`GET/PUT/DELETE /rules/{id}`、`PUT /rules/{id}/devices|/enabled`；`GET/POST /targets`、`GET /targets/export`、`PUT/DELETE /targets/{id}`、`PUT /targets/{id}/rules`、`POST /targets/{id}/probe`；`GET /records?ruleId|targetId|keyword|status`、`GET /records/export?ruleId|targetId|keyword|status` | `ForwardController` | 接口冒烟已通过（登录 → 规则/目标 CRUD → 绑设备 → 绑规则 → 星图 → 记录 → 导出），冒烟数据自动清理；记录接口支持按规则或目标过滤（`targetId` 于 2026-12-02 新增，供转发目标详情右栏使用）；`probe` 用与转发同一套 `ForwardSender` 发一条带 `probe` 标记的裸 JSON，返回地址、字节数、耗时与错误，用于现场判断「发送端成功、接收端无数据」；若 8080 仍是改动前启动的旧进程，需重启应用加载新类 |
| 健康检查 | `GET /health` | `HealthController` | 已确认 |
| 验证码 / 登录 / 退出 | `GET /auth/captcha`、`POST /auth/login`、`POST /auth/logout` | `AuthController` | 已确认 |
| 用户、路由、修改密码 | `GET /auth/me`、`GET /auth/routes`、`PUT /auth/password` | 同上 | 已确认 |
| 工作台 | `GET /dashboard/summary`（含 `trendPrev`、`dailyOps`；`stats` 含 `menus` 菜单项、`depts` 部门数） | `DashboardController` | 已确认 |
| 工作台监测读数 | `GET /data-monitor/workbench/measurements`（设备 + 物模型测点 + 时序库最新值，15 秒缓存，有值测点优先，最多 50 条） | `WorkbenchController`（`data:device:list`） | 单测通过；本地浏览器联调通过 |
| 权限溯源图 | `GET /system/permissions/graph` | `SystemManagementController`（`system:role:list`） | 已确认 |
| 用户 | `GET/POST /system/users`（列表支持 `postId` 岗位过滤）、`PUT/DELETE /system/users/{id}` | `SystemManagementController` | 已确认 |
| 用户引用 / 导出 / 状态 / 密码 | `GET /system/users/options`、`GET /system/users/export`、`PUT /system/users/{id}/status`、`PUT /system/users/{id}/password` | 同上 | 已确认 |
| 角色 | `GET/POST /system/roles`、`PUT/DELETE /system/roles/{id}`、`GET /system/roles/{id}/menus`、`GET /system/roles/export` | 同上 | 已确认 |
| 菜单 | `GET /system/menus/tree`、`POST /system/menus`、`PUT/DELETE /system/menus/{id}`、`GET /system/menus/export` | 同上 | 已确认 |
| 部门 | `GET /system/depts/tree`、`POST /system/depts`、`PUT/DELETE /system/depts/{id}`、`GET /system/depts/export` | 同上 | 已确认 |
| 岗位 / 参数 / 字典类型 | `GET/POST /system/posts`、`/system/configs`、`/system/dict/types`；各资源支持 `PUT/DELETE /{id}` 和 `GET /export` | 同上 | 已确认 |
| 字典数据 / 业务选项 | `GET /system/dict/data/{dictType}`、`POST /system/dict/data`、`PUT/DELETE /system/dict/data/{id}`、`GET /system/dict/options/{dictType}` | 同上 | 已确认 |
| 两类日志 | `GET /monitor/oper-logs`、`/monitor/login-logs`；各支持 `GET /export`、`DELETE /{id}`、`DELETE` 清空 | `MonitorController` | 已确认 |
| 登录热力 | `GET /monitor/login-logs/heatmap?days=7|30`（`cells` 星期×小时、`anomalies` 连续失败聚合） | 同上（`monitor:loginlog:list`） | 已确认 |
| 日志统计 / 泳道 | `GET /monitor/oper-logs/stats`、`GET /monitor/oper-logs/timeline`、`GET /monitor/login-logs/stats` | 同上 | 已确认 |
| 生成器表与导入 | `GET /tool/generator/tables`、`GET /tool/generator/importable-tables`、`POST /tool/generator/import` | `GeneratorController` | 已确认 |
| 生成器配置与输出 | `PUT /tool/generator/tables/{id}`；其后追加 `GET /columns`、`GET /preview`、`POST /generate`、`GET /download` | 同上 | 已确认 |

## 六、改动影响链

| 变更 | 必查位置 |
| --- | --- |
| 新增业务页面 | 业务表 / DTO → Mapper → Service → Controller → `src/api` → `ListPage` / `FormDialog` → `COMPONENT_MAP` → 菜单及角色授权 |
| 改权限 | `sys_role` / `sys_menu` / 关联表 → `AuthMapper`、`SystemPermissionResolver` → `@RequiresPermission` → `auth.ts`、`PermissionButton` → 低权限浏览器 / 接口回归 |
| 改数据范围 | `SystemDataScopeResolver` → `DataScopeCriteria` → 查询与导出 SQL → 用户筛选 / 分页；新增业务必须显式接入 |
| 改字段 | 初始化或后续迁移 SQL → Mapper 字段别名 → DTO 校验 / Service → API 类型 → 页面表单、表格与导出 |
| 改外观 / 公共交互 | 样式令牌或公共组件 → 代表性页面 → 浅色 / 深色 / 窄宽度 / 键盘 / 减少动效 |
| 改认证 | `JwtService`、`TokenStore`、认证过滤器 → `AuthService` → `session.ts`、`http.ts`、`auth.ts`、路由守卫 → 会话回归脚本 |
| 改生成模板 | `GeneratorService.renderFiles` → 全文件预览 → ZIP 内容 → 菜单 SQL 与当前 schema；骨架接口需业务开发者接入 |

## 七、症状定位表

| 症状 | 第一现场 | 排查重点 | 来源 |
| --- | --- | --- | --- |
| 切换账号后停留登录页 / 旧菜单仍可见 | `router/index.ts`、`composables/auth.ts`、`AppShell.vue` | 会话同步清理、旧请求版本、路由初始化取消、失效跳转 | 已确认 |
| 登录成功但没有菜单 | `AuthService.routes`、`AuthMapper`、`NoAccess.vue` | 角色启用状态、菜单授权、组件是否注册 | 已确认 |
| 菜单可见但接口返回 403 | `PermissionAspect`、`SystemPermissionResolver` | 当前角色 / 按钮权限、用户状态；引用选项使用专用接口 | 已确认 |
| 部门筛选漏掉下级 / 数据范围错误 | `SystemManagementMapper`、`SystemDataScopeResolver` | `ancestors`、部门范围、分页和导出是否同口径 | 已确认 |
| 时间差 8 小时 / 连接时区异常 | `application-dev.yml`、`DbInit` | Hikari 连接属性、`DB_TIMEZONE`、MySQL 会话 `NOW()` | 已确认 |
| 页面过渡空白 / 后台浮层未关闭 | `composables/motion.ts` | Vue 过渡完成回调、后台状态与减少动效终态 | 已确认 |
| 读数停在 0 / 动画停在中途 | `Odometer.vue`、`motion.ts` | 后台标签页 rAF 不触发：读数用定时器兜底，GSAP 补间在切到后台时走完 | 已确认 |
| 登录成功后停在对勾圆环 | `Login.vue` | 进入外壳的导航被取消（会话过期等）时须恢复登录按钮 | 已确认 |
| 抽屉内确认框被挡 / Escape 连带关闭 | `focus.ts`、`Modal.vue`、`Drawer.vue`、`Select.vue` | 打开顺序、公共层级、最上层焦点与事件 | 已确认 |
| 预览其他文件无代码 / 菜单 SQL 不匹配 | `GeneratorService`、`Generator.vue` | 每份文件的 `code`、当前菜单字段和类型 | 已确认 |

## 八、权限标识速查

| 模块 | 权限码 | 用途 |
| --- | --- | --- |
| 用户 | `system:user:list/add/edit/remove/resetPwd` | 查询导出 / 新增 / 编辑状态 / 删除 / 重置密码 |
| 角色、菜单、部门、岗位、字典、参数 | `system:role`、`system:menu`、`system:dept`、`system:post`、`system:dict`、`system:config`，后缀 `list/add/edit/remove` | 各模块查询导出与写入操作 |
| 日志 | `monitor:operlog:list/remove`、`monitor:loginlog:list/remove` | 查询导出 / 删除清理 |
| 消息模板 | `notify:template:list/add/edit/remove/test` | 查询导出 / 新增 / 编辑 / 删除 / 测试发送 |
| 告警记录 | `notify:alarm:list/read/handle/remove` | 查询导出 / 标为已读 / 处理 / 删除 |
| 发送配置 | `notify:config:list/edit` | 查看配置 / 保存配置 |
| 测点模版 | `industry:measurement-template:list/add/edit/remove/grant` | 查询导出 / 新增（自定义与基础模版批量共用 add）/ 编辑 / 删除（全部按项目 ID 隔离）/ 测点类型授权（V24 占位按钮，未接弹窗与接口） |
| 场景联动 | `data:scene:list/add/edit/remove/enable` | 查询导出 / 新增 / 编辑 / 删除 / 启停 |
| 转发列表 | `data:forward:list/add/edit/remove/config/enable` | 规则查询导出 / 新增 / 编辑 / 删除 / 配置设备 / 启停（转发记录随 `list`） |
| 转发目标 | `data:forward-target:list/add/edit/remove` | 目标查询导出 / 新增 / 编辑（含绑定规则）/ 删除 |
| 代码生成 | `tool:gen:list` | 当前生成器全部接口 |

- 超级管理员角色编码为 `super_admin`，后端操作权限直接放行，菜单按启用和显示状态读取。
- 业务字典选项仅需已登录；字典管理数据和写入仍使用对应权限。
- 用户引用选项要求 `system:user:list`；只读用户不接收角色、岗位及初始密码选项，也不接收部门联系人信息。
- 数据范围：`ALL` 全部、`DEPT_AND_CHILD` 本部门及下级、`DEPT` 本部门、`SELF` 本人、`CUSTOM` 自选部门。

## 九、特殊机制备忘

- Redis token key 前缀为 `auth:token:`；退出删除当前 token，每次登录的 JWT 带独立 ID。
- 工作台聚合快照 key `scaffold:workbench:measurements`，TTL 15 秒；Redis 不可用或反序列化失败时降级查库，不阻塞页面渲染。
- JWT 签名密钥读取必填环境变量 `JWT_SECRET`，UTF-8 编码至少 32 字节且不能全为空白；缺失或长度不足时阻止启动。
- 验证码保存在 Redis、验证时消费；当前开发底座接口返回四位字符供页面显示。
- `session.ts` 统一管理 localStorage / sessionStorage；会话清理两处都清，外观设置独立保留。
- `sessionVersion` 阻止旧菜单 / 用户请求写回；旧 token 的 401 不能清除新账号会话。
- 字典、部门缓存随账号切换清除；列表以请求序号避免晚到结果覆盖新查询。
- MySQL 时区以连接属性传递并强制到会话；不修改实例全局时区。
- 初始化 SQL 是新项目起点，不是旧库的自动升级迁移；`DbInit fix` 会删除整个目标库。
- 日志表、关联表、生成字段表不强制使用全部四个业务审计字段；`sys_file` 为保留表，当前没有上传业务接口。
- `composables/ask.ts` 是本地规则问答引擎：各模块注册 `intent{patterns, run}`，按 `hasPermission` 过滤不可用意图；命令面板输入 `?` 进入同一引擎。
- 视口平移缩放集中在 `composables/viewport.ts`（`useViewportPan`）：组织画布与关系图共用；`firstTimeInSession` 控制工作台开场等“每会话一次”的编排。
- 用户按岗位过滤走 `sys_user_post` 关联条件，分页、统计、导出一致生效并沿用 `@DataScope`。
- 场景引擎常驻内存规则缓存（启用场景 → 条件 → 动作），场景增删改/启停后按 `SceneChanged` 事件（事务提交后）失效重建；事件在独立单线程队列评估，不阻塞 TCP/UDP 收包线程。
- 场景 Redis 键：`scaffold:scene:silent:<sceneId>`（静默期去重，TTL = 静默秒数，Redis 不可用时按不静默处理）；`scaffold:scene:delay`（ZSet，score = 到期毫秒，成员含动作与运行时变量快照，重启不丢）。
- 场景 WS 复用 `/api/data-monitor/device-communication-status/ws` 通道，消息类型 `sceneEvent`（kind = ALARM / NOTIFY），与原有 `deviceCommunicationStatus` 并存。
- 转发引擎常驻 `LinkedBlockingQueue`（容量 10000）+ `forward-dispatch` 单守护线程，收包线程只做路由解析与入队，不阻塞 TCP/UDP 接收；队列满时记 ERROR 丢弃该条报文（不重试、不持久化待发队列）。
- 转发 Redis 键 `scaffold:forward:device:<deviceId>` 缓存「启用规则 → 启用目标」快照，TTL 3600 秒；`ForwardConfigChanged` 用 `@TransactionalEventListener(AFTER_COMMIT)` 在事务提交后逐设备删键，规则/目标增删改、启停、设备绑定、目标绑定与设备删除均会发布。Redis 不可用时降级为每次查库并打 WARN。
- MySQL 8 的 `JSON_CONTAINS` 不接受 JDBC 数值参数直接作为候选值，会报 `Invalid data type for JSON data`；`ForwardMapper` 中三处查询统一写为 `JSON_CONTAINS(ids, CAST(#{id} AS JSON))`。涉及 `selectEnabledRulesByDevice`（上数路由）、`selectRulesByDevice`（设备删除解绑）、`selectRulesByTarget`（目标绑定）。

<!-- MANUAL-NOTES-START -->
## 十、人工维护备注

后续项目的业务规则、特殊权限和人工定位说明可补充在此区域。
<!-- MANUAL-NOTES-END -->

## 十一、待核实与开发边界

| 项目 | 当前事实 | 后续处理 |
| --- | --- | --- |
| 生成业务 CRUD | 生成器输出文件骨架，尚未实现生成模块的完整 CRUD | 新业务接入时实现并单独验证 |
| 新业务数据权限 | 当前接入用户列表与导出，其他新增业务不会自动具备数据范围 | 按业务表的部门 / 创建人字段接入公共能力 |
| 文件业务与防重复提交 | 文件表已保留，统一上传及防重复提交能力未提供完整业务闭环 | 有实际需求时扩展公共能力 |
| 历史能力边界 | 早期版本包含当前已删除的建筑与工作流模块 | 当前范围查本地图与 README |
| 数据转发接收方 | TCP/UDP/HTTP 发送已由本地回环端口单元测试覆盖 | 接入真实接收方后验证网络可达性、鉴权与报文格式约定 |
