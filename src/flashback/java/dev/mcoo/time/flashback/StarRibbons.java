package dev.mcoo.time.flashback;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mcoo.time.ReplayStarTrails;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/** For pipelines that actually draw Minecraft stars, follow the game's own
 * POSITION quads through its sky pass, including weather and pack post effects.
 * Only the star draw uses these temporary buffers. */
public final class StarRibbons implements AutoCloseable {
    private static final int STRIDE=4*3*Float.BYTES;
    private static final float STEP=(float)(Math.PI/192);
    private final Vector4f[] stars;
    private ByteBuffer bytes;
    private GpuBuffer vertices;
    private int indices;

    public StarRibbons(ByteBuffer original){
        var input=original.duplicate().order(ByteOrder.nativeOrder()).asFloatBuffer();
        if(original.remaining()%STRIDE!=0 || input.remaining()>65536*12){
            stars=new Vector4f[0];
            return;
        }
        stars=new Vector4f[input.remaining()/12];
        for(int i=0;i<stars.length;i++){
            var a=vertex(input);
            var b=vertex(input);
            float width=a.distance(b)*0.5f;
            a.add(b).add(vertex(input)).add(vertex(input)).mul(0.25f);
            stars[i]=new Vector4f(a,width);
        }
    }
    private static Vector3f vertex(FloatBuffer data){
        return new Vector3f(data.get(),data.get(),data.get());
    }

    public int count(int original){return indices>0?indices:original;}
    public GpuBuffer buffer(GpuBuffer original){return indices>0?vertices:original;}

    public Matrix4fc prepare(Matrix4fc sky){
        indices=0;
        if(!ReplayStarTrails.drawMesh() || stars.length==0){
            // Progress/UI draws can be interleaved between two exported
            // frames. Never show the ribbon there, or churn buffers per frame.
            if (!ReplayStarTrails.inJob()) close();
            return sky;
        }
        var state=CapturedRenderingState.INSTANCE;
        var view=state.getGbufferModelView();
        var orbit=ReplayStarTrails.orbit(state.getGbufferProjection(),view);
        var axis=new Vector3f(orbit.x,orbit.y,orbit.z);
        if(!orbit.isFinite() || axis.lengthSquared()<0.5f)return sky;
        Matrix4f world=RenderSystem.getModelViewMatrixCopy().invert().mul(new Matrix4f(view).setTranslation(0,0,0));
        if(!world.isFinite())return sky;
        int steps=Math.max(1,(int)Math.ceil(Math.abs(orbit.w)/STEP));
        int size=Math.multiplyExact(stars.length*STRIDE,steps);
        if(bytes==null || vertices==null || bytes.capacity()<size){
            close();
            // Leave some headroom so a slowly growing arc does not allocate
            // a new buffer on each output frame.
            int capacity=stars.length*STRIDE*Math.min(97,Integer.highestOneBit(steps)*2);
            bytes=MemoryUtil.memAlloc(capacity);
            try{
                vertices=RenderSystem.getDevice().createBuffer(()->"OMT star trails",
                        GpuBuffer.USAGE_VERTEX|GpuBuffer.USAGE_COPY_DST,capacity);
            }catch(RuntimeException failure){
                close();
                throw failure;
            }
        }
        bytes.clear();
        write(bytes,axis,-orbit.w,steps,ReplayStarTrails.softness());
        bytes.flip();
        if(!bytes.hasRemaining())return sky;
        int length=bytes.remaining();
        RenderSystem.getDevice().createCommandEncoder().writeToBuffer(vertices.slice(0,length),bytes);
        indices=length/STRIDE*6;
        return world;
    }

    private void write(ByteBuffer data,Vector3f axis,float sweep,int steps,float softness){
        float sign=sweep>0?1:-1;
        var center=new Vector3f();
        var radial=new Vector3f();
        var tangent=new Vector3f();
        var p=new Vector3f();
        var meridian=new Vector3f();
        var left=new Vector3f();
        var right=new Vector3f();
        var prevLeft=new Vector3f();
        var prevRight=new Vector3f();
        for(var star:stars){
            radial.set(star.x,star.y,star.z);
            float r=radial.length();
            if(!star.isFinite() || r<1 || star.w<=0)continue;
            float height=radial.dot(axis);
            center.set(axis).mul(height);
            radial.sub(center);
            float ring=radial.length();
            if(ring<1e-4f)continue;
            axis.cross(radial,tangent);
            float arc=ring*Math.abs(sweep);
            float taper=softness*0.9f*Math.min(1,arc/(10*star.w));
            for(int i=0;i<=steps;i++){
                float a=sign*Math.min(i*STEP,Math.abs(sweep));
                float c=(float)Math.cos(a),s=(float)Math.sin(a);
                p.set(radial).mul(c).fma(s,tangent);
                meridian.set(axis).mul(ring/r).fma(-height/(r*ring),p);
                p.add(center);
                // Cover the original point and the tip, including zero sweep.
                if(i==0 || i==steps){
                    float cap=(i==0?-sign:sign)*star.w/ring;
                    p.fma(cap*c,tangent).fma(-cap*s,radial);
                }
                float t=Math.min(1,Math.abs(a)*ring/Math.max(star.w,0.18f*arc));
                float w=-sign*star.w*(1-taper*(1-t*t*(3-2*t)));
                left.set(p).fma(-w,meridian);
                right.set(p).fma(w,meridian);
                if(i>0){
                    put(data,prevLeft);put(data,left);put(data,right);put(data,prevRight);
                }
                prevLeft.set(left);
                prevRight.set(right);
            }
        }
    }

    private static void put(ByteBuffer b,Vector3f v){
        b.putFloat(v.x).putFloat(v.y).putFloat(v.z);
    }

    @Override public void close(){
        indices=0;
        if(vertices!=null){vertices.close();vertices=null;}
        if(bytes!=null){MemoryUtil.memFree(bytes);bytes=null;}
    }
}
