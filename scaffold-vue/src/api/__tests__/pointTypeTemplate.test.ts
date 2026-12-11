import test from 'node:test'
import assert from 'node:assert/strict'
import { createHttpClient } from '../http.ts'
import { createPointTypeTemplateApi } from '../pointTypeTemplate.ts'
const PROJECT = 'A2001012100001'

test('point type template api scopes every request to the configured project', async () => {
  const calls: string[] = []
  const fetcher = async (url: string | URL | Request, init?: RequestInit) => {
    calls.push(`${init?.method ?? 'GET'} ${String(url)}`)
    return new Response(JSON.stringify({ code: 200, message: 'success', data: {} }), {
      status: 200, headers: { 'content-type': 'application/json' },
    })
  }
  const api = createPointTypeTemplateApi(createHttpClient({ baseUrl: '/api', tokenProvider: () => 'token', fetcher }), PROJECT)
  const body = { pointTypeName: '水位', pointTypeOldName: null, icon: null, baseTemplateId: null }
  const baseBody = { ...body, baseTemplateId: 'B1' }

  await api.list({ keyword: '水位' })
  await api.bases()
  await api.export()
  await api.create(body)
  await api.createBatch([baseBody])
  await api.update('T1', body)
  await api.remove('T1')

  const project = encodeURIComponent(PROJECT)
  assert.deepEqual(calls, [
    `GET /api/industry/point-type-templates?keyword=${encodeURIComponent('水位')}&projectId=${project}`,
    'GET /api/industry/point-type-templates/bases',
    `GET /api/industry/point-type-templates/export?projectId=${project}`,
    `POST /api/industry/point-type-templates?projectId=${project}`,
    `POST /api/industry/point-type-templates/batch?projectId=${project}`,
    `PUT /api/industry/point-type-templates/T1?projectId=${project}`,
    `DELETE /api/industry/point-type-templates/T1?projectId=${project}`,
  ])
})
