package dev.eriksonn.aeronautics.content.blocks.levitite;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.eriksonn.aeronautics.index.AeroBlocks;
import dev.eriksonn.aeronautics.index.AeroTags;
import dev.eriksonn.aeronautics.index.client.AeroRenderTypes;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.render.SubLevelRenderData;
import dev.simulated_team.simulated.client.render.OptionalShaderPipeline;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * levitite（浮空石）渲染 —— 26.2 方案 A：CPU 预细分 + 顶点着色器位移。
 *
 * <p>1.21.1 的实现是一条自定义区块渲染层（{@code AeroRenderTypes.levitite()}）+
 * tessellation 着色器（tesc/tesh 每面 4×4 细分、按速度/噪声位移）。26.2 没有
 * tessellation 阶段，{@code ChunkSectionLayer} 也变成闭枚举，所以：</p>
 * <ul>
 *   <li>细分搬到 CPU：每个可见面按 1×1 / 2×2 / 4×4 生成子四边形（按距离 LOD）；</li>
 *   <li>位移留在顶点着色器（{@code shaders/core/levitite.vsh}，噪声 + {@code Globals.GameTime}）；</li>
 *   <li>几何用 {@code submitCustomGeometry} 在 {@code LevelRenderEvents.COLLECT_SUBMITS}
 *       阶段提交，基底层 + 两个幽灵层（正/反向色相）各一次。</li>
 * </ul>
 *
 * <p><b>已知近似</b>：</p>
 * <ul>
 *   <li>没有速度/角速度/重力项（那需要自定义 UBO + 1 个 mixin = 方案 B1），幽灵层用常量
 *       幅度常亮，观感是“持续缓慢流动”而不是“跟随速度形变”；</li>
 *   <li>没有和主场景深度的 soft intersection（原版采样 {@code minecraft:main:depth}）；</li>
 *   <li>原生方块模型仍然照常渲染（26.2 无法按方块替换区块层），本渲染是叠在它上面的
 *       流动壳层，而不是替换它。</li>
 * </ul>
 */
public final class LevititeRenderer {
    /** 基底层的渲染半径（格）。 */
    private static final double BASE_RADIUS = 96.0;
    /** 幽灵层的渲染半径（格，比基底层小以省顶点）。 */
    private static final double GHOST_RADIUS = 64.0;
    /** 每帧最多提交多少个方块（按距离取最近的）。 */
    private static final int MAX_BLOCKS = 640;
    /** 每 tick 扫描几个区块（主世界，环形轮询）。 */
    private static final int CHUNKS_PER_TICK = 3;
    /** 主世界扫描半径（区块，最多 8）。 */
    private static final int MAX_CHUNK_RADIUS = 8;

    /** 距离 LOD：<=24 格 4×4，<=56 格 2×2，更远 1×1（与原 tcsh 的 level 4 对齐的只有近处）。 */
    private static final double LOD_NEAR = 24.0;
    private static final double LOD_MID = 56.0;

    /** 主世界区块缓存：chunkPos -> 该区块内所有 levitite 方块（绝对坐标）。 */
    private static final Map<Long, List<BlockPos>> MAIN_CACHE = new HashMap<>();
    /** 子世界缓存：sub-level -> (chunkPos -> levitite 方块，plot 坐标)。 */
    private static final Map<ClientSubLevel, Map<Long, List<BlockPos>>> SUB_CACHE = new HashMap<>();

    private static final List<Long> SWEEP_QUEUE = new ArrayList<>();
    private static ClientLevel cachedLevel;
    private static int sweepCursor;
    private static int lastCenterChunkX = Integer.MIN_VALUE;
    private static int lastCenterChunkZ = Integer.MIN_VALUE;
    private static int lastChunkRadius = -1;

    private static boolean listenerRegistered;
    private static boolean disabled;
    private static int tickCounter;

    private static final Matrix4f TRANSFORM = new Matrix4f();
    private static final Vector3f TEMP_POS = new Vector3f();

    private LevititeRenderer() {
    }

