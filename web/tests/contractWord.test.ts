import assert from 'node:assert/strict'
import test from 'node:test'
import { isDocx, wordPreviewHtml, wordTextHtml } from '../src/components/crm/contractWord.ts'

test('recognizes DOCX bytes even when the original filename uses .doc', () => {
  assert.equal(isDocx(Uint8Array.from([0x50, 0x4b, 3, 4, 0]).buffer), true)
  assert.equal(isDocx(Uint8Array.from([0xd0, 0xcf, 0x11, 0xe0]).buffer), false)
  assert.equal(isDocx(new ArrayBuffer(0)), false)
})

test('legacy Word text remains literal and preserves paragraphs', () => {
  const html = wordTextHtml('第一条\n<script>alert("x")</script> & <img src=x>')
  assert.ok(html.includes('第一条\n&lt;script&gt;alert(&quot;x&quot;)&lt;/script&gt; &amp; &lt;img src=x&gt;'))
  assert.ok(!html.includes('<script>'))
})

test('preview policy allows embedded document resources but blocks external access and scripts', () => {
  const html = wordPreviewHtml('<p>劳务合同</p>')
  assert.ok(html.includes("default-src 'none'"))
  assert.ok(html.includes('img-src data:; font-src data:;'))
  assert.ok(html.includes("base-uri 'none'; form-action 'none'"))
  assert.ok(!html.includes("script-src 'unsafe-inline'"))
  assert.ok(html.includes('<p>劳务合同</p>'))
})
