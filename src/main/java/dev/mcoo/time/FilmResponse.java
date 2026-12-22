package dev.mcoo.time;

import static org.lwjgl.opengl.GL33C.*;

/** Same emulsion, spectral response and exposure curve for a film still or one replay frame. */
final class FilmResponse {
    private FilmResponse(){}
    static void bind(int program,Stock stock,double seconds,int frame,float grain,float halo){
        glUniform1i(glGetUniformLocation(program,"stock"),stock==null?0:stock.medium.ordinal()+1);
        if(stock==null)return;
        glUniform3f(glGetUniformLocation(program,"sensitivityRGB"),stock.red,stock.green,stock.blue);
        glUniform4f(glGetUniformLocation(program,"emulsion"),stock.contrast,stock.chroma,stock.grain*grain,stock.halo*halo);
        glUniform1f(glGetUniformLocation(program,"reciprocity"),(float)Math.pow(Math.max(1,seconds),-stock.loss));
        glUniform1i(glGetUniformLocation(program,"frameNo"),frame+stock.ordinal()*37);
    }
}
