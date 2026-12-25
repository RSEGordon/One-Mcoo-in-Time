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
    private static final Sectors SECTORS=Sectors.find();
    /** Same sector and distance breakpoints as Lights Client emitLaser. */
    private record Sectors(Method position,Method lookup,Method length,Method crossings,Method colors){
        static Sectors find(){
            if(API==null)return null;
            try{
                var pos=API.extract.getReturnType().getMethod("pos");
                var type=Class.forName("dev.mcoo.lights.client.BeamOcclusion",false,LaserDamage.class.getClassLoader());
                var lookup=type.getMethod("sectorsFor",pos.getReturnType(),API.config.getReturnType());
                var sector=lookup.getReturnType().getComponentType();
                return new Sectors(pos,lookup,sector.getMethod("length"),sector.getMethod("crossings"),sector.getMethod("colors"));
            }catch(ReflectiveOperationException | LinkageError unavailable){return null;}
        }
        Integer color(Object state,Object config,double distance)throws ReflectiveOperationException{
            var sectors=(Object[])lookup.invoke(null,position.invoke(state),config);
            if(sectors==null || sectors.length==0 || sectors[0]==null)return null;
            Object ray=sectors[0];
            if(distance>(float)length.invoke(ray))return 0;
            float[] stops=(float[])crossings.invoke(ray);
            int[] palette=(int[])colors.invoke(ray);
            if(stops==null || palette==null || palette.length==0)return null;
            int i=0;
            while(i<stops.length && distance>=stops[i] && i+1<palette.length)i++;
            return palette[i]&0xffffff;
        }
    }
    private CameraKit.Body body;
    private static final int LIMIT=12;
    private final float[] points=new float[LIMIT*3];
    private static final class Spot { int hits; float u,v; }
    private final java.util.Map<Integer,Spot> active=new java.util.HashMap<>();
    private static String slot(CameraKit k,int i){return i==0?key(k):key(k)+"."+i;}
    static int count(CameraKit k){
        if(!k.digital())return 0;
        int i=0;
        while(i<LIMIT && k.memory.containsKey(slot(k,i)))i++;
        return i;
    }
    void bind(CameraKit k,int sizeLocation,int pointsLocation){
        int n=count(k);
        for(int i=0;i<n;i++){
            int packed=read(k,i);
            points[3*i]=(packed>>>16)/65535f;
            points[3*i+1]=(packed&65535)/65535f;
            // Old saves only contain coordinates. Give those local damage, never a surprise full line.
            int seed=(Integer.rotateLeft(packed,7)&0xfffff0)|15;
            String saved=k.memory.getProperty(slot(k,i)+".seed");
            if(saved!=null){
                try{seed=Integer.parseInt(saved)&0xffffff;}
                catch(NumberFormatException ignored){}
            }
            points[3*i+2]=seed;
        }
        org.lwjgl.opengl.GL33C.glUniform1i(sizeLocation,n);
        if(n>0)org.lwjgl.opengl.GL33C.glUniform3fv(pointsLocation,points);
    }

    private static float distance(float u,float v,float x,float y,float aspect){
        return (float)Math.hypot(u-x,(v-y)/aspect);
    }
    void dwell(Viewfinder view,int id,float u,float v,float aspect){
        var k=view.kit;
        Spot spot=active.computeIfAbsent(id,key->new Spot());
        int n=count(k);
        if(n>=LIMIT)return;
        for(int i=0;i<n;i++){
            int packed=read(k,i);
            if(distance(u,v,(packed>>>16)/65535f,(packed&65535)/65535f,aspect)<.005f){
                spot.hits=0;return;
            }
        }
        // Measure from the first sample, so a slow pan cannot accumulate a hit across the frame.
        if(spot.hits==0 || distance(u,v,spot.u,spot.v,aspect)>.0025f){
            spot.u=u;spot.v=v;spot.hits=0;
        }
        if(++spot.hits<6)return;
        int packed=(Math.round(u*65535)<<16)|Math.round(v*65535);
        k.memory.setProperty(slot(k,n),Integer.toString(packed));
        // 24 bits survive exact conversion to a GLSL float.
        int seed=java.util.concurrent.ThreadLocalRandom.current().nextInt(1<<24);
        k.memory.setProperty(slot(k,n)+".seed",Integer.toString(seed));
        if((seed&15)<6)k.memory.setProperty(slot(k,n)+".line","true");
        spot.hits=0;
        k.save();
        view.notify("激光灼伤传感器 · "+(n+1)+" 处 · 器材库检查");
    }
    private boolean failed;
    private static String key(CameraKit k){return "memory.laser."+k.body;}
    static int defect(CameraKit k){return read(k,0);}
    private static int read(CameraKit k,int i){
        if(!k.digital())return 0;
        try{return Integer.parseInt(k.memory.getProperty(slot(k,i),"0"));}
        catch(NumberFormatException ignored){return 0;}
    }
    static void repair(Viewfinder v){repair(v,false);}
    static void repair(Viewfinder v,boolean replace){
        int keep=0;
        for(int i=0;!replace && i<count(v.kit);i++){
            String src=slot(v.kit,i);
            if(!Boolean.parseBoolean(v.kit.memory.getProperty(src+".line")))continue;
            String dest=slot(v.kit,keep++);
            v.kit.memory.setProperty(dest,v.kit.memory.getProperty(src));
            v.kit.memory.setProperty(dest+".seed",v.kit.memory.getProperty(src+".seed","0"));
            v.kit.memory.setProperty(dest+".line","true");
        }
        for(int i=keep;i<LIMIT;i++){
            v.kit.memory.remove(slot(v.kit,i));
            v.kit.memory.remove(slot(v.kit,i)+".seed");
            v.kit.memory.remove(slot(v.kit,i)+".line");
        }
        v.laserDamage.active.clear();
        v.notify(v.kit.saveChecked()?replace?"已更换传感器":keep>0?"行列故障需按住 Shift 点击更换传感器":"像素映射完成":"像素映射未能保存");
    }

    static boolean inside(Vec3 fromFace,Vec3 axis,double range){
        double along=fromFace.dot(axis);
        return along>.02 && along<=range && fromFace.cross(axis).lengthSqr()<=RADIUS*RADIUS;
    }

    void tick(Viewfinder v){
        if(API==null || failed)return;
        var mc=Minecraft.getInstance();
        if(body!=v.kit.body){body=v.kit.body;active.clear();}
        if(!v.kit.digital() || count(v.kit)>=LIMIT || mc.level==null || mc.player==null || mc.isPaused()
                || v.album.open || v.equipment.open || v.menu || v.settings.open || v.help || v.hub
                || v.probe.running() || v.folders.open || v.filters.open || v.colorPanel.open){
            active.clear();return;
        }
        var beams=traceAll(v);
        active.keySet().removeIf(id->beams.stream().noneMatch(b->b.id==id));
        for(Hit hit:beams)dwell(v,hit.id,hit.u,hit.v,(float)mc.getWindow().getWidth()/Math.max(1,mc.getWindow().getHeight()));
    }

    record Hit(int id,float u,float v,float power,int rgb){}
    Hit trace(Viewfinder v){
        var beams=traceAll(v);
        return beams.isEmpty()?null:beams.getFirst();
    }
    java.util.List<Hit> traceAll(Viewfinder v){
        var beams=new java.util.ArrayList<Hit>();
        var mc=Minecraft.getInstance();
        if(API==null || failed || mc.level==null || mc.player==null)return beams;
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
                if(!(local.z<0))continue;
                float scale=(float)(-.5/Math.tan(Math.toRadians(v.verticalFov()*.5))/local.z);
                float aspect=(float)mc.getWindow().getWidth()/Math.max(1,mc.getWindow().getHeight());
                float dx=local.x*scale/aspect-v.shiftU(),dy=local.y*scale-v.shiftV();
                float factor=v.session.af.projectionFactor(v,dx,dy,aspect);
                float u=.5f+dx*factor,w=.5f+dy*factor;
                if(!v.inFrame(u,w) || !(u>0 && u<1 && w>0 && w<1))continue;
                Integer rgb=SECTORS==null?null:SECTORS.color(state,config,eye.subtract(face).dot(axis)+RADIUS);
                if(rgb!=null && rgb==0)continue;
                if(rgb==null && mc.level.clip(new ClipContext(eye,face,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,
                        mc.player)).getType()!=HitResult.Type.MISS)continue;
                float power=(float)API.brightness.invoke(config)/100f;
                if(Float.isFinite(power))beams.add(new Hit(e.getId(),u,w,power,rgb==null?0xffffff:rgb));
                if(beams.size()==LIMIT)break;
            }
        }catch(ReflectiveOperationException | LinkageError | ClassCastException incompatible){
            failed=true;
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Laser detection unavailable",incompatible);
        }
        return beams;
    }
}
