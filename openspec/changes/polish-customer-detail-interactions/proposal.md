## Why

进入客户详情后选择“时间轴”会在顶部追加一行筛选按钮，使菜单区域变成两行并挤占内容；时间轴“发生时间”直接显示带时区偏移的原始时间戳（如 `+08:00`）；“分配联系人”按钮整行铺满；客户列表的归属范围按钮会换行。这些细节影响客户界面的可读性与一致性。

## What Changes

- 客户详情：选择“时间轴”时不再在顶部追加第二行筛选。时间轴类型筛选（全部、跟进、活动、权益使用、订单）移到客户姓名下方，改为点击展开后再切换的紧凑控件。
- 客户详情：时间轴的“发生时间”按北京时间格式展示，不再显示 `+08:00` 之类的时区后缀。
- 客户详情：“分配联系人”改为右上角紧凑按钮，不再占满整行。
- 客户列表：将“全部客户”“我负责的客户”“下属负责的客户”放到同一行，并使用更小字号。

## Capabilities

### New Capabilities
- `android-customer-interface`: Android 客户列表与客户详情页的展示与交互约束，包括归属范围切换、时间轴筛选与时间展示、分配联系人入口布局。

### Modified Capabilities
（无）

## Impact

- `android/app/src/main/java/com/pandora6ix/app/ui/crm/CustomerProfilesScreen.kt`
- `android/app/src/main/java/com/pandora6ix/app/ui/crm/CustomerDirectoryContent.kt`
- `android/app/src/main/java/com/pandora6ix/app/ui/crm/CrmComponents.kt`（按需为选择控件增加小字号参数）
- 仅影响 Android 展示层，不改变后端接口、数据模型或权限。
