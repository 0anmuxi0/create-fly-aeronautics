# Create Fly: Aeronautics Fly · 航空学飞跃

[Simulated Project](https://github.com/Creators-of-Aeronautics/Simulated-Project) 的非官方 Minecraft Fabric 移植。使用热气球、螺旋桨和浮空水晶打造物理飞艇，或使用 Offroad 搭建地面载具。

## 模块与版本

| 模块 | Mod ID | 用途 |
| --- | --- | --- |
| Aeronautics | `aeronautics` | 气囊、螺旋桨、浮空水晶与飞行部件 |
| Simulated | `simulated` | 载具装配、机械交互与物理系统 |
| Offroad | `offroad` | 轮组及地面载具部件 |

当前分支以 Minecraft **26.2** 为目标，使用 **JDK 25**、**Fabric Loader 0.19.5** 和 **Fabric API 0.161.0+26.2**。测试依赖包括 Create Fly **6.0.9-2**、Sable **3.0.0** 的 26.2 Fabric 构件、ForgeConfigAPIPort **26.2.1** Fabric 版及 Team Reborn Energy **5.0.0**。Sable 是外置依赖，不随整合包提供。

## 安装和资源包

公开安装包不带任何客户端素材。未启用资源包时，方块和物品可能显示紫黑缺失纹理或缺失模型，声音、翻译和 Ponder 画面也可能缺失。模组不会联网下载资源、弹出提示或要求重启。

将安装包和 Fabric API、Create Fly、Sable Fly、ForgeConfigAPIPort 放进 `mods`；安装包已内嵌去掉图标的 Team Reborn Energy 代码。如果已有合法取得且兼容 Minecraft 26.2 的资源包，把它放到游戏的 `resourcepacks` 目录，再在 **选项 → 资源包** 手动启用。项目不提供或转发原版资源包。

## 构建与回归

```bash
# 在公开源码快照中准备经哈希校验的 Fabric 构建依赖
python3 tools/fetch_dev_dependencies.py
./gradlew verifyAssetlessJar :aeronautics:gametestClasses
```

Windows 可使用 `.\gradlew.bat`。可分发的无素材安装包位于 `build/distributions/assetless/`，包含 Aeronautics、Simulated 和 Offroad 以及它们的游戏数据。`build4In1Jar` 的本地产物可能包含原版保留版权的资源，仅用于本地开发，不可用于公开发布。

渲染、游戏内功能和 Flashback 验证见 [本地回归说明](docs/LOCAL-REGRESSION.md)；分支规则见 [贡献指南](CONTRIBUTING.md)。

## 许可与致谢

- 源码按 [MIT 许可证](LICENSE.md) 提供，保留 The Simulated Team / The Creators of Aeronautics 的版权声明。
- 原版保留版权的美术、音效和音乐不随公开源码快照分发。
- 感谢 [Simulated Project](https://github.com/Creators-of-Aeronautics/Simulated-Project)、[Create Fly](https://github.com/ZurrTum/Create-Fly) 与 [Sable Fly](https://github.com/0anmuxi0/sable-fly) 的开发者和贡献者。
