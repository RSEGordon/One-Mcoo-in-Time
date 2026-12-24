package dev.mcoo.time;

import java.io.IOException;

/** OMT's approximate white balance control, in stops relative to the 5600 K UI default. */
record RawBalance(int kelvin,double tint) {
    static final RawBalance DEFAULT=new RawBalance(5600,0);

    double[] gains(){
        double red=Math.pow(2,(kelvin-5600)/3200.);
        return new double[]{red,Math.pow(2,-tint),1/red};
    }
    int[] neutral(boolean mosaic){
        double[] gain=gains(),n=new double[3];
        double max=0;
        for(int c=0;c<3;c++){
            n[c]=mosaic?BayerSensor.response(c,1/gain[0],1/gain[1],1/gain[2]):1/gain[c];
            max=Math.max(max,n[c]);
        }
        int[] result=new int[6];
        for(int c=0;c<3;c++){
            result[2*c]=(int)Math.round(1e6*n[c]/max);
            result[2*c+1]=1000000;
        }
        return result;
    }
    static RawBalance fromNeutral(double[] n,boolean mosaic)throws IOException{
        double[] rgb=n.clone();
        if(mosaic)for(int c=0;c<3;c++)rgb[c]=BayerSensor.linear(c,n[0],n[1],n[2]);
        double r=rgb[0],g=rgb[1],b=rgb[2];
        double k=5600+1600*Math.log(b/r)/Math.log(2);
        double tint=Math.log(g/Math.sqrt(r*b))/Math.log(2);
        if(!(r>0 && g>0 && b>0 && k>=1999 && k<=12001 && Math.abs(tint)<=.301))
            throw new IOException("Invalid OMT AsShotNeutral");
        return new RawBalance((int)Math.round(k),Math.clamp(tint,-.3,.3));
    }
}
