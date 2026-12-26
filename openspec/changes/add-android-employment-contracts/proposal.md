## Why

Android 用户需要在手机上查看本人和逐级下属的劳动合同及 PDF 附件。

## What Changes

- 在 Android「我的」页的「审批中心」下方加入「劳动合同」入口。
- 按部门和团队逐层展示可查阅的员工，点击姓名查看合同名称、日期、状态和附件。
- 提供 PDF 预览和下载，后端按当前逐级汇报关系校验读取权限，并对组长和部门长应用当前组织范围。

## Capabilities

### New Capabilities

- `android-employment-contracts` 提供 Android 劳动合同目录、详情和附件读取。

### Modified Capabilities

## Impact

涉及 Android 个人页、合同浏览和 PDF 操作，以及后端合同只读接口和 API 文档。复用现有合同数据和附件存储。
