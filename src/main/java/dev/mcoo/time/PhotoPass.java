package dev.mcoo.time;

import com.mojang.blaze3d.opengl.GlTexture;
import net.irisshaders.iris.targets.RenderTargets;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;
import static org.lwjgl.opengl.GL33C.*;

/** Display-referred preview and PNG only. Raw layers are captured before this pass. */
final class PhotoPass {
    private int program, vao, fbo, copy, width, height;
    private boolean failed;
    private static final String VERTEX = """
            #version 330 core
            out vec2 uv;
            void main() {
                uv = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2);
                gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
            }
            """;
    private static final String FRAGMENT = """
            #version 330 core
            in vec2 uv;
            out vec4 result;
            uniform sampler2D scene, depthMap;
            uniform vec2 focus, projection;
            uniform float lens, aperture, ev, warmth;
            uniform int look;
            float distanceAt(vec2 p) {
                float ndc = texture(depthMap, clamp(p, vec2(0.001), vec2(0.999))).r * 2.0 - 1.0;
                return abs(projection.y) / max(abs(ndc + projection.x), 1e-6);
            }
            vec3 sampleColor(vec2 p) { return pow(max(texture(scene, p).rgb, vec3(0)), vec3(2.2)); }
            void main() {
                vec3 color = sampleColor(uv);
                if (aperture > 0.0) {
                    vec2 size = vec2(textureSize(scene, 0));
                    float z = distanceAt(uv), target = distanceAt(focus);
                    // Thin-lens circle of confusion, one block treated as one metre.
                    float scale = lens * lens * size.x / (72000.0 * aperture * max(target - lens * 0.001, 0.01));
                    float radius = min(22.0, scale * abs(z - target) / max(z, 0.01));
                    if (radius > 0.5) {
                        float weight = 1.0;
                        for (int i = 0; i < 24; i++) {
                            float angle = float(i) * 2.399963;
                            vec2 p = uv + vec2(cos(angle), sin(angle)) * sqrt((float(i)+0.5)/24.0) * radius / size;
                            float tap = distanceAt(p);
                            float w = smoothstep(z * 0.85, z * 0.99, tap);
                            color += sampleColor(p) * w;
                            weight += w;
                        }
                        color /= weight;
                    }
                }
                color *= exp2(ev);
                color *= exp2(vec3(warmth, 0.0, -warmth));
                float l = dot(color, vec3(0.2126, 0.7152, 0.0722));
                if (look == 1) color = (mix(vec3(l), color, 1.22) - 0.18) * 1.12 + 0.18;
                if (look == 2) color = mix(vec3(l), color, 0.88) * vec3(1.05, 0.97, 0.88)
                        + vec3(0.002, 0.012, 0.023) * (1.0 - smoothstep(0.0, 0.5, l));
                if (look == 3) color = vec3(l);
                result = vec4(pow(clamp(color, 0.0, 1.0), vec3(1.0 / 2.2)), texture(scene, uv).a);
            }
            """;

    private void attach(int type, String source) {
        int shader = glCreateShader(type);
        try {
            glShaderSource(shader, source);
            glCompileShader(shader);
            if (glGetShaderi(shader, GL_COMPILE_STATUS) == 0) throw new IllegalStateException(glGetShaderInfoLog(shader));
            glAttachShader(program, shader);
        } finally { glDeleteShader(shader); }
    }

