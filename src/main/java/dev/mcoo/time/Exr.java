package dev.mcoo.time;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** OpenEXR v2, uncompressed planar FLOAT scanlines. Input is bottom-up interleaved RGB. */
final class Exr {
    private static ByteBuffer buffer(int bytes) {
        return ByteBuffer.allocate(bytes).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static void string(ByteBuffer out, String value) {
        out.put(value.getBytes(java.nio.charset.StandardCharsets.US_ASCII)).put((byte) 0);
    }

    private static void attribute(ByteBuffer out, String name, String type, byte[] bytes) {
        string(out, name);
        string(out, type);
        out.putInt(bytes.length).put(bytes);
    }

    static void write(Path file, int width, int height, float[] rgb,Shot shot,float tint) throws IOException {
        if(width<=0 || height<=0 || rgb.length!=3L*width*height)throw new IllegalArgumentException();
        String caption=shot.caption();
        var header = buffer(1024+caption.length()).putInt(20000630).putInt(2);
        attribute(header,"comments","string",caption.getBytes(StandardCharsets.US_ASCII));
        if(!shot.hdrInput().isEmpty())attribute(header,"omtInput","string",shot.hdrInput().getBytes(StandardCharsets.US_ASCII));
        attribute(header,"omtWhiteBalance","v2f",buffer(8).putFloat(shot.kelvin()).putFloat(tint).array());
        attribute(header,"expTime","float",buffer(4).putFloat((float)shot.seconds()).array());
        attribute(header,"isoSpeed","float",buffer(4).putFloat(shot.iso()).array());
        attribute(header,"aperture","float",buffer(4).putFloat(shot.aperture()).array());
        attribute(header,"omtFocalLengthMm","float",buffer(4).putFloat(shot.mm()).array());
        attribute(header,"omtExposureBiasEV","float",buffer(4).putFloat(shot.thirds()/3f).array());
        var channels = buffer(55);
        for (String name : new String[]{"B", "G", "R"}) {
            string(channels, name);
            channels.putInt(2).putInt(0).putInt(1).putInt(1);
        }
        attribute(header, "channels", "chlist", channels.array());
        attribute(header, "compression", "compression", new byte[1]);
        byte[] window = buffer(16).putLong(0).putInt(width - 1).putInt(height - 1).array();
        attribute(header, "dataWindow", "box2i", window);
        attribute(header, "displayWindow", "box2i", window);
        attribute(header, "lineOrder", "lineOrder", new byte[1]);
        // Same linear Rec.709 / D65 working primaries as the DNG matrix.
        attribute(header,"chromaticities","chromaticities",buffer(32)
                .putFloat(.64f).putFloat(.33f).putFloat(.30f).putFloat(.60f)
                .putFloat(.15f).putFloat(.06f).putFloat(.3127f).putFloat(.3290f).array());
        byte[] one = buffer(4).putFloat(1).array();
        attribute(header, "pixelAspectRatio", "float", one);
        attribute(header, "screenWindowCenter", "v2f", new byte[8]);
        attribute(header, "screenWindowWidth", "float", one);
        header.put((byte) 0);

        var row = buffer(8 + width * 12);
        var offsets = buffer(8 * height);
        long start = header.position() + offsets.capacity();
        for (int y = 0; y < height; y++) offsets.putLong(start + (long) y * row.capacity());
        try (var out = new BufferedOutputStream(Files.newOutputStream(file, StandardOpenOption.CREATE_NEW))) {
            out.write(header.array(), 0, header.position());
            out.write(offsets.array());
            for (int y = 0; y < height; y++) {
                row.clear().putInt(y).putInt(width * 12);
                int base = (height - 1 - y) * width * 3;
                for (int c = 2; c >= 0; c--)
                    for (int x = 0; x < width; x++) {
                        float v=rgb[base+3*x+c];
                        row.putFloat(Float.isFinite(v)?v:0);
                    }
                out.write(row.array());
            }
        }
    }
}
