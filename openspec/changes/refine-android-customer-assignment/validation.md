# 验证记录

执行命令（Windows PowerShell，android 目录）：

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:compileAvatarQaAndroidTestKotlin "-Pkotlin.compiler.execution.strategy=daemon" "-Pkotlin.daemon.jvmargs=-Xmx8192m" --console=plain "-Dorg.gradle.jvmargs=-Xmx2048m -Dfile.encoding=GBK"
```

- 负责人修正阶段构建成功（52 秒）：Debug APK 成功生成，设备测试 Kotlin 代码编译通过。
- 全部 208 项单元测试通过，0 失败、0 错误、0 跳过。其中新增 8 项回归覆盖负责人优先、禁止取消、其他接收人增删、已有负责人自动带入、刷新保持既有负责人、不预填旧服务说明，以及新打开表单清理草稿客户和自动接收人。既有组织树测试继续通过。
- Compose 设备测试断言覆盖内嵌搜索尺寸和键盘搜索、无负责人提示、空服务说明、部门和团队展开单选，以及已有负责人不在候选列表时仍锁定展示并允许添加其他接收人。本次仅编译，遵循用户“暂不进行手机测试”的要求，没有安装、运行设备测试或取得视觉截图。
- `openspec validate refine-android-customer-assignment --strict` 和 `git diff --check` 通过。
- 构建使用临时命令行内存及编码参数，未修改 Gradle 持久配置。Web、后端和业务接口未修改。

APK：`android/app/build/outputs/apk/debug/app-debug.apk`。

“我的”页面客户档案入口随后改为与劳动合同相同的默认 `PandoraPanel`、圆形图标底、正文标题、行间距和右侧箭头，删除副标题。入口组件及原导航回调保留，主页面代码不变。

该入口样式调整的 `git diff --check` 和 OpenSpec 严格校验通过。重新构建多次停留在 Kotlin 编译阶段；诊断曾观察到 Kotlin daemon 8 GiB 堆接近满占用、线程停留在 FIR 数据流分析。构建最终手动取消并停止已识别的本次 Kotlin 编译器进程，因此不能将上面的成功构建及单元测试结果视为本次入口样式调整的编译验证，现有 APK 也不是最终入口样式的产物。未修改持久构建配置，未进行手机测试。
