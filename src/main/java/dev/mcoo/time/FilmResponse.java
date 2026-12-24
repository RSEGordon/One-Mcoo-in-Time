package dev.mcoo.time;

import static org.lwjgl.opengl.GL33C.*;

/** Same emulsion, spectral response and exposure curve for a film still or one replay frame. */
final class FilmResponse {
    private FilmResponse(){}
    static void bind(int program,Stock stock,double seconds,int frame,float grain,float halo){
        bind(program,stock,seconds,frame,grain,halo,FilmProcess.NORMAL);
    }
    static void bind(int program,Stock stock,double seconds,int frame,float grain,float halo,FilmProcess process){
        glUniform1i(glGetUniformLocation(program,"filmProcess"),process.code);
        glUniform1i(glGetUniformLocation(program,"stock"),stock==null?0:stock.medium.ordinal()+1);
        glUniform1i(glGetUniformLocation(program,"infraredProxy"),stock!=null && stock.infraredProxy()?1:0);
        glUniform1i(glGetUniformLocation(program,"aerochrome"),stock!=null && stock.aerochrome()?1:0);
        glUniform1i(glGetUniformLocation(program,"redscale"),stock!=null && stock.redscale()?1:0);
        if(stock==null)return;
        glUniform1i(glGetUniformLocation(program,"plantClasses"),stock.aerochrome() && IrisReplay.profileId().equals("EUPHORIA 1.11.6")?1:0);
        glUniform1f(glGetUniformLocation(program,"grainPitchMm"),stock.grainPitchMm());
        var curve=stock.curve;
        glUniform1i(glGetUniformLocation(program,"silverImage"),curve.mono()?1:0);
        glUniform1i(glGetUniformLocation(program,"clearBacking"),stock.redHalation()?1:0);
        glUniform3f(glGetUniformLocation(program,"densityRange"),curve.shadows(),curve.highlights(),curve.coupling());
        glUniform3f(glGetUniformLocation(program,"sensitivityRGB"),stock.red,stock.green,stock.blue);
        glUniform4f(glGetUniformLocation(program,"emulsion"),stock.contrast,curve.paperChroma(),stock.grain*grain,stock.halo*halo);
        glUniform1f(glGetUniformLocation(program,"reciprocity"),(float)Math.pow(Math.max(1,seconds),-stock.loss));
        glUniform1i(glGetUniformLocation(program,"frameNo"),frame+stock.ordinal()*37);
    }
}
