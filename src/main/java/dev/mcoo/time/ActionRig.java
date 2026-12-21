package dev.mcoo.time;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Optical-axis smoothing after the game's seat transform. Never steers the player or a subject. */
final class ActionRig {
    static final String[] MOUNTS={"随身","车顶 / 机背","左侧","右侧","尾部朝后"};
    static final String[] AIR={"驾驶舱","垂尾向前","左翼尖回看","右翼尖回看","左舷看翼","右舷看翼","机背向前","机尾朝后"};
    static final String[] FIELD={"线性","广角","超广角"};
    static final String[] STEADY={"关","标准","强力"};
    int mount,airMount,field;
    boolean aircraft;
    private boolean wasAircraft;
    int selected(){return aircraft?airMount:mount;}
    String[] mounts(){return aircraft?AIR:MOUNTS;}
    String label(){return mounts()[selected()];}
    void select(int i){if(aircraft)airMount=i;else mount=i;}
    void cycle(int direction){select(Math.floorMod(selected()+direction,mounts().length));}
    boolean horizon;
    private final Quaternionf filtered=new Quaternionf();
    private long last;
    private Entity previous;
    private int lastMount;
    private FlyBounds bounds;
    private boolean tried;

    float span(){return field==2?1.25f:field==1?1.1f:1;}
    float warp(){return field==2?-.28f:field==1?-.115f:0;}
    void reset(){last=0;previous=null;}
    void store(CameraMemory m){m.put("mount",mount);m.put("airMount",airMount);m.put("field",field);m.put("horizon",horizon);}
    void restore(CameraMemory m){
        mount=m.get("mount",0,0,MOUNTS.length-1);field=m.get("field",0,0,FIELD.length-1);horizon=m.flag("horizon");reset();
        airMount=m.get("airMount",0,0,AIR.length-1);
    }
    // Fixed local offsets and optical axes. +X is port, +Z is forward.
    private Vector3f airPosition(Vector3f h,Quaternionf axis){
        float side=airMount==2 || airMount==4?1:-1;
        Vector3f offset,aim;
        switch(airMount){
            case 1 -> {offset=new Vector3f(0,h.y+.25f,-.68f*h.z);aim=new Vector3f(0,-.12f*h.y,.06f*h.z);}
            case 2,3 -> {offset=new Vector3f(side*(h.x+.18f),.04f*h.y+.18f,-.4f*h.z);aim=new Vector3f(0,-.18f*h.y,.05f*h.z);}
            case 4,5 -> {offset=new Vector3f(side*(.16f*h.x+.12f),.04f*h.y,.28f*h.z);aim=new Vector3f(side*.82f*h.x,-.24f*h.y,-.24f*h.z);}
            case 6 -> {offset=new Vector3f(0,h.y+.22f,0);aim=new Vector3f(0,0,h.z);}
            default -> {return new Vector3f(0,.25f*h.y,-h.z-.25f);}
        }
        axis.lookAlong(aim.sub(offset),new Vector3f(0,1,0)).conjugate();
        return offset;
    }
    Vec3 apply(Camera camera,Viewfinder view){
        var mc=Minecraft.getInstance();var player=mc.player;
        var vehicle=player==null?null:player.getVehicle();
        Vec3 pos=camera.position();var q=camera.rotation();
        float t=camera.getCameraEntityPartialTicks(mc.getDeltaTracker());
        FlyBounds.Box box=null;
        if(vehicle!=null && vehicle.isAlive()){
            if(!tried){bounds=FlyBounds.connect();tried=true;}
            if(bounds!=null)try {box=bounds.read(vehicle,t);}catch(ReflectiveOperationException|LinkageError e){bounds=null;}
        }
        aircraft=box!=null && box.aircraft();
        int selected=selected();
        if(vehicle!=null && selected!=0 && vehicle.isAlive()){
            var origin=vehicle.getPosition(t);
            var attitude=new Quaternionf().rotationYXZ((float)-Math.toRadians(vehicle.getViewYRot(t)),(float)Math.toRadians(vehicle.getViewXRot(t)),0);
            var half=new Vector3f(vehicle.getBbWidth()/2,vehicle.getBbHeight()/2,vehicle.getBbWidth()/2);
            var center=origin.add(0,half.y,0);
            if(box!=null){center=box.center();half=box.half();attitude.set(box.rotation());}
            var axis=new Quaternionf();
            Vector3f local=aircraft?airPosition(half,axis):switch(mount){
                case 1->new Vector3f(0,half.y+.22f,0);
                case 2,3->new Vector3f((mount==2?1:-1)*(half.x+.2f),half.y*.45f,0);
                default->new Vector3f(0,half.y*.25f,-half.z-.25f);
            };
            attitude.transform(local);var dest=center.add(local.x,local.y,local.z);
            var hit=mc.level.clip(new ClipContext(pos,dest,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,player));
            if(hit.getType()==HitResult.Type.MISS)pos=dest;
            else pos=hit.getLocation().add(pos.subtract(dest).normalize().scale(.08));
            q.set(attitude);if(aircraft)q.mul(axis);else if(mount!=4)q.rotateY((float)Math.PI);
        }
        long now=System.nanoTime();float dt=(now-last)*1e-9f;
        int level=view.session.timing.stabilization;
        if(level==0 || last==0 || dt>.25 || previous!=vehicle || wasAircraft!=aircraft || lastMount!=selected || Math.abs(filtered.dot(q))<.65f)filtered.set(q);
        else filtered.slerp(q,(float)-Math.expm1(-dt/(level==1?.065:.155)));
        last=now;previous=vehicle;lastMount=selected;wasAircraft=aircraft;q.set(filtered);
        var up=q.transformInverse(new Vector3f(0,1,0));
        float roll=(float)Math.atan2(up.x,up.y);
        if(horizon && up.x*up.x+up.y*up.y>.0004f){q.rotateZ(-roll);roll=0;}
        view.mount.bank=(float)Math.toDegrees(roll);
        return pos;
    }
}
