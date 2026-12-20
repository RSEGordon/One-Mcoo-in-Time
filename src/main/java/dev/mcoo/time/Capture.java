package dev.mcoo.time;

import com.mojang.blaze3d.opengl.GlTexture;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import static org.lwjgl.opengl.GL33C.*;

public final class Capture {
    private static final String PACK = "ComplementaryUnbound_r5.10.1 + EuphoriaPatches_1.11.6";
    private static final org.slf4j.Logger LOG = LoggerFactory.getLogger("OneMcooInTime");
    static volatile String status = "照片保存至 screenshots/OneMcooInTime";
    private static volatile boolean writing;
    private static boolean pending, pair;
    private static long deadline;
    private static float[] hdr;
    private static int w, h;

    static String profile() {
        if (!IrisApi.getInstance().isShaderPackInUse()) return "请先开启 Iris 光影";
        return PACK.equals(Iris.getCurrentPackName()) ? "IRIS  /  EUPHORIA 1.11.6  /  PRE-TONEMAP" : "IRIS  /  PNG ONLY";
    }

    static void request(boolean exr) {
        if (pending || writing) return;
        if (!IrisApi.getInstance().isShaderPackInUse()) { status = "请先开启 Iris 光影"; return; }
        if (exr && !PACK.equals(Iris.getCurrentPackName())) { status = "此光影暂无 EXR 配置，请选择 PNG"; return; }
        pair = exr;
        pending = true;
        deadline = System.nanoTime() + 5_000_000_000L;
        status = "正在采集…";
    }

    static void cancelPending() {
        if (pending) status = "拍摄已取消";
        pending = false;
        hdr = null;
    }

    static void expire() {
        if (pending && System.nanoTime() > deadline) {
            cancelPending();
            status = "未收到 Iris 画面，请检查光影";
        }
    }

    public static void beforeToneMap() {
        if (!pending || !pair || !PACK.equals(Iris.getCurrentPackName())) return;
        try {
            int program = glGetInteger(GL_CURRENT_PROGRAM);
            int loc = glGetUniformLocation(program, "colortex0");
            if (loc < 0) throw new IllegalStateException("Missing colortex0");
            int active = glGetInteger(GL_ACTIVE_TEXTURE);
            try {
                glActiveTexture(GL_TEXTURE0 + glGetUniformi(program, loc));
                read(true);
            } finally { glActiveTexture(active); }
        } catch (RuntimeException e) { fail(e); }
    }

    public static void finish() {
        if (!pending) return;
        pending = false;
        if (pair && hdr == null) { status = "未找到 composite5 输入，已取消"; return; }
        int bound = glGetInteger(GL_TEXTURE_BINDING_2D);
        try {
            var texture = Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTexture();
            if (!(texture instanceof GlTexture gl)) throw new IllegalStateException("OpenGL required");
            glBindTexture(GL_TEXTURE_2D, gl.glId());
            read(false);
        } catch (RuntimeException e) { fail(e); }
        finally { glBindTexture(GL_TEXTURE_2D, bound); hdr = null; }
    }

    private static void read(boolean floating) {
        int width = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_WIDTH);
        int height = glGetTexLevelParameteri(GL_TEXTURE_2D, 0, GL_TEXTURE_HEIGHT);
        if (width <= 0 || height <= 0 || (long) width * height > 34_000_000L)
            throw new IllegalStateException("Invalid capture size: " + width + "x" + height);
        int pbo = glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        int[] keys = {GL_PACK_ALIGNMENT, GL_PACK_ROW_LENGTH, GL_PACK_SKIP_ROWS, GL_PACK_SKIP_PIXELS, GL_PACK_SWAP_BYTES};
        int[] saved = java.util.Arrays.stream(keys).map(k -> glGetInteger(k)).toArray();
        try {
            glBindBuffer(GL_PIXEL_PACK_BUFFER, 0);
            for (int k : keys) glPixelStorei(k, k == GL_PACK_ALIGNMENT ? 1 : 0);
            if (floating) {
                w = width; h = height;
                hdr = new float[w * h * 3];
                glGetTexImage(GL_TEXTURE_2D, 0, GL_RGB, GL_FLOAT, hdr);
            } else {
                int[] pixels = new int[width * height];
                glGetTexImage(GL_TEXTURE_2D, 0, GL_BGRA, GL_UNSIGNED_INT_8_8_8_8_REV, pixels);
                save(width, height, pixels, w, h, hdr);
            }
        } finally {
            for (int i = 0; i < keys.length; i++) glPixelStorei(keys[i], saved[i]);
            glBindBuffer(GL_PIXEL_PACK_BUFFER, pbo);
        }
    }

    private static void save(int width, int height, int[] pixels, int exrW, int exrH, float[] data) {
        var dir = Minecraft.getInstance().gameDirectory.toPath().resolve("screenshots/OneMcooInTime");
        var name = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
        writing = true;
        status = "正在写入…";
        Thread.ofPlatform().name("One Mcoo photo writer").start(() -> {
            try {
                Files.createDirectories(dir);
                var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                image.setRGB(0, 0, width, height, pixels, width * (height - 1), -width);
                try (var out = Files.newOutputStream(dir.resolve(name + ".png"), StandardOpenOption.CREATE_NEW)) {
                    ImageIO.write(image, "png", out);
                }
                if (data != null) {
                    Exr.write(dir.resolve(name + ".exr"), exrW, exrH, data);
                    float peak = 0;
                    for (float v : data) if (Float.isFinite(v)) peak = Math.max(peak, v);
                    LOG.info("{} composite5 RGB peak: {}", name, peak);
                }
                status = "已保存 " + name + (data == null ? " PNG" : " EXR + PNG");
            } catch (Exception e) { fail(e); }
            finally { writing = false; }
        });
    }

    private static void fail(Exception e) {
        cancelPending();
        status = "拍摄失败，请查看 latest.log";
        LOG.error("Photo capture failed", e);
    }
}
