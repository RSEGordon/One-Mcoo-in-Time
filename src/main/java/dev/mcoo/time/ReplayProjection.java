package dev.mcoo.time;

import org.joml.Vector4f;
import static org.lwjgl.opengl.GL33C.*;

/** Geometry of the rendered replay frame, including the resolved AF-C distance. */
record ReplayProjection(int width,int height,float mm,float focus,float breathing,boolean fisheye) {
    static ReplayProjection of(McooCameraState s,Optics model,int w,int h){
        return new ReplayProjection(w,h,(float)s.focalLength(),(float)s.focusDistance(),
                model.breath*.1f,s.lens()==LensSpec.FISH);
    }
    boolean warped(){return fisheye || breathing!=0;}

    void bind(int program){
        glUniform1i(glGetUniformLocation(program,"scene"),0);
        glUniform4f(glGetUniformLocation(program,"tile"),1,1,0,0);
        glUniform1f(glGetUniformLocation(program,"lens"),mm);
        glUniform1f(glGetUniformLocation(program,"manualFocus"),focus);
        glUniform1f(glGetUniformLocation(program,"breathing"),breathing);
        glUniform1i(glGetUniformLocation(program,"fisheye"),fisheye?1:0);
    }

    // Screen to source, as in optical.glsl sourceUV. Replay uses a full tile
    // and no additional radial correction. The projection already includes FOV.
    Vector4f pick(Vector4f ndc,float shiftY){
        float k=1/(1+breathing*Math.clamp(mm*.001f/Math.max(focus,.01f),0f,.15f));
        if(fisheye){
            float x=ndc.x*width,y=ndc.y*height;
            float radius2=(x*x+y*y)/((float)width*width+(float)height*height);
            k/=Math.max(1,2-radius2);
        }
        ndc.x*=k;
        // Flashback negates Y *after* unprojection. Reflect about the shifted
        // principal point so that the projection offset itself isn't negated.
        ndc.y=ndc.y*k-2*shiftY;
        return ndc;
    }
}
