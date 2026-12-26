## Context
当前 dev 的正常模式有客户字段授权、商城订单、活动和权益/服务状态。旧 CRM_V0.1 的 dev2 已废弃，不作为接口实现依据。Web 管理入口仅管理员，员工使用移动端，不新增员工 Web 入口。现有任务有直属上级审批，不能把一次客户下次联系自动变成已批准任务。
## Goals / Non-Goals
Goals: 形成客户建档、授权、跟进、活动、服务记录与历史查看闭环；保持业务与系统审计分离。
Non-Goals: 不复制悟空源码，不实现销售全套、短信、AI、余额扣减、退款和续期规则，不改变一期任务审批。
## Decisions
- 右侧客户工作区保留列表及筛选，打开客户加入可切换标签；详情含时间轴、资料、订单、跟进、活动、权益。桌面双列概况、窄屏单列，统一 40px 操作、字段栅格和底部操作区。
- V27 追加跟进和权益逐次服务表，复用当前 crm_customer_activity 与 crm_customer_entitlement。活动追加执行人与录入人；旧数据为空时显示历史未记录。跟进实际发生时间、方式、内容、反馈、结果、下次联系、可选活动关联；执行人来自会话，管理员仅安排及查看，禁止代录；员工使用正常模式移动端提交。
- 客户锁串行化分配及记录写入；当前负责人加 records:followups / records:activities / records:entitlements 明确授权后才可读写对应集合。旧分配无新增默认权限。时间轴每类来源单独鉴权，订单按已有逐字段授权裁剪，下单时间未授权时不进入时间轴；拒绝通过关联 ID 越权。
- 跟进与逐次服务采用客户端 UUID 幂等号，重试同一内容返回原记录，变更内容冲突。权益使用仅登记服务事实及结果，不计算剩余次数。跨客户权益/活动引用拒绝。状态更新继续版本保护。
- 2026-12-07 用户再次明确 Web 仅管理员。移除误加的员工 Web 页面和认证分支；旧 service=customers URL 恢复管理员入口。非 ADMIN 角色不允许登录 Web，员工集合授权仍保留在后端，不改变移动端接口规则。
- 时间轴服务端合并业务记录并稳定分页，业务时间和录入时间分别返回；未知订单时间留在订单页，不伪造日期。下一次联系单独展示，不混入已发生历史；后续联系记录可填补跟进，暂不创建任务或日历模块。
## Risks / Trade-offs
- 历史数据缺执行人 → 显示未记录，保留原文。
- 业务自由文本可能包含敏感内容 → 整个记录集合授权需明确，界面说明授权包含记录正文。
- 关联客户被撤销 → 每次读取/写入重新授权，客户端清除旧结果，禁止缓存串客户。
## Migration Plan
追加迁移，不修改既有迁移；前后端配套启动。本地文件库验证迁移；生产备份不在本轮执行。
## Open Questions
权益次数、余额、续期与撤销规则待甲方确认；本轮只登记事实。多员工同时服务、自动任务联动单独确认。

日期时间输入统一复用 DateRangePicker 日历和 Select 时分控件，公共样式从系统日志页移至共用样式文件；保留表单值及必填、日期范围约束。客户表头统一中线，空活动集合显示说明。

客户建档改用现有 previewCustomerImport 客户档案模板；订单导入移至明确客户的订单消费区，人工确认商城分组与客户映射，复用带版本校验的客户编辑接口，只追加订单并完整保留原档案字段，不按姓名或收货手机号自动创建/绑定客户。

客户批量导入采用统一可编辑表格：初始三空行，支持添加和删除，CSV 读取为同一草稿。沿用 generatedSourceId、100 行上限、整批校验及结果不确定保护。文件替换或重开批次前确认舍弃已有内容。分类使用 Select，日期使用 DateField。

统一单个新增、批量表格与 CSV 的 11 个客户字段及校验。新增客户删除旧商城订单、物流及统计表单，不删除已有历史商城资料。详情默认客户资料并完整显示联系方式、来源标识和会员状态；时间轴仅汇总独立业务事实。

工作区后续界面修正：桌面采用客户概况、紧凑服务提示、左侧分组导航和右侧内容区；常用管理操作直接可达。客户资料分成基础联系方式、会员资格及历史商城摘要。窄屏使用单个内容分区选择器替代六个横向标签。保持当前授权、记录与返回列表语义。

后续按参考布局将客户模块置于全局左侧导航及右侧工作区：客户列表、按客户查看时间轴/跟进/活动/权益、批量导入。客户详情保留侧栏。跨客户业务页面使用管理员专用分页聚合接口，客户上下文作为显式筛选；单客户详情复用受保护记录接口。采用现有配色，不扩展企微、公海或外勤模块。批量导入移除教学段落，保留错误状态及紧凑操作区。


## 管理与执行修正设计（2026-12-07）

