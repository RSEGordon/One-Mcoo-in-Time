package dev.mcoo.time;

import static org.lwjgl.opengl.GL33C.*;

/** Owned GPU copies: accumulated HDR and a quarter-resolution nearest-visible-emitter depth map. */
final class LightLayers {
    private int fbo, vao, buffer, combine, locate, image, map, width, height;
    private float[] points=new float[0];
    int combined, depth;
    boolean mipsReady;
    private boolean failed;

    private static final String SUM="""
            #version 330 core
            uniform sampler2D base, sceneLight, bloomLight, starLight;
            uniform float bloomGain;
            out vec4 result;
            void main() {
                ivec2 p=ivec2(gl_FragCoord.xy);
                vec3 rgb=texelFetch(base,p,0).rgb;
                rgb+=texelFetch(sceneLight,p,0).rgb;
                // Preserve the luminous core while suppressing the broad veil on dark pixels.
                vec3 bloom=texelFetch(bloomLight,p,0).rgb;
                float peak=max(rgb.r,max(rgb.g,rgb.b));
                float core=smoothstep(.12,.62,peak)*smoothstep(.025,.25,max(bloom.r,max(bloom.g,bloom.b)));
                rgb+=bloom*mix(bloomGain,1.0,core);
                // Visibility includes area lamps for which Clair supplies no rays.
                // Carry actual star coverage through the private mip chain instead.
                vec3 rays=texelFetch(starLight,p,0).rgb;
                result=vec4(rgb+rays,1.+min(1.,dot(rays,vec3(1.))));
            }
            """;
    private static final String SOURCES="""
            #version 330 core
            layout(location=0) in vec4 pointData;
            uniform sampler2D visibility;
            flat out float inverseZ;
            void main() {
                float visible=texelFetch(visibility,ivec2(gl_VertexID,0),0).r;
                gl_Position=vec4(pointData.xy*2.0-1.0,0,1);
                gl_PointSize=clamp(pointData.w*.5+1.0,1.5,16.0);
                inverseZ=visible>.01 && pointData.z>0.0 ? 1.0/pointData.z : 0.0;
            }
            """;
    private static final String DISTANCE="""
            #version 330 core
            flat in float inverseZ;
            out float result;
            void main() {
                if(length(gl_PointCoord-.5)>.5 || inverseZ<=0.0) discard;
                result=inverseZ;
            }
            """;

    float[] points(int count) {
        if(points.length<count*4) points=new float[count*4];
        return points;
    }
    void reset() { combined=depth=0; mipsReady=false; }

