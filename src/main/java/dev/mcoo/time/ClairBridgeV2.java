package dev.mcoo.time;

import dev.mcoo.irisaddon.ClairHdrApiV2;
import static dev.mcoo.irisaddon.ClairHdrApiV2.*;

/** This class is loaded only when Clair 3.3+ is available. No borrowed texture escapes onFrame. */
final class ClairBridgeV2 implements Listener {
    private final boolean sources = (ClairHdrApiV2.capabilities() & SOURCES)!=0;
    private Request requested;
    private Viewfinder owner;
    private ReplayLight replay;

    static Runnable connect() {
        return connect(null);
    }
    static Runnable connect(ReplayLight replay) {
        int required=SCENE|BLOOM|STARS;
        if (ClairHdrApiV2.version()!=2 || (ClairHdrApiV2.capabilities()&required)!=required) return null;
        var bridge=new ClairBridgeV2();
        bridge.replay=replay;
        if (!ClairHdrApiV2.register(bridge)) return null;
        return () -> ClairHdrApiV2.unregister(bridge);
    }

    // Optional default method in Clair 5.0.1. Older v2 implementations can
    // still deliver synchronously during the Iris pass.
    public boolean afterEditorLights(){return replay!=null && McooReplayState.afterEditorLights();}

    @Override public Request request(int width,int height) {
        owner=Viewfinder.active();
        requested=null;
        if(replay!=null){
            var s=McooReplayState.current();
            if(owner!=null || !McooReplayState.needsFrame() || replay.base(width,height)==0)return null;
            var filter=McooReplayState.filter();
            float power=s==null?0:filter.diffraction(McooReplayState.aperture(),s.minAperture());
            var glass=power>0?new Lens(filter.spikes(),power,Math.min(2f,.55f+.7f*power)):null;
            if(s==null && dev.mcoo.irisaddon.IrisAddonConfig.starburstEnabled()){
                requested=new Request(SCENE|BLOOM|STARS,null);
                return requested;
            }
            requested=new Request(SCENE|BLOOM|(glass!=null?STARS|(sources?SOURCES:0):0),glass);
            return requested;
        }
        if(owner==null || !owner.capture.clair.layered()) return null;
        var o=owner.session.optics;
        int mask=sources && owner.aperture()>0 ? SOURCES : 0;
        Lens lens=null;
        if (owner.capture.base(width,height)!=0) {
            mask|=SCENE|BLOOM;
            float intensity=owner.diffraction();
            if(intensity>0){
                mask|=STARS;
                lens=new Lens(Math.max(3,o.diffractionBlades()),intensity,Math.min(2f,.55f+.7f*intensity));
            }
        }
        if (mask!=0) requested=new Request(mask,lens);
        return requested;
    }

    @Override public void onFrame(Frame frame) {
        var req=requested;
        requested=null;
        if(req==null || owner!=Viewfinder.active() || replay==null && (owner==null || !owner.capture.clair.layered())) return;
        int w=frame.width(), h=frame.height();
        var layers=replay!=null?replay.layers:owner.layers;
        int base=replay!=null?replay.base(w,h):owner.capture.base(w,h);
        boolean complete=(!req.wants(SCENE) || frame.scene()!=0) && (!req.wants(BLOOM) || frame.bloom()!=0)
                && (!req.wants(STARS) || frame.stars()!=0);
        boolean compose=base!=0 && complete && (req.layers() & (SCENE|BLOOM|STARS))!=0;
        int count=frame.visibility()==0 ? 0 : frame.sources().size();
        if (!compose && count==0) return;
        float[] points=layers.points(count);
        for (int i=0;i<count;i++) {
            var s=frame.sources().get(i);
            points[i*4]=s.u(); points[i*4+1]=s.v();
            points[i*4+2]=s.depthBlocks(); points[i*4+3]=s.radiusPixels();
        }
        boolean diffraction=req.wants(STARS) && (req.lens()==null || req.lens().intensity()>0);
        layers.consume(w,h,compose?base:0,frame.scene(),frame.bloom(),frame.stars(),frame.visibility(),count,replay!=null?replay.optics:owner.session.optics,diffraction);
    }
}
