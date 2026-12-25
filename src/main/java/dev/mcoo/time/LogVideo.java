package dev.mcoo.time;

import java.nio.file.Path;
import java.util.List;

/** The CPU fallback and time-lapse path mirror video_log.frag, including top-left crop and odd edge replication. */
final class LogVideo {
    private static void put(byte[] dst,int index,float value){
        int code=Math.clamp(Math.round(value),4,1019);
        dst[2*index]=(byte)code;
        dst[2*index+1]=(byte)(code>>>8);
    }
    static void pack(CameraCurve curve,float[] rgb,int width,int height,VideoFrame frame,byte[] dst){
        int w=frame.evenWidth(),h=frame.evenHeight(),pixels=w*h;
        float[] c=new float[6];
        for(int y=0;y<h;y++){
            int row=(height-1-frame.y()-Math.min(y,frame.height()-1))*width+frame.x();
            for(int x=0;x<w;x+=2){
                int i=y*w+x;
                for(int j=0;j<2;j++){
                    int p=3*(row+Math.min(x+j,frame.width()-1));
                    curve.transform(rgb[p],rgb[p+1],rgb[p+2],c,j*3);
                }
                float y0=.2126f*c[0]+.7152f*c[1]+.0722f*c[2];
                float y1=.2126f*c[3]+.7152f*c[4]+.0722f*c[5];
                put(dst,i,64+876*y0);
                put(dst,i+1,64+876*y1);
                put(dst,pixels+i/2,512+224*(c[2]+c[5]-y0-y1)/(1-.0722f));
                put(dst,pixels+pixels/2+i/2,512+224*(c[0]+c[3]-y0-y1)/(1-.2126f));
            }
        }
    }

    static String exportHint(int height){
        return height<720?" · PR 转码请核对 BT.709 矩阵":"";
    }

    /** Apply to every final MOV, including stream copies. NCLC has no exact S-Log3 / S-Gamut3.Cine pair. */
    static ProcessBuilder mov(ProcessBuilder builder,CameraCurve curve,Path path,String input){
        if(!input.isEmpty())builder.command().addAll(List.of("-metadata","omt_input_start="+input));
        builder.command().addAll(List.of("-tag:v","apch","-bsf:v","prores_metadata=colorspace=bt709",
                "-colorspace","bt709","-color_range","tv","-movflags","+write_colr+use_metadata_tags+faststart",
                "-metadata","omt_profile="+curve.id,"-metadata","omt_transfer="+curve.name,
                "-metadata","omt_primaries="+curve.gamut,"-metadata","omt_levels=video Y 64-940 C 64-960 (headroom 4-1019)",
                "-metadata","comment="+curve.label()+" / BT.709 YCbCr matrix / video levels with headroom",path.toString()));
        return builder;
    }
}
