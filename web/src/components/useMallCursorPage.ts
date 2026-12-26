import { useState } from 'react'
import { useServiceQuery } from '../api/customerService.ts'
import type { ServicePage } from '../api/customerService.ts'

export function useMallCursorPage<T>(path: string, revision: unknown = 0) {
  const [history, setHistory] = useState<{ key: string; pages: (string | null)[] }>({ key: path, pages: [null] })
  const pages = history.key === path ? history.pages : [null]
  const cursor = pages.at(-1)
  const result = useServiceQuery<ServicePage<T>>(`${path}${cursor ? `&cursor=${encodeURIComponent(cursor)}` : ''}`, revision)
  const next = result.data?.nextCursor
  const canNext = !!next && !pages.includes(next)
  function setPage(delta: number) {
    if (delta < 0 && pages.length > 1) setHistory({ key: path, pages: pages.slice(0, -1) })
    if (delta > 0 && canNext) setHistory({ key: path, pages: [...pages, next] })
  }
  return { ...result, page: pages.length, setPage, canNext }
}
