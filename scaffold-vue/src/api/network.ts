import type { HttpClient, QueryParams } from './http'
import type { IdResponse, PageResult } from './system'

export type NetworkType = 'tcp' | 'udp' | 'mqtt'
export type NetworkProtocol = 'json_passthrough' | 'SL651'

export interface NetworkRow {
  id: number // 网络组件 ID
  name: string // 网络组件名称
  type: NetworkType // TCP、UDP 或 MQTT
  protocol: NetworkProtocol // 应用层协议：json_passthrough 为 JSON 透传，SL651 为水文协议
  config: Record<string, unknown> | string // 协议配置；不返回 MQTT 密码
  listenPort: number | null // 本机监听端口；MQTT 为空
  status: number // 1 启用、0 停用
  connectionStatus: number // 0 未连接、1 已连接
  connectedCount: number // 当前已连接客户端数
  remark: string | null // 备注
  createTime: string // 创建时间
}

export interface NetworkOption {
  id: number
  name: string
  type: NetworkType
  status: number
}

export interface NetworkWriteRequest {
  name: string
  type: NetworkType
  protocol: NetworkProtocol
  config: Record<string, unknown>
  status: number
  remark: string | null
}

export interface NetworkCredentialResponse extends IdResponse {
  username: string | null
  password: string | null
  clientId: string | null
}

export function createNetworkApi(client: HttpClient) {
  const path = '/data-monitor/networks'
  return {
    list: (query?: QueryParams) => client.get<PageResult<NetworkRow>>(path, query),
    connections: (id: number, query?: QueryParams) => client.get<PageResult<NetworkConnectionRow>>(`${path}/${id}/connections`, query),
    export: (query?: QueryParams) => client.download(path + '/export', query),
    options: () => client.get<NetworkOption[]>(path + '/options'),
    create: (body: NetworkWriteRequest) => client.post<NetworkCredentialResponse>(path, body),
    update: (id: number, body: NetworkWriteRequest) => client.put<NetworkCredentialResponse>(path + '/' + id, body),
    remove: (id: number) => client.delete<void>(path + '/' + id),
  }
}

export interface NetworkConnectionRow {
  id: number // 连接记录 ID
  transportType: 'tcp' | 'mqtt' // 连接类型
  remoteIp: string | null // TCP 客户端 IP
  username: string | null // MQTT 用户名
  clientId: string | null // MQTT Client ID
  connectedAt: string // 连接时间
  disconnectedAt: string | null // 断开时间，空值表示在线
}
