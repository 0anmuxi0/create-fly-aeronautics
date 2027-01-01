package dev.eriksonn.aeronautics.fabric.data;

import com.mojang.serialization.Lifecycle;
import dev.eriksonn.aeronautics.Aeronautics;
import dev.eriksonn.aeronautics.index.AeroAdvancements;
import dev.eriksonn.aeronautics.index.AeroSoundEvents;
import dev.eriksonn.aeronautics.index.AeroTags;
import io.github.fabricators_of_create.porting_lib.data.ExistingFileHelper;
import net.fabricmc.fabric.api.datagen.v1.DataGeneratorEntrypoint;
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.JukeboxSong;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

public final class AeronauticsDataGenerator implements DataGeneratorEntrypoint {
    private static final ResourceKey<JukeboxSong> CLOUD_SKIPPER_SONG =
            ResourceKey.create(Registries.JUKEBOX_SONG, Aeronautics.path("cloud_skipper"));

    /**
     * jukebox_song is a datapack-driven dynamic registry: at runtime it is read from
     * {@code data/aeronautics/jukebox_song/cloud_skipper.json}, and datagen has no
     * datapack. The default components of {@code music_disc_cloud_skipper} must still
     * resolve this holder, otherwise DataComponentInitializers throws
     * {@code Missing element aeronautics:cloud_skipper}.
     *
     * <p>{@link DataGeneratorEntrypoint#buildReloadableRegistry} cannot be used here:
     * Fabric pre-populates jukebox_song with a stub, and a later {@code add} collides
     * with {@code Multiple entries with same key}. So we merge our own registry on top
     * of Fabric's provider.</p>
     *
     * <p>Fields must stay in sync with that JSON.</p>
     */
    private static HolderLookup.Provider withCloudSkipperSong(final HolderLookup.Provider base) {
        final MappedRegistry<JukeboxSong> songs = new MappedRegistry<>(Registries.JUKEBOX_SONG, Lifecycle.stable());

        // The base provider already contains vanilla's datapack songs (minecraft:13 etc.);
        // they must be carried over, otherwise vanilla discs fail to resolve their
        // jukebox_playable component.
        base.lookup(Registries.JUKEBOX_SONG).ifPresent(lookup -> lookup.listElements()
                .forEach(holder -> songs.register(holder.key(), holder.value(), RegistrationInfo.BUILT_IN)));

        if (songs.get(CLOUD_SKIPPER_SONG).isEmpty()) {
            songs.register(CLOUD_SKIPPER_SONG, cloudSkipperSong(), RegistrationInfo.BUILT_IN);
        }
        songs.freeze();

        return new HolderLookup.Provider() {
            @Override
            public Stream<ResourceKey<? extends Registry<?>>> listRegistryKeys() {
                return base.listRegistryKeys();
            }

            @SuppressWarnings("unchecked")
            @Override
            public <T> Optional<? extends HolderLookup.RegistryLookup<T>> lookup(final ResourceKey<? extends Registry<? extends T>> key) {
                return Registries.JUKEBOX_SONG.equals(key)
                        ? Optional.of((HolderLookup.RegistryLookup<T>) songs)
                        : base.lookup(key);
            }
        };
    }

    private static JukeboxSong cloudSkipperSong() {
        final Identifier discSound = AeroSoundEvents.MUSIC_DISC_CLOUD_SKIPPER.id();
        final SoundEvent discSoundEvent = BuiltInRegistries.SOUND_EVENT
                .getOptional(ResourceKey.create(Registries.SOUND_EVENT, discSound))
                // Sound events are normally registered during mod init; if the
                // RegistrationProvider has not committed yet, build an equivalent
                // SoundEvent in place - this holder is only resolved once inside datagen.
                .orElseGet(() -> SoundEvent.createVariableRangeEvent(discSound));

        return new JukeboxSong(
                BuiltInRegistries.SOUND_EVENT.wrapAsHolder(discSoundEvent),
                Component.translatable("jukebox_song.aeronautics.cloud_skipper"),
                225.0f,
                12);
    }

    @Override
    public void onInitializeDataGenerator(final FabricDataGenerator generator) {
        // 26.3 moved default data components of elements from Item construction time to
        // DataComponentInitializers; PendingComponents#apply for all holders runs only
        // when ReloadableServerResources loads. Fabric datagen runs before that, so mod
        // item holders have no bound components yet and any
        // new ItemStack(modItem) throws "Components not bound yet" - bind them manually once.
        BuiltInRegistries.DATA_COMPONENT_INITIALIZERS
                .build(withCloudSkipperSong(generator.getRegistries().join()))
                .forEach(DataComponentInitializers.PendingComponents::apply);

        // Must be registered before setupDatagen, otherwise the already-constructed root
        // generator throws.
        AeroTags.addGenerators();

        final FabricDataGenerator.Pack pack = generator.createPack();
        Aeronautics.getRegistrate().setupDatagen(
                pack, new ExistingFileHelper(List.of(), Set.of(), false, null, null));
        pack.addProvider(AeroAdvancements::new);
        pack.addProvider((output, registries) -> AeroSoundEvents.REGISTRY.getProvider(output));
    }
}
