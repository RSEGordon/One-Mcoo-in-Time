package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import org.slf4j.LoggerFactory;
import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/** 30 Hz scene capture. Only the worker writes to FFmpeg; the render thread never waits on the pipe. */
final class LogRecorder {
    private static final int FPS = 30;
    private static final double LOG_RANGE = Math.log1p(64 * 16);
    private static class Encoder { static final int[] CURVE = curve(); }
    private record Frame(long index, float[] rgb) {}
    private final ArrayBlockingQueue<Frame> queue = new ArrayBlockingQueue<>(2);
    private final Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("videos/OneMcooInTime");
    private final String name = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS"));
    private int width, height;
    private long start, next;
    private volatile boolean stopped;
    static volatile boolean finishing;

    private long index() { return (System.nanoTime() - start) * FPS / 1_000_000_000L; }
    boolean ready() { return !stopped && queue.remainingCapacity() > 0 && (width == 0 || index() >= next); }
    boolean stopped() { return stopped; }

    String label() {
        long seconds = width == 0 ? 0 : index() / FPS;
        return String.format(Locale.ROOT, "REC  %02d:%02d  M-LOG", seconds / 60, seconds % 60);
    }

    void submit(int w, int h, float[] rgb) {
        if (stopped) return;
        if (width == 0) {
            width = w;
            height = h;
            start = System.nanoTime();
            Thread.ofPlatform().name("One Mcoo ProRes").start(this::encode);
        } else if (width != w || height != h) {
            stop();
            return;
        }
        long frame = index();
        if (queue.offer(new Frame(frame, rgb))) next = frame + 1;
    }

    void stop() {
        if (stopped) return;
        finishing = width != 0;
        Capture.status = finishing ? "正在封装视频…" : "未收到 HDR 视频帧";
        stopped = true;
    }

    private void encode() {
        Process process = null;
        try {
            Files.createDirectories(dir);
            Path movie = dir.resolve(name + ".mov");
            process = new ProcessBuilder("ffmpeg", "-hide_banner", "-loglevel", "error", "-n",
                    "-f", "rawvideo", "-pixel_format", "rgb48le", "-video_size", width + "x" + height,
                    "-framerate", String.valueOf(FPS), "-i", "pipe:0", "-an",
                    "-vf", "pad=ceil(iw/2)*2:ceil(ih/2)*2,scale=out_color_matrix=bt709:out_range=tv",
                    "-c:v", "prores_ks", "-profile:v", "3", "-pix_fmt", "yuv422p10le",
                    "-colorspace", "bt709", "-color_primaries", "bt709", movie.toString())
                    .redirectError(dir.resolve(name + ".log").toFile()).start();
            writeLut(dir.resolve(name + "_M-Log_to_sRGB.cube"));
            writeBridge(dir.resolve(name + "_M-Log_to_SLog3_Cine_approx.cube"));
            byte[] packed = new byte[width * height * 6];
            long count = 0;
            try (var pipe = new BufferedOutputStream(process.getOutputStream())) {
                while (!stopped || !queue.isEmpty()) {
                    Frame frame = queue.poll(100, TimeUnit.MILLISECONDS);
                    if (frame == null) continue;
                    // Repeat the preceding image for missed slots, rather than speeding up the clip.
                    if (frame.index - count > 5L * FPS) throw new IOException("Capture stalled for over five seconds");
                    while (count > 0 && count < frame.index) { pipe.write(packed); count++; }
                    pack(frame.rgb, packed);
                    pipe.write(packed);
                    count++;
                }
            }
            if (!process.waitFor(30, TimeUnit.SECONDS) || process.exitValue() != 0)
                throw new IOException("FFmpeg did not finalize " + movie);
            Capture.status = "已保存 " + movie.getFileName();
            LoggerFactory.getLogger("OneMcooInTime").info("M-Log: {} frames -> {}", count, movie);
        } catch (Exception e) {
            Capture.status = process == null ? "无法启动 FFmpeg，请检查 PATH 和写入权限" : "录制中断，请查看日志";
            LoggerFactory.getLogger("OneMcooInTime").error("M-Log recording failed", e);
        } finally {
            stopped = true;
            if (process != null && process.isAlive()) process.destroyForcibly();
            queue.clear();
            finishing = false;
        }
    }

    // Dense samples in shadows, coarser in highlights. Full-range RGB is converted to legal YUV by FFmpeg.
    private static int[] curve() {
        int[] values = new int[16 * 65536 + 1];
        for (int i = 0; i < values.length; i++)
            values[i] = (int) Math.round(65535 * Math.log1p(i / 1024.0) / LOG_RANGE);
        return values;
    }

    private void pack(float[] rgb, byte[] bytes) {
        int[] curve = Encoder.CURVE;
        int dst = 0;
        for (int y = height - 1; y >= 0; y--) {
            for (int i = y * width * 3; i < (y + 1) * width * 3; i++) {
                int value = curve[Math.clamp(Math.round(rgb[i] * 65536), 0, curve.length - 1)];
                bytes[dst++] = (byte) value;
                bytes[dst++] = (byte) (value >>> 8);
            }
        }
    }

    private static void writeLut(Path path) throws IOException {
        try (var out = Files.newBufferedWriter(path, StandardOpenOption.CREATE_NEW)) {
            out.write("TITLE \"M-Log v1 to sRGB - soft shoulder\"\nLUT_1D_SIZE 4096\n");
            for (int i = 0; i < 4096; i++) {
                double x = Math.expm1(LOG_RANGE * i / 4095.0) / 64;
                double y = x / (1 + x);
                String v = Double.toString(y < .0031308 ? y * 12.92 : 1.055 * Math.pow(y, 1 / 2.4) - .055);
                out.write(v + " " + v + " " + v + "\n");
            }
        }
    }

    // Assumes the pack uses linear Rec.709 primaries. The next LUT must expect
    // S-Gamut3.Cine / S-Log3 full normalized code values, not display RGB.
    private static void writeBridge(Path path) throws IOException {
        double[] x = new double[33];
        for (int i=0;i<x.length;i++) x[i]=Math.expm1(LOG_RANGE*i/32.0)/64;
        try (var out=Files.newBufferedWriter(path,StandardOpenOption.CREATE_NEW)) {
            out.write("TITLE \"M-Log v1 to S-Gamut3.Cine S-Log3 (approximate)\"\nLUT_3D_SIZE 33\n");
            for (double b:x) for (double g:x) for (double r:x) {
                float red=slog(.64567948*r+.25911455*g+.09520598*b);
                float green=slog(.08753000*r+.75969956*g+.15277045*b);
                float blue=slog(.03695742*r+.12928090*g+.83376167*b);
                out.write(red+" "+green+" "+blue+"\n");
            }
        }
    }

    private static float slog(double linear) {
        double code = linear < .01125 ? 95 + linear * (171.2102946929 - 95) / .01125
                : 420 + 261.5 * Math.log10((linear + .01) / .19);
        return (float)(code/1023);
    }
}
