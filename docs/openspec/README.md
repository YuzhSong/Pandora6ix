# 使用 OpenSpec 协作

[主规格](../../openspec/specs/) · [活动变更](../../openspec/changes/) · [归档](../../openspec/changes/archive/) · [变更与实现对照](changes.md) · [提交约定](../../AGENTS.md)

主规格记录已归档的要求。活动变更可能尚在设计，也可能已经合并、等待设备或业务验证。阅读代码时同时查对应的规格、增量和 PR。`openspec validate` 检查文档结构，不能替代编译、权限回归或业务确认。

## 从需求到归档

以下命令在仓库根目录执行，使用 OpenSpec CLI 1.4.1。首次使用可通过 `npm install -g @fission-ai/openspec@1.4.1` 安装。示例名称需替换为实际工作项。

```powershell
git fetch origin dev
git switch -c docs/example-guide origin/dev
openspec list
openspec list --specs
$change = 'example-guide'
openspec new change $change
openspec status --change $change --json
openspec instructions proposal --change $change --json
```

1. 先查重。明确甲方已确认的规则、未决事项、涉及客户端及数据影响。按 CLI 输出目录撰写 proposal。依次对已就绪的 `design`、`specs`、`tasks` 调用 `openspec instructions <artifact> --change $change --json`。修改现有要求时提供完整要求及场景，保留仍然适用的旧场景。
2. 按确认范围实施，每个任务完成后写明验证环境、命令和结果。API 变化核对 Controller、DTO、权限、实际客户端与文档。迁移要验证旧库升级和空库初始化。未执行的设备或外部服务验证保持开放。
3. 运行相关[模块检查](../testing/README.md)、`openspec validate $change --strict` 与 `git diff --cached --check`。按路径暂存，使用 `type(scope): summary`。PR 目标为 `dev`，附真实工作项、变更名、影响和验证边界。非作者审阅，稳定集成另向 `main` 提交。
4. 合并后在新的集成基线上复核最终代码、回退提交和测试。确认没有未完成任务或被后续设计替代的冲突，检查每个 delta 对现有主规格的影响。使用 `openspec archive $change`，审阅同步结果和新规格 Purpose，再运行 `openspec validate --all --strict`。只有确实无需同步规格的纯工具、基础设施或文档变更才考虑 `--skip-specs`。

## 当前规格与实现的差异

| 能力 | 使用时注意 |
|---|---|
| [派发授权](../../openspec/specs/backend-task-workflow/spec.md) | 全企业候选与自派已有实现，PR #60 的授权增量已同步。旧 [身份能力说明](../../openspec/specs/backend-identity-directory/spec.md) 的员工派发位仍写成 false。[IdentityService](../../backend/src/main/java/com/pandora6ix/backend/service/IdentityService.java) 实际对业务角色返回 true，审批能力仍按管理职级 |
| [完成与验收](../../openspec/specs/task-workflow-completion/spec.md) | 旧逐人验收条款与 V17 共享完成及最新审核人规则有差异。对照[共享状态变更](../../openspec/changes/unify-task-completion-state/tasks.md)和[任务流程](../requirements/README.md#52-任务审批与时间视图)，保留双账号联调项 |
| [日志](../../openspec/specs/backend-journals-dashboard/spec.md) | 当前创建日期限制与发布后 24 小时编辑窗口独立。早期按工作日、创建日判断的提案不能叠加。留言权限另见[日志留言](../../openspec/specs/journal-manager-comments/spec.md) |
| 客户范围 | [个人客户规格](../../openspec/changes/archive/2026-12-26-restrict-crm-to-personal-customers/specs/personal-customer-only/spec.md)取代早期双类型方案。当前变更覆盖默认库和隔离库，组织类型保持不变 |
| 订单与授权 | [订单可见性](../../openspec/changes/archive/2026-12-26-align-customer-order-access/specs/customer-order-visibility/spec.md)统一两类订单，停用员工活动授权，并规定目录返回状态。 |
| 客户查重 | [联系方式唯一性](../../openspec/changes/archive/2026-12-26-enforce-customer-contact-uniqueness/specs/customer-contact-uniqueness/spec.md)允许同名，手机号与非空邮箱独立校验，禁止确认绕过。 |
| 客户分配 | V29 保留历史引用，当前任务创建拒绝 `customerAssignment`，V33 多人授权已合并。[多人清单](../../openspec/changes/crm-customer-multi-contact-and-ui/tasks.md)仍未勾选，订单与独立跟进方案仍有业务问题 |
| Web CRM | [当前导航](../../web/src/data/crmNavigation.ts)只有客户列表、订单记录。[旧时间轴要求](../../openspec/changes/simplify-web-crm-timeline/tasks.md)包含历史计划调整入口，相关组件尚存但不在当前导航调用链 |
| 合同 | [合同识别](../../openspec/specs/web-contract-intake-polish/spec.md)适用电子文本。仅人员联合建档可新增，独立创建被拒。先建合同后绑员工和任意换绑的旧要求不适用 |
| 旧文档布局 | [十月规格](../../openspec/specs/latest-documentation-layout/spec.md)对应当时的五份主文档。旧版要求由原路径链接至 Git 历史。现行文档规则见[文档变更](../../openspec/changes/archive/2026-12-26-publish-developer-documentation/proposal.md) |

[对照表](changes.md)逐项链接 `ea35e92` 基线的 118 个原有活动变更。19 个归档，44 个留有未勾任务，55 个虽已勾完但需复核后续规则或验证。12 月 26 日复核合入的 #108–#111：新增 5 项归档并同步主规格，剩余 100 个活动变更（45 个含未勾任务、55 个虽已勾完但仍需复核）；全库累计 92 个归档目录。详见[结题复核](changes.md#12-月-26-日结题复核)。
