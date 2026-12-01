import assert from 'node:assert/strict'
import test from 'node:test'
import { createApiClient } from '../src/api/client.ts'
import { parseCrmCustomerPage, readCrmCustomers } from '../src/api/crmCustomers.ts'

const customer = {
  id: 'customer-id',
  name: '示例商贸',
  source: 'OFFLINE',
  customerType: 'ENTERPRISE',
  sourceCustomerId: 'B-1',
  createdAt: '2026-12-01T08:30:00Z',
}

test('customer list accepts a valid batch of records and preserves its opaque cursor', () => {
  assert.deepEqual(parseCrmCustomerPage({ items: [customer], nextCursor: 'opaque' }), { items: [customer], nextCursor: 'opaque' })
  assert.deepEqual(parseCrmCustomerPage({ items: [], nextCursor: null }), { items: [], nextCursor: null })
})

test('customer list rejects malformed records and cursors instead of showing a misleading result', () => {
  assert.throws(() => parseCrmCustomerPage({ items: [customer], nextCursor: '' }), /接口约定/)
  assert.throws(() => parseCrmCustomerPage({ items: [customer, customer], nextCursor: null }), /接口约定/)
  assert.throws(() => parseCrmCustomerPage({ items: [{ ...customer, createdAt: 'invalid' }], nextCursor: null }), /接口约定/)
  assert.throws(() => parseCrmCustomerPage({ items: [{ ...customer, source: 'unknown' }], nextCursor: null }), /接口约定/)
})

test('customer list encodes keywords and opaque cursors through the existing API client', async () => {
  const client = createApiClient({ baseUrl: '/api/v1', fetcher: async input => {
    const url = new URL(String(input), 'https://example.test')
    assert.equal(url.pathname, '/api/v1/crm/customers')
    assert.equal(url.searchParams.get('keyword'), '示例 & 1')
    assert.equal(url.searchParams.get('cursor'), 'opaque+token')
    return Response.json({ data: { items: [customer], nextCursor: null } })
  } })
  assert.deepEqual(await readCrmCustomers(client, '示例 & 1', 'opaque+token', new AbortController().signal), { items: [customer], nextCursor: null })
})
