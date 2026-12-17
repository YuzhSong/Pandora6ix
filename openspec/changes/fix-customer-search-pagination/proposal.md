## Why
客户检索输入过程中搜索框会消失，客户列表缺少总页数。非会员仍显示会员编号，不符合已确认的简化规则。

## What Changes
- 非会员隐藏并清空会员编号和到期日；前后端一致处理。
- 修复客户检索输入期间焦点及弹层稳定性，保留 @ 检索入口。
- 客户列表每页最多 10 条，底部显示当前页/总页数，保留上一页和下一页。
- 现有客户列表响应补充受同样权限、搜索和筛选限制的 totalCount。

## Capabilities
### New Capabilities
- `customer-directory-navigation`: 稳定检索、十条分页及准确总页数。
### Modified Capabilities
无；会员变更延续未归档 simplify-customer-membership 的规则。

## Impact
Android、Web 客户表单和目录、后端客户保存与列表查询、OpenAPI、回归测试。不新增接口或数据库表。
