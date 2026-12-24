package dev.mcoo.time;

import dev.mcoo.time.render.GpuPrograms;
import dev.mcoo.time.render.RenderState;
import dev.mcoo.time.render.ShaderSource;
import static org.lwjgl.opengl.GL33C.*;

/** Run the production focus probe against known axial distances in stableLab. */
final class FocusDepthTest {
    private static int frames;
    private static boolean locked,voxy;
    private static void command(net.minecraft.client.Minecraft mc,String text){
        var server=mc.getSingleplayerServer();
        server.execute(()->server.getCommands().performPrefixedCommand(
                server.getPlayerList().getPlayers().getFirst().createCommandSourceStack(),text));
    }
    static void startTracking(net.minecraft.client.Minecraft mc,Viewfinder v){
        command(mc,"summon cow 2000.5 250.65 212.5 {NoAI:1b,NoGravity:1b,Tags:[omt_focus_fixture]}");
        var af=v.session.af;
        af.select(Focus.Mode.CONTINUOUS);
        af.area=Focus.Area.WIDE;
        af.target=Focus.Target.MOB;
        af.motor=0;
        af.center();
    }
    static boolean tracked(net.minecraft.client.Minecraft mc,Viewfinder v){
        var af=v.session.af;
        voxy|=DistantDepth.texture!=0;
        locked|=af.tracking() && af.state==Focus.State.LOCK && Math.abs(af.plane-6)<1;
        if(++frames==65){
            System.out.println("STABLE live focus "+af.distance()+" expected "+af.expected+" locked "+locked+" Voxy "+voxy);
            command(mc,"kill @e[type=cow,tag=omt_focus_fixture]");
        }
        if(frames<72)return false;
        if(!locked)throw new AssertionError("Live cow focus failed");
        return true;
    }

    private static int texture(int unit){
        glActiveTexture(GL_TEXTURE0+unit);
        glBindSampler(unit,0);
        int tex=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,tex);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
        return tex;
    }

    private static void verify(int program,String name,float background,float center,float distant,
                               float subject,float expected,boolean reverse){
        float[] pixels=new float[81];
        for(int i=0;i<pixels.length;i++){
            float z=i==40?center:background;
            float inv=z==0?0:1/z;
            pixels[i]=reverse?inv:1-inv;
        }
        glActiveTexture(GL_TEXTURE0);
        glTexImage2D(GL_TEXTURE_2D,0,GL_R32F,9,9,0,GL_RED,GL_FLOAT,pixels);
        glActiveTexture(GL_TEXTURE1);
        glTexImage2D(GL_TEXTURE_2D,0,GL_R32F,1,1,0,GL_RED,GL_FLOAT,new float[]{distant});
        glUniform1i(glGetUniformLocation(program,"reverseDepth"),reverse?1:0);
        glUniform2f(glGetUniformLocation(program,"projection"),reverse?0:-1,reverse?1:-2);
        glUniform4f(glGetUniformLocation(program,"subjectBox"),.9f,.9f,subject,.4f);
        glDrawArrays(GL_TRIANGLES,0,3);
        float[] value=new float[1];
        glReadPixels(0,0,1,1,GL_RED,GL_FLOAT,value);
        if(!(Math.abs(value[0]-expected)<.01f))throw new AssertionError(name+" got "+value[0]);
        System.out.println("STABLE focus "+name+" "+value[0]);
    }

    static void run(){
        try(var state=new RenderState()){
            int[] keys={GL_UNPACK_ROW_LENGTH,GL_UNPACK_SKIP_ROWS,GL_UNPACK_SKIP_PIXELS,GL_UNPACK_SWAP_BYTES,
                        GL_PACK_ROW_LENGTH,GL_PACK_SKIP_ROWS,GL_PACK_SKIP_PIXELS,GL_PACK_SWAP_BYTES,
                        GL_UNPACK_ALIGNMENT,GL_PACK_ALIGNMENT};
            int[] saved=java.util.Arrays.stream(keys).map(k->glGetInteger(k)).toArray();
            int pack=glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING);
            int program=GpuPrograms.screenProgram(ShaderSource.PROBE);
            int vao=glGenVertexArrays(),fbo=glGenFramebuffers();
            int scene=texture(0),lod=texture(1),out=texture(2);
            try{
                for(int k:keys)glPixelStorei(k,k==GL_UNPACK_ALIGNMENT || k==GL_PACK_ALIGNMENT?1:0);
                glBindBuffer(GL_PIXEL_PACK_BUFFER,0);
                glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
                glTexImage2D(GL_TEXTURE_2D,0,GL_R32F,1,1,0,GL_RED,GL_FLOAT,0L);
                glBindFramebuffer(GL_FRAMEBUFFER,fbo);
                glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,out,0);
                glViewport(0,0,1,1);
                glDisablei(GL_BLEND,0);
                glDisable(GL_DEPTH_TEST);
                glDisable(GL_SCISSOR_TEST);
                glDisable(GL_CULL_FACE);
                glBindVertexArray(vao);
                glUseProgram(program);
                glUniform4f(glGetUniformLocation(program,"tile"),1,1,0,0);
                glUniform2f(glGetUniformLocation(program,"focus"),.5f,.5f);
                glUniform1i(glGetUniformLocation(program,"distantMap"),1);
                glUniform3f(glGetUniformLocation(program,"distantProjection"),0,1,1);
                verify(program,"entity",3,3,1f/256,0,3,false);
                verify(program,"thin",0,4,1f/256,4,4,true);
                verify(program,"occluder",4,2,1f/256,4,2,false);
                verify(program,"sky-LOD",0,0,1f/512,0,512,false);
                verify(program,"near-LOD",900,900,1f/512,0,512,true);
                verify(program,"sky",0,0,0,0,10000,true);
                verify(program,"sentinel",6,6,1,0,6,false);
                glUniform3f(glGetUniformLocation(program,"distantProjection"),-1,-2,0);
                verify(program,"standard-LOD",0,0,1-1f/1024,0,1024,false);
            }finally{
                for(int i=0;i<keys.length;i++)glPixelStorei(keys[i],saved[i]);
                glBindBuffer(GL_PIXEL_PACK_BUFFER,pack);
                glDeleteTextures(new int[]{scene,lod,out});
                glDeleteFramebuffers(fbo);
                glDeleteVertexArrays(vao);
                glDeleteProgram(program);
            }
        }
    }
}
