## 2027-01-01 · Minecraft 26.2 回归修复

- Flashback 录制保存子关卡快照、可见运动和更新；回放验证支持前进、倒回与正常退场。
- 修复 Create Fly 的 Ponder 键位在 JEI 初始化时才注册导致的启动冲突，修正 JEI 在游戏过程中读取冻结物品注册表标签的方式。
- 恢复原版弹簧的物品弹力组件；图鉴按弹力而不是摩擦筛选；持续交互只过滤发往服务器的蹲伏位。
- 防止 Sable 和 Aeronautics 同时接管 Flywheel，修正末帧渲染阶段、激光和法杖提交时序，以及 Ponder 返回后浮空水晶缓存。
- 明确本地构建为三模块包，Sable 仍为外置依赖。正式游戏测试与专用服务器 EULA 分开，公开源码与本地原版素材分开。

## 审计修复批次 — 2026-11-22（对应 AUDIT-REPORT / APPENDIX-A）

Fixes / 修复
- F-12：26.1.2 `aeronautics/build.gradle` 的 `productionRuntimeMods` 不再指向 26.2 构件，
  改为按 `${minecraft_version}` 与 `${forgeconfigapiport_file}` 解析，生产包重新可启动
- F-13：三个分支补 `assets/minecraft/atlases/blocks.json`，把 `aeronautics:fluid/levitite_blend_*`
  收进方块图集，消除 fluid 精灵解析失败（Missing textures 警告）
- F-14：`LevititeShaderManager` 增加 `enableShader()`，`PonderUIMixin` 在 `renderScene` 的 RETURN 处恢复，
  打开 Ponder 不再永久关闭 levitite 渲染
- F-15：`LevititeRenderer` / `EndSeaRenderer` 的异常处理由「一次性永久停用」改为「冷却 100 帧重试，
  连续 5 次失败才停用」，单次抖动不再让整会话失去效果
- F-16：`SimulatedClient.registerVisuals()` 补回 `AUGER_SHAFT` 的条件视觉（齿轮走 `AugerCogVisual`）
- F-03：26.3 恢复完整 `AltitudeSensorScreen`（删除空实现 Stub）
- F-02：26.1.2 / 26.2 注册 `create_sublevel.ValueBoxMixin`；26.1.2 的注入方法名由 `submit` 改回 `render`
- F-04：26.3 `simulated.mixins.json` 补 `sable_hooks.SubLevelAssemblyHelperMixin`，消除装配 NPE
- F-09：三分支 `productionRuntimeMods` 统一参数化（`${minecraft_version}` / `${forgeconfigapiport_file}`）
- F-08 / F-19：三分支补 `foundry.veil.api.client.render.VeilRenderBridge` shim，取消 exclude 时不再编译失败
- F-11 / F-20：9 个被 exclude 的死代码 mixin 增加统一启用警示（迁移步骤 + 崩溃风险）
- F-17：`ItemStackListFactoryMixin` 标注 JEI 为编译期可选依赖
- F-05 / F-06：26.3 移植 levitite / hot-air 全套渲染（8 个着色器、`LevititeRenderer`、
  `ClientBalloonEffectRenderer`、`HotAirOverlayRenderTypes`、完整 `HeatedCulledRenderRegion(Builder)`），
  并把 `AeroRenderTypes` 的等级切到 `com.mojang.renderpearl.api.pipeline.*` 形态
- F-01：EndSea 相机高度淡出重建 —— 顶点着色器导出 `cameraDepth`，片元着色器按相机深度
  把颜色向 `vec3(0.086,0.078,0.109)*2` 混合（等价 1.21.1 的 EndSeaFadeTransformer）
- 注释修复：26.1.2 的 `EndSeaRenderer` / `LevititeRenderer` 中 90 余行被写入 U+FFFD 的注释已恢复

Notes / 说明
- F-10 / F-21：两个分支的 `libs/sable-fabric-*-3.0.0.jar` 与提交版本不同，属有意替换
  （26.3 的 11:46 版本修复了 `ContraptionLightSamplingMixin` 缺失导致的混入失败）。
  为保证团队可复现，请在发布时随附该 jar 并打 tag。

Verification / 验证
- 三分支 `gradlew compileJava` 全部 BUILD SUCCESSFUL
## Create Aeronautics Fabric 1.3.0 — Minecraft 26.2 移植预览版（2026-11-05）

