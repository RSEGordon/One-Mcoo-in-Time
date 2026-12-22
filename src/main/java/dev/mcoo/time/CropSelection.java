package dev.mcoo.time;

/** Draft geometry in source pixels. The committed box is shared by FFmpeg preview and export. */
final class CropSelection {
    record Box(int x,int y,int width,int height,int preset) {}
    static final String[] NAMES={"自由","原比例","1:1","4:3","3:2","16:9","9:16","4:5","2.39:1"};
    private static final double[] RATIOS={0,0,1,4./3,1.5,16./9,9./16,.8,2.39};
    final int width,height;
    final double scale,left,top;
    private double x,y,w,h;
    private int preset;
    private double downX,downY,oldX,oldY,oldW,oldH;
    private int horizontal,vertical;
    private boolean dragging;

    CropSelection(int width,int height,Box previous){
        this.width=width;this.height=height;
        scale=Math.min(336./width,208./height);
        left=181-width*scale/2;top=136-height*scale/2;
        if(previous==null)reset();
        else {x=previous.x;y=previous.y;w=previous.width;h=previous.height;preset=previous.preset;}
    }
    void reset(){x=y=0;w=width;h=height;preset=0;dragging=false;}
    private double ratio(){return preset==1?(double)width/height:RATIOS[preset];}
    void preset(int i){
        dragging=false;preset=Math.floorMod(i,NAMES.length);
        if(preset==0)return;
        double cx=x+w/2,cy=y+h/2,r=ratio();
        w=Math.min(width,height*r);h=w/r;
        move(cx,cy);
    }
    private void move(double cx,double cy){
        x=Math.clamp(cx-w/2,0.,Math.max(0.,width-w));
        y=Math.clamp(cy-h/2,0.,Math.max(0.,height-h));
    }
    Box box(){
        int cw=Math.clamp((int)Math.round(w),1,width),ch=Math.clamp((int)Math.round(h),1,height);
        return new Box(Math.clamp((int)Math.round(x),0,width-cw),Math.clamp((int)Math.round(y),0,height-ch),cw,ch,preset);
    }
    int sx(double px){return (int)Math.round(left+px*scale);}
    int sy(double py){return (int)Math.round(top+py*scale);}
    void begin(double mx,double my){
        double px=(mx-left)/scale,py=(my-top)/scale,t=5/scale;
        if(px<x-t || px>x+w+t || py<y-t || py>y+h+t)return;
        horizontal=Math.abs(px-x)<=t?-1:Math.abs(px-x-w)<=t?1:0;
        vertical=Math.abs(py-y)<=t?-1:Math.abs(py-y-h)<=t?1:0;
        oldX=x;oldY=y;oldW=w;oldH=h;downX=px;downY=py;dragging=true;
    }
    void end(){dragging=false;}
    void drag(double mx,double my){
        if(!dragging)return;
        double dx=(mx-left)/scale-downX,dy=(my-top)/scale-downY;
        int a=horizontal,b=vertical;
        double cx=oldX+oldW/2,cy=oldY+oldH/2;
        if(a==0 && b==0){move(cx+dx,cy+dy);return;}
        double fixedX=cx-a*oldW/2,fixedY=cy-b*oldH/2;
        double maxW=a<0?fixedX:a>0?width-fixedX:2*Math.min(cx,width-cx);
        double maxH=b<0?fixedY:b>0?height-fixedY:2*Math.min(cy,height-cy);
        double min=14/scale,r=ratio();
        if(r==0){
            w=Math.clamp(oldW+a*dx,Math.min(min,maxW),maxW);
            h=Math.clamp(oldH+b*dy,Math.min(min,maxH),maxH);
        }else{
            double limit=Math.min(maxW,r*maxH);
            double change=a==0?b*dy*r:b==0?a*dx:(a*dx+b*dy/r)/(1+1/(r*r));
            w=Math.clamp(oldW+change,Math.min(limit,min*Math.max(1,r)),limit);h=w/r;
        }
        move(fixedX+a*w/2,fixedY+b*h/2);
    }
    void zoom(int direction){
        double cx=x+w/2,cy=y+h/2;
        double max=Math.min(width/w,height/h),min=Math.min(max,14/(scale*Math.min(w,h)));
        double factor=Math.clamp(direction>0?.9:1/.9,min,max);
        w*=factor;h*=factor;move(cx,cy);
    }
}
