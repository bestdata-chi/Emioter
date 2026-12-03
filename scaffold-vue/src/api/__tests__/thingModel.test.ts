import test from 'node:test'
import assert from 'node:assert/strict'
import { createHttpClient } from '../http.ts'
import { createThingModelApi } from '../thingModel.ts'

test('thing model api exposes calculation options and formula validation', async () => {
  const calls: Array<{ url: string; method: string; body?: string }> = []
  const fetcher = async (url: string | URL | Request, init?: RequestInit) => {
    calls.push({ url: String(url), method: init?.method ?? 'GET', body: init?.body as string | undefined })
    return new Response(JSON.stringify({
      code: 200, message: 'success', traceId: 't',
      data: String(url).includes('calculation-options') ? [] : { formula: 'a + b', result: 3, dependencies: [] },
    }), { status: 200, headers: { 'content-type': 'application/json' } })
  }
  const api = createThingModelApi(createHttpClient({ baseUrl: '/api', tokenProvider: () => 'token', fetcher }))

  await api.calculationOptions()
  const result = await api.validateCalculation({ formula: 'a + b', values: { a: 1, b: 2 } })

  assert.equal(result.result, 3)
  assert.deepEqual(calls.map(call => `${call.method} ${call.url}`), [
    'GET /api/data-monitor/thing-models/calculation-options',
    'POST /api/data-monitor/thing-models/calculation/validate',
  ])
  assert.deepEqual(JSON.parse(calls[1].body ?? '{}'), { formula: 'a + b', values: { a: 1, b: 2 } })
})
