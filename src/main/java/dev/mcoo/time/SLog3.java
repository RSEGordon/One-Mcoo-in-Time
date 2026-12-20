package dev.mcoo.time;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** S-Log3 code values with S-Gamut3.Cine primaries, assuming linear Rec.709 / D65 scene RGB. */
final class SLog3 {
    private static final double TOE = 171.2102946929;
    private static final short[] TABLE = table();

    // FFmpeg maps full RGB to 10-bit legal YUV. Undo this scale first so a neutral
    // patch is actually written as 95 (black), 420 (18% gray), or 598 (90% white).
    private static short[] table() {
        short[] result = new short[65536];
        for (int i=0;i<result.length;i++) {
            double x=i/65535.0;
            double linear=20*x*x;
            double code=linear<.01125 ? 95+linear*(TOE-95)/.01125 : 420+261.5*Math.log10((linear+.01)/.19);
            result[i]=(short)Math.round(Math.clamp((code-64)/876,0,1)*65535);
        }
        return result;
    }

    private static void put(float x,byte[] bytes,int offset) {
        int i=(int)(Math.sqrt(Math.clamp(x,0f,20f)*.05)*65535+.5);
        int sample=TABLE[i];
        bytes[offset]=(byte)sample;
        bytes[offset+1]=(byte)(sample>>>8);
    }

    static void encode(float r,float g,float b,byte[] bytes,int offset) {
        put(.64567948f*r+.25911455f*g+.09520598f*b,bytes,offset);
        put(.08753000f*r+.75969956f*g+.15277045f*b,bytes,offset+2);
        put(.03695742f*r+.12928090f*g+.83376167f*b,bytes,offset+4);
    }

    private static double decode(double y) {
        double code=64+876*y;
        return code<TOE ? .01125*(code-95)/(TOE-95) : .19*Math.pow(10,(code-420)/261.5)-.01;
    }

    private static float display(double x) {
        x=Math.max(0,x);
        // Soft shoulder, then encode for an SDR display.
        return (float)Math.pow(x/(1+x),1/2.4);
    }

    static void writePresets(Path dir) throws IOException {
        Files.createDirectories(dir);
        double[] axis = new double[33];
        for (int i=0;i<axis.length;i++) axis[i]=decode(i/32.0);
        for (String look : new String[]{"Neutral","Cinema","Chrome"}) {
            Path path=dir.resolve("OMIT_SLog3_Cine_to_709_"+look+"_v1.cube");
            if (Files.exists(path)) continue;
            Path temp=Files.createTempFile(dir,"preset-",".tmp");
            try {
                try (var out=Files.newBufferedWriter(temp,StandardOpenOption.TRUNCATE_EXISTING)) {
                    out.write("TITLE \"One Mcoo S-Log3 Cine to Rec709 - "+look+"\"\nLUT_3D_SIZE 33\n");
                    for (double b:axis) for (double g:axis) for (double r:axis) {
                        double red=1.62694741*r-.54013855*g-.08680888*b;
                        double green=-.17851555*r+1.41794094*g-.23942541*b;
                        double blue=-.04443611*r-.19591996*g+1.24035609*b;
                        double l=.2126*red+.7152*green+.0722*blue;
                        if (look.equals("Cinema")) {
                            red=(.88*red+.12*l)*1.08+.002;
                            green=(.88*green+.12*l)*.97+.007;
                            blue=(.88*blue+.12*l)*.86+.016;
                        } else if (look.equals("Chrome")) {
                            red=1.28*red-.18*l-.008;
                            green=1.28*green-.18*l-.008;
                            blue=1.28*blue-.18*l-.008;
                        }
                        out.write(display(red)+" "+display(green)+" "+display(blue)+"\n");
                    }
                }
                Files.move(temp,path);
            } finally { Files.deleteIfExists(temp); }
        }
    }
}
