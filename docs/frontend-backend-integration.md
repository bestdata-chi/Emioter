# 前后端接口约定

前端统一通过 `src/api` 请求 `/api`，开发服务器代理到本地 Spring Boot。接口、页面与表的完整定位见根目录 `PROJECT_MAP.md`。

## 响应与分页

普通 JSON 响应为 `code`（结果码）、`message`（提示）、`data`（业务内容）、`traceId`（追踪 ID）；HTTP 与业务码均成功时客户端返回 `data`，错误抛出 `ApiError`。CSV 与 ZIP 使用文件响应。

| 字段 | 中文含义 |
| --- | --- |
| `pageNum` / `pageSize` | 页码 / 每页数量；默认 1 / 10，每页最多 100 |
| `total` / `rows` | 总记录数 / 当前页数据 |
| `id` / `parentId` | 当前记录 ID / 上级记录 ID |
| `username` / `nickname` | 登录账号 / 用户姓名 |
| `deptName` / `postName` / `roleName` | 部门 / 岗位 / 角色显示名称 |
| `status` | 启用或成功为 1，停用或失败为 0 |
| `permission` / `permissions` | 单个操作权限码 / 当前用户权限码列表 |
| `dataScope` | 角色数据范围；写入使用编码，列表可返回中文名称 |
| `createTime` / `updateTime` | 创建 / 更新时间 |
| `menuIds` / `roleIds` / `postIds` | 已选菜单 / 角色 / 岗位 ID 列表 |

## 核心调用

| 页面 / 公共能力 | API 文件 | 后端路径（均带 /api 前缀） |
| --- | --- | --- |
| 登录、当前用户、菜单、密码 | `auth.ts` | `/auth/captcha`、`/auth/login`、`/auth/me`、`/auth/routes`、`/auth/logout`、`/auth/password` |
| 用户、角色、菜单、部门、岗位、字典、参数 | `system.ts` | `/system/users`（可选 `postId` 岗位过滤）、`/roles`、`/menus`、`/depts`、`/posts`、`/dict`、`/configs`（后六项也带 /system） |
| 权限溯源图 | `system.ts` 的 `permissions.graph` | `/system/permissions/graph` |
| 登录热力 | `system.ts` 的 `loginLogs.heatmap` | `/monitor/login-logs/heatmap` |
| 用户引用选项 | `system.ts` 的 `users.options` | `/system/users/options` |
| 业务字典下拉 | `system.ts` 的 `dictData.options` | `/system/dict/options/{dictType}` |
| 两类日志 | `system.ts` | `/monitor/oper-logs`、`/monitor/login-logs` |
| 日志统计与泳道 | `system.ts` 的 `operLogs.stats / timeline`、`loginLogs.stats` | `/monitor/oper-logs/stats`、`/monitor/oper-logs/timeline`、`/monitor/login-logs/stats` |
| 工作台 | `portal.ts` | `/dashboard/summary` |
| 服务健康（登录页） | `portal.ts` 的 `health` | `/health`（匿名） |
| 代码生成 | `portal.ts` | `/tool/generator` 下的表、字段、导入、预览、生成与下载 |
| 设备管理 / 扫码详情 | `device.ts` | `/data-monitor/devices`、`/data-monitor/devices/export`、`/public/devices/{token}` |
| 物模型 | `thingModel.ts` | `/data-monitor/thing-models`（列表、新增、导出）、`/data-monitor/thing-models/{id}`（详情、编辑、删除）、`/calculation-options`（可引用数字节点）、`/calculation/validate`（公式试算） |

## 物模型

物模型定义存于 `czy_thing_model` 父子表。`parent_id` 为直接父节点 ID（0 是顶级），`root_id` 为所属顶级节点 ID，顶级节点的 `root_id` 等于自己的 `id`。相比整树 JSON，此方式可在数据库约束同级编码唯一、单独索引并查询节点。前端一次提交整棵树，后端事务验证及写入；编辑保留顶级 ID、重建子节点 ID，删除会删除整棵树。设备通过 `czy_device_thing_model` 绑定顶级物模型；当前不持久化原始报文，测值进入时序库。

