import assert from 'node:assert/strict'
import test from 'node:test'
import { groupActivityRecords, groupCustomerRecords, groupContactPlans } from '../src/data/crmRecordGroups.ts'

test('customer grouping keeps same-name customers separate and preserves individual records',()=>{
  const rows=[{customerId:'a',customerName:'林晓',id:'first'},{customerId:'b',customerName:'林晓',id:'second'},{customerId:'a',customerName:'林晓',id:'third'}]
  const groups=groupCustomerRecords(rows)
  assert.equal(groups.length,2)
  assert.deepEqual(groups[0].items.map(row=>row.id),['first','third'])
  assert.equal(groups[1].id,'b')
})

test('activity grouping uses Shanghai occurrence dates and never merges same-name records',()=>{
  const rows=[{id:'first',title:'沙龙',occurredAt:'2026-12-07T16:30:00Z'},{id:'second',title:'沙龙',occurredAt:'2026-12-08T10:00:00+08:00'},{id:'third',title:'沙龙',occurredAt:'2026-12-07T10:00:00+08:00'},{id:'undated'}]
  const groups=groupActivityRecords(rows)
  assert.deepEqual(groups.map(group=>group.date),['2026-12-08','2026-12-07',''])
  assert.deepEqual(groups[0].items.map(row=>row.id),['first','second'])
  assert.deepEqual(groupActivityRecords([]),[])
})

test('contact plan board distinguishes overdue from ended and treats due-now as pending',()=>{
 const now=Date.parse('2026-12-08T10:00:00+08:00')
 const rows=[{id:'late',status:'PENDING',occurredAt:'2026-12-08T09:59:00+08:00'},{id:'now',status:'PENDING',occurredAt:'2026-12-08T10:00:00+08:00'},{id:'done',status:'COMPLETED',occurredAt:'2026-12-01T00:00:00+08:00'},{id:'cancel',status:'CANCELLED'}]
 assert.deepEqual(groupContactPlans(rows,now).map(group=>group.items.map(row=>row.id)),[['late'],['now'],['done','cancel']])
})
