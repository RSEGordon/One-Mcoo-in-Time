package dev.mcoo.time;

import java.awt.image.BufferedImage;

/** Accelerated, illustrative integral film. Settings are frozen before the writer starts. */
record PaperProcess(int temperature,int rollers,int fog,boolean mono){
    static PaperProcess from(CameraKit k){
        return new PaperProcess(k.ui.get("paperTemp",21,5,35),k.ui.get("rollers",0,0,3),
                k.ui.get("paperLight",0,0,3),k.instant==Stock.BW);
    }
    double seconds(){return Math.clamp(4*Math.pow(2,(21-temperature)/16.),2.,8.);}
    private static int channel(double x){return Math.clamp((int)Math.round(x),0,255);}
    void finish(BufferedImage paper,int edge,int size){
        if(temperature==21 && rollers==0 && fog==0)return;
        double cold=(21-temperature)/16.;
        for(int x=0;x<size;x++){
            double u=(x+.5)/size;
            double seam=Math.exp(-Math.pow((u-.34)*90,2))+.65*Math.exp(-Math.pow((u-.78)*68,2));
            for(int y=0;y<size;y++){
                double v=(y+.5)/size;
                double gap=Math.max(0,1-55*Math.min(Math.min(u,1-u),Math.min(v,1-v)));
                double uneven=rollers*(.042*seam*(1+.7*Math.cos(35*v))+.08*gap*(1+.45*Math.sin(53*u+19*v)));
                double veil=uneven+.07*fog*(1-v);
                int rgb=paper.getRGB(x+edge,y+edge);
                int packed=0;
                for(int i=0;i<3;i++){
                    int c=(rgb>>(8*i))&255;
                    double dye=c*(1-.07*Math.abs(cold))+(mono?0:(1-i)*cold*10)+9*Math.abs(cold);
                    packed|=channel(dye+(226-dye)*veil)<<(8*i);
                }
                paper.setRGB(x+edge,y+edge,packed);
            }
        }
    }
    void reveal(BufferedImage source,BufferedImage preview,double t){
        double p=Math.clamp((t-.45)/seconds(),0.,1.);
        double[] rate=new double[3];
        for(int i=0;i<3;i++){
            double x=Math.clamp(p+(mono?0:(1-i)*.32*p*(1-p)),0.,1.);
            rate[i]=x*x*(3-2*x);
        }
        for(int y=18;y<306;y++)for(int x=18;x<306;x++){
            int rgb=source.getRGB(x,y),out=0;
            for(int i=0;i<3;i++){
                int base=mono?212:198+9*i;
                out|=channel(base+(((rgb>>(i*8))&255)-base)*rate[i])<<(8*i);
            }
            preview.setRGB(x,y,out);
        }
    }
}
