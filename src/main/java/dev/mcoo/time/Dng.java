package dev.mcoo.time;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.format.DateTimeFormatter;
import java.util.TreeMap;

/** Classic TIFF: RGB thumbnail in IFD0 and one uncompressed LinearRaw or CFA SubIFD. */
final class Dng {
    private static final int BYTE = 1, ASCII = 2, SHORT = 3, LONG = 4, RATIONAL = 5, SRATIONAL = 10;
    private static final String MODEL = "One Mcoo in Time";
    private record Tag(int type, int count, byte[] data) {}

    private static ByteBuffer bytes(int n) {
        return ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static class Directory {
        final TreeMap<Integer, Tag> tags = new TreeMap<>();
        Directory() {}

        Directory(int width, int height, boolean raw) {
            int bits = raw ? 16 : 8;
            put(254, LONG, raw ? 0 : 1);
            put(256, LONG, width);
            put(257, LONG, height);
            put(258, SHORT, bits, bits, bits);
            put(259, SHORT, 1);
            put(262, SHORT, raw ? 34892 : 2);
            put(273, LONG, 0); // strip offset, patched after layout
            put(277, SHORT, 3);
            put(278, LONG, height);
            put(279, LONG, Math.multiplyExact(Math.multiplyExact(width, height), bits / 8 * 3));
            put(284, SHORT, 1);
        }

        void text(int id, String value) {
            byte[] data = (value + '\0').getBytes(StandardCharsets.US_ASCII);
            tags.put(id, new Tag(ASCII, data.length, data));
        }

        void put(int id, int type, int... values) {
            int size = type == BYTE ? 1 : type == SHORT ? 2 : 4;
            var data = bytes(values.length * size);
            for (int value : values) {
                if (size == 1) data.put((byte) value);
                else if (size == 2) data.putShort((short) value);
                else data.putInt(value);
            }
            int count = type == RATIONAL || type == SRATIONAL ? values.length / 2 : values.length;
            tags.put(id, new Tag(type, count, data.array()));
        }

        private static int aligned(int n) { return (n + 3) & ~3; }

        int size() {
            int length = aligned(6 + 12 * tags.size());
            for (var tag : tags.values()) if (tag.data.length > 4) length += aligned(tag.data.length);
            return length;
        }

        void write(ByteBuffer out) {
            int extra = out.position() + aligned(6 + 12 * tags.size());
            out.putShort((short) tags.size());
            for (var entry : tags.entrySet()) {
                var tag = entry.getValue();
                out.putShort(entry.getKey().shortValue()).putShort((short) tag.type).putInt(tag.count);
                if (tag.data.length <= 4) {
                    out.put(tag.data).position(out.position() + 4 - tag.data.length);
                } else {
                    out.putInt(extra).put(extra, tag.data);
                    extra += aligned(tag.data.length);
                }
            }
            out.putInt(0).position(extra);
        }
    }

    // One uncompressed RGB strip. Leave ICC unspecified for camera Log data.
    static byte[] logHeader(int width,int height,String description){
        var image=new Directory(width,height,true);
        image.put(262,SHORT,2);
        image.put(274,SHORT,1);
        image.text(270,description);
        image.text(305,MODEL);
        int start=8+image.size();
        image.put(273,LONG,start);
        var header=bytes(start).putInt(0x002a4949).putInt(8);
        image.write(header);
        return header.array();
    }

    private static Directory details(Shot shot) {
        Directory d=new Directory();
        d.put(33434,RATIONAL,(int)Math.round(shot.seconds()*1_000_000),1_000_000);
        d.put(33437,RATIONAL,Math.round(100*shot.aperture()),100);
        d.put(34855,SHORT,Math.min(65535,shot.iso()));
        d.put(34864,SHORT,3);
        d.put(34867,LONG,shot.iso());
        d.text(36867,shot.time().format(DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")));
        d.put(37380,SRATIONAL,shot.thirds(),3);
        d.put(37385,SHORT,shot.flashed()?1:0);
        d.put(37386,RATIONAL,Math.round(shot.mm()*100),100);
        d.put(41987,SHORT,shot.awb()?0:1);
        d.text(42036,shot.lens());
        return d;
    }
    static byte[] metadata(Shot shot) {
        Directory main=new Directory(),exif=details(shot);
        main.text(271,"Mcoo");main.text(272,MODEL);main.text(270,shot.caption());
        main.put(34665,LONG,0);main.put(34665,LONG,8+main.size());
        var out=bytes(8+main.size()+exif.size()).putInt(0x002a4949).putInt(8);
        main.write(out);exif.write(out);
        return out.array();
    }
    static void write(Path file, int width, int height, float[] rgb, Shot shot,float tint) throws IOException {
        if (width <= 0 || height <= 0 || rgb.length != 3L * width * height) throw new IllegalArgumentException();
        // Keep a single scale for all channels. The next whole stop fits the brightest sample.
        double range = 1;
        for (float value : rgb) {
            if (!Float.isFinite(value)) continue;
            while (value > range) range *= 2;
        }
        writeImage(file,width,height,shot,rgb,null,range,tint);
    }

    static void writeBayer(Path file,int width,int height,short[] sites,BayerSensor sensor,Shot shot,float tint)throws IOException{
        if(sites==null || sites.length!=(long)width*height)throw new IllegalArgumentException("Invalid Bayer data");
        writeImage(file,width,height,shot,null,sites,sensor.range,tint);
    }
    private static void writeImage(Path file,int width,int height,Shot shot,float[] rgb,short[] sites,double range,float tint)throws IOException{
        boolean cfa=sites!=null;
        String model=cfa?BayerSensor.MODEL:MODEL;
        int step = Math.max(1, (Math.max(width, height) + 255) / 256);
        int tw = Math.max(1, width / step), th = Math.max(1, height / step);
        var preview = new Directory(tw, th, false);
        preview.text(271, "Mcoo");
        preview.text(272, model);
        preview.put(274, SHORT, 1);
        preview.text(305, MODEL);
        preview.text(306, shot.time().format(DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss")));
        preview.text(270,shot.caption()+(shot.hdrInput().isEmpty()?"":" | OMT "+shot.hdrInput()));
        Directory exif=details(shot);
        preview.put(34665,LONG,0);
        preview.put(330, LONG, 0);
        preview.put(50706, BYTE, 1, 4, 0, 0);
        preview.put(50707, BYTE, 1, 1, 0, 0);
        preview.text(50708, model);
        // ColorMatrix1 maps XYZ D65 to the assumed linear sRGB primaries, not the inverse.
        preview.put(50721, SRATIONAL, 3240454,1000000, -1537139,1000000, -498531,1000000,
                -969266,1000000, 1876011,1000000, 41556,1000000, 55643,1000000, -204026,1000000, 1057225,1000000);
        var balance=new RawBalance(shot.kelvin(),tint);
        preview.put(50728,RATIONAL,balance.neutral(cfa));
        if(cfa)preview.put(50730,SRATIONAL,(int)Math.round(1e6*Math.log(range)/Math.log(2)),1000000);
        else preview.put(50730,SRATIONAL,Math.getExponent(range),1);
        preview.put(50778, SHORT, 21);
        var raw = new Directory(width, height, true);
        raw.put(50714, SHORT, 0, 0, 0);
        raw.put(50717, LONG, 65535, 65535, 65535);
        raw.put(50718, RATIONAL, 1,1, 1,1);
        raw.put(50719, LONG, 0, 0);
        raw.put(50720, LONG, width, height);
        BayerImage mosaic=null;
        if(cfa){
            preview.put(50721,SRATIONAL,BayerSensor.matrix());
            raw.put(258,SHORT,16); // uint16 storage, 14 significant bits
            raw.put(262,SHORT,32803);
            raw.put(277,SHORT,1);
            raw.put(279,LONG,Math.multiplyExact(sites.length,2));
            raw.put(33421,SHORT,2,2);raw.put(33422,BYTE,0,1,1,2);
            raw.put(50710,BYTE,0,1,2);raw.put(50711,SHORT,1);
            raw.put(50713,SHORT,1,1);raw.put(50714,SHORT,BayerSensor.BLACK);
            raw.put(50717,LONG,BayerSensor.WHITE);
            raw.put(50829,LONG,0,0,height,width);
            mosaic=new BayerImage(java.nio.ShortBuffer.wrap(sites),width,height,range);
        }

        int exifIfd=8+preview.size(),rawIfd=exifIfd+exif.size(),thumbnail=rawIfd+raw.size();
        preview.put(34665,LONG,exifIfd);
        int start = Directory.aligned(thumbnail + tw * th * 3);
        preview.put(330, LONG, rawIfd);
        preview.put(273, LONG, thumbnail);
        raw.put(273, LONG, start);
        var header = bytes(start).putInt(0x002a4949).putInt(8);
        preview.write(header);
        exif.write(header);
        raw.write(header);
        double[] sample=new double[3];
        double[] gains=balance.gains();
        for (int y = 0; y < th; y++) {
            for (int x = 0; x < tw; x++) {
                int p = ((height - 1 - y * step) * width + x * step) * 3;
                if(cfa)mosaic.pixel(x*step,y*step,sample);
                for (int c = 0; c < 3; c++) {
                    double v = Math.max(0,(cfa?sample[c]:rgb[p + c])*gains[c]);
                    if(!Double.isFinite(v))v=0;
                    header.put((byte) Math.round(255 * Math.pow(v / (1 + v), 1 / 2.2)));
                }
            }
        }
        try (var out = new BufferedOutputStream(Files.newOutputStream(file, StandardOpenOption.CREATE_NEW))) {
            out.write(header.array());
            if(cfa){
                var row=bytes(width*2);var shorts=row.asShortBuffer();
                for(int y=0;y<height;y++){
                    shorts.clear().put(sites,y*width,width);
                    out.write(row.array());
                }
                return;
            }
            var row = bytes(width * 6);
            for (int y = height - 1; y >= 0; y--) {
                row.clear();
                for (int i = y * width * 3; i < (y + 1) * width * 3; i++) {
                    float v = rgb[i];
                    row.putShort((short) (Float.isFinite(v) && v > 0 ? Math.round(v * 65535.0 / range) : 0));
                }
                out.write(row.array());
            }
        }
    }
}
