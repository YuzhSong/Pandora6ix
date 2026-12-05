## Context

合同附件通过鉴权 API 下载，现有组件仅支持 PDF 预览。Word 正文识别接口已支持 DOC 和 DOCX。

## Goals / Non-Goals

Goals: 在详情阅读 Word，保留下载、错误提示和附件更新；列表字段单行展示。
Non-Goals: 在线编辑、电子签名或变更存储格式。

## Decisions

- DOCX 使用懒加载 docx-preview，读取鉴权下载的二进制并按实际文件签名识别 ZIP 格式，兼容扩展名为 DOC 的 DOCX。
- 渲染结果放入禁用脚本、导航及外部资源的沙箱 iframe，内嵌图片使用 data URI，关闭 HTML altChunks，防止合同样式影响应用。
- 旧 OLE DOC 复用现有 Word 提取接口，明确展示正文模式；不引入服务端 Office 转换或外部预览服务。
- 预览组件以合同 ID、版本为 key，附件替换和切换时中止旧请求并丢弃旧渲染。
- 合同表格设定合理列宽和 nowrap，容器提供可聚焦横向滚动。

## Risks / Trade-offs

- Word 与浏览器排版存在差异 → 提供原文件下载；旧 DOC 标明正文预览。
- 损坏、加密或渲染失败 → 展示可读错误提示，不阻断下载和维护。
- 窄屏表格宽度超出视口 → 限定合同表格滚动容器，保持页面宽度。