| 字段 | 中文含义 / 用途 |
| --- | --- |
| `id` / `parentId` / `rootId` | 节点 ID / 父节点 ID / 顶级节点 ID；接口详情只返回前两项 |
| `code` / `name` | 属性编码（同级唯一，最多 50 字符）/ 属性名称 |
| `dataType` / `numberType` | `number` 数字、`struct` 结构体 / 数字精度 `int32`、`float`、`double` |
| `sourceType` / `fixedValue` / `formula` | `report` 设备上报、`fixed` 固定值、`calculated` 计算值 / 固定来源的数值 / 计算值公式，引用格式 `root.child` |
| `unit` / `unitName` | 单位符号 / 单位名称，仅数字节点使用 |
| `minValue` / `maxValue` / `stepValue` | 数值下限 / 上限 / 步长，最多 14 位整数、6 位小数；步长同时决定入库与展示精度（0.01 → 2 位、0.1 → 1 位、1 → 0 位，未配置按 2 位） |
| `accessMode` / `required` | `r` 只读、`rw` 读写 / 是否必填 |
| `sort` / `remark` / `children` | 同级排序 / 说明 / 子属性列表 |
| `createBy` / `updateBy` / `createTime` / `updateTime` | 创建人 / 更新人 / 创建时间 / 更新时间；审计字段在表中，列表只返回创建时间 |
| `keyword` / `dataType` | 列表及导出的关键词 / 数据类型筛选参数；仅筛顶级节点 |

结构体必须有子属性，可继续包含结构体，但每条分支必须以数字节点结束；数字节点不得有子属性。结构体不能设置单位、数值规格、固定值或公式；固定来源的数字节点必须给出固定值并满足上下限；计算值来源必须填写公式。`GET /calculation-options` 返回全部已创建、来源为 `report` 或 `fixed` 的数字节点，独立配置弹窗按顶级物模型分组展示并支持名称、编码、单位搜索，每个节点分配一种线缆色，点选后在光标处插入引用键，公式与引用清单同步着色。公式只能引用这些节点，引用键为点分路径（如 `environment.temperature`），支持 `+ - * / % ^`、括号、`square/sqrt/pow/sin/cos/tan/asin/acos/atan/abs/ln/log10/exp/floor/ceil/round/min/max`，不接受数字常量，固定系数须先建立固定值物模型。`POST /calculation/validate` 接收 `formula`、`values`（设备上报依赖的试算值）与可选的 `stepValue`（该计算值节点的步长），返回 `result`（已按步长四舍五入）与 `dependencies`；固定值依赖由后端读取配置，不信任前端传值。限制为最多 8 层、500 节点。管理权限为 `data:thing-model:list/add/edit/remove`，试算复用 `list` 权限，物模型作为全局配置不受部门数据范围约束。导出只包含顶级模型概要，最多 5000 条。

### 数值精度

设备上报、固定值与计算值在解析阶段统一按各自物模型的 `stepValue` 四舍五入（`MeasurementPrecision`：`0.01` → 2 位、`0.1` → 1 位、`1` → 0 位，未配置按 2 位）。取整后的值同时用于计算值入参、时序库写入、场景规则、转发与日志，保证同一条数据在各链路一致；计算值使用已取整的依赖值运算，历史数据可重算复现。

时序库（TDengine）只有 `FLOAT` 列且不支持就地改为 `DOUBLE`（`ALTER STABLE ... MODIFY COLUMN` 报 9803），存储端只能保证约 7 位有效数字。因此读接口 `real-time-data` / `history` 用 `MeasurementPrecision.fromValue` 把 float 按步长还原为带小数位的 `BigDecimal`（`624` → `624.00`），前端再用同一套 `decimalsOfStep` 补足尾零。

阿里云物联网平台用户指南说明结构体不支持嵌套；本项目按业务需求扩展为递归结构体，编码、数值规格和读写模式借鉴其属性模型。多层结构不保证可直接导入阿里云平台。

## 设备管理

`czy_device` 通过 `V3__device_management.sql` 建立；管理员须先核对菜单 ID 再执行脚本。管理接口要求 `data:device:list`（列表 / 导出）、`data:device:add`（新增）、`data:device:edit`（编辑）、`data:device:remove`（删除）。`GET /public/devices/{token}` 供扫码匿名访问，只返回限定字段。设备采用软删除，删除后原二维码失效。导出最多取当前筛选结果的前 5000 条，与现有管理模块一致。

| 字段 | 中文含义 / 用途 |
| --- | --- |
| `id` | 设备记录 ID |
| `deviceCode` / `deviceName` / `category` | 设备编号（唯一）/ 设备名称 / 设备类型 |
| `model` / `manufacturer` / `serialNumber` | 型号 / 生产厂商 / 出厂序列号 |
| `location` / `installDate` | 安装位置 / 安装日期 |
| `status` / `remark` | 状态（1 正常、0 停用）/ 备注 |
| `qrToken` | 随机扫码访问标识；只在管理列表返回，不在公开接口返回 |
| `createTime` | 创建时间 |
| `keyword` / `category` / `status` | 列表及导出的关键词 / 类型 / 状态筛选参数 |

