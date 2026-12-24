package dev.mcoo.time;

import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Direct illumination only. The LC laser has a 1/16-block diameter. */
final class LaserDamage {
    private static final double RADIUS=1./32;
    private static final Api API=Api.find();
    private record Api(Method extract,Method laser,Method on,Method origin,Method direction,
                       Method config,Method range,Method brightness) {
        static Api find(){
            try{
                var cone=Class.forName("dev.mcoo.lights.client.SearchlightCone",false,LaserDamage.class.getClassLoader());
                var extract=cone.getMethod("extract",Display.class);
                var state=extract.getReturnType();
                var config=cone.getMethod("effectiveConfig",state);
                return new Api(extract,state.getMethod("laser"),state.getMethod("on"),state.getMethod("origin"),
                        state.getMethod("direction"),config,config.getReturnType().getMethod("range"),
                        config.getReturnType().getMethod("brightness"));
            }catch(ReflectiveOperationException | LinkageError unavailable){return null;}
        }
    }
    private CameraKit.Body body;
    private int ticks,hits,source;
    private boolean failed;
    private static String key(CameraKit k){return "memory.laser."+k.body;}
    static int defect(CameraKit k){
        if(!k.digital())return 0;
        try{return Integer.parseInt(k.memory.getProperty(key(k),"0"));}
        catch(NumberFormatException ignored){return 0;}
    }
    static void repair(Viewfinder v){
        v.kit.memory.remove(key(v.kit));
        v.notify(v.kit.saveChecked()?"像素映射完成":"像素映射未能保存");
    }

    static boolean inside(Vec3 fromFace,Vec3 axis,double range){
        double along=fromFace.dot(axis);
        return along>.02 && along<=range && fromFace.cross(axis).lengthSqr()<=RADIUS*RADIUS;
    }

    void tick(Viewfinder v){
        if(API==null || failed)return;
        var mc=Minecraft.getInstance();
        if(body!=v.kit.body){body=v.kit.body;hits=0;}
        if(!v.kit.digital() || defect(v.kit)!=0 || mc.level==null || mc.player==null || mc.isPaused()
                || v.album.open || v.equipment.open || v.menu || v.settings.open || v.help || v.hub
                || v.probe.running() || v.folders.open || v.filters.open || v.colorPanel.open){
            hits=0;return;
        }
        if(++ticks%2!=0)return;
        try{
            for(var e:mc.level.entitiesForRendering()){
                if(!(e instanceof Display.BlockDisplay display) || display.blockRenderState()==null
                        || !display.blockRenderState().blockState().is(net.minecraft.world.level.block.Blocks.QUARTZ_BLOCK))continue;
                Object state=API.extract.invoke(null,display);
                if(state==null || !(boolean)API.laser.invoke(state) || !(boolean)API.on.invoke(state))continue;
                var config=API.config.invoke(null,state);
                if(config==null || !((float)API.brightness.invoke(config)>0))continue;
                var o=(Vector3f)API.origin.invoke(state);
                var d=(Vector3f)API.direction.invoke(state);
                var axis=new Vec3(d.x,d.y,d.z).normalize();
                var face=display.position().add(o.x,o.y,o.z).add(axis.scale(RADIUS));
                var camera=mc.gameRenderer.mainCamera();
                var eye=camera.position();
                if(!inside(eye.subtract(face),axis,(float)API.range.invoke(config)-RADIUS))continue;
                var local=camera.rotation().transformInverse(face.subtract(eye).toVector3f());
                if(!(local.z<0) || local.x*local.x+local.y*local.y>.032*local.z*local.z)continue;
                float scale=(float)(-.5/Math.tan(Math.toRadians(v.verticalFov()*.5))/local.z);
                float u=.5f+local.x*scale*mc.getWindow().getHeight()/mc.getWindow().getWidth()-v.shiftU();
                float w=.5f+local.y*scale-v.shiftV();
                if(!(u>.01 && u<.99 && w>.01 && w<.99))continue;
                if(mc.level.clip(new ClipContext(eye,face,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,
                        mc.player)).getType()!=HitResult.Type.MISS)continue;
                if(source!=e.getId()){source=e.getId();hits=0;}
                if(++hits>=3){
                    int packed=(Math.round(u*65535)<<16)|Math.round(w*65535);
                    v.kit.memory.setProperty(key(v.kit),Integer.toString(packed));
                    hits=0;
                    v.kit.save();
                    v.notify("激光灼伤传感器 · 可在器材库进行像素映射");
                }
                return;
            }
            hits=0;
        }catch(ReflectiveOperationException | LinkageError | ClassCastException incompatible){
            failed=true;
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Laser detection unavailable",incompatible);
        }
    }
}
