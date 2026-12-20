package dev.mcoo.time;

import com.mojang.blaze3d.opengl.GlTexture;
import net.minecraft.client.Minecraft;
import java.util.Arrays;
import static org.lwjgl.opengl.GL33C.*;

/** Display luminance only. Downsample before readback and run only on the metering DISP page. */
final class Histogram {
    final int[] bins = new int[64];
    private final int[] pixels = new int[128 * 72];
    private int input, output, color;
    long sampled;

    void sample() {
        long now = System.nanoTime();
        if (now - sampled < 200_000_000L) return;
        sampled = now;
        var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (!(main.getColorTexture() instanceof GlTexture texture)) return;
        int read = glGetInteger(GL_READ_FRAMEBUFFER_BINDING), draw = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int rb = glGetInteger(GL_RENDERBUFFER_BINDING), pbo = glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        int[] keys = {GL_PACK_ROW_LENGTH,GL_PACK_SKIP_PIXELS,GL_PACK_SKIP_ROWS,GL_PACK_SWAP_BYTES};
        int[] saved = Arrays.stream(keys).map(k -> glGetInteger(k)).toArray();
        boolean scissor = glIsEnabled(GL_SCISSOR_TEST);
        try {
            if (input == 0) {
                input = glGenFramebuffers(); output = glGenFramebuffers(); color = glGenRenderbuffers();
                glBindRenderbuffer(GL_RENDERBUFFER, color);
                glRenderbufferStorage(GL_RENDERBUFFER, GL_RGBA8, 128, 72);
                glBindFramebuffer(GL_DRAW_FRAMEBUFFER, output);
                glFramebufferRenderbuffer(GL_DRAW_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_RENDERBUFFER, color);
            }
            glDisable(GL_SCISSOR_TEST);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, input);
            glFramebufferTexture2D(GL_READ_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, texture.glId(), 0);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, output);
            glBlitFramebuffer(0,0,main.width,main.height,0,0,128,72,GL_COLOR_BUFFER_BIT,GL_LINEAR);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, output);
            glBindBuffer(GL_PIXEL_PACK_BUFFER, 0);
            for (int key : keys) glPixelStorei(key, 0);
            glReadPixels(0,0,128,72,GL_RGBA,GL_UNSIGNED_INT_8_8_8_8_REV,pixels);
            Arrays.fill(bins, 0);
            for (int p : pixels) bins[((p&255)*54 + ((p>>8)&255)*183 + ((p>>16)&255)*19) >> 10]++;
        } finally {
            for (int i = 0; i < keys.length; i++) glPixelStorei(keys[i],saved[i]);
            glBindBuffer(GL_PIXEL_PACK_BUFFER,pbo);
            glBindRenderbuffer(GL_RENDERBUFFER,rb);
            glBindFramebuffer(GL_READ_FRAMEBUFFER,read);
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,draw);
            if (scissor) glEnable(GL_SCISSOR_TEST);
        }
    }

    void close() {
        if (input == 0) return;
        glDeleteFramebuffers(input); glDeleteFramebuffers(output); glDeleteRenderbuffers(color);
        input = output = color = 0;
    }
}
