## Why

已归档的 Word 合同只能下载，详情右侧无法阅读正文；合同列表的岗位、部门和日期列过窄，文字频繁折行。

## What Changes

- 增加 DOCX 格式预览和旧 DOC 正文预览，沿用附件鉴权及原文件下载。
- 预览失败提供下载提示，替换附件后重新加载预览。
- 加宽合同列表字段，优先单行展示，窄窗口允许横向滚动。

## Capabilities

### New Capabilities
- `contract-document-preview`: Word 附件在线阅读及合同列表单行浏览。

### Modified Capabilities

无。

## Impact

Web 合同组件、样式、测试及 DOCX 渲染依赖；复用现有附件下载和 Word 正文识别接口，无数据库或后端接口变更。
