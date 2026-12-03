import type { HttpClient, QueryParams } from './http'
import type { IdResponse, PageResult } from './system'

/** 触发逻辑：any 任一条件满足、all 全部条件满足 */
export type SceneTriggerMode = 'any' | 'all'

/** 条件类型：设备上线 / 设备离线 / 物模型上报 / 测值比较 / 定时 */
export type SceneConditionType = 'DEVICE_ONLINE' | 'DEVICE_OFFLINE' | 'PROPERTY_REPORT' | 'PROPERTY_VALUE' | 'TIMER'

/** 动作类型：发短信 / 发邮件 / 站内推送 / 产生告警 / 设备下行 */
export type SceneActionType = 'NOTIFY_SMS' | 'NOTIFY_EMAIL' | 'NOTIFY_WS' | 'CREATE_ALARM' | 'DEVICE_DOWNLINK'

/** 测值比较操作符 */
export type SceneOperator = 'gt' | 'gte' | 'lt' | 'lte' | 'eq' | 'ne' | 'between' | 'between_out'

/** 触发条件项 */
export interface SceneCondition {
  conditionType: SceneConditionType
  deviceId: number | null // 设备 ID（设备与测值类条件必填）
  thingModelId: number | null // 顶级物模型 ID（测值类条件必填）
  operator: SceneOperator | null // 比较操作符
  thresholdValue: number | null // 比较阈值；区间为下限
  thresholdValue2: number | null // 区间上限
  durationSeconds: number | null // 持续满足时长秒
  timerCron: string | null // 定时表达式
  sort: number
}

/** 执行动作项 */
export interface SceneAction {
  actionType: SceneActionType
  delaySeconds: number // 延时执行秒数，0 立即
  templateId: number | null // 引用的消息模板 ID（短信/邮件）
  recipient: string | null // 收件人：手机号或邮箱
  contentVars: Record<string, string> // 模板参数值
  deviceId: number | null // 下行目标设备 ID
  commandPayload: string | null // 下行命令内容
  alarmLevel: number | null // 告警等级 1 提示 2 一般 3 重要
  content: string | null // 内容模板（站内推送/告警）
  sort: number
}

/** 场景列表行 */
export interface SceneRow {
  id: number
  name: string
  description: string | null
  triggerMode: SceneTriggerMode
  enabled: number
  effectiveStartTime: string | null // 生效开始 HH:mm，空为全天
  effectiveEndTime: string | null
  silentSeconds: number
  lastTriggeredAt: string | null
  conditionCount: number
  actionCount: number
  createTime: string
}

/** 场景详情：主信息 + 条件 + 动作 */
export interface SceneDetail {
  id: number
  name: string
  description: string | null
  triggerMode: SceneTriggerMode
  enabled: number
  effectiveStartTime: string | null
  effectiveEndTime: string | null
  silentSeconds: number
  conditions: SceneCondition[]
  actions: SceneAction[]
}

export interface SceneWriteRequest {
  name: string
  description: string | null
  triggerMode: SceneTriggerMode
  enabled: number
  effectiveStartTime: string | null
  effectiveEndTime: string | null
  silentSeconds: number
  conditions: SceneCondition[]
  actions: SceneAction[]
}

export function createSceneApi(client: HttpClient) {
  const path = '/data-monitor/scenes'
  return {
    list: (query?: QueryParams) => client.get<PageResult<SceneRow>>(path, query),
    export: (query?: QueryParams) => client.download(`${path}/export`, query),
    detail: (id: number) => client.get<SceneDetail>(`${path}/${id}`),
    create: (body: SceneWriteRequest) => client.post<IdResponse>(path, body),
    update: (id: number, body: SceneWriteRequest) => client.put<void>(`${path}/${id}`, body),
    remove: (id: number) => client.delete<void>(`${path}/${id}`),
    toggle: (id: number, enabled: number) => client.put<void>(`${path}/${id}/enabled`, { enabled }),
  }
}