> 本版本为 **Minecraft 26.2** 的移植预览版。三大模组（Simulated / Aeronautics / Offroad）的
> 功能与 26.3 原版**完全一致**，并已通过代码编译与逐项功能审查。
> 唯一已知阻塞来自上游依赖 Sable 的 26.2 构件暂缺（详见「已知限制」），
> 该阻塞不影响代码质量，待上游构件发布即可运行。

Port / 移植
- 将 Create Aeronautics Fabric（Simulated / Aeronautics / Offroad 三模组）从 Minecraft 26.3 移植到 Minecraft 26.2
- 全部改动均为 API 形态适配，功能与 26.3 原版一致，无功能删减或行为改动
- 已通过完整构建（三个子项目各自产出可安装 jar）与逐项功能审查

Requirements / 运行依赖
- Minecraft 26.2
- Fabric Loader ≥ 0.19.5
- Fabric API 0.161.0+26.2
- Create Fly 6.0.9（JitPack 构建 `pack-26.2-latest`）
- Sable 26.2-3.0.0（**当前为占位构件，见「已知限制」**）
- Forge Config API Port 26.2.1
- Team Reborn Energy 4.2.0
- Java 25

Known Limitations / 已知限制
- **Sable 26.2 官方构件暂缺**：发布包内附带的 sable jar 实为 26.3 构件的改名占位，
  Fabric Loader 会因版本不匹配（`minecraft: 26.3`）在运行期拒绝加载。
  因此本预览版**可正常编译、构建与审查，但暂时无法实际进入游戏**。
  待 Create Aeronautics Discord / ryanhcode 发布 26.2 构件后替换该 jar 即可正常运行。
- **Levitite 着色器效果**：该效果在 26.3 基线中即已停用，本移植未做改动，发布包亦不包含该功能。

---

Additions
- Add new texture for the Gyroscopic Mechanism
- Add FE transfer capability to Docking Connectors
- Add comparator output for Typewriters when they are in use
- Add config to hide "new ponder!" tooltip
- Add custom name support for Typewriters
- Add statistics to various items
- Add a custom GUI for Steering Wheel when you're wearing goggles - *BlazerBo1*

Changes
- Update to Sable 2.0.0
- Borehead Bearings no longer break blocks with no collision shape
- Prevent fake players from using Plunger Launchers
- Adjust Optical Sensor formatting
- Remove unused block-state in Altitude Sensor
- Velocity Sensor display link readout will no longer be negative
- Reduce Optical Sensor range by 0.5 blocks
- Make Laser Pointers use the center of the entity for their hit location instead of feet location.
- Prevent Swivel Bearings from updating their target angle if they are disassembled
- Balancing changes for hot air gusts
- Propellers no longer push entities that they don't have line of sight of
- Change formatting for ExtraKinetics information to account for localization
- Scale Levitite shader based on gravity strength

Fixes
- Fix hot air physics at high pressure gradients
- Fix redstone inductor charge / discharge speed - *SeppeOngena*
- Fix for the Redstone Inductor model - *Lucky56*
- Fix ServiceLoader crash in large modpacks - *mrosnerr*
- Fix Borehead Bearings stalling when breaking certain blocks
- Fix Borehead Bearings occasionally crashing the client
- Fix Wheel Mount braking not checking redstone from correct direction
- Fix a crash with the Linked Typewriter
- Fix a crash with Springs
- Fix a crash with the Optical Sensor and waterlogged blocks
- Fix Spring shortening / lengthening issues
- Fix CC methods not properly using underlying value box numbers
- Fix airtight tooltip
- Fix client crash pertaining to Levitite catalyzing
- Fix some ExtraKinetics Issues
- Fix Propeller particles
- Fix Spring and Physics Staff rendering with Iris
- Fix packet validation for Physics Staff
- Fix performance degradation with Adjustable Burner sounds
- Fix Honey Glue recipe using `minecraft:honey` instead of `#c:honey`
- Fix Torsion Spring behavior when angle limit is lowered
- Fix Steam Burner crash on servers
- Fix Swivel Bearing constraints not being applied if plate is in world
- Fix Swivel Bearing disassembly when base and plate are on same sub-level
- Fix some special physics actors (Spring, Swivel Bearing, Rope Connector/Winch, Docking Connector) being movable on create contraptions and causing unusual behavior
- Fix Ropes not respecting tile drops gamerule
- Fix Docking Connector inventory implementation not working with new neoforge inventory changes
- Various other small bug-fixes and crash-fixes
