package dev.mcoo.time;

/** Center crop and optional 2x box resolve, on the writer thread. Input rows are bottom-up. */
record StillFrame(int sourceWidth,int sourceHeight,int width,int height,int scale) {
    static StillFrame of(int w,int h,double aspect,int scale) {
        int cw=aspect==0?w:Math.min(w,(int)Math.round(h*aspect));
        int ch=aspect==0?h:Math.min(h,(int)Math.round(w/aspect));
        return new StillFrame(w,h,Math.max(1,cw/scale),Math.max(1,ch/scale),scale);
    }
    private int start(int y) {
        return ((sourceHeight-height*scale)/2+y*scale)*sourceWidth+(sourceWidth-width*scale)/2;
    }
    private static final float[] LINEAR=new float[256];
    private static final int[] DISPLAY=new int[4097];
    static {
        for(int i=0;i<256;i++) LINEAR[i]=(float)Math.pow(i/255.,2.2);
        for(int i=0;i<=4096;i++) DISPLAY[i]=(int)Math.round(255*Math.pow(i/4096.,1/2.2));
    }
    int[] resolve(int[] pixels) {
        if(width==sourceWidth && height==sourceHeight)return pixels;
        int[] result=new int[width*height];
        for(int y=0;y<height;y++) {
            int p=start(y);
            if(scale==1) {System.arraycopy(pixels,p,result,y*width,width);continue;}
            for(int x=0;x<width;x++,p+=2) {
                int rgb=0;
                for(int c=0;c<24;c+=8) {
                    float s=LINEAR[pixels[p]>>c&255]+LINEAR[pixels[p+1]>>c&255]
                            +LINEAR[pixels[p+sourceWidth]>>c&255]+LINEAR[pixels[p+sourceWidth+1]>>c&255];
                    rgb|=DISPLAY[Math.round(1024*s)]<<c;
                }
                result[y*width+x]=rgb;
            }
        }
        return result;
    }
    float[] resolve(float[] data) {
        if(width==sourceWidth && height==sourceHeight)return data;
        float[] result=new float[width*height*3];
        for(int y=0;y<height;y++) {
            int p=3*start(y),stride=3*sourceWidth;
            if(scale==1) {System.arraycopy(data,p,result,y*width*3,width*3);continue;}
            for(int x=0;x<width;x++,p+=6) for(int c=0;c<3;c++) {
                int i=p+c;
                result[3*(y*width+x)+c]=(data[i]+data[i+3]+data[i+stride]+data[i+stride+3])*.25f;
            }
        }
        return result;
    }
}
