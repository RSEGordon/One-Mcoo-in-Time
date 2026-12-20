package dev.mcoo.time;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** .cube is red-fastest, matching OpenGL's x,y,z layout. One-dimensional curves use a single row. */
record CubeLut(int size, boolean volume, float[] min, float[] max, float[] data) {
    static CubeLut read(Path file) throws IOException {
        if (Files.size(file) > 24L * 1024 * 1024) throw new IOException("LUT too large");
        float[] lo = {0,0,0}, hi = {1,1,1}, data = null;
        boolean volume = false;
        int size = 0, index = 0;
        try (var reader = Files.newBufferedReader(file)) {
            String line;
            while ((line = reader.readLine()) != null) {
                int comment = line.indexOf('#');
                line = (comment < 0 ? line : line.substring(0, comment)).replace("\ufeff", "").trim();
                if (line.isEmpty()) continue;
                String[] parts = line.split("\\s+");
                String key = parts[0].toUpperCase(Locale.ROOT);
                switch (key) {
                    case "TITLE" -> { }
                    case "LUT_3D_SIZE", "LUT_1D_SIZE" -> {
                        if (data != null || parts.length != 2) throw new IOException("Expected one LUT");
                        volume = key.equals("LUT_3D_SIZE");
                        size = Integer.parseInt(parts[1]);
                        if (size < 2 || size > (volume ? 65 : 16384)) throw new IOException("Unsupported LUT size");
                        data = new float[3 * (volume ? size * size * size : size)];
                    }
                    case "DOMAIN_MIN", "DOMAIN_MAX" -> {
                        if (parts.length != 4) throw new IOException("Invalid input domain");
                        for (int i=0; i<3; i++) (key.endsWith("MIN") ? lo : hi)[i] = number(parts[i+1]);
                    }
                    case "LUT_3D_INPUT_RANGE", "LUT_1D_INPUT_RANGE" -> {
                        if (parts.length != 3) throw new IOException("Invalid input range");
                        java.util.Arrays.fill(lo, number(parts[1]));
                        java.util.Arrays.fill(hi, number(parts[2]));
                    }
                    default -> {
                        if (parts.length != 3 || data == null || index >= data.length) throw new IOException("Invalid LUT row");
                        for (String s : parts) data[index++] = number(s);
                    }
                }
            }
        } catch (NumberFormatException e) { throw new IOException("Invalid LUT number", e); }
        if (data == null || index != data.length) throw new IOException("Incomplete LUT");
        for (int i=0; i<3; i++) if (hi[i] <= lo[i]) throw new IOException("Empty domain");
        return new CubeLut(size, volume, lo, hi, data);
    }

    private static float number(String s) throws IOException {
        float value = Float.parseFloat(s);
        if (!Float.isFinite(value)) throw new IOException("Nonfinite value");
        return value;
    }
}
