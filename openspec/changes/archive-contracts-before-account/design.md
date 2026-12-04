# Design

## Context

Dynamics 365 Sales 把报价关联到潜在客户。SAP SuccessFactors 在转为内部员工前完成待入职人员签署。两种流程都将业务主体与内部账号分开。 [Dynamics 365 Sales](https://learn.microsoft.com/en-us/dynamics365/sales/create-edit-quote-sales) · [SAP SuccessFactors](https://help.sap.com/docs/successfactors-onboarding/implementing-onboarding/onboarding-process-overview)

## Goals / Non-Goals

支持先归档再关联。提取可复核的字段。电子签名和 OCR 服务不在本次范围内。

## Decisions

- 新建人员时姓名和岗位仅在人员资料维护。合同识别姓名、岗位、性别、证件与电话后自动回填人员表单，创建事务使用相同姓名及岗位保存合同。业务角色决定原有组织与主管规则，合同职责保存在合同快照。后续岗位调整不会改写历史合同。
- “粘贴正文”作为读取失败的补充入口，上传后直接开始识别。当前支持 Word 和文本 PDF，纯图片扫描件的 OCR 是尚未实现的能力。

- Word 使用 Apache POI 按文件签名识别 DOC、DOCX，正文提取接口仅供管理员使用且不持久化临时上传。PDF 继续由浏览器提取。附件按实际类型返回下载，Word 详情展示已提取字段并提供原文件下载。

- 依据最新确认，主要操作入口改为人员卡片。单人和批量创建均以已签合同为前置资料，复用合同提取表单，通过 multipart 在同一事务创建账号与附件。统一合同导航提供跨人员搜索及到期、附件筛选。历史已归档合同仍可由人员入口访问。

- 在现有合同存储签约人姓名，员工账号可空。由管理员明确选择账号，避免同名人员误关联。未关联记录只对管理员可见，按未分配组织展示。
- 复用 PDF.js 在浏览器读文本。对 Word 或扫描件提供粘贴正文入口。提取后自动回填空白字段及上次尚未人工修正的识别值。新增人员弹窗采用桌面双栏、窄屏单栏，统一两部分字段样式。
- 两套数据库迁移均保留现有数据和外键。已有记录的签约人继续回退至账号显示名。

## Risks / Trade-offs

PDF 可能无文本层，模板也可能留空。显示提取状态，支持人工填表及粘贴文本。
