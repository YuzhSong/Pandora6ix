## Why

批量录入需要先手工加行，缺少来源编号时也容易停下来。导入页需要让用户快速找到表格和提交入口。

## What Changes

- 默认提供三行可直接填写的表格。
- 网页录入和 CSV 缺少来源客户编号时自动生成，可保留已有编号。
- 以表头标记、行状态和具体错误提示呈现填写反馈。

## Capabilities

### New Capabilities

无。

### Modified Capabilities

- `crm-customer-directory` 更新批量录入体验和编号规则。

## Impact

Web 批量导入页和预览校验继续使用原有导入接口。
