import type { HttpClient, QueryParams } from './http'
import type { IdResponse, PageResult } from './system'

/** 转发方式：TCP / UDP / HTTP。 */
export type ForwardProtocol = 'tcp' | 'udp' | 'http'

/** 转发规则；deviceIds 为设备 ID 数组，targetIds 为目标 ID 数组。 */
export interface ForwardRuleRow {
  id: string
  name: string
  code: string
  enabled: number
  deviceIds: number[]
  targetIds: number[]
  deviceCount?: number
  targetCount?: number
  remark: string | null
  lastForwardedAt?: string | null
  createTime?: string
}

export interface ForwardTargetRow {
  id: number
  name: string
  organization: string
  contactPerson: string
  contactPhone: string
  protocol: ForwardProtocol
  ip: string | null
  port: number | null
  apiUrl: string | null
  /** 报文结尾符：'' 原样发送，lf 换行，crlf 回车换行；仅 TCP/UDP 有效。 */
  suffix?: string | null
  status: number
  remark: string | null
  createTime: string
}

export interface ForwardRuleWriteRequest {
  name: string
  enabled: number
  remark: string | null
  deviceIds: number[]
  targetIds: number[]
}

export interface ForwardTargetWriteRequest {
  name: string
  organization: string
  contactPerson: string
  contactPhone: string
  protocol: ForwardProtocol
  ip: string | null
  port: number | null
  apiUrl: string | null
  suffix: string | null
  status: number
  remark: string | null
}

export interface ForwardRecordRow {
  id: number
  ruleId: string
  ruleName: string
  ruleCode: string
  deviceId: number
  deviceCode: string
  targetId: number
  targetName: string
  protocol: ForwardProtocol
  targetAddress: string
  payload: string
  status: number
  errorMsg: string | null
  durationMs: number
  createTime: string
}

export interface ForwardGraph {
  rules: ForwardRuleRow[]
  targets: ForwardTargetRow[]
}

/** 目标连通性测试结果：用真实连接发一条可识别报文。 */
export interface ForwardProbeResult {
  ok: boolean
  protocol: ForwardProtocol
  address: string
  bytes: number
  durationMs: number
  /** 实际追加的结尾符：'' / lf / crlf。 */
  suffix: string
  payload: string
  message: string
}

export function createForwardApi(client: HttpClient) {
  const path = '/data-monitor/forward'
  return {
    ruleList: (query?: QueryParams) => client.get<PageResult<ForwardRuleRow>>(`${path}/rules`, query),
    ruleGraph: () => client.get<ForwardGraph>(`${path}/rules/graph`),
    ruleOptions: () => client.get<ForwardRuleRow[]>(`${path}/rules/options`),
    ruleDetail: (id: string) => client.get<ForwardRuleRow>(`${path}/rules/${encodeURIComponent(id)}`),
    ruleExport: (query?: QueryParams) => client.download(`${path}/rules/export`, query),
    createRule: (body: ForwardRuleWriteRequest) => client.post<{ id: string }>(`${path}/rules`, body),
    updateRule: (id: string, body: ForwardRuleWriteRequest) => client.put<void>(`${path}/rules/${encodeURIComponent(id)}`, body),
    configureDevices: (id: string, deviceIds: number[]) => client.put<void>(`${path}/rules/${encodeURIComponent(id)}/devices`, { deviceIds }),
    toggleRule: (id: string, enabled: number) => client.put<void>(`${path}/rules/${encodeURIComponent(id)}/enabled`, { enabled }),
    removeRule: (id: string) => client.delete<void>(`${path}/rules/${encodeURIComponent(id)}`),
    targetList: (query?: QueryParams) => client.get<PageResult<ForwardTargetRow>>(`${path}/targets`, query),
    targetExport: (query?: QueryParams) => client.download(`${path}/targets/export`, query),
    createTarget: (body: ForwardTargetWriteRequest) => client.post<IdResponse>(`${path}/targets`, body),
    updateTarget: (id: number, body: ForwardTargetWriteRequest) => client.put<void>(`${path}/targets/${id}`, body),
    bindTargetRules: (id: number, ruleIds: string[]) => client.put<void>(`${path}/targets/${id}/rules`, { ruleIds }),
    probeTarget: (id: number) => client.post<ForwardProbeResult>(`${path}/targets/${id}/probe`, {}),
    removeTarget: (id: number) => client.delete<void>(`${path}/targets/${id}`),
    recordList: (query?: QueryParams) => client.get<PageResult<ForwardRecordRow>>(`${path}/records`, query),
    recordExport: (query?: QueryParams) => client.download(`${path}/records/export`, query),
  }
}
