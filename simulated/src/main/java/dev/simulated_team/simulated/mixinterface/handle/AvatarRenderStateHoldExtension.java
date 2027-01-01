package dev.simulated_team.simulated.mixinterface.handle;

/**
 * Duck interface for 26.2's AvatarRenderState: carries the "this avatar is holding a
 * handle" flag from the extraction phase (where the entity is directly available) to the
 * submit phase (where HumanoidModel.setupAnim(state) runs and the model pose is applied).
 *
 * <p>The previous 26.2 port looked the player up from HumanoidModel.setupAnim via
 * AvatarRenderState.id against Minecraft.level, but submit-phase lookups can miss
 * (entity not yet in the level list, first-person hands, or a stale id), which produced
 * a wrong/default arm pose instead of the dedicated two-arms-up handle pose.</p>
 */
public interface AvatarRenderStateHoldExtension {
    boolean simulated$isHoldingHandle();

    void simulated$setHoldingHandle(boolean holding);
}
