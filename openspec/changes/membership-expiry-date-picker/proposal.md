## Why

新增客户界面的“会员到期日”目前是自由文本框，容易出现非法或格式错误的日期；分配联系人界面已有成熟的日期滚轮选择器（“选择有效期”）。复用同一选择器可保证输入格式合法（后端按 `yyyy-MM-dd` 解析）并统一交互体验。

## What Changes

- 新增客户表单的“会员到期日”由自由文本框改为“选择会员到期日”按钮。
- 点击按钮弹出与分配联系人“选择有效期”相同的日期滚轮选择器；确认后按 `yyyy-MM-dd` 写入表单值，取消则不改变。
- 未选择时按钮显示“选择会员到期日”，已选择时显示所选日期；保存时该字段随 `details` 一并提交。

## Capabilities

### New Capabilities
- `android-customer-form`: Android 新增客户表单中会员到期日的输入方式、格式约束与选择交互。

### Modified Capabilities
（无）

## Impact

- `android/app/src/main/java/com/pandora6ix/app/ui/crm/CustomerManagementForms.kt`
- 复用 `com.pandora6ix.app.ui.calendar.DateWheelDialog` 与 `com.pandora6ix.app.mock.DemoDate`，不新增依赖。
- 仅改变前端输入方式与表单值格式，后端接口与数据模型不变。
