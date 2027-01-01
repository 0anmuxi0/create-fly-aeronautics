# 本地回归

使用 JDK 25。以下命令针对 Minecraft 26.2，Windows 下将 `./gradlew` 替换成 `.\gradlew.bat`。在完整的、已获授权的本地资源树执行运行时验证；公开源码快照不附带原版资源，GitHub CI 只验证源码和测试类编译。

| 场景 | 命令 | 应核对的证据 |
| --- | --- | --- |
| 构建与用例编译 | `./gradlew build :aeronautics:gametestClasses` | 三模块产物和外置依赖检查 |
| 无头 GameTest | `./gradlew :aeronautics:runGameTest -PvanillaClientGameTest=true` | `aeronautics/build/reports/gametest/results.xml` 每个用例、日志和回环配置 |
| 基础客户端 | `./gradlew :aeronautics:runClientGameTest -PvanillaClientGameTest=true` | 客户端完成标记；走带传动、碰撞和方块实体渲染 |
| 渲染组合 | `./gradlew :aeronautics:runClientGameTest` | Sodium、Iris、EntityCulling 确认已加载，客户端用例完成 |
| 额外集成 | `./gradlew :aeronautics:runClientGameTest -PintegrationClientGameTest=true` | JEI、CC: Tweaked、Nature’s Compass、Explorer’s Compass 确认已加载；没有额外的功能用例时只能标记为共存启动通过 |
| 可选照明 | `./gradlew :aeronautics:runClientGameTest -PintegrationClientGameTest=true -PscalableLuxClientGameTest=true` | 测试专用的 ScalableLux `0.3.0-alpha.0.3+26.2` 与渲染组合同时加载；不向游戏发布包增加依赖 |
| Flashback | `./gradlew :aeronautics:runClientGameTest -PflashbackTestJar=/absolute/path/to/flashback-fabric.jar` | 创建回放、验证子关卡状态及时间跳转、正常退出 |
| 打包客户端 | `./gradlew :aeronautics:runProductionClientSmoke` | 日志含 `AERONAUTICS_PRODUCTION_CLIENT_SMOKE_OK`，无新增未解释的错误 |

Fabric 无头 GameTest 不开放专用服监听。专用服务器冒烟和客户端的专用服场景需先阅读 [Minecraft EULA](https://aka.ms/MinecraftEULA)，仅当操作者同意时分别用 `:aeronautics:runProductionServerSmoke -PacceptMinecraftEula=true` 和 `:aeronautics:runClientGameTest -PacceptMinecraftEula=true`，测试服只绑定 `127.0.0.1`。

不同矩阵运行复用客户端测试目录。每轮结束后保存实际日志，检查测试汇总、模组清单及新的异常，不要将旧日志当作本轮证据。有限的矩阵不能证明与所有第三方模组兼容。

外部仓库不可达时，可把经检查的 Fabric JAR 放入独立目录，再传入 `-PclientGameTestLocalMods=/absolute/path/to/mods` 代替在线解析。使用渲染组合时目录应包含 Sodium、Iris 与 EntityCulling，确保日志列出的模组和记录的组合一致。

ScalableLux `0.2.1+fabric.2b08348` 虽支持 Minecraft 26.2，但会在 Sable 子关卡把普通光照引擎强制转换为线程化引擎；不要将它与上面已验证的 `0.3.0-alpha.0.3+26.2` 视为等价。
