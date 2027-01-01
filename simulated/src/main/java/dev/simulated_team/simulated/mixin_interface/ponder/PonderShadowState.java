package dev.simulated_team.simulated.mixin_interface.ponder;

/**
 * 26.3 moved the platform-shadow {@code 0x66000000} color constant from {@code SceneRenderer.renderScene}
 * into the internal record {@code SceneRenderer$ShadowRenderState.addBlackVertex}.
 * The two methods live in different classes and cannot share mixin-local state, so this holder passes the
 * fade factor computed in {@code renderScene} over to {@code addBlackVertex}.
 *
 * <p>{@code renderScene} runs before {@code ShadowRenderState.render} within the same frame and client rendering
 * is single-threaded, so a plain static field is safe.
 */
public final class PonderShadowState {

    /** Platform-shadow fade factor; 1.0 means no fade. */
    public static float fade = 1.0f;

    private PonderShadowState() {
    }
}
