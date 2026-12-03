import type { HttpClient, QueryParams } from './http'
import type { IdResponse, PageResult } from './system'

export type ThingDataType = 'number' | 'struct'
export type NumberType = 'int32' | 'float' | 'double'
export type SourceType = 'report' | 'fixed' | 'calculated'

/** 可参与计算值的数字叶子节点；key 为点分路径，固定值不参与手填与随机。 */
export interface CalculationOption {
  key: string
  sensorCode: string
  pathName: string
  rootId: number
  sourceType: 'report' | 'fixed'
  fixedValue: number | null
  unit: string | null
  minValue: number | null
  maxValue: number | null
  stepValue: number | null
}

export interface CalculationValidation {
  formula: string
  result: number
  dependencies: CalculationOption[]
}

/** 物模型节点：编码、名称、数据类型、来源、数值规格、单位、读写模式和子节点。 */
export interface ThingModelNode {
  id?: number
  code: string
  name: string
  dataType: ThingDataType
  numberType: NumberType | null
  sourceType: SourceType
  fixedValue: number | null
  formula: string | null
  unit: string | null
  unitName: string | null
  minValue: number | null
  maxValue: number | null
  stepValue: number | null
  accessMode: 'r' | 'rw'
  required: boolean | number
  sort: number
  remark: string | null
  children: ThingModelNode[]
}

export interface ThingModelRow {
  id: number
  code: string
  name: string
  dataType: ThingDataType
  numberType: NumberType | null
  sourceType: SourceType
  unit: string | null
  accessMode: 'r' | 'rw'
  sort: number
  childCount: number
  createTime: string
}

export function createThingModelApi(client: HttpClient) {
  const path = '/data-monitor/thing-models'
  return {
    list: (query?: QueryParams) => client.get<PageResult<ThingModelRow>>(path, query),
    detail: (id: number) => client.get<ThingModelNode>(`${path}/${id}`),
    calculationOptions: () => client.get<CalculationOption[]>(`${path}/calculation-options`),
    validateCalculation: (body: { formula: string; values: Record<string, number>; stepValue?: number | null }) =>
      client.post<CalculationValidation>(`${path}/calculation/validate`, body),
    export: (query?: QueryParams) => client.download(`${path}/export`, query),
    create: (body: ThingModelNode) => client.post<IdResponse>(path, body),
    update: (id: number, body: ThingModelNode) => client.put<void>(`${path}/${id}`, body),
    remove: (id: number) => client.delete<void>(`${path}/${id}`),
  }
}
