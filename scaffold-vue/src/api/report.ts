import type { HttpClient, QueryParams } from './http.ts'

export interface ReportRow {
  period: string
  deviceId: number
  deviceName: string
  code: string
  name: string
  unit: string | null
  max: string
  min: string
  avg: string
  source: string
}

export interface ReportField {
  code: string
  name: string
  unit: string | null
}

export interface ReportResult {
  /** 查询的设备 ID；null 表示全部设备 */
  deviceId: number | null
  granularity: 'day' | 'month'
  rows: ReportRow[]
  /** 计算值测点元信息；其值已包含在 rows 中，来源列标注为“计算值”。 */
  calculated: ReportField[]
}

export interface ExportTask {
  taskId: string
  status: 'PENDING' | 'RUNNING' | 'DONE' | 'FAILED'
  downloadUrl?: string
  error?: string
}

export function createReportApi(client: HttpClient) {
  const path = '/data-monitor/report'
  return {
    query: (deviceId: number | null, startTime: number, endTime: number, granularity: string) =>
      client.get<ReportResult>(path, { deviceId, startTime, endTime, granularity }),
    submitExport: (deviceId: number | null, startTime: number, endTime: number, granularity: string) =>
      client.post<{ taskId: string; status: string }>(path + '/export', { deviceId, startTime, endTime, granularity }),
    status: (taskId: string) => client.get<ExportTask>(`${path}/export/${taskId}`),
    download: (taskId: string, query?: QueryParams) => client.download(`${path}/export/${taskId}/download`, query),
  }
}
