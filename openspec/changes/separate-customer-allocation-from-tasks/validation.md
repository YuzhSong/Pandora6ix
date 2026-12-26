# 验证与交付记录（2026-12-12）

## 实现

- Android 公司页“客户”入口位于通讯录之前，与通讯录使用相同的透明文字按钮、主题色、字号和图标大小；顶部操作保持单行，通过缩减留白适配普通手机，极窄屏或大字号时可横向滚动。删除我的客户档案入口及任务表单客户分配与固定接收人逻辑，旧草稿客户字段继续被清理。
- 创始人从详情进入独立分配页，按部门、团队单选联系人、选择有效期、勾选字段；详情支持重新分配及撤销。日期按公司时区选择日的结束时刻换算为 UTC。
- 创始人列表右上角加号打开新增表单，输入基本信息、来源、联系资料、会员信息及可重复添加的商城订单信息。后端限制普通员工和系统管理员新增/导入客户，只有创始人可执行。
- 联系人期限由后端持久化。列表、详情、跟进、活动、权益、时间线等共用授权边界校验有效期；历史任务中的客户链接也受期限约束。Android 列表及详情在期限到达时清空旧内容，并在前台恢复和周期刷新时重新校验。
- Web 分配页同步到期时间，新客户入口受创始人能力控制。OpenAPI 增加期限和 Word 预览，旧任务客户分配标记废弃，服务端拒绝其非空值且无任务/客户修改副作用。
- Word 预览通过已鉴权接口从原始 DOC/DOCX 生成无脚本 HTML；支持 DOCX 段落、粗体/斜体、表格及嵌入的 PNG/JPEG/GIF，DOC 提取段落。下载保留原 Word 字节、扩展名及 MIME。历史 PDF 保留原格式预览和下载，不伪装成 Word；未承诺与桌面 Word 完全一致的分页和复杂排版。

## 验证结果

- Android：`:app:assembleDebug :app:testDebugUnitTest :app:compileAvatarQaAndroidTestKotlin` 成功；最终构建耗时 6 分 26 秒。210 项单元测试，0 失败、0 错误、0 跳过。
- 顶部入口样式按后续反馈改为透明单行后，单独执行 `:app:assembleDebug` 成功（17 秒），更新 APK；OpenSpec 严格校验和 diff 空白校验通过，未进行手机视觉验收。
- 后续入口修正：删除合同姓名下副标题和客户列表/详情刷新按钮；创始人的客户卡片增加“分配客户”按钮，直接进入独立分配表单。`:app:assembleDebug :app:compileAvatarQaAndroidTestKotlin` 成功（13 秒），新增创始人列表分配操作与员工无入口的 UI 测试代码编译通过，但未在设备上执行。
- 构建时临时使用 Kotlin daemon 8 GiB、Gradle 2 GiB 和 GBK 编码参数，未修改持久 `gradle.properties`。
- 后端：`mvnw.cmd -q test`，219 项测试，0 失败、0 错误、1 项依赖外部样例 Word 文件的测试按条件跳过。覆盖到期及间接下属撤权、重新分配、缺失/过去有效期、创始人创建权限、旧任务命令无副作用、旧分配迁移、Word 内容转义/表格和预览接口鉴权。
- 后端：测试通过后执行 `mvnw.cmd -q -DskipTests package` 成功，生成最终 JAR。
- Web：`npm run build` 成功；`node --experimental-strip-types --test tests/*.test.ts`，202 项测试全部通过。当前 Node 22.17.1 低于仓库 README 要求的 22.18+，所以仅在命令行开启类型剥离，不修改项目运行环境或依赖。
- `python backend/scripts/generate-openapi.py --check`、`openspec validate separate-customer-allocation-from-tasks --strict`、`git diff --check` 通过。
- 遵循用户此前暂不进行手机测试的要求，未安装到手机，未执行设备 UI 测试，也未获得各主题的新截图。设备测试代码编译通过不能替代真机视觉验收。

## 上线兼容

1. 后端与 Android/Web 应配套更新。新分配必须使用独立 owner 接口且提供未来的 `ownerExpiresAt`；旧任务创建命令的 `customerAssignment` 非空会被拒绝。
2. 新迁移 `db/app/V30__expiring_customer_contacts.sql` 会在后端升级时立即撤销旧无期限分配及其字段授权，保留客户资料并递增版本。这项处理已由用户明确确认。需要创始人重新分配联系人和有效期；本次未运行线上迁移。
3. 到期通过统一读取/授权入口的条件清理和即时期限检查实现，不需要额外定时服务。没有访问时可能暂未物理清除到期列，但任何读取都不能凭过期归属获得资料。
4. 未 commit、push 或部署。
5. 默认 APK 访问云端 `https://www.rainycode.cn/api/v1`。Word 预览使用新增后端接口，联系人期限也依赖新版后端契约；只安装 APK 不能完成这两项功能的线上联调。预览接口已在本地鉴权测试通过，尚未完成线上手机端验证。

产物：`android/app/build/outputs/apk/debug/app-debug.apk`、`backend/target/backend-0.0.1-SNAPSHOT.jar`、`web/dist/`。

## PR #90 合入 dev 的冲突验证

- 将目标分支 `dev`（`c89d722`）合入 `Android-swj`（原 `91d9177`），保留目标分支的 @ 客户检索、时间轴原记录查看、合同检索与状态筛选，同时保留本变更的独立分配、有效期、新增入口和手动刷新删除。
- 手工整合 `CustomerDirectoryContent.kt`、`CustomerProfilesScreen.kt`、`CrmThemeDeviceTest.kt`；统一重试回调签名，修正移除“我的”入口后的测试计数。联系人到期或读取失败时同时清除原记录弹窗。
- `:app:assembleDebug :app:testDebugUnitTest :app:compileAvatarQaAndroidTestKotlin` 成功（38 秒）；211 项单元测试全部通过。
- 本变更与 `improve-android-customer-contract-workflows` 的 OpenSpec 严格校验均通过。没有执行手机测试。
- 本地合并结果暂存供提交，未自动 commit、push 或合并 GitHub PR。
