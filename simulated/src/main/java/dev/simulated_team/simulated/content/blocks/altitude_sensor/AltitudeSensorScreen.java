package dev.simulated_team.simulated.content.blocks.altitude_sensor;

import com.zurrtum.create.catnip.animation.LerpedFloat;
import com.zurrtum.create.client.catnip.gui.AbstractSimiScreen;
import com.zurrtum.create.client.catnip.gui.ScreenOpener;
import dev.simulated_team.simulated.data.SimLang;
import dev.simulated_team.simulated.util.SimColors;
import dev.simulated_team.simulated.index.SimGUITextures;
import dev.simulated_team.simulated.network.packets.ConfigureAltitudeSensorPacket;
import foundry.veil.api.network.VeilPacketManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import com.zurrtum.create.client.catnip.gui.UIRenderHelper;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

public class AltitudeSensorScreen extends AbstractSimiScreen {
    private static final SimGUITextures BACKGROUND = SimGUITextures.ALTITUDE_SENSOR;
    private static final SimGUITextures BAR = SimGUITextures.ALTITUDE_SENSOR_BAR_LIT;
    private static final SimGUITextures GRABBY = SimGUITextures.ALTITUDE_SENSOR_GRABBY_THING;
    /** 液面柱竖直方向切片数（模拟原版逐顶点 alpha 渐变）。 */
    private static final int LIQUID_SLICES = 32;
    private final AltitudeSensorBlockEntity blockEntity;
    private final LerpedFloat visualHighSignal;
    private final LerpedFloat visualLowSignal;
    private final float lerpSpeed = 0.85f;
    private final int barCenterWidth = 8;
    private final int barWidth = 13;
    private final int barHeight = 200;
    private int barLeft = this.guiLeft + 3;
    private int barTop = this.guiTop + 3;
    private int rightBarLeft = this.guiLeft + 28;
    private int soundStep;
    private int ticksOpen;
    private float highSignal;
    private float lowSignal;
    boolean dragging;
    boolean draggingLeft;
    boolean draggingRight;

    public AltitudeSensorScreen(AltitudeSensorBlockEntity blockEntity) {
        super(SimLang.translate("gui.altitude_sensor.title").component());
        this.blockEntity = blockEntity;
        this.highSignal = blockEntity.highSignal;
        this.lowSignal = blockEntity.lowSignal;
        this.visualHighSignal = LerpedFloat.linear().startWithValue(this.highSignal);
        this.visualLowSignal = LerpedFloat.linear().startWithValue(this.lowSignal);
    }

    public static void open(AltitudeSensorBlockEntity blockEntity) {
        ScreenOpener.open(new AltitudeSensorScreen(blockEntity));
    }

    @Override
    protected void init() {
        this.setWindowSize(BACKGROUND.width, BACKGROUND.height);
        super.init();
        this.barLeft = this.guiLeft + 3;
        this.barTop = this.guiTop + 3;
        this.rightBarLeft = this.guiLeft + 28;
    }

