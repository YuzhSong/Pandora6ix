import { getDocument, GlobalWorkerOptions } from 'pdfjs-dist'
import workerUrl from 'pdfjs-dist/build/pdf.worker.min.mjs?worker&url'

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
export function loadContractPdf(data: ArrayBuffer) {
  return getDocument({ data, enableXfa: false, useSystemFonts: true, useWorkerFetch: false, BinaryDataFactory: ContractPdfResources })
}

export async function readContractPdfText(file: Blob) {
  const task = loadContractPdf(await file.arrayBuffer())
  try {
    const pdf = await task.promise
    const pages: string[] = []
    for (let number = 1; number <= Math.min(pdf.numPages, 60); number++) {
      const page = await pdf.getPage(number)
      try {
        const content = await page.getTextContent()
        pages.push(content.items.map(item => 'str' in item ? item.str + (item.hasEOL ? '\n' : '') : '').join(''))
      } finally {
        page.cleanup()
      }
    }
    return pages.join('\n')
  } finally {
    await task.destroy()
  }
}
