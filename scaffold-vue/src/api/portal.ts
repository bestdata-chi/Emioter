import type { HttpClient, QueryParams } from './http'
import type { PageResult } from './system'

export interface DashboardSummary {
  /** 设备概览：总数、启用数、已连接数、未连接数、未激活数 */
  deviceOverview: { total: number; enabled: number; connected: number; disconnected: number; inactive: number }
  /** 设备类型分布：类型名称、设备数量 */
  deviceCategories: Array<{ label: string; value: number }>
  /** 常用物模型：ID、名称、编码、数据类型、来源、单位、绑定设备数、子属性数 */
  topThingModels: Array<{ id: number; name: string; code: string; dataType: string; sourceType: string; unit: string | null; deviceCount: number; childCount: number }>
  stats: Array<Record<string, unknown>>
  trend: number[]
  activities: Array<Record<string, unknown>>
  roleDist: Array<{ label: string; value: number }>
  trendTotal: number
  successRate: number
  /** 上一等长周期的登录次数，用于环比 */
  trendPrev: number
  /** 近 7 天按日操作量：date 日期、total 操作数、failed 失败数 */
  dailyOps: Array<{ date: string; total: number; failed: number }>
}

/** 工作台实时监测读数：设备档案 + 一条物模型测点。 */
export interface WorkbenchField {
  /** 物模型扁平编码（父链以 '_' 连接），与时序库测点编码一致 */
  code: string
  name: string
  unit: string
  sourceType: 'report' | 'fixed' | 'calculated'
  value: number | null
  /** 测值上报时间戳（毫秒） */
  time: number | null
  minValue: number | null
  maxValue: number | null
  state: 'ok' | 'warn' | 'bad' | 'off'
}

export interface WorkbenchRow {
  deviceId: number
  deviceCode: string
  deviceName: string
  category: string
  location: string | null
  groupName: string | null
  communicationStatus: 1 | 2 | 3
  deviceStatus: number
  field: WorkbenchField
}

export interface WorkbenchMeasurements {
  rows: WorkbenchRow[]
  cachedAt: number
}

export interface GeneratorFile {
  name: string
  path: string
  code: string
}

export interface GeneratorPreview {
  files: GeneratorFile[]
  activeFile: string
  code: string
}

export interface GeneratorTableUpdate {
  tableComment?: string
  synced?: boolean
}

export interface GeneratorImportRequest {
  tableNames: string[]
}

/** 服务健康：status 运行状态（UP 正常）、time 服务端时间 */
export interface HealthStatus {
  status: string
  time: string
}

export function createPortalApi(client: HttpClient) {
  return {
    health: () => client.get<HealthStatus>('/health'),
    dashboard: {
      summary: (query?: QueryParams) => client.get<DashboardSummary>('/dashboard/summary', query),
      measurements: () => client.get<WorkbenchMeasurements>('/data-monitor/workbench/measurements'),
    },
    generator: {
      tables: {
        list: (query?: QueryParams) => client.get<PageResult<Record<string, unknown>>>('/tool/generator/tables', query),
        importable: (query?: QueryParams) => client.get<Record<string, unknown>[]>('/tool/generator/importable-tables', query),
        import: (body: GeneratorImportRequest) => client.post<Record<string, unknown>>('/tool/generator/import', body),
        columns: (id: number) => client.get<Record<string, unknown>[]>(`/tool/generator/tables/${id}/columns`),
        preview: (id: number) => client.get<GeneratorPreview>(`/tool/generator/tables/${id}/preview`),
        update: (id: number, body: GeneratorTableUpdate) => client.put<void>(`/tool/generator/tables/${id}`, body),
        generate: (id: number) => client.post<Record<string, unknown>>(`/tool/generator/tables/${id}/generate`),
        download: (id: number) => client.download(`/tool/generator/tables/${id}/download`),
      },
    },
  }
}
