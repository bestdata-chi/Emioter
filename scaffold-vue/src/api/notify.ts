import type { HttpClient, QueryParams } from './http'
import type { IdResponse, PageResult } from './system'

/** 模板类型：1 短信、2 邮件 */
export type NotifyTemplateType = 1 | 2

/** 发送平台：短信 aliyun 阿里云 / tencent 腾讯云；邮件 mail_163 网易163 / mail_qq QQ 邮箱 */
export type NotifyTemplatePlatform = 'aliyun' | 'tencent' | 'mail_163' | 'mail_qq'

/** 模板参数说明项 */
export interface NotifyTemplateParam {
  key: string
  label: string
  example: string
}

/** 消息模板行：短信含平台模板 ID 与签名，邮件含主题，内容占位符 ${key}。 */
export interface NotifyTemplateRow {
  id: number
  name: string
  type: NotifyTemplateType
  platform: NotifyTemplatePlatform
  templateId: string | null // 平台模板 ID（阿里云如 SMS_123456、腾讯云数字模板 ID）
  signName: string | null // 短信签名
  subject: string | null // 邮件主题
  content: string
  params: string | null // 参数说明 JSON 数组字符串
  status: number
  remark: string | null
  createTime: string
}

export type NotifyTemplateWriteRequest = Pick<NotifyTemplateRow, 'name' | 'type' | 'platform' | 'content' | 'status' | 'remark'> & {
  templateId?: string | null
  signName?: string | null
  subject?: string | null
  params?: string | null
}

/** 发送配置字段：密钥类值掩码返回；fromEnv 表示由环境变量控制不可改 */
export interface NotifyConfigField {
  key: string
  name: string
  type: 'text' | 'password'
  value: string
  masked: boolean
  fromEnv: boolean
  remark: string | null
}

/** 发送配置分组：阿里云短信 / 腾讯云短信 / 163 邮箱 / QQ 邮箱 */
export interface NotifyConfigGroup {
  key: string
  label: string
  fields: NotifyConfigField[]
}

/** 测试发送结果 */
export interface NotifySendTestResult {
  ok: boolean
  message: string
  bizId: string
}

export function createNotifyApi(client: HttpClient) {
  const path = '/notify/templates'
  return {
    list: (query?: QueryParams) => client.get<PageResult<NotifyTemplateRow>>(path, query),
    export: (query?: QueryParams) => client.download(`${path}/export`, query),
    create: (body: NotifyTemplateWriteRequest) => client.post<IdResponse>(path, body),
    update: (id: number, body: NotifyTemplateWriteRequest) => client.put<void>(`${path}/${id}`, body),
    remove: (id: number) => client.delete<void>(`${path}/${id}`),
    testSend: (id: number, body: { recipient: string; params: Record<string, string> }) => client.post<NotifySendTestResult>(`${path}/${id}/test`, body),
    config: () => client.get<NotifyConfigGroup[]>('/notify/config'),
    saveConfig: (values: Record<string, string>) => client.put<void>('/notify/config', { values }),
  }
}