`VITE_PUBLIC_APP_ORIGIN` 是二维码中的前端访问地址，应配置为手机可访问的域名或局域网地址。未配置时使用当前浏览器 origin。`GET /public/devices/{token}` 公开详情返回 `deviceCode`、`deviceName`、`category`、`model`、`manufacturer`、`serialNumber`、`location`、`installDate`、`status` 和 `thingModels`，分别表示设备编号、名称、类型、型号、厂商、出厂序列号、安装位置、安装日期、状态和已绑定物模型。物模型字段 `name`（名称）、`code`（本级编码）、`sensorCode`（完整测点编码）、`dataType`（数据类型）、`sourceType`（数据来源）、`formula`（计算值公式，其他来源为空字符串）、`unit`（单位）、`stepValue`（步长，决定展示小数位）供扫码页展示。`GET /public/devices/{token}/real-time-data` 按二维码 token 匿名查询该设备已绑定测点的最新 `value`（测值）和 `time`（上报时间，epoch 毫秒）；扫码页可手动刷新。

`GET /data-monitor/devices/{id}/real-time-data` 要求 `data:device:list`。`id` 为设备记录 ID；结果以物模型 `code`（属性编码，对应时序数据 `sid`）为键，值包含 `value`（最新测值）和 `time`（上报时间，epoch 毫秒）。未上报的已配置物模型由前端显示“暂无上报数据”。
`GET /data-monitor/devices/{id}/history` 同样要求 `data:device:list`；`startTime` / `endTime` 为起止时间（epoch 毫秒，闭区间，起点须早于终点，不限制跨度），可选 `sensorId` 为物模型完整测点编码，留空查询设备全部测点。返回数据点的 `code`（测点编码）、`value`（测值）、`time`（时间戳）。前端初始时间为最近 24 小时，每次进入历史数据 Tab 重新查询，并以 Highcharts 绘制过程线；每次切回实时数据 Tab 重新查询最新测值。


## 登录与权限

登录请求包含 `username`（账号）、`password`（密码）、`captcha`（验证码字符）、`captchaUuid`（验证码标识）。成功返回 `token`（会话凭据）、`expiresIn`（有效秒数）；后续请求附加 Bearer token。

`/auth/me` 返回当前用户、启用角色与权限，`/auth/routes` 返回授权菜单树。前端仅对 `COMPONENT_MAP` 注册的组件生成可见导航和页面路由，无菜单进入 `/no-access`；直接访问未授权页面不加载对应业务页面。

按钮权限与 `@RequiresPermission` 使用同一权限码；数据范围由后端查询 / 导出执行。停用或删除角色不提供权限，前端隐藏操作不能代替后端 403 校验。

退出、401 与新登录共用清理逻辑；旧 token 的 401 不清除新 token，旧菜单 / 用户响应不能写入新会话，初始化中的旧路由会取消。

## 引用选项

用户列表行的 `lastLogin`（最近登录时间）取自 `sys_user.last_login_time`，登录成功时写入；岗位、角色列表的 `userCount`（在岗 / 持有人数）只计未删除用户。

`users/options` 返回 `depts`（部门树）、`roles`（角色选项）、`posts`（岗位选项）、`initPassword`（初始化密码）。只读用户仅得到不含联系人信息的部门结构；编辑选项与密码按用户操作权限返回。

字典业务选项返回 `label`（显示文字）、`value`（存储值）、`tone`（标签语义色）、`def`（默认标记）、`status`（状态），仅包含启用的类型和条目。管理页读取完整字典数据仍要求 `system:dict:list`。

## 工作台与监控统计

以下接口均为只读聚合，时间边界由数据库时钟给出，避免应用与会话时区不一致。

`/dashboard/summary?range=24h|7d|30d` 在原有字段外新增：

| 字段 | 中文含义 |
| --- | --- |
| `trendPrev` | 上一等长周期的登录次数，用于主卡环比 |
| `dailyOps[].date` / `total` / `failed` | 近 7 天按日：日期 / 操作次数 / 失败次数，缺失日期补 0 |
| `stats` 中 `menus` / `depts` | 统计卡两项：菜单项总数（目录 / 菜单 / 按钮）/ 未删除部门数 |
| `stats[].fresh` | 是否「新增」：上一周期为 0、无法计算环比时为 `true`，前端显示「新增」而非百分比 |
| `roleDist` | 按角色数据范围统计的持有人数，只计未删除用户 |

