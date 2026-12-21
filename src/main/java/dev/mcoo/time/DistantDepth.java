package dev.mcoo.time;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.joml.Matrix4fc;

/** Borrow Voxy's opaque depth for this world render only. Never retain a viewport or own the texture. */
public final class DistantDepth {
    static int texture;
    static float a,b;
    static boolean zeroToOne;
    private static Field fb,properties,projection,id;
    private static Method getDepth,zero;
    private static boolean unavailable;
    public static void clear(){texture=0;}
    public static void capture(Object pipeline,Object viewport){
        if(unavailable)return;
        try{
            if(fb==null){
                var type=pipeline.getClass();
                fb=type.getField("fb");properties=type.getField("properties");
                projection=viewport.getClass().getField("projection");
                zero=properties.getType().getMethod("isZero2One");
                getDepth=fb.getType().getMethod("getDepthTex");
                id=getDepth.getReturnType().getField("id");
            }
            var tex=getDepth.invoke(fb.get(pipeline));
            var matrix=(Matrix4fc)projection.get(viewport);
            if(tex==null || matrix==null || !matrix.isFinite() || matrix.m32()==0)return;
            a=matrix.m22();b=matrix.m32();zeroToOne=(boolean)zero.invoke(properties.get(pipeline));
            texture=id.getInt(tex);
        }catch(ReflectiveOperationException|LinkageError|RuntimeException e){
            clear();unavailable=true;
            org.slf4j.LoggerFactory.getLogger("OneMcooInTime").warn("Voxy depth unavailable; using scene depth",e);
        }
    }
}
