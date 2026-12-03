import type { HttpClient, QueryParams } from './http'
import type { IdResponse, PageResult } from './system'

/** 分组字段：名称、状态（1 启用、0 停用）、备注与创建时间。 */
export interface DeviceGroupRow {
  id: number
  name: string
  status: number
  remark: string | null
  createTime: string
}

export interface DeviceGroupOption {
  id: number
  name: string
}

export interface DeviceGroupWriteRequest {
  name: string
  status: number
  remark: string | null
}

export function createDeviceGroupApi(client: HttpClient) {
  const path = '/data-monitor/device-groups'
  return {
    list: (query?: QueryParams) => client.get<PageResult<DeviceGroupRow>>(path, query),
    options: () => client.get<DeviceGroupOption[]>(`${path}/options`),
    export: (query?: QueryParams) => client.download(`${path}/export`, query),
    create: (body: DeviceGroupWriteRequest) => client.post<IdResponse>(path, body),
    update: (id: number, body: DeviceGroupWriteRequest) => client.put<void>(`${path}/${id}`, body),
    remove: (id: number) => client.delete<void>(`${path}/${id}`),
  }
}
