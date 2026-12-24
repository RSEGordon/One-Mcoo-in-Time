package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import java.nio.file.*;
import java.util.*;
import static org.lwjgl.opengl.GL33C.*;

/** Never shipped in the mod. Sample both branches in the same frame at the real composite5 draw. */
public final class InputChart {
    private static int ticks;
    private static boolean done,patched;
    private static final int[] RGB={0x204080,0x148866,0x923531,0xd5804c,0xf3c090,0x835d94,0x31c8dd,0xcd3580,
            0xc52525,0x22c52d,0x2626cc,0xc5c52d,0x22c5c5,0xc52dc5,0x356443,0x712935,
            0x333333,0x555555,0x777777,0x999999,0xcccccc,0xfefefe,0x516d92,0x986848};
    static double[] target(int i){
        double[] c=new double[3];
        for(int k=0;k<3;k++){
            if(i>=24)c[k]=i==24?0:Math.scalb(.18,i-38);
            else{
                double u=((RGB[i]>>(16-8*k))&255)/255.;
                c[k]=u<=.04045?u/12.92:Math.pow((u+.055)/1.055,2.4);
            }
        }
        return c;
    }
    public static String patch(String source){
        var m=java.util.regex.Pattern.compile("color\\s*=\\s*pow\\s*\\(\\s*color\\s*,\\s*vec3\\s*\\(\\s*2[.]2\\s*\\)\\s*\\)\\s*;").matcher(source);
        if(!m.find())throw new AssertionError("No composite1 insertion point");
        int end=m.end();
        var add=java.util.regex.Pattern.compile("color\\s*\\+=\\s*volumetricEffect\\s*[.]\\s*rgb\\s*;").matcher(source);
        if(add.find(end))end=add.end();
        var code=new StringBuilder("\nint omtCell=int(texCoord.x*8.0)+8*int(texCoord.y*6.0);\n");
        for(int i=0;i<48;i++){
            double[] c=target(i);
            code.append(String.format(Locale.ROOT,"if(omtCell==%d)color=vec3(%.10f,%.10f,%.10f);\n",i,c[0],c[1],c[2]));
        }
        patched=true;
        return source.substring(0,end)+code+source.substring(end);
    }
    private static Viewfinder finder;
    private static InputProfile testProfile;
    private static int initialLevel;
    private static boolean initialMode;
    public static void tick(Minecraft mc){
        ticks++;
        if(ticks==45){
            mc.setScreenAndShow(finder=new Viewfinder());
            finder.changeBody(CameraKit.Body.DIGITAL);
            finder.session.ae.mode=Exposure.Mode.M;
            finder.display=1;
            finder.session.timing.aspect=3; // Exclude the all-black left column from P1.
            finder.session.af.manualDistance(5);
            finder.session.af.touch(5.5f/8,4.5f/6);
            testProfile=IrisReplay.profile();
            initialMode=testProfile.reference();testProfile.reference(true);
            initialLevel=testProfile.level();testProfile.level(0);
        }
        if(ticks==60)finder.greyCard(testProfile);
        if(ticks==70){
            if(Math.abs(testProfile.level()-1000)>100 || !Double.isFinite(finder.histogram.sceneSpan))
                throw new AssertionError("Card EV "+testProfile.level()+" span "+finder.histogram.sceneSpan);
            finder.greyCard(testProfile);
        }
        if(ticks==80){
            var card=finder.histogram.card;
            if(card==null || Math.abs(card.level()-.18)>.001 || Math.abs(testProfile.level()-1000)>100)
                throw new AssertionError("Recalibration drift "+card+" "+testProfile.level());
            System.out.println("STABLE card "+card+" input "+testProfile.level()+" span "+finder.histogram.sceneSpan);
            testProfile.level(initialLevel);testProfile.reference(initialMode);
            finder.session.timing.aspect=0;
            finder.onClose();
        }
        if(ticks==100){
            if(!patched || !done)throw new AssertionError("Input probe unavailable");
            System.out.println("STABLE done");mc.stop();
        }
    }
    public static void read(int mode,int count,int type,long offset){
        if(ticks<85 || done || !patched)return;
        int program=glGetInteger(GL_CURRENT_PROGRAM),capture=glGetUniformLocation(program,"mcooCapture");
        if(capture<0)return;
        var profile=IrisReplay.profile();
        boolean old=profile.reference();
        profile.reference(true);int saved=profile.level();
        int read=glGetInteger(GL_READ_FRAMEBUFFER_BINDING),pack=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
        int[] keys={GL_PACK_SKIP_PIXELS,GL_PACK_SKIP_ROWS,GL_PACK_ROW_LENGTH,GL_PACK_SWAP_BYTES,GL_PACK_ALIGNMENT};
        int[] state=Arrays.stream(keys).map(k->glGetInteger(k)).toArray();
        int scatter=glGetUniformLocation(program,"mcooScatter");
        float prior=scatter<0?0:glGetUniformf(program,scatter);
        glUniform1f(scatter,0); // Reproducible bare-lens baseline, independent of the last finder settings.
        var csv=new StringBuilder("branch,cell,R,G,B,r,g,b\n");
        try(var replay=new IrisReplay()){
            glBindBuffer(GL_PIXEL_PACK_BUFFER,0);
            for(int key:keys)glPixelStorei(key,key==GL_PACK_ALIGNMENT?1:0);
            for(String branch:List.of("original","reference","plus1")){
                profile.reference(!branch.equals("original"));profile.level(branch.equals("plus1")?1000:0);
                replay.replay((texture,w,h)->{
                    glBindFramebuffer(GL_READ_FRAMEBUFFER,glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING));
                    float[] samples=new float[9*9*4];
                    for(int i=0;i<48;i++){
                        glReadPixels((2*(i%8)+1)*w/16-4,(2*(i/8)+1)*h/12-4,9,9,GL_RGBA,GL_FLOAT,samples);
                        double[] ref=target(i);
                        csv.append(branch).append(',').append(i);
                        for(double c:ref)csv.append(',').append(c);
                        for(int c=0;c<3;c++){
                            double sum=0;
                            for(int j=c;j<samples.length;j+=4)sum+=samples[j];
                            csv.append(',').append(sum/81);
                        }
                        csv.append('\n');
                    }
                },capture,mode,count,type,offset);
            }
            var path=Path.of("input-"+profile.label()+".csv");
            Files.writeString(path,csv);
            System.out.println("STABLE chart "+profile.id+" "+path);
            done=true;
        }catch(java.io.IOException e){throw new AssertionError(e);}
        finally{
            glUniform1f(scatter,prior);
            profile.level(saved);profile.reference(old);
            glBindFramebuffer(GL_READ_FRAMEBUFFER,read);glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
            for(int i=0;i<keys.length;i++)glPixelStorei(keys[i],state[i]);
        }
    }
}