    /** 客户端 tick：注册渲染回调 + 刷新方块缓存（{@link LevititeShaderManager#tick()} 调用）。 */
    public static void tick() {
        ensureListener();

        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        final LocalPlayer player = minecraft.player;
        if (cachedLevel != level) {
            cachedLevel = level;
            MAIN_CACHE.clear();
            SUB_CACHE.clear();
            SWEEP_QUEUE.clear();
            lastChunkRadius = -1;
            tickCounter = 0;
        }
        if (level == null || player == null || !LevititeShaderManager.isEnabled()) {
            return;
        }

        tickCounter++;
        sweepMainWorld(minecraft, level, player.chunkPosition());
        // 子世界的 plot 很小但 chunk 数不定，按 10 tick 一轮刷新（船上的 levitite 不会每 tick 变）
        if (tickCounter % 10 == 0) {
            sweepSubLevels(level, player.position());
        }
    }

    private static void ensureListener() {
        if (listenerRegistered) {
            return;
        }
        listenerRegistered = true;
        LevelRenderEvents.COLLECT_SUBMITS.register(LevititeRenderer::collect);
    }

    /** 连续失败多少次后才彻底停用（避免单次异常就让整会话失去 levitite）。 */
    private static final int FAILURE_LIMIT = 5;
    /** 失败后的冷却帧数：先跳过若干帧再重试，避免每帧刷屏刷日志。 */
    private static final int RETRY_COOLDOWN_FRAMES = 100;

    private static int consecutiveFailures;
    private static int cooldownFrames;

    private static void collect(final LevelRenderContext context) {
        if (disabled) {
            return;
        }
        if (cooldownFrames > 0) {
            cooldownFrames--;
            return;
        }
        try {
            updateAnimationPhase();
            submit(context);
            consecutiveFailures = 0;
        } catch (final RuntimeException e) {
            consecutiveFailures++;
            cooldownFrames = RETRY_COOLDOWN_FRAMES;
            if (consecutiveFailures >= FAILURE_LIMIT) {
                disabled = true;
                dev.eriksonn.aeronautics.Aeronautics.LOGGER.error(
                        "levitite rendering failed {} times in a row; disabling it for this session",
                        consecutiveFailures, e);
            } else {
                dev.eriksonn.aeronautics.Aeronautics.LOGGER.warn(
                        "levitite rendering failed (attempt {} of {}); retrying after {} frames",
                        consecutiveFailures, FAILURE_LIMIT, RETRY_COOLDOWN_FRAMES, e);
            }
        }
    }

    private static void submit(final LevelRenderContext context) {
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        if (level == null || cachedLevel != level || !LevititeShaderManager.isEnabled()) {
            return;
        }

        final Vec3 cameraPos = minecraft.gameRenderer.mainCamera().position();
        final List<RenderBlock> blocks = gatherBlocks(level, cameraPos);
        if (blocks.isEmpty()) {
            return;
        }

        final PoseStack poseStack = new PoseStack();

        // 基底层（两个材质各一次提交）
        submitLayer(context, poseStack, blocks, cameraPos, 0, LevelLayer.BASE);
        submitLayer(context, poseStack, blocks, cameraPos, 1, LevelLayer.BASE);
        // 幽灵层：正/反两个色相方向
        submitLayer(context, poseStack, blocks, cameraPos, 0, LevelLayer.GHOST_FORWARD);
        submitLayer(context, poseStack, blocks, cameraPos, 1, LevelLayer.GHOST_FORWARD);
        submitLayer(context, poseStack, blocks, cameraPos, 0, LevelLayer.GHOST_BACK);
        submitLayer(context, poseStack, blocks, cameraPos, 1, LevelLayer.GHOST_BACK);
    }

