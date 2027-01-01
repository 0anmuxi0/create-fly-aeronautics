package foundry.veil.api.client.render;

import foundry.veil.api.client.render.shader.program.ShaderProgram;

/**
 * 兼容 shim：只保留本模组实际用到的 {@code VeilRenderBridge.toShaderInstance}。
 *
 * <p>1.21.1 的 Veil 用它把 {@link ShaderProgram} 适配成原版 {@code ShaderInstance}。
 * 26.x 的原版着色器体系（ShaderManager / UniformValue）已不再以 {@code ShaderInstance}
 * 作为统一入口，所以这里返回 {@code null} —— 调用方必须做空判断。</p>
 *
 * <p>存在的意义：{@code mixin/render/sodium/SodiumWorldRendererMixin} 等文件仍 import 它，
 * 补上这个类可保证「取消 gradle exclude」时至少能编译，而不是直接报找不到符号。</p>
 */
public final class VeilRenderBridge {

    private VeilRenderBridge() {
    }

    /**
     * @return 当前版本无等价对象，恒为 {@code null}；调用方需要判空后再使用
     */
    public static Object toShaderInstance(final ShaderProgram program) {
        return null;
    }
}
