package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Locale;
import java.util.function.Predicate;

/** Screen points use bottom-left UV. Focus distance is axial depth in blocks, not ray length. */
final class Focus {
    enum Mode {
        SINGLE("AF-S"), CONTINUOUS("AF-C"), DMF("DMF"), MANUAL("MF");
        final String label;
        Mode(String label) { this.label=label; }
    }
    enum Target {
        AUTO("自动"), PERSON("玩家"), MOB("生物"), VEHICLE("载具"), OFF("关闭");
        final String label;
        Target(String label) { this.label=label; }
    }
    enum Area {
        WIDE("广域",0), ZONE("区",.35f), CENTER("中间固定",.12f), SMALL("点 S",.035f), MEDIUM("点 M",.07f),
        LARGE("点 L",.13f), EXPAND("扩展点",.17f), TRACK("跟踪：点 M",.07f);
        final String label;
        final float span;
        Area(String label,float span) { this.label=label; this.span=span; }
    }
    enum State { SEEK, MOVING, LOCK, LOST, MANUAL }
    private static final float FAR=10000;
    private static final Predicate<Entity> FLY=flyProxy();
    private FlyBounds bounds;
    private boolean attempted;
    private FlyBounds.Box box(Entity e,float partial) {
        if(!FLY.test(e))return null;
        if(!attempted){attempted=true;bounds=FlyBounds.connect();}
        if(bounds!=null)try{return bounds.read(e,partial);}catch(ReflectiveOperationException|LinkageError incompatible){bounds=null;}
        return null;
    }
    private static Predicate<Entity> flyProxy() {
        try {
            var hooks=Class.forName("dev.flymetothemcoo.adapter262.proxy.ProxyClientHooks",false,Focus.class.getClassLoader());
            var check=MethodHandles.publicLookup().findStatic(hooks,"isManagedProxy",MethodType.methodType(boolean.class,Entity.class));
            return e -> {
                try { return (boolean)check.invokeExact(e); }
                catch (Throwable error) { if(error instanceof Error fatal && !(error instanceof LinkageError)) throw fatal; return false; }
            };
        } catch (ReflectiveOperationException | LinkageError absent) { return e -> false; }
    }

    Mode mode=Mode.CONTINUOUS;
    Area area=Area.WIDE;
    Target target=Target.AUTO;
    int sensitivity=2;
    float anchorX=.5f,anchorY=.5f;
    State state=State.SEEK;
    float x=.5f,y=.5f,plane=0,minimum=.35f;
    boolean peaking;
    int zoom, motor=1;
    private float goal;
    private boolean acquire=true, touched, picking, fine;
    private boolean confirmPending;
    // One confirmation per explicit request, never on automatic AF-C reacquisition.
    boolean consumeConfirmation(){
        if(!confirmPending)return false;
        if(state==State.SEEK || state==State.MOVING)return false;
        confirmPending=false;
        return state==State.LOCK;
    }
    private long lastUpdate, nextProbe, nextSearch, lostSince;
    private Entity subject;
    float expected, tolerance;
    float frameW, frameH;
    String kind="";

    int magnification() { return zoom==0?1:zoom==1?5:10; }
    boolean occluded(){return subject!=null && (state==State.LOST || state==State.SEEK);}
    boolean tracking() { return subject!=null && mode==Mode.CONTINUOUS && !occluded(); }
    Entity movingSubject() {return tracking() && subject.isAlive()?subject:null;}
    boolean manual() { return mode==Mode.MANUAL || fine; }
    boolean holdingPoint() { return touched && subject==null && !picking && area==Area.WIDE; }
    String distance() { return plane<=0?"—":plane>=FAR?"∞":String.format(Locale.ROOT,plane<10?"%.2f m":"%.1f m",plane); }
    void center() {
        anchorX=anchorY=x=y=.5f; touched=picking=false; forget();
        if(!manual()) acquire();
    }
    private void forget() {
        subject=null; kind=""; frameW=frameH=expected=tolerance=0; lostSince=0;
    }
    private void acquire() {
        confirmPending=false;
        acquire=true; fine=false; nextProbe=nextSearch=0; state=State.SEEK;
    }
    void select(Mode next) {
        mode=next; forget(); acquire();
        if(mode!=Mode.CONTINUOUS && area==Area.TRACK) area=Area.MEDIUM;
        if(mode==Mode.MANUAL) manualDistance(plane>0?plane:3);
        else if(touched) picking=true;
    }
    void cycle(int d) { select(Mode.values()[Math.floorMod(mode.ordinal()+d,Mode.values().length)]); }
    void cycleArea(int d) {
        area=Area.values()[Math.floorMod(area.ordinal()+d,Area.values().length)];
        if(manual() || area==Area.TRACK) select(Mode.CONTINUOUS);
        center();
    }
    void cycleTarget(int d) {
        target=Target.values()[Math.floorMod(target.ordinal()+d,Target.values().length)];
        center();
    }
    void touch(float u,float v) {
        if(area==Area.CENTER && mode!=Mode.MANUAL) u=v=.5f;
        anchorX=x=u; anchorY=y=v; touched=true; picking=true; forget();
        // MF moves the inspection point without changing the focusing ring.
        if(mode!=Mode.MANUAL){acquire();confirmPending=true;}
    }
    void refocus() {
        if(mode==Mode.MANUAL) mode=Mode.DMF;
        touch(x,y);
    }
    void manualDistance(float distance) {
        confirmPending=false;
        forget();
        fine=mode==Mode.DMF;
        if(!fine) mode=Mode.MANUAL;
        acquire=false; plane=goal=Math.clamp(distance,minimum,FAR); state=State.MANUAL;
    }
    void ring(double delta) {
        float from=plane>0?plane:3;
        double step=mode==Mode.DMF?1.025:1.105;
        float to=(float)(Math.min(500,from)*Math.pow(step,delta));
        manualDistance(to>500?FAR:to);
    }

