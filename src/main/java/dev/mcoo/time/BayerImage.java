package dev.mcoo.time;

import java.nio.ShortBuffer;

/** Read only the required sites of an RGGB strip. No full-size RGB intermediate for thumbnails. */
final class BayerImage {
    private final ShortBuffer sites;
    private final int w,h;
    private final double unit;
    BayerImage(ShortBuffer sites,int width,int height,double range){
        if(width<2 || height<2 || sites.remaining()!=width*(long)height)throw new IllegalArgumentException("Bad Bayer strip");
        this.sites=sites.slice();w=width;h=height;unit=range/(BayerSensor.WHITE-BayerSensor.BLACK);
    }
    // Reflect about the last pixel, preserving the CFA phase even at a corner.
    private static int mirror(int p,int n){
        if(p<0)p=-p;
        return p<n?p:Math.abs(2*n-2-p);
    }
    private double at(int x,int y){
        double value=((sites.get(mirror(y,h)*w+mirror(x,w))&65535)-BayerSensor.BLACK)*unit;
        // Equalize D65 responses before carrying detail between colours at an edge.
        return value/BayerSensor.response(BayerSensor.channel(x,y),1,1,1);
    }

    /** Malvar-He-Cutler 5x5 reconstruction in camera space, then invert the sensor response. */
    void pixel(int x,int y,double[] rgb){
        double center=at(x,y),horizontal=at(x-1,y)+at(x+1,y),vertical=at(x,y-1)+at(x,y+1);
        double xx=at(x-2,y)+at(x+2,y),yy=at(x,y-2)+at(x,y+2);
        double corners=at(x-1,y-1)+at(x+1,y-1)+at(x-1,y+1)+at(x+1,y+1);
        int c=BayerSensor.channel(x,y);double r,g,b;
        if(c==1){
            double along=(5*center+4*horizontal-xx-corners+.5*yy)/8;
            double across=(5*center+4*vertical-yy-corners+.5*xx)/8;
            r=(y&1)==0?along:across;g=center;b=(y&1)==0?across:along;
        }else{
            double opposite=(6*center+2*corners-1.5*(xx+yy))/8;
            g=(4*center+2*(horizontal+vertical)-xx-yy)/8;
            r=c==0?center:opposite;b=c==2?center:opposite;
        }
        r*=BayerSensor.response(0,1,1,1);b*=BayerSensor.response(2,1,1,1);
        for(int i=0;i<3;i++)rgb[i]=BayerSensor.linear(i,r,g,b);
    }
}
