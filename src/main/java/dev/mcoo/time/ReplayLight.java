package dev.mcoo.time;

import static org.lwjgl.opengl.GL33C.*;

/** One pre-tonemap image shared by replay film development and optional Log recording. */
final class ReplayLight implements AutoCloseable {
    private final IrisReplay iris=new IrisReplay();
    final Optics optics=new Optics();
    final LightLayers layers=new LightLayers();
    private Runnable disconnect;
    private int base,width,height;

    ReplayLight(){
        try{
            Class.forName("dev.mcoo.irisaddon.ClairHdrApiV2");
            disconnect=ClairBridgeV2.connect(this);
        }catch(ClassNotFoundException ignored){}catch(LinkageError | RuntimeException e){
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Replay uses Iris base only",e);
        }
    }
    void clear(){base=0;layers.reset();}
    int base(int w,int h){return width==w && height==h?base:0;}
    boolean nirProxy(){return base!=0 && IrisReplay.nirProxyAvailable();}
    int input(int w,int h){return base(w,h)==0?0:layers.combined!=0?layers.combined:base;}
    void capture(int program,int mode,int count,int type,long offset){
        clear();
        int capture=glGetUniformLocation(program,"mcooCapture");if(capture<0)return;
        int scatter=glGetUniformLocation(program,"mcooScatter");
        float saved=scatter<0?0:glGetUniformf(program,scatter);
        try{
            McooReplayState.filter().apply(optics);
            glUniform1f(scatter,optics.packScatter());
            iris.replay((texture,w,h)->{base=texture;width=w;height=h;},capture,mode,count,type,offset);
        }finally{glUniform1f(scatter,saved);}
    }
    @Override public void close(){
        if(disconnect!=null)disconnect.run();
        layers.close();iris.close();
    }
}
