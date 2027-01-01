package dev.simulated_team.simulated.content.blocks.redstone.linked_typewriter;

import com.mojang.blaze3d.platform.InputConstants;
import com.zurrtum.create.catnip.data.Couple;
import com.zurrtum.create.client.catnip.lang.FontHelper;
import com.zurrtum.create.client.catnip.outliner.Outliner;
import com.zurrtum.create.client.foundation.item.TooltipHelper;
import com.zurrtum.create.client.foundation.utility.CreateLang;
import com.zurrtum.create.content.redstone.link.RedstoneLinkBlockEntity;
import com.zurrtum.create.content.redstone.link.RedstoneLinkNetworkHandler;
import dev.simulated_team.simulated.content.blocks.redstone.AbstractLinkedReceiverBlockEntity;
import dev.simulated_team.simulated.data.SimLang;
import dev.simulated_team.simulated.mixin.accessor.RedstoneLinkBlockEntityAccessor;
import dev.simulated_team.simulated.network.packets.linked_typewriter.TypewriterSaveKeyToItemPacket;
import dev.simulated_team.simulated.util.SimColors;
import foundry.veil.api.network.VeilPacketManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;

/**
 * Client side handling for binding a redstone link frequency onto the linked typewriter item:
 * right clicking a receiver/link with the item starts a bind session (see
 * {@link LinkedTypewriterItem#useOn}), which highlights the clicked block and waits for a key press.
 */
public final class LinkedTypewriterItemBindHandler {

    private static final List<AABB> outlines = new ArrayList<>();
    private static BlockPos clickedPos;
    private static boolean firstTick;

    private LinkedTypewriterItemBindHandler() {}

    public static void setClickedPos(final BlockPos pos) {
        clickedPos = pos;
        if (pos != null) {
            firstTick = true;
        } else {
            reset();
        }
    }

    public static void tick() {
        final Minecraft minecraft = Minecraft.getInstance();
        final ClientLevel level = minecraft.level;
        final LocalPlayer player = minecraft.player;

        if (level == null || player == null) {
            reset();
            return;
        }

        final ItemStack mainHandItem = player.getMainHandItem();
        final ItemStack offhandItem = player.getOffhandItem();

        // 26.2: Minecraft#screen is exposed as Minecraft#gui.screen()
        if (minecraft.gui.screen() != null
                || !(mainHandItem.getItem() instanceof LinkedTypewriterItem)
                && !(offhandItem.getItem() instanceof LinkedTypewriterItem)) {
            reset();
            return;
        }

        if (clickedPos == null) {
            reset();
            return;
        }

        // Re-read the target a few times per second: the block can be broken or swapped mid session.
        if (firstTick || level.getGameTime() % 5L == 0L) {
            firstTick = false;
            outlines.clear();

            if (isPosValid(level) == null) {
                reset();
                return;
            }

            final BlockState state = level.getBlockState(clickedPos);
            final VoxelShape collisionShape = state.getShape(level, clickedPos);
            if (!collisionShape.isEmpty()) {
                outlines.addAll(collisionShape.toAabbs());
            }
        }

        for (final AABB outline : outlines) {
            Outliner.getInstance()
                    .showAABB("linked_typewriter_outliner" + clickedPos + outline, outline.move(clickedPos))
                    .colored(SimColors.GROSS_BINDING_BROWN)
                    .lineWidth(0.0625f);
        }
    }

    public static void keyPress(final int key, final int scanCode, final int action, final int modifiers) {
        final ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            reset();
            return;
        }

        final Couple<RedstoneLinkNetworkHandler.Frequency> frequency = isPosValid(level);
        if (frequency == null) {
            reset();
            return;
        }

        // ESC (and only ESC) leaves the session without writing anything to the item.
        if (key != InputConstants.KEY_ESCAPE) {
            final InteractionHand hand = getHand();
            final LocalPlayer player = Minecraft.getInstance().player;

            if (hand != null && player != null) {
                VeilPacketManager.server().sendPacket(new TypewriterSaveKeyToItemPacket(hand,
                        new LinkedTypewriterEntries.KeyboardEntry(frequency.getFirst(), frequency.getSecond(), key,
                                BlockPos.ZERO)));

                LinkedTypewriterInteractionHandler.preventPress(key, scanCode);

                // 26.2: InputConstants.getKey(int, int) is gone; the KeyEvent overload keeps the same
                // keysym/scancode resolution.
                SimLang.builder()
                        .translate("linked_typewriter.bind_success",
                                InputConstants.getKey(new KeyEvent(key, scanCode, modifiers))
                                        .getDisplayName()
                                        .getString())
                        .sendStatus(player);
            }
        }

        reset();
    }

    /**
     * Draws the bind-mode legend. 1.21.1 registered this through {@code LayeredDraw.Layer}; 26.2 has no
     * LayeredDraw, so it is called from
     * {@link dev.simulated_team.simulated.events.SimulatedCommonClientEvents#renderOverlays}.
     */
    public static void renderOverlay(final GuiGraphicsExtractor graphics) {
        if (LinkedTypewriterInteractionHandler.getMode() != LinkedTypewriterInteractionHandler.Mode.BINDING_FROM_ITEM) {
            return;
        }

        final Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.gui.hud.isHidden()) {
            return;
        }

        final List<Component> lines = new ArrayList<>();
        lines.add(CreateLang.translateDirect("linked_controller.bind_mode").withStyle(ChatFormatting.GOLD));
        lines.addAll(TooltipHelper.cutTextComponent(SimLang.translate("linked_typewriter.bind_item").component(),
                FontHelper.Palette.ALL_GRAY));

        final int lineHeight = minecraft.font.lineHeight;
        final int height = lines.size() * lineHeight;

        int width = 0;
        for (final Component line : lines) {
            width = Math.max(width, minecraft.font.width(line));
        }

        final int x = graphics.guiWidth() / 3 - width / 2;
        final int y = graphics.guiHeight() - height - 24;

        // Backdrop stands in for the tooltip frame the 1.21.1 implementation got from
        // GuiGraphics#renderComponentTooltip.
        graphics.fill(x - 4, y - 4, x + width + 4, y + height + 2, 0x90101010);

        int lineY = y;
        for (final Component line : lines) {
            graphics.text(minecraft.font, line, x, lineY, 0xFFFFFFFF, true);
            lineY += lineHeight;
        }
    }

    private static Couple<RedstoneLinkNetworkHandler.Frequency> isPosValid(final ClientLevel level) {
        if (clickedPos == null) {
            return null;
        }

        final BlockEntity blockEntity = level.getBlockEntity(clickedPos);

        if (blockEntity instanceof final AbstractLinkedReceiverBlockEntity receiver) {
            return receiver.getFrequency();
        }

        if (blockEntity instanceof final RedstoneLinkBlockEntity link) {
            return ((RedstoneLinkBlockEntityAccessor) link).getLink().getNetworkKey();
        }

        return null;
    }

    private static InteractionHand getHand() {
        final LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return null;
        }

        if (player.getMainHandItem().getItem() instanceof LinkedTypewriterItem) {
            return InteractionHand.MAIN_HAND;
        }

        if (player.getOffhandItem().getItem() instanceof LinkedTypewriterItem) {
            return InteractionHand.OFF_HAND;
        }

        return null;
    }

    public static void reset() {
        outlines.clear();
        LinkedTypewriterInteractionHandler.setMode(LinkedTypewriterInteractionHandler.Mode.IDLE);
        clickedPos = null;
    }
}
