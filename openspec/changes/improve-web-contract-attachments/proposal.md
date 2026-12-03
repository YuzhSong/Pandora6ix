## Why

新增合同和上传附件需要分开操作，已存合同也只能下载查看。

## What Changes

- 新增合同可选择 PDF，与合同信息一次保存。
- 合同详情显示已保存附件，并支持逐页预览和下载。
- 上传失败时明确提示，替换失败时保留现有附件。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `phase2-crm` 增加劳动合同附件的保存与预览。

## Impact

涉及 Web 合同页、合同 API 和上传网关配置。
