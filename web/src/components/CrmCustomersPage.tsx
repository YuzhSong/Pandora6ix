import { useEffect, useState } from 'react'
import { readCrmCustomers } from '../api/crmCustomers.ts'
import { apiClient } from '../api/config.ts'
import { errorMessage } from '../api/feedback.ts'
import { customerSources, customerTypes } from '../data/customerImport.ts'
import { logTime } from '../data/operationHistory.ts'
import { Icon } from './Icon.tsx'

interface PageRequest { keyword: string; cursors: (string | null)[] }
interface PageResult {
  request: PageRequest
  refreshKey: object
  page?: Awaited<ReturnType<typeof readCrmCustomers>>
  error?: string
}
const firstPage = (keyword: string): PageRequest => ({ keyword, cursors: [null] })

export function CrmCustomersPage({ refreshKey }: { refreshKey: object }) {
  const [draft, setDraft] = useState('')
  const [request, setRequest] = useState(() => firstPage(''))
  const [result, setResult] = useState<PageResult | null>(null)
  const current = result?.request === request && result.refreshKey === refreshKey ? result : null
  const page = current?.page
  const error = current?.error

  useEffect(() => {
    const controller = new AbortController()
    const cursor = request.cursors.at(-1) ?? null
    void readCrmCustomers(apiClient, request.keyword, cursor, controller.signal).then(resultPage => {
      if (!controller.signal.aborted) setResult({ request, refreshKey, page: resultPage })
    }).catch(reason => {
      if (!controller.signal.aborted) setResult({ request, refreshKey, error: errorMessage(reason) })
    })
    return () => controller.abort()
  }, [request, refreshKey])

  return <section className="panel" aria-labelledby="crm-customers-title">
    <div className="panel-heading">
      <h2 id="crm-customers-title">客户档案</h2>
      <a className="button secondary" href="#customer-import">导入客户</a>
    </div>
    <form className="filters" role="search" aria-label="搜索客户档案" onSubmit={event => {
      event.preventDefault()
      setRequest(firstPage(draft.trim()))
    }}>
      <label className="search-box"><Icon name="search" size={18} />
        <input aria-label="客户名称或来源客户编号" placeholder="搜索客户名称或来源客户编号" value={draft} maxLength={128} onChange={event => setDraft(event.target.value)} />
      </label>
      <button className="button primary" type="submit">搜索</button>
      {(draft || request.keyword) && <button className="text-button" type="button" onClick={() => {
        setDraft('')
        setRequest(firstPage(''))
      }}>清除搜索</button>}
    </form>
    {!current && <div className="empty-state" role="status"><p>正在加载客户档案…</p></div>}
    {error && <div className="empty-state">
      <p role="alert">{error}</p>
      <button className="button secondary" type="button" onClick={() => setRequest({ ...request })}>重试</button>
    </div>}
    {page && page.items.length === 0 && <div className="empty-state" role="status">
      <p>{request.keyword ? '没有找到匹配的客户。' : '暂无客户档案。'}</p>
    </div>}
    {page && page.items.length > 0 && <div className="personnel-table-scroll">
      <table className="personnel-table">
        <thead><tr>{['客户名称', '客户类型', '来源', '来源客户编号', '导入时间'].map(label => <th scope="col" key={label}>{label}</th>)}</tr></thead>
        <tbody>{page.items.map(item => <tr key={item.id}>
          <td>{item.name}</td>
          <td>{customerTypes[item.customerType]}</td>
          <td>{customerSources[item.source]}</td>
          <td>{item.sourceCustomerId}</td>
          <td><time dateTime={item.createdAt}>{logTime(item.createdAt)}</time></td>
        </tr>)}</tbody>
      </table>
    </div>}
    {page && (page.items.length > 0 || request.cursors.length > 1) && <div className="table-footer">
      <span role="status">第 {request.cursors.length} 页 · 本页 {page.items.length} 条</span>
      <div className="pagination" aria-label="客户档案分页">
        <button type="button" disabled={request.cursors.length === 1} onClick={() => setRequest({ ...request, cursors: request.cursors.slice(0, -1) })}>上一页</button>
        <button type="button" disabled={page.nextCursor === null || request.cursors.includes(page.nextCursor)} onClick={() => setRequest({ ...request, cursors: [...request.cursors, page.nextCursor] })}>下一页</button>
      </div>
    </div>}
  </section>
}
