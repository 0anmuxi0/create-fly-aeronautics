# 本地构建依赖

源码镜像不提交本目录中的 JAR。新检出可在仓库根目录运行 `python3 tools/fetch_dev_dependencies.py`，该命令按 SHA-256 验证下载，不覆盖已有文件。

| 文件 | 用途 |
| --- | --- |
| `create-fly-26.2-6.0.9-2.jar` | Create Fly Fabric 26.2 |
| `ForgeConfigAPIPort-v26.2.1-mc26.2.x-Fabric.jar` | Fabric 适配版；相同发布号的其他加载器构件不可替换 |
| `sable-fabric-26.2-3.0.0.jar` | Sable Fabric 26.2 独立运行时；不嵌入本项目的整合 JAR |

发布下载来源见 [Sable Fly 的固定依赖发行](https://github.com/0anmuxi0/sable-fly/releases/tag/dev-deps-26x)。本地若使用另一份同名 Sable JAR，必须记录它的具体 SHA-256；版本字符串相同不代表实现或回归结果相同。

游戏测试需要具备合法授权的本地资源完整副本；源码镜像 CI 的编译通过不代表此处任一模组组合已经通过实机测试。
