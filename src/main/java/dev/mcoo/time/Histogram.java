package dev.mcoo.time;

import com.mojang.blaze3d.opengl.GlTexture;
import net.minecraft.client.Minecraft;
import java.util.Arrays;
import static org.lwjgl.opengl.GL33C.*;

/** Downsample the ungraded Iris display signal before CPU metering. */
final class Histogram {
    final int[] bins = new int[64];
    final int[][] rgb=new int[3][64];
    int neutralK,neutralTint;
    GrayCard card;
    double sceneSpan=Double.NaN;
    private final float[] levels=new float[128*72];
    final java.awt.image.BufferedImage scope=new java.awt.image.BufferedImage(256,128,java.awt.image.BufferedImage.TYPE_INT_RGB);
    private final int[] pixels = new int[128 * 72];
    private final float[] scene=new float[128*72*4];
    private final float[] peaks=new float[128*72];
    boolean linear;
    private int input, output, color;
    long sampled;

    float correction, temperature=5600;
    private final float[] zones=new float[5];
    static final float[] SPOT={.025f,.05f,.1f};
    private boolean lab;
    private float[] measured;
    static float[] sceneLevels(Viewfinder v){
        // Separate meter so a diagnostic frame cannot alter AE or white balance.
        var meter=new Histogram();
        meter.lab=true;
        try{meter.sample(v);return meter.measured;}
        finally{meter.close();}
    }
    private static final double[] DISPLAY_LINEAR=java.util.stream.IntStream.range(0,256)
            .mapToDouble(level->Math.pow(level/255.,2.2)).toArray();
    private void downsample(int texture,int width,int height){
        glBindFramebuffer(GL_READ_FRAMEBUFFER,input);
        glFramebufferTexture2D(GL_READ_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,texture,0);
        glBlitFramebuffer(0,0,width,height,0,0,128,72,GL_COLOR_BUFFER_BIT,GL_LINEAR);
        glBindFramebuffer(GL_READ_FRAMEBUFFER,output);
    }
    private float single;
    float singleReading(Viewfinder v){
        single=Float.NaN;
        sampled=0;
        sample(v);
        return single;
    }
    void sample(Viewfinder v) {
        long now = System.nanoTime();
        if (sampled!=0 && now - sampled < 200_000_000L) return;
        sampled = now;
        if(v.samplingCard())card=null;
        neutralK=0;sceneSpan=Double.NaN;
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
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, output);
            glBindBuffer(GL_PIXEL_PACK_BUFFER, 0);
            for (int key : keys) glPixelStorei(key, 0);
            // Only the digital scopes need the display signal alongside a linear meter.
            int source=v.layers.combined!=0 && !v.anchoringInput()?v.layers.combined:v.capture.base(main.width,main.height);
            boolean film=v.film();
            boolean hdr=source!=0 && Capture.supportsHdr();
            linear=(v.session.ae.signal!=0 || !v.kit.digital()) && hdr;
            boolean readScene=linear || hdr && (lab || v.samplingCard() || v.display==1 || v.awb());
            int scopeMode=v.session.ae.monitor;
            boolean scopes=scopeMode>=4 && scopeMode<=6;
            boolean display=!lab && (!linear || scopes || v.kit.digital() && v.display==1);
            if(display){
                downsample(texture.glId(),main.width,main.height);
                glReadPixels(0,0,128,72,GL_RGBA,GL_UNSIGNED_INT_8_8_8_8_REV,pixels);
                if(scopes)VideoScopes.draw(scope,pixels,scopeMode,main.width/(double)main.height,v.cropRatio());
            }
            if(readScene){
                downsample(source,main.width,main.height);
                glReadPixels(0,0,128,72,GL_RGBA,GL_FLOAT,scene);
            }
            Arrays.fill(bins, 0);
            for(var channel:rgb)Arrays.fill(channel,0);
            double patchR=0,patchG=0,patchB=0;
            int patchCount=0,levelCount=0;
            var patch=readScene && v.samplingCard()?new GrayCard.Sample():null;
            double sum=0, weights=0, cast=0;
            double[] region=new double[5];int[] counts=new int[5];
            int neutrals=0,count=0;
            boolean instant=v.kit.body==CameraKit.Body.INSTANT;
            int mode=instant?0:v.kit.meter;
            double ratio=v.cropRatio();
            double aspect=(double)main.width/main.height;
            for(int i=0;i<pixels.length;i++) {
                double x=(i%128+.5)/128, y=(i/128+.5)/72;
                if (Math.abs(x-.5)*aspect>ratio*.5 || Math.abs(y-.5)*ratio>aspect*.5) continue;
                boolean spot=Math.abs(x-v.session.af.x)*aspect<.055 && Math.abs(y-v.session.af.y)<.055;
                int level=0;
                if(display){
                    int p=pixels[i],red=p&255,green=(p>>8)&255,blue=(p>>16)&255;
                    level=(red*54+green*183+blue*19)>>8;
                    bins[level>>2]++;
                    rgb[0][red>>2]++;rgb[1][green>>2]++;rgb[2][blue>>2]++;
                    if(!readScene){
                        int hi=Math.max(red,Math.max(green,blue)),lo=Math.min(red,Math.min(green,blue));
                        if(spot && lo>10 && hi<249){patchR+=red;patchG+=green;patchB+=blue;patchCount++;}
                        if(level>45 && hi<245 && hi-lo<level*.36){
                            cast+=GrayCard.stops((blue+1.)/(red+1.));neutrals++;
                        }
                    }
                }
                if(readScene){
                    float r=scene[4*i],g=scene[4*i+1],b=scene[4*i+2];
                    if(spot && patch!=null)patch.add(r,g,b);
                    double l=.2126*r+.7152*g+.0722*b;
                    if((lab || v.display==1) && Double.isFinite(l))levels[levelCount++]=(float)Math.max(0,l);
                    if(v.awb() && l>.008 && l<.88 && r>0 && b>0 && Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))<.36*l){
                        cast+=GrayCard.stops((double)b/r);
                        neutrals++;
                    }
                }
                if(lab)continue;
                double dx=(x-(mode==2?v.session.af.x:.5))*aspect, dy=y-(mode==2?v.session.af.y:.5);
                double r=dx*dx+dy*dy;
                float radius=film?SPOT[v.kit.spot]:.05f;
                double frameHeight=Math.min(1,aspect/ratio);
                double weight=mode==2 ? (r<radius*radius*frameHeight*frameHeight?1:0) : mode==1 ? .08+Math.exp(-18*r/(frameHeight*frameHeight)) : 1;
                double luminance=linear?0:DISPLAY_LINEAR[level];
                if(linear) {
                    float redL=scene[4*i],greenL=scene[4*i+1],blueL=scene[4*i+2];
                    float peak=Math.max(redL,Math.max(greenL,blueL));
                    if(!Float.isFinite(redL) || !Float.isFinite(greenL) || !Float.isFinite(blueL))continue;
                    if(!film && !instant && v.session.ae.signal==2)peaks[count++]=peak;
                    luminance=Math.max(0,.2126*redL+.7152*greenL+.0722*blueL);
                }
                if(film && mode==3)peaks[count++]=(float)luminance;
                if(film && mode==4) {
                    int zone=Math.abs(x-.5)*aspect<.17*frameHeight*ratio && Math.abs(y-.5)<.2*frameHeight?0:1+(x>.5?1:0)+(y>.5?2:0);
                    region[zone]+=luminance;counts[zone]++;
                }
                sum+=luminance*weight;weights+=weight;
            }
            if(lab){measured=Arrays.copyOf(levels,levelCount);return;}
            sceneSpan=GrayCard.span(levels,levelCount);
            if(patch!=null){
                card=patch.resolve();
                if(card!=null){neutralK=card.kelvin();neutralTint=card.tint();}
            }else if(patchCount>=6){
                neutralK=(int)Math.clamp(Math.round((5600+3520*Math.log(patchB/patchR)/Math.log(2))/50)*50,2000,12000);
                neutralTint=(int)Math.clamp(Math.round(110*Math.log(patchG/Math.sqrt(patchR*patchB))/Math.log(2)),-15,15);
            }
            if(neutrals>=96) {
                double target=Math.clamp(5600+1600*cast/neutrals,3200,7500);
                temperature+=.18f*(target-temperature);
            }
            if (weights>0) {
                float target=(float)Math.clamp(Math.log(.18/Math.max(.0001,sum/weights))/Math.log(2),-4,4);
                if(film) {
                    target=-stops(sum/weights);
                    if(mode==3 && count>0){
                        Arrays.sort(peaks,0,count);
                        target=Math.min(target,2.2f-stops(peaks[(int)(count*.99)]));
                    }else if(mode==4){
                        for(int i=0;i<5;i++)zones[i]=stops(counts[i]>0?region[i]/counts[i]:sum/weights);
                        target=-.5f*zones[0]-.125f*(zones[1]+zones[2]+zones[3]+zones[4]);
                    }
                    target=Math.clamp(target,-8f,8f);
                }
                if(instant)target=(float)Math.clamp(Math.log(.18/Math.max(.0001,sum/weights))/Math.log(2),-8,9);
                if(!film && !instant && linear && v.session.ae.signal==2 && count>0) {
                    Arrays.sort(peaks,0,count);
                    double high=peaks[(int)((count-1)*.995)];
                    target=(float)Math.min(target,Math.clamp(Math.log(.95/Math.max(.0001,high))/Math.log(2),-4,4));
                }
                if(linear && v.kit.digital())target=Math.clamp(target-v.calibration()/3f,-4,4);
                var job=v.capture.drive();
                float response=job!=null && job.autoMeter ? switch(v.session.timing.ae) {case 1 -> .08f; case 3 -> .75f; default -> .35f;} : .35f;
                if(film && v.handMeter.requested)single=target;
                else correction+=response*(target-correction);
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

    private static float stops(double light){return (float)(Math.log(Math.max(.00001,light)/.18)/Math.log(2));}
    void close() {
        if (input == 0) return;
        glDeleteFramebuffers(input); glDeleteFramebuffers(output); glDeleteRenderbuffers(color);
        input = output = color = 0;
    }
}
