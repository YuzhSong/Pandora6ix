import { useEffect, useState } from 'react'
import { apiClient } from '../../api/config.ts'
import { crmPath } from './api.ts'
import { isDocx, wordPreviewHtml, wordTextHtml } from './contractWord.ts'

export default function ContractWordPreview({ path, name }: { path: string; name: string }) {
  const [document, setDocument] = useState<{ html: string; textOnly: boolean } | null>(null)
  const [error, setError] = useState(false)

  useEffect(() => {
    const controller = new AbortController()
    async function open() {
      const blob = await apiClient.request<Blob>(path, { responseFormat: 'blob', signal: controller.signal })
      const data = await blob.arrayBuffer()
      if (controller.signal.aborted) return
      let html: string
      const textOnly = !isDocx(data)
      if (textOnly) {
        const body = new FormData()
        body.append('file', blob, name)
        const result = await apiClient.request<{ text: string }>(crmPath('contracts/extract-word'), {
          method: 'POST', body, signal: controller.signal,
        })
        html = wordTextHtml(result.text)
      } else {
        const { renderAsync } = await import('docx-preview')
        // Render off-screen, then display only the inert result inside a sandbox.
        const holder = window.document.createElement('div')
        await renderAsync(data, holder, holder, {
          useBase64URL: true, renderAltChunks: false, renderComments: false,
          ignoreLastRenderedPageBreak: false, ignoreWidth: true, ignoreHeight: true,
        })
        for (const element of holder.querySelectorAll('a')) element.removeAttribute('href')
        html = wordPreviewHtml(holder.innerHTML)
      }
      if (!controller.signal.aborted) setDocument({ html, textOnly })
    }
    void open().catch(() => { if (!controller.signal.aborted) setError(true) })
    return () => controller.abort()
  }, [name, path])

  if (error) return <p role="alert" className="error-message">暂时无法预览这份 Word 合同，请下载原文件查看。</p>
  return <section className="contract-preview contract-word-preview" aria-label="合同 Word 预览">
    {document ? <>
      <p className="contract-preview-count">{document.textOnly ? '旧版 Word 正文预览，原始排版请下载查看。' : 'Word 预览，实际排版以原文件为准。'}</p>
      <iframe title="合同 Word 正文" sandbox="" referrerPolicy="no-referrer" srcDoc={document.html} />
    </> : <p role="status">正在加载 Word 合同…</p>}
  </section>
}
