package dev.mcoo.time;

import dev.mcoo.time.render.ShaderSource;
import static org.lwjgl.opengl.GL33C.*;
import java.io.*;
import java.nio.file.*;

/** Test the actual film shader on a 10 micrometre pitch grid, constant 1 s shutter. */
final class BeamSpeedRegression {
    private static final int W=901,H=121;
    private static void attach(int program,int type,String text){
        int shader=glCreateShader(type);
        glShaderSource(shader,text);
        glCompileShader(shader);
        if(glGetShaderi(shader,GL_COMPILE_STATUS)==0)throw new AssertionError(glGetShaderInfoLog(shader));
        glAttachShader(program,shader);
        glDeleteShader(shader);
    }
    static void run()throws IOException{
        String source=ShaderSource.FRAGMENT.text();
        int program=glCreateProgram(),vao=glGenVertexArrays(),fbo=glGenFramebuffers(),tex=glGenTextures();
        try{
            attach(program,GL_VERTEX_SHADER,ShaderSource.VERTEX.text());
            attach(program,GL_FRAGMENT_SHADER,"#version 330 core\n"+source.substring(source.indexOf("vec2 beamErf"),source.indexOf("float beamFlux"))+"""
                uniform float speed;
                uniform int frames;
                out float value;
                void main(){
                    vec2 p=(gl_FragCoord.xy-vec2(450.5,60.5))*.01;
                    vec2 stepSize=vec2(speed/float(frames),0.);
                    value=0.;
                    for(int i=0;i<frames;i++)
                        value+=meanBeam(p+vec2(speed*.5,0.)-float(i)*stepSize,stepSize)/float(frames);
                }
                """);
            glLinkProgram(program);
            if(glGetProgrami(program,GL_LINK_STATUS)==0)throw new AssertionError(glGetProgramInfoLog(program));
            glBindVertexArray(vao);
            glUseProgram(program);
            glBindTexture(GL_TEXTURE_2D,tex);
            glTexImage2D(GL_TEXTURE_2D,0,GL_R32F,W,H,0,GL_RED,GL_FLOAT,0L);
            glBindFramebuffer(GL_FRAMEBUFFER,fbo);
            glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,tex,0);
            glViewport(0,0,W,H);
            float previous=2;
            double baseline=0;
            try(var out=new DataOutputStream(Files.newOutputStream(Path.of("build/beam-speed.f32")))){
                for(float speed:new float[]{0,.25f,1,4,8}){
                    float[] reference=null;
                    for(int frames:new int[]{1,24,60,144}){
                        glUniform1i(glGetUniformLocation(program,"frames"),frames);
                        glUniform1f(glGetUniformLocation(program,"speed"),speed);
                        glDrawArrays(GL_TRIANGLES,0,3);
                        float[] data=new float[W*H];
                        glReadPixels(0,0,W,H,GL_RED,GL_FLOAT,data);
                        if(glGetError()!=GL_NO_ERROR)throw new AssertionError("Beam raster");
                        if(reference==null)reference=data;
                        double total=0;
                        for(int i=0;i<data.length;i++){
                            if(!Float.isFinite(data[i]) || Math.abs(data[i]-reference[i])>.0002)
                                throw new AssertionError("Sampling drift at "+speed+" / "+frames);
                            total+=data[i];
                        }
                        if(frames==60){
                            float center=data[data.length/2];
                            if(speed==0)baseline=total;
                            if(center>=previous || Math.abs(total/baseline-1)>.001)throw new AssertionError("Energy drift");
                            previous=center;
                            System.out.println("Beam mm/s "+speed+" center "+center+" area "+total);
                            for(float d:data)out.writeFloat(d);
                        }
                    }
                }
            }
        }finally{
            glUseProgram(0);glBindFramebuffer(GL_FRAMEBUFFER,0);
            glDeleteProgram(program);glDeleteVertexArrays(vao);glDeleteFramebuffers(fbo);glDeleteTextures(tex);
        }
    }
}