    private static int program(String vertex,String fragment) {
        int id=glCreateProgram();
        try {
            PhotoPass.attach(id,GL_VERTEX_SHADER,vertex);
            PhotoPass.attach(id,GL_FRAGMENT_SHADER,fragment);
            glLinkProgram(id);
            if(glGetProgrami(id,GL_LINK_STATUS)==0) throw new IllegalStateException(glGetProgramInfoLog(id));
            return id;
        } catch (RuntimeException e) { glDeleteProgram(id); throw e; }
    }
    private static int texture(int w,int h,int format) {
        int id=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,id);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,format==GL_R32F?GL_NEAREST:GL_LINEAR_MIPMAP_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,format==GL_R32F?GL_NEAREST:GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_S,GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_WRAP_T,GL_CLAMP_TO_EDGE);
        glTexImage2D(GL_TEXTURE_2D,0,format,w,h,0,format==GL_R32F?GL_RED:GL_RGBA,GL_FLOAT,0L);
        return id;
    }
    private static void target(int id,int w,int h) {
        glFramebufferTexture2D(GL_DRAW_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,id,0);
        if(glCheckFramebufferStatus(GL_DRAW_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
            throw new IllegalStateException("Incomplete HDR v2 framebuffer");
        glViewport(0,0,w,h);
    }
    private static void input(int program,String name,int unit,int texture) {
        glActiveTexture(GL_TEXTURE0+unit);
        glBindSampler(unit,0);
        glBindTexture(GL_TEXTURE_2D,texture);
        glUniform1i(glGetUniformLocation(program,name),unit);
    }

    void consume(int w,int h,int base,int scene,int bloom,int stars,int visibility,int count,Optics o) {
        if(failed) return;
        int prev=glGetInteger(GL_CURRENT_PROGRAM), draw=glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int active=glGetInteger(GL_ACTIVE_TEXTURE), unpack=glGetInteger(GL_PIXEL_UNPACK_BUFFER_BINDING);
        int array=glGetInteger(GL_VERTEX_ARRAY_BINDING), vbo=glGetInteger(GL_ARRAY_BUFFER_BINDING);
        int eq=glGetInteger(GL_BLEND_EQUATION_RGB),eqA=glGetInteger(GL_BLEND_EQUATION_ALPHA);
        boolean blend=glIsEnabledi(GL_BLEND,0), z=glIsEnabled(GL_DEPTH_TEST), scissor=glIsEnabled(GL_SCISSOR_TEST);
        boolean cull=glIsEnabled(GL_CULL_FACE), pointSize=glIsEnabled(GL_PROGRAM_POINT_SIZE);
        int[] viewport=new int[4], tex=new int[4], sampler=new int[4];
        glGetIntegerv(GL_VIEWPORT,viewport);
        for(int i=0;i<4;i++) {
            glActiveTexture(GL_TEXTURE0+i);
            tex[i]=glGetInteger(GL_TEXTURE_BINDING_2D); sampler[i]=glGetInteger(GL_SAMPLER_BINDING);
        }
        try {
            if (fbo==0) { fbo=glGenFramebuffers(); vao=glGenVertexArrays(); buffer=glGenBuffers(); }
            if(width!=w || height!=h) { releaseTextures(); width=w; height=h; }
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER,fbo);
            glBindVertexArray(vao);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,0);
            glDisable(GL_DEPTH_TEST); glDisable(GL_CULL_FACE); glDisable(GL_SCISSOR_TEST); glDisablei(GL_BLEND,0);
            if(base!=0) {
                if(combine==0) combine=program(PhotoPass.VERTEX,SUM);
                if(image==0) image=texture(w,h,GL_RGBA32F);
                target(image,w,h);
                glUseProgram(combine);
                input(combine,"base",0,base);
                input(combine,"sceneLight",1,scene);
                input(combine,"bloomLight",2,bloom);
                input(combine,"starLight",3,stars);
                glUniform1f(glGetUniformLocation(combine,"bloomGain"),o.bloomGain());
                glDrawArrays(GL_TRIANGLES,0,3);
                combined=image;
            }
            if(count>0) {
                int mw=(w+3)/4,mh=(h+3)/4;
                if(locate==0) locate=program(SOURCES,DISTANCE);
                if(map==0) map=texture(mw,mh,GL_R32F);
                target(map,mw,mh);
                glClearBufferfv(GL_COLOR,0,new float[4]);
                glUseProgram(locate);
                input(locate,"visibility",0,visibility);
                glBindBuffer(GL_ARRAY_BUFFER,buffer);
                glBufferData(GL_ARRAY_BUFFER,points,GL_STREAM_DRAW);
                glVertexAttribPointer(0,4,GL_FLOAT,false,0,0L);
                glEnableVertexAttribArray(0);
                glEnable(GL_PROGRAM_POINT_SIZE);
                glEnablei(GL_BLEND,0);
                glBlendEquation(GL_MAX);
                glDrawArrays(GL_POINTS,0,count);
                glDisableVertexAttribArray(0);
                depth=map;
            }
        } catch (RuntimeException error) {
            failed=true;
            reset();
            throw error;
        } finally {
            glUseProgram(prev);glBindVertexArray(array);glBindBuffer(GL_ARRAY_BUFFER,vbo);
            glBindBuffer(GL_PIXEL_UNPACK_BUFFER,unpack);glBindFramebuffer(GL_DRAW_FRAMEBUFFER,draw);
            glViewport(viewport[0],viewport[1],viewport[2],viewport[3]);
            if(count>0) glBlendEquationSeparate(eq,eqA);
            if(blend) glEnablei(GL_BLEND,0); else glDisablei(GL_BLEND,0);
            if(!pointSize) glDisable(GL_PROGRAM_POINT_SIZE);
            if(z) glEnable(GL_DEPTH_TEST);
            if(cull) glEnable(GL_CULL_FACE);
            if(scissor) glEnable(GL_SCISSOR_TEST);
            for(int i=0;i<4;i++) {
                glActiveTexture(GL_TEXTURE0+i);glBindTexture(GL_TEXTURE_2D,tex[i]);glBindSampler(i,sampler[i]);
            }
            glActiveTexture(active);
        }
    }
    private void releaseTextures() {
        if(image!=0) glDeleteTextures(image);
        if(map!=0) glDeleteTextures(map);
        image=map=0;
        reset();
    }
    void close() {
        releaseTextures();
        if(combine!=0) glDeleteProgram(combine);
        if(locate!=0) glDeleteProgram(locate);
        if(fbo!=0) glDeleteFramebuffers(fbo);
        if(vao!=0) glDeleteVertexArrays(vao);
        if(buffer!=0) glDeleteBuffers(buffer);
        combine=locate=fbo=vao=buffer=0;
        failed=false;
    }
}
