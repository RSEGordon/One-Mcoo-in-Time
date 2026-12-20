package dev.mcoo.time;

import com.mojang.blaze3d.opengl.GlTexture;
import net.minecraft.client.Minecraft;
import java.util.Arrays;
import static org.lwjgl.opengl.GL33C.*;

/** Downsample the ungraded Iris display signal before CPU metering. */
final class Histogram {
    final int[] bins = new int[64];
    private final int[] pixels = new int[128 * 72];
    private final float[] scene=new float[128*72*4];
    private final float[] peaks=new float[128*72];
    boolean linear;
    private int input, output, color;
    long sampled;

    float correction, temperature=5600;
    void sample(Viewfinder v) {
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
                glRenderbufferStorage(GL_RENDERBUFFER, GL_RGBA16F, 128, 72);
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
            int source=v.layers.combined!=0?v.layers.combined:Capture.base(main.width,main.height);
            linear=v.ae.signal!=0 && source!=0 && Capture.supportsHdr();
            if(linear) {
                glBindFramebuffer(GL_READ_FRAMEBUFFER,input);
                glFramebufferTexture2D(GL_READ_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,source,0);
                glBlitFramebuffer(0,0,main.width,main.height,0,0,128,72,GL_COLOR_BUFFER_BIT,GL_LINEAR);
                glBindFramebuffer(GL_READ_FRAMEBUFFER,output);
                glReadPixels(0,0,128,72,GL_RGBA,GL_FLOAT,scene);
            }
            Arrays.fill(bins, 0);
            double sum=0, weights=0, cast=0;
            int neutrals=0,count=0;
            int mode=v.kit.meter;
            double ratio=v.cropRatio();
            double aspect=(double)main.width/main.height;
            for(int i=0;i<pixels.length;i++) {
                double x=(i%128+.5)/128, y=(i/128+.5)/72;
                if (Math.abs(x-.5)*aspect>ratio*.5 || Math.abs(y-.5)*ratio>aspect*.5) continue;
                int p=pixels[i];
                int level=((p&255)*54+((p>>8)&255)*183+((p>>16)&255)*19)>>8;
                bins[level>>2]++;
                int red=p&255, green=(p>>8)&255, blue=(p>>16)&255;
                int hi=Math.max(red,Math.max(green,blue)),lo=Math.min(red,Math.min(green,blue));
                if(level>45 && hi<245 && hi-lo<level*.36) {
                    cast+=Math.log((blue+1.)/(red+1.))/Math.log(2);
                    neutrals++;
                }
                double dx=(x-(mode==2?v.af.x:.5))*aspect, dy=y-(mode==2?v.af.y:.5);
                double r=dx*dx+dy*dy;
                double weight=mode==2 ? (r<.0025?1:0) : mode==1 ? .08+Math.exp(-18*r) : 1;
                double luminance=Math.pow(level/255.,2.2);
                if(linear) {
                    float redL=scene[4*i],greenL=scene[4*i+1],blueL=scene[4*i+2];
                    float peak=Math.max(redL,Math.max(greenL,blueL));
                    if(!Float.isFinite(peak))continue;
                    peaks[count++]=peak;
                    luminance=Math.max(0,.2126*redL+.7152*greenL+.0722*blueL);
                }
                sum+=luminance*weight;weights+=weight;
            }
            if(neutrals>=96) {
                double target=Math.clamp(5600+1600*cast/neutrals,3200,7500);
                temperature+=.18f*(target-temperature);
            }
            if (weights>0) {
                float target=(float)Math.clamp(Math.log(.18/Math.max(.0001,sum/weights))/Math.log(2),-4,4);
                if(linear && v.ae.signal==2 && count>0) {
                    Arrays.sort(peaks,0,count);
                    double high=peaks[(int)((count-1)*.995)];
                    target=(float)Math.min(target,Math.clamp(Math.log(.95/Math.max(.0001,high))/Math.log(2),-4,4));
                }
                if(linear)target=Math.clamp(target-v.calibration()/3f,-4,4);
                var job=Capture.drive();
                float response=job!=null && job.autoMeter ? switch(v.timing.ae) {case 1 -> .08f; case 3 -> .75f; default -> .35f;} : .35f;
                correction+=response*(target-correction);
            }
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