    private void init() {
        program = glCreateProgram();
        attach(GL_VERTEX_SHADER, VERTEX);
        attach(GL_FRAGMENT_SHADER, FRAGMENT);
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == 0) throw new IllegalStateException(glGetProgramInfoLog(program));
        vao = glGenVertexArrays();
        fbo = glGenFramebuffers();
        copy = glGenTextures();
        glBindTexture(GL_TEXTURE_2D, copy);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }

    private int uniform(String name) { return glGetUniformLocation(program, name); }

    void render(Viewfinder v, RenderTargets targets) {
        if (failed) return;
        var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (!(main.getColorTexture() instanceof GlTexture color)) return;
        var projection = CapturedRenderingState.INSTANCE.getGbufferProjection();
        int depth = targets.getDepthTextureNoTranslucents() instanceof GlTexture tex ? tex.glId() : 0;
        int active = glGetInteger(GL_ACTIVE_TEXTURE), previous = glGetInteger(GL_CURRENT_PROGRAM);
        int draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING), read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int array = glGetInteger(GL_VERTEX_ARRAY_BINDING), unpack = glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int[] viewport = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);
        boolean blend = glIsEnabledi(GL_BLEND, 0), z = glIsEnabled(GL_DEPTH_TEST);
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST), cull = glIsEnabled(GL_CULL_FACE);
        glActiveTexture(GL_TEXTURE1);
        int tex1 = glGetInteger(GL_TEXTURE_BINDING_2D), sampler1 = glGetInteger(GL_SAMPLER_BINDING);
        glActiveTexture(GL_TEXTURE0);
        int tex0 = glGetInteger(GL_TEXTURE_BINDING_2D), sampler0 = glGetInteger(GL_SAMPLER_BINDING);
        try {
            if (program == 0) init();
            glBindFramebuffer(GL_FRAMEBUFFER, fbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, color.glId(), 0);
            if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
                throw new IllegalStateException("Invalid viewfinder target");
            glBindSampler(0, 0);
            glBindTexture(GL_TEXTURE_2D, copy);
            if (main.width != width || main.height != height) {
                width = main.width;
                height = main.height;
                glBindBuffer(GL_PIXEL_UNPACK_BUFFER, 0);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
            }
            glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height);
            glActiveTexture(GL_TEXTURE1);
            glBindSampler(1, 0);
            glBindTexture(GL_TEXTURE_2D, depth);
            glViewport(0, 0, width, height);
            glDisablei(GL_BLEND, 0);
            glDisable(GL_DEPTH_TEST);
            glDisable(GL_SCISSOR_TEST);
            glDisable(GL_CULL_FACE);
            glUseProgram(program);
            glBindVertexArray(vao);
            glUniform1i(uniform("scene"), 0);
            glUniform1i(uniform("depthMap"), 1);
            glUniform1f(uniform("lens"), v.mm());
            glUniform1f(uniform("ev"), v.exposure());
            glUniform1f(uniform("warmth"), (v.kelvin() - 5600) / 3200f);
            glUniform1i(uniform("look"), v.look);
            glUniform2f(uniform("focus"), v.focusX, v.focusY);
            glUniform1f(uniform("aperture"), depth == 0 || projection == null ? 0 : v.aperture());
            if (projection != null) glUniform2f(uniform("projection"), projection.m22(), projection.m32());
            glDrawArrays(GL_TRIANGLES, 0, 3);
        } catch (RuntimeException e) {
            failed = true;
            Capture.status = "取景效果不可用，查看 latest.log";
            LoggerFactory.getLogger("OneMcooInTime").error("Viewfinder pass failed", e);
        } finally {
            glUseProgram(previous);
            glBindVertexArray(array);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, draw);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, read);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER, unpack);
            glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (blend) glEnablei(GL_BLEND, 0);
            if (z) glEnable(GL_DEPTH_TEST);
            if (scissor) glEnable(GL_SCISSOR_TEST);
            if (cull) glEnable(GL_CULL_FACE);
            glActiveTexture(GL_TEXTURE1);
            glBindTexture(GL_TEXTURE_2D, tex1);
            glBindSampler(1, sampler1);
            glActiveTexture(GL_TEXTURE0);
            glBindTexture(GL_TEXTURE_2D, tex0);
            glBindSampler(0, sampler0);
            glActiveTexture(active);
        }
    }

    void close() {
        if (program != 0) glDeleteProgram(program);
        if (vao != 0) glDeleteVertexArrays(vao);
        if (copy != 0) glDeleteTextures(copy);
        if (fbo != 0) glDeleteFramebuffers(fbo);
        program = vao = copy = fbo = width = height = 0;
    }
}
