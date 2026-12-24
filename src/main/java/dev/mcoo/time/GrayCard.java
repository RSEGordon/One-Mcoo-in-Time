package dev.mcoo.time;

import java.util.Arrays;

/** Invert OMT's camera gains on a local, known achromatic patch. Values are before lens exposure. */
record GrayCard(int kelvin,int tint,double level) {
    static double stops(double ratio){return Math.log(ratio)/Math.log(2);}
    int correction(int current){return current+(int)Math.round(1000*stops(.18/level));}

    static final class Sample {
        private int count,total;
        private final double[] sum=new double[3],square=new double[3];
        void add(double r,double g,double b){
            total++;
            if(!(r>1e-5 && g>1e-5 && b>1e-5 && Math.max(r,Math.max(g,b))<128))return;
            count++;
            sum[0]+=r;sum[1]+=g;sum[2]+=b;
            square[0]+=r*r;square[1]+=g*g;square[2]+=b*b;
        }
        GrayCard resolve(){
            if(count<6 || count!=total)return null;
            // Reject mixed patches, specular edges and gradients with more than 6% channel deviation.
            for(int c=0;c<3;c++)if(square[c]*count>sum[c]*sum[c]*(1+.06*.06))return null;
            double neutral=Math.sqrt(sum[0]*sum[2]);
            double k=5600+1600*stops(sum[2]/sum[0]);
            double tint=50*stops(sum[1]/neutral);
            if(k<1999 || k>12001 || Math.abs(tint)>15.05)return null;
            return new GrayCard((int)Math.round(k),(int)Math.round(tint),neutral/count);
        }
    }
    static double span(float[] values,int n){
        if(n<100)return Double.NaN;
        Arrays.sort(values,0,n);
        float lo=values[n/100],hi=values[n-1-n/100];
        return lo>0 && Float.isFinite(hi)?stops((double)hi/lo):Double.NaN;
    }
}
