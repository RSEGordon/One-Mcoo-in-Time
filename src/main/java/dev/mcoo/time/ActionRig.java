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
    static final String[] FIELD={"线性","广角","超广角"};
    static final String[] STEADY={"关","标准","强力"};
    int mount,field;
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
    void store(CameraMemory m){m.put("mount",mount);m.put("field",field);m.put("horizon",horizon);}
    void restore(CameraMemory m){
        mount=m.get("mount",0,0,MOUNTS.length-1);field=m.get("field",0,0,FIELD.length-1);horizon=m.flag("horizon");reset();
    }
    Vec3 apply(Camera camera,Viewfinder view){
        var mc=Minecraft.getInstance();var player=mc.player;
        var vehicle=player==null?null:player.getVehicle();
        Vec3 pos=camera.position();var q=camera.rotation();
        if(vehicle!=null && mount!=0 && vehicle.isAlive()){
            float t=camera.getCameraEntityPartialTicks(mc.getDeltaTracker());
            var origin=vehicle.getPosition(t);
            var attitude=new Quaternionf().rotationYXZ((float)-Math.toRadians(vehicle.getViewYRot(t)),(float)Math.toRadians(vehicle.getViewXRot(t)),0);
            var half=new Vector3f(vehicle.getBbWidth()/2,vehicle.getBbHeight()/2,vehicle.getBbWidth()/2);
            var center=origin.add(0,half.y,0);
            if(!tried){bounds=FlyBounds.connect();tried=true;}
            if(bounds!=null)try {
                var box=bounds.read(vehicle,t);
                if(box!=null){center=box.center();half=box.half();attitude.set(box.rotation());}
            }catch(ReflectiveOperationException|LinkageError e){bounds=null;}
            Vector3f local=switch(mount){
                case 1->new Vector3f(0,half.y+.22f,0);
                case 2,3->new Vector3f((mount==2?1:-1)*(half.x+.2f),half.y*.45f,0);
                default->new Vector3f(0,half.y*.25f,-half.z-.25f);
            };
            attitude.transform(local);var dest=center.add(local.x,local.y,local.z);
            var hit=mc.level.clip(new ClipContext(pos,dest,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,player));
            if(hit.getType()==HitResult.Type.MISS)pos=dest;
            else pos=hit.getLocation().add(pos.subtract(dest).normalize().scale(.08));
            q.set(attitude);if(mount!=4)q.rotateY((float)Math.PI);
        }
        long now=System.nanoTime();float dt=(now-last)*1e-9f;
        int level=view.timing.stabilization;
        if(level==0 || last==0 || dt>.25 || previous!=vehicle || lastMount!=mount || Math.abs(filtered.dot(q))<.65f)filtered.set(q);
        else filtered.slerp(q,(float)-Math.expm1(-dt/(level==1?.065:.155)));
        last=now;previous=vehicle;lastMount=mount;q.set(filtered);
        var up=q.transformInverse(new Vector3f(0,1,0));
        float roll=(float)Math.atan2(up.x,up.y);
        if(horizon && up.x*up.x+up.y*up.y>.0004f){q.rotateZ(-roll);roll=0;}
        view.bank=(float)Math.toDegrees(roll);
        return pos;
    }
}
