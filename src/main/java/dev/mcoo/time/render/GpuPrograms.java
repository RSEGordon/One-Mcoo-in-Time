package dev.mcoo.time.render;

import static dev.mcoo.time.render.ShaderSource.*;
import static org.lwjgl.opengl.GL33C.*;

public final class GpuPrograms {
    private GpuPrograms() {}
    static void attach(int program, int type, ShaderSource source) {
        int shader = glCreateShader(type);
        try {
            glShaderSource(shader, source.text());
            glCompileShader(shader);
            if (glGetShaderi(shader, GL_COMPILE_STATUS) == 0) throw new IllegalStateException(source+": "+glGetShaderInfoLog(shader));
            glAttachShader(program, shader);
        } finally { glDeleteShader(shader); }
    }

    public static int screenProgram(ShaderSource fragment){return link(VERTEX,null,fragment);}

    public static int link(ShaderSource vertex,ShaderSource geometry,ShaderSource fragment){
        int id=glCreateProgram();
        try {
            attach(id,GL_VERTEX_SHADER,vertex);
            if(geometry!=null)attach(id,GL_GEOMETRY_SHADER,geometry);
            attach(id,GL_FRAGMENT_SHADER,fragment);
            glLinkProgram(id);
            if(glGetProgrami(id,GL_LINK_STATUS)==0)throw new IllegalStateException(fragment+": "+glGetProgramInfoLog(id));
            return id;
        }catch(RuntimeException error){glDeleteProgram(id);throw error;}
    }
}
