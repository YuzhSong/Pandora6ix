export function isDocx(data: ArrayBuffer): boolean {
  const bytes = new Uint8Array(data)
  return bytes.length >= 4 && bytes[0] === 0x50 && bytes[1] === 0x4b && bytes[2] === 3 && bytes[3] === 4
}

// The document runs in an opaque-origin iframe; only embedded resources and styles are allowed.
export function wordPreviewHtml(content: string): string {
  return `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src data:; font-src data:; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>body{margin:0;background:#f2f2f2;color:#222;font-family:system-ui,sans-serif} .docx-wrapper{padding:16px!important} .docx-wrapper>section.docx{margin-bottom:16px!important;box-shadow:0 1px 4px #0002} a{pointer-events:none;color:inherit} pre{white-space:pre-wrap;overflow-wrap:anywhere;margin:0;padding:24px;background:white;font:16px/1.8 system-ui,sans-serif}</style>
</head><body>${content}</body></html>`
}

export function wordTextHtml(text: string): string {
  return wordPreviewHtml(`<pre>${text.replace(/[&<>"']/g, char => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char]!)}</pre>`)
}
