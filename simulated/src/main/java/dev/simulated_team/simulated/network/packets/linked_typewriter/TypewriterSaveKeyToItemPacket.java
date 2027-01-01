package dev.simulated_team.simulated.network.packets.linked_typewriter;

import com.mojang.serialization.DataResult;
import dev.simulated_team.simulated.Simulated;
import dev.simulated_team.simulated.content.blocks.redstone.linked_typewriter.LinkedTypewriterEntries;
import dev.simulated_team.simulated.index.SimBlocks;
import dev.simulated_team.simulated.index.SimBlockEntityTypes;
import foundry.veil.api.network.handler.ServerPacketContext;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;

public record TypewriterSaveKeyToItemPacket(InteractionHand hand, LinkedTypewriterEntries.KeyboardEntry entry) implements CustomPacketPayload {

    /** 单个按键绑定在 NBT 里的列表键名。 */
    private static final String KEYS = "Keys";

    /**
     * 方块实体把自定义数据写在这个子标签里，见
     * {@code dev.simulated_team.simulated.compat.create.SmartBlockEntity#LEGACY_DATA_KEY}。
     *
     * <p>26.2 的 {@code BlockEntity} 改用 {@code ValueInput}/{@code ValueOutput}，Create 的
     * {@code SmartBlockEntity} 在新签名上转发，而 simulated 的兼容层为了保留旧的
     * {@code read(CompoundTag, HolderLookup.Provider, boolean)} 签名，把整块数据塞进了这个子标签。
     * 物品的 {@code BLOCK_ENTITY_DATA} 由原版 {@code BlockItem#updateCustomBlockEntityTag} 在放置时
     * 直接合并到方块实体 NBT 的<b>顶层</b>（{@code TypedEntityData#loadInto}），所以物品数据必须
     * 使用和方块实体存档完全相同的结构，否则放置时 {@code Keys} 落在顶层而读取路径只看子标签，
     * 绑定就被丢掉了。</p>
     */
    private static final String LEGACY_DATA_KEY = "simulated_legacy_data";

    public static Type<TypewriterSaveKeyToItemPacket> TYPE = new Type<>(Simulated.path("linked_typewriter_bind_item"));

    public static StreamCodec<RegistryFriendlyByteBuf, TypewriterSaveKeyToItemPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.INT, (packet) -> packet.hand.ordinal(),
            LinkedTypewriterEntries.KeyboardEntry.STREAM_CODEC, TypewriterSaveKeyToItemPacket::entry,
            (h, e) -> new TypewriterSaveKeyToItemPacket(InteractionHand.values()[h], e));

    public void handle(final ServerPacketContext context) {
        final ServerPlayer player = context.player();
        final ItemStack item = player.getItemInHand(this.hand);

        // 只在服务端真正握着打字机时才写，避免把数据写到别的物品上。
        if (!item.is(SimBlocks.LINKED_TYPEWRITER.asItem())) {
            Simulated.LOGGER.info("[typewriter-bind] 忽略绑定包：hand={} item={} 不是 linked_typewriter", this.hand, item.getItem());
            return;
        }

        CompoundTag currentTag = new CompoundTag();
        if (item.has(DataComponents.BLOCK_ENTITY_DATA)) {
            final TypedEntityData<BlockEntityType<?>> existing = item.get(DataComponents.BLOCK_ENTITY_DATA);
            if (existing != null) {
                currentTag = existing.copyTagWithoutId();
            }
        }

        // 与方块实体存档同构：自定义数据全在 legacy 子标签里。
        final CompoundTag blockEntityTag = currentTag.getCompoundOrEmpty(LEGACY_DATA_KEY);

        // 兼容上一版写在顶层的 Keys：迁移进子标签，避免两条路径各存一份。
        final ListTag keys = blockEntityTag.contains(KEYS)
                ? blockEntityTag.getListOrEmpty(KEYS)
                : currentTag.getListOrEmpty(KEYS).copy();
        currentTag.remove(KEYS);

        final int keysBefore = keys.size();

        final RegistryOps<Tag> ops = context.level().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        final DataResult<Tag> result = LinkedTypewriterEntries.KeyboardEntry.CODEC.encodeStart(ops, this.entry);
        if (result.isError()) {
            Simulated.LOGGER.warn("Unable to process entry for item saving!: {}", result.error().get().message());
            return;
        }

        final CompoundTag entryTag = (CompoundTag) result.getOrThrow();
        boolean alreadyPresent = false;

        for (int i = 0; i < keys.size(); i++) {
            final Tag key = keys.get(i);
            final int glfwKey = ((CompoundTag) key).getIntOr("GLFWKey", 0);

            if (glfwKey == this.entry.glfwKeyCode) {
                alreadyPresent = true;
                keys.set(i, entryTag);
                break;
            }
        }

        if (!alreadyPresent) {
            keys.add(entryTag);
        }

        blockEntityTag.put(KEYS, keys);
        currentTag.put(LEGACY_DATA_KEY, blockEntityTag);

        item.set(DataComponents.BLOCK_ENTITY_DATA,
                TypedEntityData.of(SimBlockEntityTypes.LINKED_TYPEWRITER.get(), currentTag));

        Simulated.LOGGER.info("[typewriter-bind] hand={} key={} keysBefore={} keysAfter={} tag={}",
                this.hand, this.entry.glfwKeyCode, keysBefore, keys.size(), currentTag);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
