# 微语内置 Skills

本目录存放微语（Bytedesk）内置的 AI Skills 资源，面向**微语客服人员及负责配置/支持的团队**。每个子目录一个 Skill，入口为 `SKILL.md`，通过 YAML frontmatter 的 `name` 和 `description` 描述触发场景，正文给出微语语境下的处理流程、输出格式和操作边界。

## 定位与边界

- 这些 Skills 是**任务指引**，告诉模型在特定客服场景下如何组织信息、如何输出；它们不是工具，也不会自动执行任何操作。
- Skills 不会自动读取微语数据库、工单、会话或知识库。所有需要实时数据的判断，必须由用户提供上下文或由当前会话明确授权的工具提供。
- Skills 不会自动发送消息、创建/转派工单、保存快捷回复或发布知识文章。所有写操作由客服或管理员在工作台手动完成。
- Skills 中涉及的功能名称、字段和可选值以微语当前实现为准；涉及开源版/企业版差异的能力会注明「需确认版别」。

## 目录

| 目录 | Skill | 用途 |
| --- | --- | --- |
| `ticket-triage/` | `ticket-triage` | 客服问题分诊：提炼问题、判断内外部工单类型与六级优先级、建议下一步与建单参考 |
| `customer-research/` | `customer-research` | 产品与问题信息核查：基于已有资料给出结论、依据层级、版别提示与未知项 |
| `draft-response/` | `draft-response` | 客服回复草拟：面向访客/客户/内部同事的会话、留言、工单、评价回复草稿 |
| `customer-escalation/` | `customer-escalation` | 问题升级与交接摘要：整理成内部工单评论或内部工单可用的升级摘要 |
| `kb-article/` | `kb-article` | 知识库内容草拟：帮助中心文章、大模型知识库 Q&A、FAQ、内部知识库草稿 |
| `thread-summary/` | `thread-summary` | 会话小结：会话状态、主线、已解决/未解决、承诺项与接手建议 |
| `next-step/` | `next-step` | 下一步建议：判断继续回复/查知识库/转接/邀请/建单/接管/结束等 |
| `quick-reply/` | `quick-reply` | 快捷回复编写：标题、内容、快捷键、分类与适用场景草稿 |
| `ticket-internal-note/` | `ticket-internal-note` | 工单内部评论：过程记录、转派/退回/接手说明、待办提醒 |

## Skills 之间的协作

一个客服问题通常会依次用到多个 Skill：

```text
问题进来 → ticket-triage（分诊）
         ├─ 需要确认答案 → customer-research → draft-response（回复）
         ├─ 需要跟进     → ticket-triage 建单 → ticket-internal-note（过程记录）
         ├─ 需要升级     → customer-escalation → ticket-internal-note（转派说明）
         └─ 反复出现     → kb-article（沉淀）→ quick-reply（常用答复）
会话中途 → next-step（判断走向）
会话结束 → thread-summary（小结）
```

每个 Skill 的「不适用场景」一节列出了应改用哪个 Skill。

## 微语术语约定

Skills 正文统一使用以下微语术语，与工作台和工单表单一致：

| 术语 | 含义 |
| --- | --- |
| 访客 | 通过网站/APP/微信等渠道发起咨询的终端用户 |
| 客户 | 外部工单的提交方，可能是访客或业务系统对接的用户 |
| 客服 / 客服人员 | 企业内部接待访客的成员 |
| 工作组 | 客服团队，配置机器人、转人工和路由规则 |
| 机器人 / 智能体 | 工作组或客服配置的 AI 接待，可转人工 |
| 会话 | 访客与客服/机器人之间的对话，含工作组会话、一对一会话、机器人会话、工单会话等 |
| 内部工单 / 外部工单 | 面向企业成员 / 面向访客客户的工单 |
| 优先级 | 工单紧急程度：最低、低、中、高、紧急、严重 |
| 帮助中心 / 大模型知识库 / FAQ / 内部知识库 | 微语不同类型的知识库，各有不同格式要求 |
| 快捷回复 | 客服输入时可快速调出的常用答复 |

## 加载方式

本目录随 `starter` 模块打包到 classpath，由以下机制发现：

- 平台同步：`SkillRestService` 扫描 `classpath*:skills/*/SKILL.md`，解析 `name` 和 `description` 同步到技能列表。**`name` 和 `description` 必须非空**，否则该 Skill 不会入库。
- Skills 试跑：`SkillTestService` 通过 `agent.skills.dirs`（默认 `classpath:/skills`）加载本目录，在调试接口中试跑。各环境的开关见 `starter/src/main/resources/properties/<profile>/ai-skills.properties`。

目录名即 Skill 的稳定标识（用于生成平台 UID），新增或重命名目录需同步更新本文件。

## 新增 Skill 的要求

1. 目录名使用小写短横线，与 frontmatter `name` 一致
2. frontmatter 只保留 `name`、`description`（可加 `argument-hint`）；`description` 用中文写清触发场景
3. 正文必须包含：适用场景、不适用场景、微语术语对照（如涉及）、工作流程、输出格式、边界、示例
4. 示例中的功能名、字段、可选值必须有微语实现依据；不确定的用「待核实」
5. 涉及写操作的能力只写「建议」或「草稿」，不声称已执行
6. 涉及版别差异的能力注明「需确认版别」

## 关联文档

- 产品文档：`docs/docs/provider/skills.md`
- 改造规划：`docs/plans/2026-12-22-weiyu-product-skills-plan.md`
- 运行时接入规划：`docs/plans/2026-12-22-weiyu-skills-runtime-capability-plan.md`
