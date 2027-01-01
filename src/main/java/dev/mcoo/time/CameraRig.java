package dev.mcoo.time;

import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class CameraRig {
    CameraRig() {}
    int rolling;
    long rollTime;
    void roll(float delta){
        playing=0;
        rig=new Pose(rig.pan,rig.tilt,rig.roll+delta,rig.x,rig.y,rig.z);
    }
    float bank;
    record Pose(float pan, float tilt, float roll, float x, float y, float z) {}
    private static final Pose ZERO = new Pose(0,0,0,0,0,0);
    private Pose rig = ZERO, start, end;
    long playing;
    private static float mix(float a, float b, float t) { return a + (b-a)*t; }
    private float steadyPan,steadyTilt;
    private long steadyTime;
    private boolean selfie;
    private float selfieBase;
    void reset() {
        playing=0;rolling=0;rig=ZERO;start=end=null;steadyPan=steadyTilt=0;selfie=false;
    }
    void resetPosition(){rig=ZERO;playing=0;rolling=0;}
    Pose swapPose(Pose next) {
        Pose previous=rig;
        selfie=false;
        rig=next;
        steadyPan=next.pan;steadyTilt=next.tilt;
        playing=0;rolling=0;
        return previous;
    }
    Pose beginSelfie() {
        Pose previous=swapPose(ZERO);
        selfie=true;
        selfieBase=0;
        return previous;
    }

    public record Orbit(float yaw,float pitch) {}

    // Use the mirrored camera's pre-orbit pitch for drag limits. The last frame's
    // camera.xRot() already includes our orbit and must not be added a second time.
    public static Orbit selfieOrbit(Camera camera) {
        var mc=Minecraft.getInstance();
        if(mc.gui==null || !(mc.gui.screen() instanceof PhoneCameraScreen phone) || !phone.finder.mount.selfie
                || mc.options.getCameraType()!=CameraType.THIRD_PERSON_FRONT || camera.entity()!=mc.player)return null;
        var mount=phone.finder.mount;
        mount.selfieBase=camera.xRot();
        float pitch=Math.clamp(mount.selfieBase+mount.rig.tilt,-89.95f,89.95f);
        return new Orbit(camera.yRot()+mount.rig.pan,pitch);
    }
    void zeroRoll(){rolling=0;roll(-rig.roll);}
    void saveStart(){start=rig;}
    void saveEnd(){end=rig;}
    boolean ready(){return start!=null && end!=null;}
    void dolly(int d){
            rig = new Pose(rig.pan,rig.tilt,rig.roll,rig.x,rig.y,Math.clamp(rig.z-d*.25f,-6,6));
    }
    void rotate(double dx,double dy,float scale,float base){
            if(selfie)base=selfieBase;
            rig = new Pose(rig.pan+(float)dx*scale,Math.clamp(rig.tilt+(float)dy*scale,-89.95f-base,89.95f-base),rig.roll,rig.x,rig.y,rig.z);
    }
    void translate(double dx,double dy){
            rig = new Pose(rig.pan,rig.tilt,rig.roll,Math.clamp(rig.x+(float)dx*.02f,-6,6),Math.clamp(rig.y-(float)dy*.02f,-6,6),rig.z);
    }
    Vec3 apply(Camera cam,boolean blocked,boolean waist,int stabilization) {
        var minecraft=Minecraft.getInstance();
        if(selfie && minecraft.gui.screen() instanceof PhoneCameraScreen phone && phone.finder.mount==this) {
            if(minecraft.options.getCameraType()!=CameraType.THIRD_PERSON_FRONT || cam.entity()!=minecraft.player)return cam.position();
            // Orbit and obstacle clipping have already placed the camera. Tilt the
            // lens alone to put the eyes near the upper third, even after zooming.
            var view=phone.finder;
            var win=minecraft.getWindow();
            double aspect=(double)win.getWidth()/Math.max(1,win.getHeight());
            double halfHeight=Math.tan(Math.toRadians(view.verticalFov())*.5)*Math.min(1,aspect/view.cropRatio());
            double down=Math.min(Math.toRadians(5),Math.atan(halfHeight/3));
            cam.rotation().rotateX((float)-down);
            bank=0;
            return cam.position();
        }
        if (playing != 0) {
            float t = Math.clamp((System.nanoTime()-playing)/5_000_000_000f, 0, 1);
            if (t >= 1) playing = 0;
            t = t*t*(3-2*t);
            rig = new Pose(mix(start.pan,end.pan,t), mix(start.tilt,end.tilt,t), mix(start.roll,end.roll,t),
                    mix(start.x,end.x,t), mix(start.y,end.y,t), mix(start.z,end.z,t));
        }
        var q = cam.rotation();
        var offset = q.transform(new Vector3f(rig.x, rig.y, rig.z));
        if(waist)offset.y-=.58f;
        float rad = (float) (Math.PI / 180);
        long now=System.nanoTime();
        float dt=(now-steadyTime)*1e-9f;
        if(rolling!=0){
            if(blocked || !minecraft.isWindowActive() || Capture.drive()!=null)rolling=0;
            else if(now>rollTime){
                roll(rolling*Math.min(.06f,(now-rollTime)*1e-9f)*(minecraft.hasShiftDown()?5:32));
                rollTime=now;
            }
        }
        steadyTime=now;
        float response=stabilization==0 || dt>.25f || playing!=0?1:(float)-Math.expm1(-dt/.075);
        steadyPan=mix(steadyPan,rig.pan,stabilization==2?1:response);
        steadyTilt=mix(steadyTilt,rig.tilt,response);
        // Pan about world up, not a pitched camera's local Y. Keep vehicle attitude intact.
        if(minecraft.player!=null && minecraft.player.isPassenger())q.rotateYXZ(-steadyPan*rad,-steadyTilt*rad,rig.roll*rad);
        else if(steadyPan!=0 || steadyTilt!=0 || rig.roll!=0){
            float pitch=(float)Math.asin(Math.clamp(q.transform(new Vector3f(0,0,-1)).y,-1,1));
            float target=Math.clamp(pitch-steadyTilt*rad,-89.95f*rad,89.95f*rad);
            q.rotateLocalY(-steadyPan*rad).rotateX(target-pitch).rotateZ(rig.roll*rad);
        }
        var up = q.transformInverse(new Vector3f(0,1,0));
        bank = (float) Math.toDegrees(Math.atan2(up.x, up.y));
        var pos = cam.position();
        if (offset.lengthSquared() == 0 || minecraft.level == null || minecraft.player == null) return pos;
        Vec3 to = pos.add(offset.x, offset.y, offset.z);
        var hit = minecraft.level.clip(new ClipContext(pos, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, minecraft.player));
        if (hit.getType() == HitResult.Type.MISS) return to;
        return pos.add(to.subtract(pos).normalize().scale(Math.max(0, pos.distanceTo(hit.getLocation()) - .15)));
    }
}
