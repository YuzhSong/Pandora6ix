import assert from 'node:assert/strict'
import test from 'node:test'
import { createApiClient } from '../src/api/client.ts'
import { createCrmCustomer, parseCrmCustomerPage, readCrmCustomers } from '../src/api/crmCustomers.ts'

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

test('manual customer creation submits profile data with the Web audit source', async () => {
  const command = { name: '示例商贸', customerType: 'ENTERPRISE', source: 'OFFLINE', sourceCustomerId: 'B-1', details: { contactName: '示例联系人' } } as const
  const client = createApiClient({ baseUrl: '/api/v1', fetcher: async (input, options) => {
    assert.equal(input, '/api/v1/crm/customers')
    assert.equal(options?.method, 'POST')
    assert.equal(new Headers(options?.headers).get('X-Client-Source'), 'WEB')
    assert.deepEqual(JSON.parse(String(options?.body)), command)
    return Response.json({ data: customer }, { status: 201 })
  } })
  assert.equal(await createCrmCustomer(client, command), customer.id)
})

test('department results include only customers in the requested department', async () => {
  const client = createApiClient({ baseUrl: '/api/v1', fetcher: async input => {
    const url = new URL(String(input), 'https://example.test')
    assert.equal(url.searchParams.get('keyword'), '示例')
    return Response.json({ data: { items: [{ ...customer, departmentId: 'dept-a' }], nextCursor: null } })
  } })
  const signal = new AbortController().signal
  assert.equal((await readCrmCustomers(client, '示例', null, signal, 'dept-a')).items[0].departmentId, 'dept-a')
  await assert.rejects(readCrmCustomers(client, '示例', null, signal, 'unassigned'), /部门分组/)
})