管理员工作台负责客户建档维护、服务安排、资料授权、跨客户进度查看；员工在正常模式移动端执行并反馈。用户已确认管理员只安排和查看，员工提交结果；不允许管理员代录，界面与后端同时限制。

模块页改为跨客户记录表，详情侧栏只围绕一个客户。模块级当前客户状态显式保留，支持“全部客户”范围；禁止落回第一条客户。资料编辑复用客户档案校验与版本控制，保留商城历史；重复会员编号/电话仅作为核对提示，不自动合并。

全局查询复用当前业务表；商城 JSON 的日期及显示字段构建可重建的订单索引，原 JSON 仍为来源，不改旧业务内容。索引按客户版本刷新，管理端分页查询无需逐客户读取。联系人和权限字段不加入普通员工全局查询。

联系安排使用独立轻量记录，不自动创建任务或跳过审批，不发送通知。既有 next_contact_at 可幂等映射到安排，后续空日期不清除安排。权益定义的可用状态与单次服务完成状态分开；次数、余额、撤销和续期仍不自动处理。


范围纠正（2026-12-07）：用户明确安卓不属于本次分工。本轮仅修改 Web、后端和接口对接文档，不改 Android；移动端 UI 和联调由安卓负责人完成。后端测试可验证员工接口权限，不作为移动端界面验收。


最新确认：保留单客户完整详情。外部模块承担跨客户总览与筛选，内部详情集中查看当前客户资料与业务历史；两者共用后端数据，保留管理/执行权限分工。

### Requirement: Coherent management workflow
Management SHALL distinguish customer access grants from contact arrangements. Contact presets SHALL include followup permission and remain individually editable. External arrangements SHALL support customer selection and creation. Record details SHALL identify the selected record. Module filters SHALL persist, and viewing a customer SHALL NOT silently change record scope. Membership qualification, configured entitlements and individual use results SHALL be distinguished without automatic balance rules.
#### Scenario: Arrange contact after granting access
- **WHEN** a manager saves an employee's customer authorization and chooses to continue
- **THEN** the same customer's contact arrangement opens with current permissions reloaded
#### Scenario: Browse and return to records
- **WHEN** a manager views a record/customer and returns or switches modules
- **THEN** the original scope, filters and pagination remain, with explicit controls for changing customer scope

### Requirement: Flat aggregate customer modules
External customer record modules SHALL show aggregate records without receiving the last viewed customer's identity as a filter. Customer details SHALL remain independent. The left module navigation SHALL be retained and the right title, controls and table SHALL share a flat content area without a whole-page nested card. Table borders SHALL remain.
#### Scenario: View a customer and switch to timeline
- **WHEN** an administrator views a customer's details and opens the external timeline
- **THEN** aggregate records are shown without that customer's ID filter

### Requirement: Customer horizontal timeline workspace
The customer module SHALL use a continuous white left navigation and a softly separated right workspace with white data surfaces, rather than transparent content over the page gradient or nested whole-page cards. The external timeline SHALL show customers as rows, a month/day horizontal axis, business event markers and a today line. Pagination SHALL apply to customers, preserving customers with no events. Events SHALL use occurrence time, retain record detail links, and honor enterprise and manager permissions. No sales, ownership or employee Web features SHALL be added.
#### Scenario: View a month across customers
- **WHEN** a manager selects a month and record type
- **THEN** each paged customer has its own row and matching dated events are placed on that month's horizontal axis without conflating recorder and service employee

新增与编辑客户沿用档案导入的11个字段，按基本信息及会员资料分组，两列标签与控件对齐，底部操作固定；不迁入截图中默认负责人、团队共享、地图、AI等功能。详情维持抽屉及分区导航，概况与操作紧凑呈现；跟进总览显示下次联系和处理结果。

## 分业务总览展示

外部订单保留适合对账查找的表格，列为客户、订单号、商品、下单时间和详情；不展示无执行人/状态的空列，不杜撰金额。跟进改成按记录时间排列的阅读式列表，内容、结果、下次联系和执行员工直接可见。活动改成日期、活动名称、客户及员工、记录说明的双列卡片。权益改成名称、客户、启停状态及配置说明的双列卡片，通过查看使用记录读取真实逐次记录，不推算余额/次数。各模块保留现有服务器筛选、游标分页及记录详情，卡片不将本页统计当作全量统计。加载、错误、空记录继续明确展示。仅展示层改变，不扩展业务模型。

跟进、活动、权益记录的查看详情使用独立右侧模态抽屉，不再在列表上方插入字段块；打开关闭不改变列表滚动、筛选与分页，Escape和关闭按钮均可返回。跟进按沟通内容/客户反馈/处理结果及时间与人员组织；活动按活动说明/时间与人员组织；权益按权益内容/可用状态及逐次记录组织。读取失败不得显示使用记录，提供重试；可跳转对应客户完整资料。继续按客户、类型、记录ID读取原接口。

