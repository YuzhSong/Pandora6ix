## 1. 表单输入改造

- [ ] 1.1 将 `CustomerProfileInputs` 中 `membershipExpiresOn` 由文本框改为“选择会员到期日”按钮，并接入 `DateWheelDialog`（初始取已选日期或当天，确认写 `yyyy-MM-dd`，取消不变）— 验证：代码审查确认按钮文案与回调格式，符合规格场景
- [ ] 1.2 保持其他输入字段与保存流程不变，未选择时该字段不写入 `details` — 验证：代码审查确认 `save()` 的空值过滤逻辑未改动

## 2. 校验

- [ ] 2.1 运行 `openspec validate membership-expiry-date-picker --strict` 并确认通过
- [ ] 2.2 运行 Android 编译检查（`:app:compileDebugKotlin`，JDK 21）并如实记录结果
