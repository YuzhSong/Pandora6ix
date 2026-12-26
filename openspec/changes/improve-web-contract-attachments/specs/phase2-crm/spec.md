## ADDED Requirements

### Requirement: Save and preview employment contract PDFs in Web

Web SHALL 允许管理员在新增合同时选择 PDF，并一次保存合同与附件。合同详情 SHALL 显示已保存的附件，允许授权用户连续滚动预览和下载。生产构建 SHALL 以可由浏览器加载为 JavaScript 的资源发布 PDF 预览 worker。

#### Scenario: 新增时上传合同附件
- **WHEN** 管理员填写合同并选择有效 PDF 后保存
- **THEN** 合同和附件一起保存，详情显示附件名称和预览入口

#### Scenario: 新增或替换的 PDF 未通过校验
- **WHEN** PDF 无效或无法存储
- **THEN** 新增合同及其附件不提交，已有合同保留原附件，页面显示失败原因

#### Scenario: 在不同窗口宽度查看合同预览
- **WHEN** 管理员打开合同详情
- **THEN** 宽屏并列显示合同信息与预览，窄屏使用接近窗口全宽的上下布局，关闭和编辑入口持续可见

#### Scenario: 在合同详情内直接编辑
- **WHEN** 管理员点击标题左侧区域的编辑入口
- **THEN** 合同信息在详情内直接变为表单，管理员可保存或取消，PDF 保持在同一详情页

#### Scenario: 单独滚动合同附件
- **WHEN** 管理员在合同附件区滚动 PDF
- **THEN** 只滚动附件区，宽屏布局中的合同信息仍停留在原位

#### Scenario: 在不同窗口宽度新增劳动合同
- **WHEN** 管理员打开新增劳动合同弹窗
- **THEN** 宽屏表单双列排列且日期按钮之间留有间距，窄屏表单改为单列，两个日期按钮均可独立操作