    private static void submitLayer(final LevelRenderContext context, final PoseStack poseStack,
                                    final List<RenderBlock> blocks, final Vec3 cameraPos,
                                    final int material, final LevelLayer layer) {
        final RenderType renderType = switch (layer) {
            case BASE -> AeroRenderTypes.levititeBase(material == 1);
            case GHOST_FORWARD -> AeroRenderTypes.levititeGhostForward(material == 1);
            case GHOST_BACK -> AeroRenderTypes.levititeGhostBack(material == 1);
        };
        final boolean ghost = layer != LevelLayer.BASE;
        final double radius = ghost ? GHOST_RADIUS : BASE_RADIUS;

        boolean any = false;
        for (final RenderBlock block : blocks) {
            if (block.pearlescent() != (material == 1)) {
                continue;
            }
            if (block.distanceSq() > radius * radius) {
                continue;
            }
            any = true;
            break;
        }
        if (!any || !OptionalShaderPipeline.isReady(renderType.pipeline())) {
            return;
        }

        context.submitNodeCollector().submitCustomGeometry(poseStack, renderType, (pose, builder) -> {
            for (final RenderBlock block : blocks) {
                if (block.pearlescent() != (material == 1) || block.distanceSq() > radius * radius) {
                    continue;
                }
                final double distance = Math.sqrt(block.distanceSq());
                final int subdivision = ghost
                        ? subdivisionFor(distance * 1.6) // 幽灵层更省顶点
                        : subdivisionFor(distance);
                emitBlock(builder, block, cameraPos, subdivision);
            }
        });
    }

    private static int subdivisionFor(final double distance) {
        if (distance <= LOD_NEAR) {
            return 4;
        }
        if (distance <= LOD_MID) {
            return 2;
        }
        return 1;
    }

    // ------------------------------------------------------------------
    // 方块收集
    // ------------------------------------------------------------------

    private record RenderBlock(BlockPos pos, ClientSubLevel subLevel, double distanceSq,
                               boolean pearlescent) {
    }

    private static List<RenderBlock> gatherBlocks(final ClientLevel level, final Vec3 cameraPos) {
        final List<RenderBlock> blocks = new ArrayList<>();

        // 主世界
        for (final List<BlockPos> positions : MAIN_CACHE.values()) {
            for (final BlockPos pos : positions) {
                final double dx = pos.getX() + 0.5 - cameraPos.x;
                final double dy = pos.getY() + 0.5 - cameraPos.y;
                final double dz = pos.getZ() + 0.5 - cameraPos.z;
                final double distanceSq = dx * dx + dy * dy + dz * dz;
                if (distanceSq > BASE_RADIUS * BASE_RADIUS) {
                    continue;
                }
                addIfLevitite(blocks, level, pos, null, distanceSq);
            }
        }

        // 子世界（物理结构上的 levitite）：坐标仍是 plot 坐标，渲染时用 renderData 的变换
        for (final Map.Entry<ClientSubLevel, Map<Long, List<BlockPos>>> entry : SUB_CACHE.entrySet()) {
            final ClientSubLevel subLevel = entry.getKey();
            final SubLevelRenderData renderData = subLevel.getRenderData();
            if (subLevel.isRemoved() || renderData == null) {
                continue;
            }
            final Vector3dc anchor = subLevel.renderPose().position();
            final double dx = anchor.x() - cameraPos.x;
            final double dy = anchor.y() - cameraPos.y;
            final double dz = anchor.z() - cameraPos.z;
            final double shipDistanceSq = dx * dx + dy * dy + dz * dz;
            if (shipDistanceSq > (BASE_RADIUS + 64.0) * (BASE_RADIUS + 64.0)) {
                continue;
            }
            final ClientLevel plotLevel = subLevel.getLevel();
            for (final List<BlockPos> positions : entry.getValue().values()) {
                for (final BlockPos pos : positions) {
                    addIfLevitite(blocks, plotLevel, pos, subLevel, shipDistanceSq);
                }
            }
        }

        if (blocks.size() > MAX_BLOCKS) {
            blocks.sort((a, b) -> Double.compare(a.distanceSq(), b.distanceSq()));
            return blocks.subList(0, MAX_BLOCKS);
        }
        return blocks;
    }

    private static void addIfLevitite(final List<RenderBlock> blocks, final ClientLevel level,
                                      final BlockPos pos, final ClientSubLevel subLevel, final double distanceSq) {
        // A broken block must stop rendering even before the incremental scan revisits its chunk.
        final BlockState state = level.getBlockState(pos);
        if (isLevitite(state)) {
            blocks.add(new RenderBlock(pos, subLevel, distanceSq, state.is(AeroBlocks.PEARLESCENT_LEVITITE.get())));
        }
    }