    /**
     * 26.2: {@code Screen.extractBackground} 对非 in-game 界面会画不透明的菜单背景，
     * 会把窗口的透明区域盖成白色。所以这里**什么都不画**（只保留字幕），
     * 背景完全交给 {@link #renderWindowBackground} —— 那里画的是 1.21.1 {@code renderBackground}
     * 里那唯一一层 0x101010 渐变 + BACKGROUND 贴图。
     *
     * <p>注意不要在这里调 {@code extractTransparentBackground}：1.21.1 的
     * {@code AltitudeSensorScreen.renderBackground} 是**完全覆盖**父类的，只画那一层
     * 80/255 alpha 的暗色；如果这里再叠一层 0xC0 的 {@code extractTransparentBackground}，
     * 背景会比原版暗一大截（用户反馈的「和 1.21.1 不太一样」）。</p>
     */
    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        this.minecraft.gui.hud.extractDeferredSubtitles();
    }

    @Override
    protected void renderWindowBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        int a = (int) (80.0f * Math.min(1.0f, ((float) this.ticksOpen + partialTicks) / 20.0f)) << 24;
        graphics.fillGradient(0, 0, this.width, this.height, 0x101010 | a, 0x101010 | a);
        BACKGROUND.render(graphics, this.guiLeft, this.guiTop);
    }

    @Override
    protected void renderWindow(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        float visualHighPT = this.visualHighSignal.getValue(partialTicks);
        float visualLowPT = this.visualLowSignal.getValue(partialTicks);
        float invHighSignal = 1.0f - visualHighPT;
        float invLowSignal = 1.0f - visualLowPT;
        int x = this.width / 2 - 5;
        int y = this.height / 2 - this.barHeight / 2;
        int highMax = (int) (visualHighPT * 200.0f);
        int lowMax = (int) (visualLowPT * 200.0f);

        if (this.lowSignal > this.highSignal) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, BAR.location, x, y + BAR.height - highMax,
                    BAR.startX, BAR.height - highMax - BAR.startY, BAR.width, highMax, BAR.texWidth, BAR.texHeight);
        } else {
            graphics.blit(RenderPipelines.GUI_TEXTURED, BAR.location, x, y,
                    BAR.startX, BAR.startY, BAR.width, BAR.height - highMax, BAR.texWidth, BAR.texHeight);
        }

        // 液面柱（low→high 之间那一段）：1.21.1 是**用 BAR 贴图**画的一个 quad，顶点色
        // 从 (1,1,1,1) 渐变到 (1,1,1,0)。26.2 移植时改成了
        //   graphics.fillGradient(0xFFFFFFFF, 0x00FFFFFF)
        // —— 那是纯白色实心渐变、不采样贴图，所以液面柱变成一条白块（用户反馈的
        // 「透明的地方变白」）。这里恢复成按 BAR 贴图分片绘制，用每片的不透明度近似
        // 原版的逐顶点 alpha 渐变。
        final int invHighMax = (int) (invHighSignal * 200.0f);
        final int invLowMax = (int) (invLowSignal * 200.0f);
        drawLiquidStrip(graphics, x, y, highMax, lowMax);

        GRABBY.render(graphics, this.guiLeft - this.barWidth / 2, this.barTop - GRABBY.height / 2 + invLowMax);
        GRABBY.render(graphics, this.rightBarLeft - this.barWidth / 2, this.barTop - GRABBY.height / 2 + invHighMax);

        int worldHigh = (int) this.blockEntity.toWorldHeight(this.highSignal);
        int worldLow = (int) this.blockEntity.toWorldHeight(this.lowSignal);
        String lowText = String.valueOf(worldLow);
        String highText = String.valueOf(worldHigh);
        int n = this.barLeft + this.barCenterWidth / 2;
        graphics.centeredText(this.font, lowText, n, this.barTop - 9 / 2 + invLowMax,
                this.draggingLeft || this.overGrabby(mouseX, mouseY, true) ? SimColors.OFF_WHITE : SimColors.WOODEN_BROWN);
        int n2 = this.rightBarLeft + this.barWidth / 2 + 1;
        graphics.centeredText(this.font, highText, n2, this.barTop - 9 / 2 + invHighMax,
                this.draggingRight || this.overGrabby(mouseX, mouseY, false) ? SimColors.OFF_WHITE : SimColors.WOODEN_BROWN);
        int textWidth = this.font.width(this.title);
        int textX = this.guiLeft - textWidth / 2 - 10;
        int n3 = this.height / 2;
        graphics.centeredText(this.font, this.title, textX, n3 - 9, SimColors.OFF_WHITE);
    }

    /**
     * 用 {@link #BAR} 贴图画 low→high 之间的液面柱，竖直方向按片插值不透明度。
     *
     * <p>1.21.1 的写法是 {@code BufferUploader.drawWithShader} 画一个 POSITION_TEX_COLOR quad，
     * 上端 alpha=1、下端 alpha=0。26.2 的 GUI 没有等价的一次性 buffer，所以这里沿竖直方向
     * 切成 {@value #LIQUID_SLICES} 片，每片用 {@code UIRenderHelper.drawColoredTexture} 带一个
     * 固定的 alpha —— 视觉上是同一条渐变柱，但采样的是 BAR 贴图而不是纯白色。</p>
     */
    private void drawLiquidStrip(final GuiGraphicsExtractor graphics, final int x, final int y,
                                 final int highMax, final int lowMax) {
        final int top = y - highMax + BAR.height;
        final int bottom = y - lowMax + BAR.height;
        final int totalHeight = bottom - top;
        if (totalHeight <= 0) {
            return;
        }

        final TextureSetup texture = BAR.bind();
        final int slices = Math.min(LIQUID_SLICES, totalHeight);
        for (int i = 0; i < slices; i++) {
            final int sliceTop = top + totalHeight * i / slices;
            final int sliceBottom = top + totalHeight * (i + 1) / slices;
            final int sliceHeight = sliceBottom - sliceTop;
            if (sliceHeight <= 0) {
                continue;
            }

            // 上端 1.0 → 下端 0.0
            final float progress = (float) i / (float) Math.max(1, slices - 1);
            final int alpha = Math.round(255.0f * (1.0f - progress));
            if (alpha <= 0) {
                continue;
            }

            // BAR 的贴图 v 从 startY + highMax 走到 startY + lowMax（和原版一致）。
            final float v0 = BAR.startY + highMax + (float) (lowMax - highMax) * i / slices;
            final float v1 = BAR.startY + highMax + (float) (lowMax - highMax) * (i + 1) / slices;

            UIRenderHelper.drawColoredTexture(graphics, texture,
                    new com.zurrtum.create.catnip.theme.Color(255, 255, 255, alpha),
                    x, sliceTop, BAR.startX, v0, BAR.width, sliceHeight,
                    BAR.texWidth, BAR.texHeight);
        }
    }

    private boolean overBar(double mouseX, double mouseY, boolean left) {
        int x = left ? this.guiLeft : this.rightBarLeft + 1;
        int y = this.barTop;
        return mouseX > x && mouseX < x + this.barWidth && mouseY > y && mouseY < y + this.barHeight;
    }

    private boolean overGrabby(double mouseX, double mouseY, boolean left) {
        float visualHighPT = this.visualHighSignal.getValue(0.0f);
        float visualLowPT = this.visualLowSignal.getValue(0.0f);
        float invHighSignal = 1.0f - visualHighPT;
        float invLowSignal = 1.0f - visualLowPT;
        int invHighMax = (int) (invHighSignal * 200.0f);
        int invLowMax = (int) (invLowSignal * 200.0f);
        int x = (left ? this.barLeft : this.rightBarLeft) - this.barWidth / 2;
        int y = this.barTop - GRABBY.height / 2 + (left ? invLowMax : invHighMax);
        return mouseX > x && mouseX < x + GRABBY.width && mouseY > y && mouseY < y + GRABBY.height;
    }

    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        this.draggingLeft = this.overGrabby(event.x(), event.y(), true);
        this.draggingRight = this.overGrabby(event.x(), event.y(), false);
        return super.mouseClicked(event, doubleClick);
    }

    /**
     * 26.2：{@code Screen#mouseMoved(double, double)} 已被删除（不再是可覆写的回调，
     * 框架也不会调用它），拖拽改由 {@link #mouseDragged(net.minecraft.client.input.MouseButtonEvent, double, double)}
     * 派发。1.21.1 的拖拽逻辑就写在 {@code mouseMoved} 里，26.2 移植时只改了方法头，
     * 结果拖动时 {@link #updateValues} 永远不被调用 —— 表现为「侧面选择框的数值调不了」。
     * 这里补上 26.2 的入口，{@code mouseDragged} 与旧的 {@code mouseMoved} 语义一致
     * （都只在按住拖动时触发）。
     */
    @Override
    public boolean mouseDragged(final net.minecraft.client.input.MouseButtonEvent event,
                                final double dragX, final double dragY) {
        if (this.draggingLeft || this.draggingRight) {
            this.updateValues(event.x(), event.y());
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    private void updateValues(double mouseX, double mouseY) {
        int barTop = this.guiTop + 3;
        int barHeight = 200;
        float mouseProgress = (float) Mth.clamp(1.0 - (mouseY - (double) barTop) / 200.0, 0.0, 1.0);
        float change = Minecraft.getInstance().hasControlDown()
                ? (this.draggingLeft ? mouseProgress - this.lowSignal : mouseProgress - this.highSignal) : 0.0f;
        if (this.outOfBounds(this.lowSignal + change) || this.outOfBounds(this.highSignal + change)) {
            return;
        }
        if (this.draggingLeft) {
            this.lowSignal = mouseProgress;
            this.highSignal += change;
        } else if (this.draggingRight) {
            this.highSignal = mouseProgress;
            this.lowSignal += change;
        }
        this.visualHighSignal.chase(this.highSignal, this.lerpSpeed, LerpedFloat.Chaser.EXP);
        this.visualLowSignal.chase(this.lowSignal, this.lerpSpeed, LerpedFloat.Chaser.EXP);
        int soundSteps = 15;
        double newSoundStep = Math.floor(mouseProgress * 15.0f);
        if (newSoundStep != this.soundStep) {
            this.soundStep = (int) newSoundStep;
            Minecraft.getInstance().player.playSound(SoundEvents.LEVER_CLICK, 0.2f, 0.25f + mouseProgress * 0.5f);
        }
    }

    public boolean outOfBounds(float value) {
        return value < 0.0f || value > 1.0f;
    }

    @Override
    public boolean mouseReleased(net.minecraft.client.input.MouseButtonEvent event) {
        this.draggingLeft = false;
        this.draggingRight = false;
        return super.mouseReleased(event);
    }

    @Override
    public void tick() {
        ++this.ticksOpen;
        this.visualHighSignal.tickChaser();
        this.visualLowSignal.tickChaser();
    }

    @Override
    public void onClose() {
        VeilPacketManager.server().sendPacket(new ConfigureAltitudeSensorPacket(this.blockEntity.getBlockPos(), this.highSignal, this.lowSignal));
        super.onClose();
    }
}
