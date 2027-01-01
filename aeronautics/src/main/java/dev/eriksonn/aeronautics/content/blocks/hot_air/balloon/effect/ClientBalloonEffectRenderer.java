package dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.effect;

import dev.eriksonn.aeronautics.content.blocks.hot_air.BlockEntityLiftingGasProvider;
import dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.Balloon;
import dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.ClientBalloon;
import dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.map.BalloonMap;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;

/**
 * 热气球加热视觉特效。
 *
 * <p>1.21.1 版本监听 Veil 的 {@code AFTER_SOLID_BLOCKS} 阶段，把所有气球的 hot air 体积
 * 画进一个屏幕大小的 FBO，再用 {@code soft_light} 后处理把它混合到主画面。26.2 没有
 * Veil，也没有帧缓冲绑定，所以这个移植版本改成：</p>
 * <ol>
 *   <li>在 {@link LevelRenderEvents#COLLECT_SUBMITS} 里遍历 {@link BalloonMap}，
 *       按 {@code filledPercent} 计算每个气球的液面高度；</li>
 *   <li>把可见面作为半透明世界几何提交，由 {@code FeatureRenderDispatcher} 在实体与
 *       方块实体之后绘制（对应 1.21.1 的 {@code AFTER_SOLID_BLOCKS} 时机）；</li>
 *   <li>颜色/透明度随时间与填充度变化的部分保持不变。</li>
 * </ol>
 *
 * <p>尚未移植：{@code soft_light} 后处理（1.21.1 用它把 overlay 以柔光方式混合到屏幕上）。
 * 第一版用常规 alpha 混合近似，视觉上更接近「半透明热气层」而不是「柔光提亮」，
 * 见审计任务 A-5 的第二版范围。</p>
 */
public final class ClientBalloonEffectRenderer {
    /**
     * 1.21.1：{@code scrollAmount = (renderTick + partialTicks) / -20.0F}，即每 20 tick
     * 纹理向上滚动一整格。这里用游戏 tick 时间代替当年的帧计数，滚动速度与 TPS 绑定，
     * 不会因为帧率变化而改变。
     */
    private static final float SCROLL_DIVISOR = -20.0F;

    private static boolean initialized;

    private ClientBalloonEffectRenderer() {
    }

    /**
     * 注册渲染事件并确保 overlay 的 pipeline 在第一次资源重载前完成注册。
     *
     * <p>必须由客户端入口在资源重载发生之前调用。</p>
     */
    public static void init() {
        if (initialized) {
            return;
        }
        initialized = true;

        // 触发静态初始化：RenderPipelines.register 只在首次资源重载时被 ShaderManager 读取。
        HotAirOverlayRenderTypes.init();

        LevelRenderEvents.COLLECT_SUBMITS.register(ClientBalloonEffectRenderer::collectSubmits);
    }

    private static void collectSubmits(final LevelRenderContext context) {
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;

        if (level == null) {
            return;
        }

        final BalloonMap balloonMap = BalloonMap.MAP.get(level);
        if (balloonMap == null || balloonMap.isEmpty()) {
            return;
        }

        final SubmitNodeCollector collector = context.submitNodeCollector();
        if (collector == null) {
            return;
        }

        final float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        final float scrollAmount = (level.getGameTime() + partialTick) / SCROLL_DIVISOR;
        final float scroll = (float) (Math.floor(scrollAmount * 16.0F) / 16.0F);

        for (final Balloon balloon : balloonMap.getBalloons()) {
            if (!(balloon instanceof final ClientBalloon clientBalloon)) {
                continue;
            }

            final HeatedCulledRenderRegion renderRegion = clientBalloon.getRenderRegion();
            if (renderRegion == null) {
                continue;
            }

            final int capacity = balloon.getCapacity();
            if (capacity <= 0) {
                continue;
            }

            float filledPercent = 0.0F;
            for (final BlockEntityLiftingGasProvider heater : balloon.getHeaters()) {
                filledPercent = Math.max(filledPercent,
                        (float) heater.getClientPredictedVolume() / (float) capacity);
            }
            filledPercent = Mth.clamp(filledPercent, 0.0F, 1.0F);

            // 液面以下的 hot air 完全透明，之上逐格渐显。
            final float cutoffY = (1.0F - filledPercent) * (balloon.getHeight() + 1.0F);

            renderRegion.submit(collector, cutoffY, scroll);
        }
    }
}
