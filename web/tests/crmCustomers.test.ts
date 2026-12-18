import assert from 'node:assert/strict'
import test from 'node:test'
import { createApiClient } from '../src/api/client.ts'
import { changeCrmContacts, changeCrmOwner, createCrmCustomer, emptyCustomerFilters, parseCrmCustomerPage, readCrmContacts, readCrmCustomers } from '../src/api/crmCustomers.ts'

const customer = {
  id: 'customer-id',
  name: '示例商贸',
  source: 'OFFLINE',
  customerType: 'ENTERPRISE',
  sourceCustomerId: 'B-1',
  createdAt: '2026-12-01T08:30:00Z',
}

test('contact allocation sends field grants and a finite expiry independently of tasks', async () => {
  const expiry='2030-01-02T16:00:00.000Z'
  const client=createApiClient({baseUrl:'/api/v1',fetcher:async(input,options)=>{
    assert.equal(input,'/api/v1/crm/customers/customer-id/owner')
    assert.equal(options?.method,'PATCH')
    assert.deepEqual(JSON.parse(String(options?.body)),{ownerUserId:'staff',expectedVersion:0,visibleFields:['phone'],serviceInstruction:'',ownerExpiresAt:expiry})
    return Response.json({data:{id:'customer-id',ownerUserId:'staff',version:1}})
  }})
  await changeCrmOwner(client,'customer-id','staff',0,['phone'],'',expiry)
})

test('multi-contact allocation replaces the full contact list and validates the result', async () => {
  const contacts = [
    { userId: 'staff-a', visibleFields: ['phone'], serviceInstruction: '售后跟进', ownerExpiresAt: '2030-01-02T16:00:00.000Z' },
    { userId: 'staff-b', visibleFields: [], serviceInstruction: '配送服务', ownerExpiresAt: '2030-02-02T16:00:00.000Z' },
  ]
  const client = createApiClient({ baseUrl: '/api/v1', fetcher: async (input, options) => {
    assert.equal(input, '/api/v1/crm/customers/customer-id/contacts')
    assert.equal(options?.method, 'PATCH')
    assert.deepEqual(JSON.parse(String(options?.body)), { expectedVersion: 3, contacts })
    return Response.json({ data: { id: 'customer-id', version: 4 } })
  } })
  await changeCrmContacts(client, 'customer-id', 3, contacts)
})

test('reading contacts parses each contact and its version', async () => {
  const client = createApiClient({ baseUrl: '/api/v1', fetcher: async input => {
    assert.equal(input, '/api/v1/crm/customers/customer-id/contacts')
    return Response.json({ data: { version: 2, items: [
      { userId: 'staff', visibleFields: ['phone'], serviceInstruction: '负责跟进', ownerExpiresAt: '2030-01-02T16:00:00.000Z' },
    ] } })
  } })
  const view = await readCrmContacts(client, 'customer-id')
  assert.equal(view.version, 2)
  assert.equal(view.items[0].serviceInstruction, '负责跟进')
})

test('revoking a contact clears its expiry in the command', async () => {
  const client=createApiClient({baseUrl:'/api/v1',fetcher:async(_input,options)=>{
    const body=JSON.parse(String(options?.body))
    assert.equal(body.ownerUserId,null);assert.equal(body.ownerExpiresAt,null);assert.deepEqual(body.visibleFields,[])
    return Response.json({data:{id:'customer-id',ownerUserId:null,version:2}})
  }})
  await changeCrmOwner(client,'customer-id',null,1)
})

test('customer filters accompany every paged request and preserve server membership facets', async () => {
  const filters = {...emptyCustomerFilters, customerType:'ENTERPRISE',source:'OFFLINE',membershipTier:'金卡',membershipExpiry:'EXPIRING',assignment:'ASSIGNED'}
  const client = createApiClient({baseUrl:'/api/v1',fetcher:async input=>{
    const params = new URL(String(input),'http://localhost').searchParams
    for (const [key,value] of Object.entries(filters)) assert.equal(params.get(key),value)
    assert.equal(params.get('cursor'),'opaque')
    return Response.json({data:{items:[customer],nextCursor:null,membershipTiers:['金卡','银卡']}})
  }})
  const result = await readCrmCustomers(client,'', 'opaque',new AbortController().signal,undefined,filters)
  assert.deepEqual(result.membershipTiers,['金卡','银卡'])
})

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


test('customer paging requests ten records and preserves validated totals', async () => {
  const client=createApiClient({baseUrl:'/api/v1',fetcher:async input=>{
    assert.equal(new URL(String(input),'http://localhost').searchParams.get('limit'),'10')
    return Response.json({data:{items:[customer],nextCursor:null,totalCount:151,totalPages:16}})
  }})
  const page=await readCrmCustomers(client,'',null,new AbortController().signal)
  assert.equal(page.totalCount,151);assert.equal(page.totalPages,16)
  for(const totals of [{totalCount:-1},{totalPages:0},{totalPages:'16'}])
    assert.throws(()=>parseCrmCustomerPage({items:[],nextCursor:null,...totals}))
})
