package dev.mcoo.time;

import java.lang.reflect.Method;
import java.util.Optional;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Optional Fly 26.2 model-space bounds. Read the same pose and origin as ProxyModelRenderer. */
final class FlyBounds {
    record Box(Vec3 center,Vector3f half,Quaternionf rotation,boolean aircraft) {
        Vector3f extent(Quaternionf camera) {
            var q=new Quaternionf(camera).invert().mul(rotation);
            var a=q.transform(new Vector3f(half.x,0,0)).absolute();
            var b=q.transform(new Vector3f(0,half.y,0)).absolute();
            return q.transform(new Vector3f(0,0,half.z)).absolute().add(a).add(b);
        }
    }
    private static final String CLIENT="dev.flymetothemcoo.adapter262.client.";
    private final Method get,resolve,load;
    private Object model,config;
    private Vector3f center,half;
    private boolean aircraft;
    private FlyBounds() throws ReflectiveOperationException {
        Class<?> registry=Class.forName(CLIENT+"state.ClientProxyStateRegistry");
        get=registry.getMethod("get",Entity.class);
        resolve=registry.getMethod("resolveModelId",Entity.class);
        load=Class.forName(CLIENT+"render.bbmodel.BBModelLoader").getMethod("get",Identifier.class);
    }
    static FlyBounds connect() {
        try {return new FlyBounds();}catch(ReflectiveOperationException|LinkageError unavailable){return null;}
    }
    private static float field(Object o,String name) throws ReflectiveOperationException {return o.getClass().getField(name).getFloat(o);}
    private static float angle(Object o,String name,float t) throws ReflectiveOperationException {return (float)o.getClass().getMethod(name,float.class).invoke(o,t);}
    private static float value(Object o,String name) throws ReflectiveOperationException {return (float)o.getClass().getMethod(name).invoke(o);}
    Box read(Entity e,float partial) throws ReflectiveOperationException {
        Object state=get.invoke(null,e);
        if(state==null)return null;
        Object cfg=state.getClass().getField("config").get(state);
        Object id=((Optional<?>)resolve.invoke(null,e)).orElse(null);
        if(id==null || cfg==null)return null;
        Object mesh=load.invoke(null,id);
        if(mesh==null)return null;
        if(mesh!=model || config!=cfg) {
            var min=new Vector3f(field(mesh,"minX"),field(mesh,"minY"),field(mesh,"minZ"));
            var max=new Vector3f(field(mesh,"maxX"),field(mesh,"maxY"),field(mesh,"maxZ"));
            float scale=value(cfg,"modelScale");
            var render=state.getClass().getField("modelRender").get(state);
            float yaw=(float)Math.toRadians(value(render,"yawOffset"));
            half=new Vector3f(max).sub(min).mul(.5f*scale);
            center=max.add(min).mul(.5f*scale).rotateY(yaw).add(value(render,"originX"),value(render,"originY"),value(render,"originZ"));
            aircraft=(boolean)cfg.getClass().getMethod("airplane").invoke(cfg);
            model=mesh;config=cfg;
        }
        if(!half.isFinite() || half.lengthSquared()<.01f || half.lengthSquared()>250000)return null;
        boolean live=state.getClass().getField("hasTelemetry").getBoolean(state);
        float yaw=live?angle(state,"yaw",partial):e.getViewYRot(partial);
        float pitch=live?angle(state,"pitch",partial):e.getViewXRot(partial);
        float roll=live?angle(state,"roll",partial):0,rad=(float)(Math.PI/180);
        var rotation=new Quaternionf().rotationYXZ(-yaw*rad,pitch*rad,roll*rad);
        var c=rotation.transform(new Vector3f(center));
        var origin=e.getPosition(partial);
        var render=state.getClass().getField("modelRender").get(state);
        return new Box(origin.add(c.x,c.y+angle(state,"visualSuspensionOffset",partial),c.z),half,
                rotation.rotateY(rad*value(render,"yawOffset")),aircraft);
    }
}