`/monitor/oper-logs/stats?range=` 与 `/monitor/login-logs/stats?range=`（权限分别为 `monitor:operlog:list`、`monitor:loginlog:list`）：

| 字段 | 中文含义 |
| --- | --- |
| `range` | 实际统计范围；未知取值按 `24h` 处理 |
| `total` / `failed` / `successRate` | 总次数 / 失败次数 / 成功率百分比（无记录时为 100） |
| `avgCost` / `p95Cost` | 操作平均耗时 / 95 分位耗时，单位毫秒（仅操作日志） |
| `activeUsers` | 区间内有操作的账号数（仅操作日志） |
| `users` / `ips` | 区间内登录账号数 / 来源 IP 数（仅登录日志） |
| `series[].bucket` / `total` / `failed` | 时间桶标签（24h 为 `HH:00`，按天为 `MM-dd`）/ 次数 / 失败次数；24h 返回 24 个桶，7d / 30d 返回 7 / 30 个桶 |

`/system/permissions/graph`（权限 `system:role:list`，遵守数据权限）供角色「溯源」视图与菜单星图角色环使用：

| 字段 | 中文含义 |
| --- | --- |
| `users[].id` / `nickname` / `deptName` / `status` | 用户 ID / 昵称 / 部门名 / 状态 |
| `roles[].id` / `name` / `code` / `builtin` / `status` / `dataScope` | 角色 ID / 名称 / 编码 / 内置标记 / 状态 / 数据范围 |
| `menus[].id` / `parentId` / `name` / `type` / `permission` | 菜单 ID / 父级 / 名称 / 类型（目录、菜单、按钮）/ 权限码 |
| `userRoles` / `roleMenus` | 用户-角色、角色-菜单 `[from, to]` 关联对 |

`/monitor/login-logs/heatmap?days=7|30`（权限 `monitor:loginlog:list`）：

| 字段 | 中文含义 |
| --- | --- |
| `cells[].dow` / `hour` / `total` / `failed` | 星期（0–6）/ 小时（0–23）/ 登录次数 / 失败次数，组成 7×24 网格 |
| `anomalies[].kind` / `key` / `failed` / `firstTime` / `lastTime` | 异常类型（`ip` 或 `user`）/ 来源标识 / 失败次数 / 首次 / 最近失败时间；同 IP 或同账号窗口内连续失败达到阈值即聚合，阈值读 `sys_config`，缺省 5 |

用户列表 `GET /system/users` 新增可选 `postId`（岗位 ID，经 `sys_user_post` 关联过滤），分页、统计与导出一致生效，仍受 `@DataScope` 数据范围约束；前端用于岗位阶梯的成员触须。

`/monitor/oper-logs/timeline?date=yyyy-MM-dd`（缺省为数据库当天，格式错误返回 400）：

| 字段 | 中文含义 |
| --- | --- |
| `date` / `nowSec` | 统计日期 / 当前时刻的当日秒数（非当天为 `null`） |
| `lanes[].module` / `count` | 泳道对应的操作模块 / 当日次数，按次数降序 |
| `blocks[].startSec` / `endSec` | 时间块起止的当日秒数；同模块相邻操作间隔不超过 15 分钟即合并 |
| `blocks[].count` / `failed` / `maxCost` | 块内次数 / 失败次数 / 最大耗时毫秒 |
| `blocks[].ids` | 块内日志 ID，最多 50 个，用于定位明细 |

## 代码生成契约与边界

预览返回 `files`（文件列表）、`activeFile`（默认文件名）、`code`（默认文件代码）；每个文件含 `name`（文件名）、`path`（相对路径）、`code`（该文件代码）。前端按完整路径切换，所有文件都可查看。

生成表字段：`tableName`（表名）、`tableComment`（说明）、`className`（实体名）、`module`（模块名）、`businessName`（业务名）、`synced`（配置确认标记）。配置保存当前支持说明与确认标记，字段信息只展示；ZIP 为 7 份开发骨架，业务 CRUD 尚需实现和验证，不自动写入项目。

## 验证入口

后端集成测试通过真实验证码契约登录，覆盖认证、接口权限、数据范围、管理写入、日志、日志统计与泳道、工作台与生成器；前端单测验证统一请求与契约。`scaffold-vue/scripts/session-regression.py` 验证浏览器中的旧请求晚到、慢退出、低权限与无菜单账号。

测试使用独立本地数据库；变更公共能力后补受影响页面的实际操作验证。
