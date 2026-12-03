import type { HttpClient, QueryParams } from './http'
import type { PageResult } from './system'

/** 告警等级：1 提示、2 一般、3 重要 */
export type AlarmLevel = 1 | 2 | 3

/** 告警记录行：已读状态与处理信息由消息中心维护。 */
export interface AlarmRecordRow {
  id: number
  alarmLevel: AlarmLevel
  content: string
  status: number // 1 未处理、2 已处理
  readStatus: number // 0 未读、1 已读
  sceneId: number
  sceneName: string | null
  deviceId: number | null
  deviceName: string | null
  deviceCode: string | null
  handleBy: string | null
  handleMethod: string | null
  handleRemark: string | null
  handleTime: string | null
  readTime: string | null
  createTime: string
}

/** 处理告警：处理方法 + 处理意见 */
export interface AlarmHandleRequest {
  handleMethod: string
  handleRemark: string
}

export function createAlarmApi(client: HttpClient) {
  const path = '/notify/alarms'
  return {
    list: (query?: QueryParams) => client.get<PageResult<AlarmRecordRow>>(path, query),
    export: (query?: QueryParams) => client.download(`${path}/export`, query),
    unreadCount: () => client.get<number>(`${path}/unread-count`),
    markRead: (id: number, read = 1) => client.put<void>(`${path}/${id}/read`, { read }),
    markAllRead: () => client.put<number>(`${path}/read-all`),
    handle: (id: number, body: AlarmHandleRequest) => client.put<void>(`${path}/${id}/handle`, body),
    remove: (id: number) => client.delete<void>(`${path}/${id}`),
  }
}
