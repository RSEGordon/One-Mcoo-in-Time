package dev.mcoo.time;

/** Centered in the rendered image, measured from the top left. Crop before GPU readback. */
record VideoFrame(int x,int y,int width,int height) {
    static final String[] NAMES={"原生","16:9","17:9","1.85:1","2:1","2.39:1","21:9","3:2","4:3","1:1","竖 4:5","竖 3:4","竖 2:3","竖 9:16"};
    static final int PORTRAIT=10;
    private static final int[] NUM={0,16,17,37,2,239,7,3,4,1,4,3,2,9};
    private static final int[] DEN={1,9,9,20,1,100,3,2,3,1,5,4,3,16};
    static int limited(int value,int longest,int edge){
        if(edge==0 || edge>=longest)return value;
        return Math.max(2,2*(int)Math.round(value*.5*edge/longest));
    }
    static VideoFrame of(int w,int h,int aspect){
        if(aspect==0 || w<2 || h<2)return new VideoFrame(0,0,w,h);
        int a=NUM[aspect],b=DEN[aspect];
        double unit=Math.min((double)w/a,(double)h/b);
        // Use exact even multiples when possible. For ratios like 239:100, avoid
        // throwing away a large strip of the image just to reach a whole multiple.
        int even=(int)unit&~1;
        if(even>=unit*.97)unit=even;
        int cw=Math.clamp(Math.round(unit*a/2)*2,2,w&~1);
        int ch=Math.clamp(Math.round(unit*b/2)*2,2,h&~1);
        return new VideoFrame((w-cw)/2,(h-ch)/2,cw,ch);
    }
    int evenWidth(){return (width+1)&~1;}
    int evenHeight(){return (height+1)&~1;}
    double ratio(){return (double)width/height;}
}
