import type { HttpClient, QueryParams } from './http'
import type { PageResult } from './system'
import { APP } from '../data/index.ts'

/** 测点模版字段：名称、原始名称、图标编码、项目 ID、是否基础模版（1 是 0 否）。 */
export interface PointTypeTemplateRow {
  id: string
  pointTypeName: string
  pointTypeOldName: string | null
  icon: string | null
  projectId: string
  isBaseTemplate: number
}

export interface PointTypeTemplateBase {
  id: string
  pointTypeName: string
  icon: string | null
}

export interface PointTypeTemplateWriteRequest {
  pointTypeName: string
  pointTypeOldName: string | null
  icon: string | null
  baseTemplateId: string | null
}

export function createPointTypeTemplateApi(client: HttpClient, projectId: string = APP.projectId) {
  const path = '/industry/point-type-templates'
  /** 项目 ID 唯一来源：默认取配置；显式传参仅用于测试 */
  const scoped = (query: QueryParams = {}): QueryParams => ({ ...query, projectId })
  // 写接口底层 client 不支持 query 入参，项目 ID 直接拼进路径（buildUrl 会原样保留）
  const writePath = (suffix = '') => `${path}${suffix}?projectId=${encodeURIComponent(projectId)}`
  return {
    list: (query?: QueryParams) => client.get<PageResult<PointTypeTemplateRow>>(path, scoped(query)),
    bases: () => client.get<PointTypeTemplateBase[]>(`${path}/bases`),
    export: (query?: QueryParams) => client.download(`${path}/export`, scoped(query)),
    create: (body: PointTypeTemplateWriteRequest) => client.post<string>(writePath(), body),
    createBatch: (body: PointTypeTemplateWriteRequest[]) => client.post<void>(writePath('/batch'), body),
    update: (id: string, body: PointTypeTemplateWriteRequest) => client.put<void>(writePath(`/${id}`), body),
    remove: (id: string) => client.delete<void>(writePath(`/${id}`)),
  }
}
