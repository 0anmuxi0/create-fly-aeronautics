# 贡献与合并规则

本仓库是 [Simulated Project](https://github.com/Creators-of-Aeronautics/Simulated-Project) 的非官方 Fabric 移植。分支和合并规则参考 [Sable Fly](https://github.com/0anmuxi0/sable-fly)。保留原版的许可与署名；提交不得包含上游保留版权的资源、依赖 JAR、本地存档、回放、账号数据或完整本机日志。

## 分支与合并

- `main` 汇总稳定源码和维护规则，`mc26.x` 分支按 Minecraft 版本独立验证。对尚未发布的分支，不视为支持承诺。
- 从目标分支建立 `fix/*` 或 `feat/*`，向同一目标分支开 PR；跨版本修补需分别验证，不能仅凭编译通过合并。
- 维护分支禁止直接修改、强推和删除；需要一位评审通过、解决讨论且 `Gradle verification` 通过后才能合并。新的提交会使旧批准失效。
- 使用 Squash merge 并自动清理 PR 分支。CI 只验证公开源码，不能替代完整本地回归。

## 本地回归

PR 应说明原版对照、复现步骤、修复方法及验证过的 Minecraft、Create Fly、Sable、Fabric API、Flashback 和其他模组版本。分别列出没跑、跳过和失败的项目；不要用 Gradle 的退出码代替游戏测试报告。

- 服务端和客户端本地流程见 [回归说明](docs/LOCAL-REGRESSION.md)。改动联网、渲染、回放或方块实体同步时，需要测试相关的真实游戏路径。
- 对可选依赖至少验证未安装与已安装两种配置。若修复依赖于外部模组，附上精确版本、哈希和复现证据。
- 只允许从拥有授权的本地副本提供测试资源。GitHub 源码快照和自动构建工件不分发原版美术或音频。
