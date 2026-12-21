## Why
合同详情操作未对齐，合同导入缺少结构化月薪和可靠的证件字段识别。切换管理页面时，顶部公共布局会位移。

## What Changes
- 对齐合同详情信息与操作。
- 在人员合同导入中识别可确认的月薪金额并单独保存。
- 校验电话及证件号的数字边界，对可疑识别结果提示核对。
- 稳定不同管理页共享的顶栏布局。

## Capabilities
### New Capabilities
- `web-contract-intake-polish` 规范合同详情、人员合同导入和顶栏布局。

### Modified Capabilities

## Impact
影响 Web 合同、人员导入和顶栏，复用已有合同月薪列。
