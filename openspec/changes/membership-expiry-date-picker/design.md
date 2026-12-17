## Context

见 proposal.md - Why。`CustomerCreateScreen` 通过 `CustomerProfileInputs(values, busy)` 渲染联系与会员信息，`customerInputFields` 中 `membershipExpiresOn` 当前落入通用的 `PandoraTextField` 分支。同一文件中的 `CustomerContactScreen` 已用 `DateWheelDialog` + `DemoDate` 实现“选择有效期”：状态 `date`/`choosingDate`，按钮显示 `date?.toString() ?: "选择有效期"`，弹窗确认后 `date=LocalDate.of(...)`。

后端 `CrmCustomerService` 对 `membershipExpiresOn` 调用 `LocalDate.parse`，测试样例为 `2028-02-29`，格式为 `yyyy-MM-dd` 纯日期，与分配界面 `LocalDate.toString()` 一致。

## Goals / Non-Goals

**Goals:**
- 会员到期日改为按钮 + 日期滚轮选择，写入合法的 `yyyy-MM-dd`。
- 交互与“选择有效期”一致，取消不改变原值。

**Non-Goals:**
- 不修改后端解析、字段格式或数据模型。
- 不改变其他客户输入字段的输入方式。
- 不引入新的日期选择组件。

## Decisions

- **复用 `DateWheelDialog`**：与分配界面使用同一组件和 `DemoDate(initial, ...)` 回调，保证交互一致。初始值优先取已存的 `values["membershipExpiresOn"]` 解析结果，否则取当天 `LocalDate.now()`（设备时区，与分配界面默认一致）。
- **状态内聚在 `CustomerProfileInputs`**：新增 `choosingDate` 局部状态；因该函数无 `timezone` 参数且不涉及时区换算（会员到期日是纯日期，非 instant），不额外引入时区参数。
- **格式写入**：确认后用 `LocalDate.of(chosen.year, chosen.month, chosen.day).toString()` 写入 `values["membershipExpiresOn"]`，对齐后端 `LocalDate.parse` 与 `Contracts` 的 `@Size(max=10)`。
- **按钮文案**：未选择显示“选择会员到期日”，已选择显示当前值，与分配界面“选择有效期”模式一致。

## Risks / Trade-offs

- [已存值格式异常导致解析失败] → `runCatching` 回退到当天日期作为初始值，不崩溃。
- [空值误提交] → `save()` 既有逻辑仅写入非空 value，未选择时不会写入该字段。
