import type { HttpClient, QueryParams } from './http'
import type { IdResponse, PageResult } from './system'

/** 设备字段：编号、名称、类型、型号、厂商、序列号、位置、安装日期、状态、备注及扫码标识。 */
export interface DeviceRow {
  id: number
  deviceCode: string
  deviceName: string
  category: string
  model: string | null
  manufacturer: string | null
  serialNumber: string | null
  location: string | null
  groupId: number | null // 设备分组 ID
  groupName: string | null // 设备分组名称
  installDate: string | null
  status: number
  communicationStatus: 1 | 2 | 3 // 通信状态：已连接、未连接、未激活
  remark: string | null
  networkId: number | null // 关联的网络组件 ID
  networkName: string | null // 网络组件名称
  networkType: 'tcp' | 'udp' | 'mqtt' | null // 网络传输类型，供通信状态展示判断
  qrToken: string
  createTime: string
}

export type DeviceWriteRequest = Pick<DeviceRow, 'deviceCode' | 'deviceName' | 'category' | 'model' | 'manufacturer' | 'serialNumber' | 'location' | 'installDate' | 'status' | 'remark' | 'networkId' | 'groupId'>
export type PublicDevice = Pick<DeviceRow, 'deviceCode' | 'deviceName' | 'category' | 'model' | 'manufacturer' | 'serialNumber' | 'location' | 'installDate' | 'status'> & {
  thingModels: Array<{ name: string; code: string; sensorCode: string; dataType: 'number' | 'struct'; sourceType: 'report' | 'fixed' | 'calculated'; formula: string; unit: string; stepValue: number | null }>
}

/** 设备可绑定的顶级物模型摘要。 */
export interface DeviceThingModelOption {
  id: number
  code: string
  name: string
  dataType: 'number' | 'struct'
  sourceType: 'report' | 'fixed' | 'calculated'
  formula: string | null
  unit: string | null
  sort: number
  childCount: number
}

export interface DeviceThingModelConfig {
  device: Pick<DeviceRow, 'id' | 'deviceCode' | 'deviceName'>
  bound: DeviceThingModelOption[]
  pool: DeviceThingModelOption[]
}

/** 设备与其绑定物模型的星图数据。 */
export interface DeviceThingModelChild {
  id: number
  code: string
  name: string
  dataType: 'number' | 'struct'
  sourceType: 'report' | 'fixed' | 'calculated'
  formula: string | null
  unit: string | null
  /** 步长决定入库与展示的小数位（0.01 → 2 位），为空时按 2 位处理。 */
  stepValue: number | null
  children: DeviceThingModelChild[]
}

export interface DeviceThingModelGraphNode extends Pick<DeviceRow, 'id' | 'deviceCode' | 'deviceName' | 'category' | 'model' | 'manufacturer' | 'serialNumber' | 'location' | 'groupId' | 'installDate' | 'status' | 'communicationStatus' | 'remark' | 'networkId' | 'networkName' | 'networkType'> {
  thingModels: Array<Pick<DeviceThingModelOption, 'id' | 'code' | 'name' | 'dataType' | 'sourceType' | 'formula' | 'unit' | 'childCount'> & { stepValue: number | null; children: DeviceThingModelChild[] }>
}

export function createDeviceApi(client: HttpClient) {
  const path = '/data-monitor/devices'
  return {
    list: (query?: QueryParams) => client.get<PageResult<DeviceRow>>(path, query),
    export: (query?: QueryParams) => client.download(`${path}/export`, query),
    create: (body: DeviceWriteRequest) => client.post<IdResponse>(path, body),
    update: (id: number, body: DeviceWriteRequest) => client.put<void>(`${path}/${id}`, body),
    remove: (id: number) => client.delete<void>(`${path}/${id}`),
    thingModelConfig: (id: number) => client.get<DeviceThingModelConfig>(`${path}/${id}/thing-model-config`),
    saveThingModelConfig: (id: number, thingModelIds: number[]) => client.put<void>(`${path}/${id}/thing-model-config`, { thingModelIds }),
    thingModelGraph: () => client.get<DeviceThingModelGraphNode[]>('/data-monitor/device-thing-model-graph'),
    realTimeData: (id: number) => client.get<Record<string, { value: number; time: number }>>(`${path}/${id}/real-time-data`),
    history: (id: number, startTime: number, endTime: number, sensorId?: string) => client.get<Array<{ code: string; value: number; time: number }>>(`${path}/${id}/history`, { startTime, endTime, sensorId }),
    publicDetail: (token: string) => client.get<PublicDevice>(`/public/devices/${encodeURIComponent(token)}`),
    publicRealTimeData: (token: string) => client.get<Record<string, { value: number; time: number }>>(`/public/devices/${encodeURIComponent(token)}/real-time-data`),
  }
}