    private static boolean isLevitite(final BlockState state) {
        return state.is(AeroTags.BlockTags.LEVITITE);
    }

    private static void sweepMainWorld(final Minecraft minecraft, final ClientLevel level, final ChunkPos center) {
        final int radius = Math.min(minecraft.options.renderDistance().get(), MAX_CHUNK_RADIUS);
        if (center.x() != lastCenterChunkX || center.z() != lastCenterChunkZ || radius != lastChunkRadius) {
            lastCenterChunkX = center.x();
            lastCenterChunkZ = center.z();
            lastChunkRadius = radius;
            SWEEP_QUEUE.clear();
            sweepCursor = 0;
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    SWEEP_QUEUE.add(ChunkPos.pack(center.x() + dx, center.z() + dz));
                }
            }
            MAIN_CACHE.keySet().removeIf(key ->
                    Math.abs(ChunkPos.getX(key) - center.x()) > radius
                            || Math.abs(ChunkPos.getZ(key) - center.z()) > radius);
        }

        for (int i = 0; i < CHUNKS_PER_TICK && !SWEEP_QUEUE.isEmpty(); i++) {
            final long key = SWEEP_QUEUE.get(sweepCursor);
            sweepCursor = (sweepCursor + 1) % SWEEP_QUEUE.size();
            scanChunk(level, key, MAIN_CACHE);
        }
    }

    private static void sweepSubLevels(final ClientLevel level, final Vec3 cameraPos) {
        final BoundingBox3d bounds = new BoundingBox3d(
                cameraPos.x - 160.0, cameraPos.y - 160.0, cameraPos.z - 160.0,
                cameraPos.x + 160.0, cameraPos.y + 160.0, cameraPos.z + 160.0);

        final ObjectArrayList<ClientSubLevel> nearby = new ObjectArrayList<>();
        for (final SubLevel subLevel : Sable.HELPER.getAllIntersecting(level, bounds)) {
            nearby.add((ClientSubLevel) subLevel);
        }

        SUB_CACHE.keySet().removeIf(subLevel -> subLevel.isRemoved() || !nearby.contains(subLevel));

        for (final ClientSubLevel subLevel : nearby) {
            final ClientLevel plotLevel = subLevel.getLevel();
            if (plotLevel == null) {
                continue;
            }
            final Map<Long, List<BlockPos>> cache =
                    SUB_CACHE.computeIfAbsent(subLevel, ignored -> new HashMap<>());

            final ChunkPos min = subLevel.getPlot().getChunkMin();
            final ChunkPos max = subLevel.getPlot().getChunkMax();
            for (int cx = min.x(); cx <= max.x(); cx++) {
                for (int cz = min.z(); cz <= max.z(); cz++) {
                    scanChunk(plotLevel, ChunkPos.pack(cx, cz), cache);
                }
            }
        }
    }

    private static void scanChunk(final ClientLevel level, final long packedChunk,
                                  final Map<Long, List<BlockPos>> cache) {
        final ChunkAccess chunk = level.getChunkSource()
                .getChunk(ChunkPos.getX(packedChunk), ChunkPos.getZ(packedChunk), ChunkStatus.FULL, false);
        if (chunk == null) {
            cache.remove(packedChunk);
            return;
        }

        final List<BlockPos> found = new ArrayList<>();
        final LevelChunkSection[] sections = chunk.getSections();
        final int baseX = chunk.getPos().getMinBlockX();
        final int baseZ = chunk.getPos().getMinBlockZ();

        for (int index = 0; index < sections.length; index++) {
            final LevelChunkSection section = sections[index];
            if (section == null || section.hasOnlyAir() || !section.maybeHas(LevititeRenderer::isLevitite)) {
                continue;
            }
            final int baseY = chunk.getSectionYFromSectionIndex(index) << 4;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (isLevitite(section.getBlockState(x, y, z))) {
                            found.add(new BlockPos(baseX + x, baseY + y, baseZ + z));
                        }
                    }
                }
            }
        }
        cache.put(packedChunk, found);
    }

    // ------------------------------------------------------------------
    // 几何生成（每面 1×1 / 2×2 / 4×4 细分的四边形）
    // ------------------------------------------------------------------

    private enum LevelLayer {
        BASE,
        GHOST_FORWARD,
        GHOST_BACK
    }

    /**
     * 六个面的四个角（方块局部 0..1 坐标）。
     * 顺序与 1.21.1 tesh 的 {@code mix(mix(v0,v3,v), mix(v1,v2,v), u)} 双线性插值一致。
     */
    private static final float[][][] FACE_CORNERS = new float[6][4][3];

    static {
        // Direction 顺序：DOWN, UP, NORTH, SOUTH, WEST, EAST
        setFace(0, new float[][]{{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}});   // DOWN
        setFace(1, new float[][]{{0, 1, 1}, {1, 1, 1}, {1, 1, 0}, {0, 1, 0}});   // UP
        setFace(2, new float[][]{{0, 0, 0}, {1, 0, 0}, {1, 1, 0}, {0, 1, 0}});   // NORTH
        setFace(3, new float[][]{{1, 0, 1}, {0, 0, 1}, {0, 1, 1}, {1, 1, 1}});   // SOUTH
        setFace(4, new float[][]{{0, 0, 1}, {0, 0, 0}, {0, 1, 0}, {0, 1, 1}});   // WEST
        setFace(5, new float[][]{{1, 0, 0}, {1, 0, 1}, {1, 1, 1}, {1, 1, 0}});   // EAST
    }

    private static void setFace(final int index, final float[][] corners) {
        FACE_CORNERS[index] = corners;
    }

    private static void emitBlock(final VertexConsumer builder, final RenderBlock block,
                                  final Vec3 cameraPos, final int subdivision) {
        final ClientSubLevel subLevel = block.subLevel();
        final BlockPos pos = block.pos();

        Matrix4f transform = null;
        double originX;
        double originY;
        double originZ;
        int light;

        if (subLevel == null) {
            final ClientLevel level = Minecraft.getInstance().level;
            if (level == null) {
                return;
            }
            originX = pos.getX() - cameraPos.x;
            originY = pos.getY() - cameraPos.y;
            originZ = pos.getZ() - cameraPos.z;
            light = LightCoordsUtil.getLightCoords(level, pos);
        } else {
            final ClientLevel plotLevel = subLevel.getLevel();
            if (plotLevel == null) {
                return;
            }
            final SubLevelRenderData renderData = subLevel.getRenderData();
            if (renderData == null) {
                return;
            }
            transform = TRANSFORM.set(renderData.getTransformation(
                    cameraPos.x, cameraPos.y, cameraPos.z));
            final Vector3d chunkOffset = renderData.getChunkOffset();
            originX = pos.getX() + chunkOffset.x;
            originY = pos.getY() + chunkOffset.y;
            originZ = pos.getZ() + chunkOffset.z;
            light = LightCoordsUtil.getLightCoords(plotLevel, pos);
        }

        final int lightU = light & 0xFFFF;
        final int lightV = (light >> 16) & 0xFFFF;

        for (final Direction direction : Direction.values()) {
            if (isFaceHidden(subLevel, pos, direction)) {
                continue;
            }
            final float[][] corners = FACE_CORNERS[direction.ordinal()];
            emitFace(builder, transform, originX, originY, originZ, direction, corners, subdivision, lightU, lightV);
        }
    }

    private static boolean isFaceHidden(final ClientSubLevel subLevel, final BlockPos pos,
                                        final Direction direction) {
        final ClientLevel level = subLevel == null
                ? Minecraft.getInstance().level
                : subLevel.getLevel();
        if (level == null) {
            return false;
        }
        // 未加载/世界外的邻居 getBlockState 会返回空气，于是保守地把面画出来（不抛异常）。
        return level.getBlockState(pos.relative(direction)).canOcclude();
    }

    private static void emitFace(final VertexConsumer builder, final Matrix4f transform,
                                 final double originX, final double originY, final double originZ,
                                 final Direction direction, final float[][] corners, final int subdivision,
                                 final int lightU, final int lightV) {
        final float[] c0 = corners[0];
        final float[] c1 = corners[1];
        final float[] c2 = corners[2];
        final float[] c3 = corners[3];
        final float step = 1.0f / subdivision;
        final Vector3f normal = new Vector3f(direction.getStepX(), direction.getStepY(), direction.getStepZ());
        if (transform != null) {
            transform.transformDirection(normal).normalize();
        }

        for (int i = 0; i < subdivision; i++) {
            final float u0 = i * step;
            final float u1 = u0 + step;
            for (int j = 0; j < subdivision; j++) {
                final float v0 = j * step;
                final float v1 = v0 + step;

                addVertex(builder, transform, originX, originY, originZ,
                        c0, c1, c2, c3, u0, v0, lightU, lightV, normal);
                addVertex(builder, transform, originX, originY, originZ,
                        c0, c1, c2, c3, u1, v0, lightU, lightV, normal);
                addVertex(builder, transform, originX, originY, originZ,
                        c0, c1, c2, c3, u1, v1, lightU, lightV, normal);
                addVertex(builder, transform, originX, originY, originZ,
                        c0, c1, c2, c3, u0, v1, lightU, lightV, normal);
            }
        }
    }

    private static void addVertex(final VertexConsumer builder, final Matrix4f transform,
                                  final double originX, final double originY, final double originZ,
                                  final float[] c0, final float[] c1, final float[] c2, final float[] c3,
                                  final float u, final float v, final int lightU, final int lightV, final Vector3f normal) {
        // 双线性插值：p = mix(mix(c0, c3, v), mix(c1, c2, v), u)（与 1.21.1 tesh 一致）
        final float x0 = lerp(c0[0], c3[0], v);
        final float y0 = lerp(c0[1], c3[1], v);
        final float z0 = lerp(c0[2], c3[2], v);
        final float x1 = lerp(c1[0], c2[0], v);
        final float y1 = lerp(c1[1], c2[1], v);
        final float z1 = lerp(c1[2], c2[2], v);
        final float x = lerp(x0, x1, u);
        final float y = lerp(y0, y1, u);
        final float z = lerp(z0, z1, u);

        float px = (float) originX + x;
        float py = (float) originY + y;
        float pz = (float) originZ + z;

        if (transform != null) {
            TEMP_POS.set(px, py, pz);
            transform.transformPosition(TEMP_POS);
            px = TEMP_POS.x;
            py = TEMP_POS.y;
            pz = TEMP_POS.z;
        }

        // 顶点 alpha 借给着色器当动画相位（0..1 循环）：26.2 的 core 着色器拿不到
        // Globals.GameTime（#moj_import <minecraft:globals.glsl> 不生效），而几何本来
        // 就是每帧重建，所以在 CPU 侧把时间写进顶点最省事。
        builder.addVertex(px, py, pz)
                .setColor(1.0f, 1.0f, 1.0f, ANIMATION_PHASE)
                .setUv(u, v)
                .setUv1(0, 10)
                .setUv2(lightU, lightV)
                .setNormal(normal.x(), normal.y(), normal.z());
    }

    private static float lerp(final float from, final float to, final float t) {
        return from + (to - from) * t;
    }

    /**
     * 每帧更新的动画相位（0..1），写进顶点 alpha 传给着色器。
     *
     * <p>26.2 的 core 着色器没有可用的时间 uniform（{@code Globals} 块 import 不生效），
     * 而 levitite 的几何本来每帧在 CPU 重建，所以这里把 {@code gameTime + partialTick}
     * 归一化成 0..1 直接写进顶点属性，着色器再乘回一个时间尺度。</p>
     */
    private static float ANIMATION_PHASE = 0.0f;

    /** 由 {@link #collect(net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext)} 每帧调用。 */
    private static void updateAnimationPhase() {
        final Minecraft minecraft = Minecraft.getInstance();
        final var level = minecraft.level;
        if (level == null) {
            return;
        }
        final long ticks = level.getGameTime();
        final float partial = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        // 200 tick 一个循环（和原版 time/200 的量级一致）。
        ANIMATION_PHASE = ((ticks % 200L) + partial) / 200.0f;
    }
}
