## ADDED Requirements

### Requirement: Jsoup bump preserves existing parse contracts

将 jsoup 升级到 1.23.1 MUST NOT 破坏既有 ArticleBlock 解析、相关阅读链接、译文 HTML 对齐与去标签纯文本契约。本 change 无新 UI，仍 MUST 使既有 jsoup 相关单元测试通过，且 manual-qa 须包含资讯正文块手测。MUST NOT 以「surface=no-ui」为由跳过这些回归。

#### Scenario: Existing jsoup unit tests stay green

- **WHEN** 批次 B 将 jsoup 钉为 1.23.1 且执行既有 `ArticleContentParser` / `HtmlLinkParser` / `TranslatedHtmlParagraphRealign` / `TranslationPostProcessor` 以及 `IthomeTableRegressionTest` / `IthomeTableHeaderHeuristicTest` / `IthomeTableParseReproTest`
- **THEN** 上述测试 MUST 通过
- **AND** MUST NOT 删除或空断言这些测试以使批次变绿

#### Scenario: Display copy still goes through gateway

- **WHEN** jsoup 解析结果用于 Feed 或正文展示文案
- **THEN** 格式化 MUST 仍经 `DisplayCopyGateway`
- **AND** Screen / business / unified MUST NOT 因此次升级改为直调 `DisplayCopyFormatter`