    // The same mapping is used by the display-only focus magnifier and touch input.
    float origin(float point) {
        float span=1f/magnification();
        return Math.clamp(point-span*.5f,0f,1-span);
    }
    float screen(float point) { return (point-origin(point))*magnification(); }

    private record Candidate(Entity entity,Target type,String label,Vec3 aim,float u,float v,float z,float w,float h,float extent,double score) {}
    private Candidate project(Viewfinder view,Entity e,boolean hitTest) {
        var mc=Minecraft.getInstance();
        var camera=mc.gameRenderer.mainCamera();
        if(e==camera.entity() || e==mc.player || e.isSpectator() || !e.isAlive() || e.level()!=mc.level) return null;
        boolean fly=FLY.test(e);
        Target type=fly || e instanceof VehicleEntity ? Target.VEHICLE : e instanceof Player ? Target.PERSON : e instanceof Mob ? Target.MOB : null;
        if(type==null || (!fly && e.isInvisibleTo(mc.player)) || (target!=Target.AUTO && target!=type)) return null;
        var box=e.getBoundingBox();
        float partial=camera.getCameraEntityPartialTicks(mc.getDeltaTracker());
        Vec3 center=box.getCenter().add(e.getPosition(partial).subtract(e.position()));
        var model=fly?box(e,partial):null;
        if(model!=null)center=model.center();
        Vec3 aim=type==Target.PERSON ? e.getEyePosition(partial) : type==Target.MOB ? center.add(0,box.getYsize()*.18,0) : center;
        Vec3 rel=aim.subtract(camera.position());
        if(rel.lengthSqr()>512*512) return null;
        Vector3f local=camera.rotation().transformInverse(new Vector3f((float)rel.x,(float)rel.y,(float)rel.z));
        float z=-local.z;
        if(z<.2f || Math.abs(local.x)>z*2 || Math.abs(local.y)>z*2) return null;
        float k=(float)(.5/Math.tan(Math.toRadians(view.verticalFov()*.5)))/z;
        float aspect=(float)mc.getWindow().getWidth()/Math.max(1,mc.getWindow().getHeight());
        float dx=local.x*k/aspect-view.shiftU(),dy=local.y*k-view.shiftV();
        float factor=projectionFactor(view,dx,dy,aspect);
        float u=.5f+dx*factor,v=.5f+dy*factor;
        if(!view.inFrame(u,v)) return null;
        float radius=(float)Math.max(box.getXsize(),box.getZsize());
        var extent=model==null?null:model.extent(camera.rotation());
        float w=Math.clamp(k*(extent==null?radius:2*extent.x)*factor/aspect,.025f,.94f);
        float h=Math.clamp(k*(extent==null?(float)box.getYsize():2*extent.y)*factor,.035f,.9f);
        if(type==Target.PERSON) h=Math.min(h,w*aspect);
        float du=u-anchorX,dv=v-anchorY;
        if(area!=Area.WIDE && !(area==Area.TRACK && e==subject)) {
            float half=area.span*.5f;
            if(Math.abs(du)>half/aspect+w*.5f || Math.abs(dv)>half+h*.5f) return null;
        }
        if(hitTest && area==Area.WIDE && (Math.abs(du)>w*.55f+.012f || dv < -h*.55f-.015f || dv>h*(type==Target.PERSON?2.7f:.8f)+.015f)) return null;
        double score=(du*du*aspect*aspect+dv*dv)/(hitTest || area==Area.EXPAND ? .01 : 1)+.0004*z-(hitTest?0:Math.min(.25,w*h));
        String label=model==null?type.label:model.aircraft()?"飞机":"载具";
        return new Candidate(e,type,label,aim,u,v,z,w,h,Math.max(.5f,extent==null?radius*.85f:extent.z+.2f),score);
    }
    private boolean visible(Candidate c) {
        var mc=Minecraft.getInstance();
        var eye=mc.gameRenderer.mainCamera().position();
        for(var shape:new ClipContext.Block[]{ClipContext.Block.VISUAL,ClipContext.Block.COLLIDER}){
            if(mc.level.clip(new ClipContext(eye,c.aim,shape,ClipContext.Fluid.NONE,mc.player)).getType()!=HitResult.Type.MISS)return false;
        }
        return true;
    }
    private Candidate find(Viewfinder view) {
        Candidate best=null;
        for (Entity e:Minecraft.getInstance().level.entitiesForRendering()) {
            Candidate c=project(view,e,picking);
            if(c!=null && (best==null || c.score<best.score) && visible(c)) best=c;
        }
        return best;
    }
    private void lost(long now) {
        confirmPending=false;
        state=State.LOST;
        if(lostSince==0) lostSince=now;
        if(now-lostSince>(5L-sensitivity)*180_000_000L) {
            forget(); nextSearch=0;
            touched=false;
            if(area==Area.WIDE) anchorX=anchorY=.5f;
            x=anchorX; y=anchorY;
        }
    }
    boolean update(Viewfinder view,long now) {
        float seconds=lastUpdate==0?0:Math.clamp((now-lastUpdate)*1e-9f,0f,.1f);
        lastUpdate=now;
        if(manual() || Minecraft.getInstance().level==null || Minecraft.getInstance().player==null) return false;
        boolean continuous=mode==Mode.CONTINUOUS;
        if(acquire || continuous) {
            if(target!=Target.OFF && !holdingPoint()) {
                Candidate c=null;
                if(subject!=null) {
                    c=project(view,subject,false);
                    if(c==null || !visible(c)) { lost(now); return false; }
                } else if(now>=nextSearch) {
                    c=find(view); nextSearch=now+180_000_000L; picking=false;
                }
                if(c!=null) {
                    if(subject!=c.entity) { nextProbe=0; state=State.SEEK; }
                    subject=c.entity; kind=c.label; x=c.u;y=c.v; frameW=c.w;frameH=c.h;
                    expected=c.z; tolerance=c.extent;
                }
            }
        }
        if(state!=State.SEEK && state!=State.LOST && goal>0) {
            float t=motor==0?1:1-(float)Math.exp(-seconds*(motor==1?18:6));
            plane=1f/((1-t)/plane+t/goal);
            if(Math.abs(plane-goal)<Math.max(.005f,goal*.008f)) { plane=goal;state=State.LOCK; }
            else state=State.MOVING;
        }
        if((acquire || continuous) && now>=nextProbe) {
            nextProbe=now+(subject==null?80_000_000L:40_000_000L);
            return true;
        }
        return false;
    }
    void measured(float z) {
        if(!Float.isFinite(z) || z<=0) { confirmPending=false;state=State.LOST; return; }
        if(subject!=null) {
            if(Math.abs(z-expected)>tolerance) { lost(System.nanoTime()); return; }
            z=Math.min(z,expected);
        }
        lostSince=0;
        if(z<minimum)confirmPending=false;
        goal=Math.clamp(z,minimum,FAR);
        if(plane<=0 || motor==0) plane=goal;
        state=Math.abs(plane-goal)<Math.max(.005f,goal*.008f)?State.LOCK:State.MOVING;
        acquire=false;
        if(mode!=Mode.CONTINUOUS) forget();
    }
    float projectionFactor(Viewfinder view,float dx,float dy,float aspect){
        // Invert PhotoPass.sourceUV so a tracked point follows barrel/pincushion and breathing.
        float warp=view.session.optics.warp(view);
        float expand=(1+view.session.optics.breath(view)*Math.min(.15f,view.mm()*.001f/Math.max(minimum,plane)))*(1+Math.max(-warp,0));
        float r2=4*(dx*dx*aspect*aspect+dy*dy)/(aspect*aspect+1),factor=expand;
        for(int i=0;i<3;i++) factor=expand/(1-warp*r2*factor*factor);
        if(view.kit.lens==LensSpec.FISH)factor*=4f/(1+(float)Math.sqrt(1+8*r2*factor*factor));
        return factor;
    }
}
