import { useEffect, useRef, useState } from 'react'
import { getDocument, GlobalWorkerOptions } from 'pdfjs-dist'
import type { PDFDocumentLoadingTask, PDFDocumentProxy, PDFPageProxy, RenderTask } from 'pdfjs-dist'
import workerUrl from 'pdfjs-dist/build/pdf.worker.min.mjs?worker&url'
import { apiClient } from '../../api/config.ts'

GlobalWorkerOptions.workerSrc = workerUrl

const pdfResources = import.meta.glob<string>('/node_modules/pdfjs-dist/{cmaps,iccs,standard_fonts,wasm}/*.{bcmap,icc,pfb,ttf,wasm}', {
  eager: true, import: 'default', query: '?url&no-inline',
})
const resourceDirectory = { cMapUrl: 'cmaps', iccUrl: 'iccs', standardFontDataUrl: 'standard_fonts', wasmUrl: 'wasm' } as const

class ContractPdfResources {
  async fetch({ kind, filename }: { kind: keyof typeof resourceDirectory; filename: string }) {
    const url = pdfResources[`/node_modules/pdfjs-dist/${resourceDirectory[kind]}/${filename}`]
    if (!url) throw new Error('PDF resource unavailable')
    const response = await fetch(url)
    if (!response.ok) throw new Error('PDF resource unavailable')
    return new Uint8Array(await response.arrayBuffer())
  }
}

export default function ContractPdfPreview({ path }: { path: string }) {
  const [preview, setPreview] = useState<{ pdf: PDFDocumentProxy; ratio: number } | null>(null)
  const [error, setError] = useState('')

  useEffect(() => {
    const controller = new AbortController()
    let loading: PDFDocumentLoadingTask | undefined
    async function open() {
      const blob = await apiClient.request<Blob>(path, { responseFormat: 'blob', signal: controller.signal })
      const data = await blob.arrayBuffer()
      if (controller.signal.aborted) return
      if (blob.type !== 'application/pdf') throw new Error('Unexpected contract file type')
      loading = getDocument({ data, enableXfa: false, useSystemFonts: true, useWorkerFetch: false, BinaryDataFactory: ContractPdfResources })
      const pdf = await loading.promise
      if (controller.signal.aborted) return
      const sheet = await pdf.getPage(1)
      const { width, height } = sheet.getViewport({ scale: 1 })
      if (!controller.signal.aborted) setPreview({ pdf, ratio: width / height })
    }
    void open().catch(() => {
      if (!controller.signal.aborted) setError('暂时无法预览这份 PDF，请尝试下载后查看。')
    })
    return () => {
      controller.abort()
      void loading?.destroy().catch(() => {})
    }
  }, [path])

  if (error) return <p className="error-message" role="alert">{error}</p>
  return <section className="contract-preview" aria-label="合同 PDF 预览">
    {preview ? <>
      <p className="contract-preview-count">共 {preview.pdf.numPages} 页</p>
      {Array.from({ length: preview.pdf.numPages }, (_, index) => <ContractPdfPage key={index + 1}
        pdf={preview.pdf} number={index + 1} initialRatio={preview.ratio} />)}
    </> : <p role="status">正在加载 PDF…</p>}
  </section>
}

function ContractPdfPage({ pdf, number, initialRatio }: { pdf: PDFDocumentProxy; number: number; initialRatio: number }) {
  const holder = useRef<HTMLDivElement>(null)
  const [near, setNear] = useState(false)
  const [ratio, setRatio] = useState(initialRatio)
  useEffect(() => {
    const element = holder.current
    if (!element) return
    const observer = new IntersectionObserver(([entry]) => setNear(entry.isIntersecting), {
      root: element.closest('.contract-detail-attachment'), rootMargin: '300px 0px',
    })
    observer.observe(element)
    return () => observer.disconnect()
  }, [])
  return <div className="contract-preview-page">
    <div ref={holder} className="contract-preview-sheet" style={{ aspectRatio: ratio }}>
      {near && <ContractPdfCanvas pdf={pdf} number={number} onMeasure={setRatio} />}
    </div>
    <p className="contract-preview-page-label">第 {number} 页</p>
  </div>
}

function ContractPdfCanvas({ pdf, number, onMeasure }: { pdf: PDFDocumentProxy; number: number; onMeasure: (ratio: number) => void }) {
  const canvas = useRef<HTMLCanvasElement>(null)
  const [ready, setReady] = useState(false)
  const [error, setError] = useState(false)
  useEffect(() => {
    const element = canvas.current
    if (!element) return
    let stopped = false
    let sheet: PDFPageProxy | undefined
    let rendering: RenderTask | undefined
    async function render(target: HTMLCanvasElement) {
      sheet = await pdf.getPage(number)
      if (stopped) return
      const size = sheet.getViewport({ scale: 1 })
      onMeasure(size.width / size.height)
      const viewport = sheet.getViewport({ scale: Math.min(2, 1600 / Math.max(size.width, size.height)) })
      target.width = Math.ceil(viewport.width)
      target.height = Math.ceil(viewport.height)
      rendering = sheet.render({ canvas: target, viewport })
      await rendering.promise
      if (!stopped) setReady(true)
    }
    void render(element).catch(() => {
      if (!stopped) setError(true)
    }).finally(() => sheet?.cleanup())
    return () => { stopped = true; rendering?.cancel() }
  }, [number, onMeasure, pdf])

  return <>
    {error && <p className="error-message" role="alert">此页无法预览，请尝试下载 PDF 后查看。</p>}
    <canvas ref={canvas} role="img" aria-label={`合同 PDF 第 ${number} 页`} style={{ visibility: ready ? 'visible' : 'hidden' }} />
  </>
}