## 本地评审修正（2026-12-08）
客户全宽工作区顶部品牌/主导航取消1440px居中约束，使用统一页边距。移除重复的分配范围按钮，仅保留表头筛选。联系安排的日期时间字段占整行，窄窗口时日期与时分纵排，避免侵入员工栏。会员状态仅提供有效/已过期/已暂停，空值用请选择提示且不擅自推断；建档及导入一致。服务员工选项复用当前管理员目录，显示姓名、部门/团队及账号，选择仍按员工ID，不改变权限。客户详情的订单、跟进、活动、权益卡片用surface背景与浅色工作区区分，兼容深色主题。

时间轴和订单总览中的订单详情复用记录抽屉，分订单、支付、收货物流展示接口已返回字段，不在时间轴上方展开；记录权限及返回位置保持原规则。

员工选择统一扩展至Web所有入口，使用共享目录上下文和格式函数：部门/团队前缀、姓名、登录账号；公司直属标明公司直属。覆盖服务授权、执行员工筛选、合同人员、接任负责人及通用负责人选择，不改变可选人员权限过滤。缺失组织/账号明确提示未记录，不伪造信息。

员工选择增加按最长选项自适应宽度，弹出层按文本测量并限制在视口内；触发框优先展开，表单员工字段占整行，窄屏受限时允许文字完整换行。时间轴SERVICE权益使用记录统一抽屉，明确与ENTITLEMENT权益配置区分，不将使用记录ID误当权益ID查询。

## 订单消费按客户时间轴展示

订单消费默认以客户为行、月份日期为横轴，仅展示ORDER事件，复用现有按客户分页的月度接口。每个节点直接展示商品及订单编号，同日多笔纵向堆叠，第二固定列展示当月订单笔数。提供切换订单列表以保留订单号/内容查找及无下单时间的历史订单入口。时间轴按客户名搜索，列表仍按原客户/内容搜索，明确占位文案。月份导航、类型隔离、独立详情抽屉及返回位置沿用。

跟进总览默认每客户一条时间轴，仅FOLLOWUP事件；每节点显示跟进内容、实际执行员工、业务发生时刻，不能把当前服务员工当作历史执行人。沿用月份导航、按客户分页、执行员工过滤及抽屉详情，保留阅读列表切换。

## 活动服务与会员权益信息层次

活动总览采用按业务发生日期分组的活动清单，以活动名称为第一层、参与客户和实际执行员工为第二层、服务说明为第三层；同名活动不推断为同一活动，不以标题合并客户参与事实。权益总览按客户ID分组，各客户面板列出权益名称、启停状态和说明，突出查看使用记录。会员状态与权益可用状态仍区分，不显示未知额度/余额。分组只组织当前服务端分页结果，保留搜索、日期/员工/状态筛选、分页和记录抽屉，不能将本页分组理解为完整参与人数或全部权益数。窄屏操作换行、长文完整断行；加载/空/错误沿用。

## 视口固定工作区

客户模块八个页面使用同一视口高度布局，头部按实际内容占高、其余区域用flex/grid分配，不硬编码电脑分辨率或头部高度。左侧导航独立固定在工作区内，导航过长只滚动导航本身。右侧标题、筛选、分页或导入操作固定，只有表格/时间轴/记录面板内容区滚动。表格表头固定于滚动区顶部，时间轴去掉65dvh限制并填充剩余空间。批量导入只滚动录入表格，确认导入操作可见；隐藏模块不参与布局。小高度窗口提供面板整体内部滚动兜底，不能将内容裁剪至无法操作。不改服务器分页语义，仍每次加载部分客户并通过分页获取余下数据。

联系安排采用三栏任务看板：已逾期、待联系、已结束；按实际状态及dueAt对当前分页结果分类，不将本页数量当全量统计。卡片突出联系时间、客户、执行员工及内容，结束卡片区分完成/取消。每栏独立滚动，窄窗口可横向浏览看板，新增/筛选/分页保持可见。PLAN详情统一抽屉，保留完成跟进入口和客户完整资料入口，不改变安排创建/取消和员工执行权限。

客户模块现有搜索入口统一内置放大镜输入框，移除独立搜索按钮，输入300ms后提交、回车立即提交、输入框内清除；中文输入法组合期间不查询。保留原查询范围和分页复位，客户选择弹窗同样适配，批量导入无原搜索不新增。
### 评审修正：权益卡片与客户批量表单
权益网格行按内容高度计算，禁止为了适配固定工作区压缩卡片并裁切正文；数据区独立滚动。客户批量导入复用员工批量表单的视觉组织：白色主体、标题及关闭入口、独立文件工具栏、内容高度表格（设最大高度）、表格下方添加行、固定底部操作区。保留客户字段、校验和导入接口，不复用员工字段或账号创建行为。
### 七页顶部密度
客户、时间轴、联系安排、订单、跟进、活动和权益统一收紧标题与筛选上下间距：标题到筛选10px、筛选到数据12px，工作区顶部14px。保留当前字号和40px控件高度，避免以缩小文字牺牲可读性；批量导入保留独立表单布局。
