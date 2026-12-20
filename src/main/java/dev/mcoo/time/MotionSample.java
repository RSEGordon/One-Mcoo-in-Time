package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import static org.lwjgl.opengl.GL33C.*;

/** Reproject a rendered depth sample to the previous shutter instant. Never moves the camera. */
final class MotionSample {
    private final Quaternionf orientation=new Quaternionf();
    private Vec3 eye,position;
    private Entity subject;
    boolean upload(int program,Viewfinder view,boolean first) {
        var mc=Minecraft.getInstance();var camera=mc.gameRenderer.mainCamera();
        var current=camera.position();var q=camera.rotation();
        var tracked=view.af.movingSubject();
        var point=tracked==null?null:tracked.getPosition(camera.getCameraEntityPartialTicks(mc.getDeltaTracker()));
        boolean moving=false;
        if(!first && eye!=null) {
            var inverse=new Quaternionf(orientation).invert();
            var rotation=new Quaternionf(inverse).mul(q);
            var shift=inverse.transform(vector(current.subtract(eye)));
            var travel=tracked!=null && subject==tracked?inverse.transform(vector(point.subtract(position))):new Vector3f();
            moving=(rotation.x*rotation.x+rotation.y*rotation.y+rotation.z*rotation.z>1e-12f || shift.lengthSquared()+travel.lengthSquared()>1e-10f)
                    && Math.abs(rotation.w)>.985f && shift.lengthSquared()<64 && travel.lengthSquared()<256;
            if(moving) {
                float a=view.sensorWidth()/view.mm();
                glUniform2f(glGetUniformLocation(program,"filmSpan"),a,a*mc.getWindow().getHeight()/mc.getWindow().getWidth());
                glUniform4f(glGetUniformLocation(program,"rotationDelta"),rotation.x,rotation.y,rotation.z,rotation.w);
                glUniform3f(glGetUniformLocation(program,"eyeDelta"),shift.x,shift.y,shift.z);
                glUniform3f(glGetUniformLocation(program,"subjectDelta"),travel.x,travel.y,travel.z);
                glUniform2f(glGetUniformLocation(program,"subjectDepth"),view.af.expected,view.af.tolerance);
                glUniform2f(glGetUniformLocation(program,"subjectSize"),view.af.frameW,view.af.frameH);
            }
        }
        eye=current;orientation.set(q);subject=tracked;position=point;
        return moving;
    }
    private static Vector3f vector(Vec3 p){return new Vector3f((float)p.x,(float)p.y,(float)p.z);}
}
