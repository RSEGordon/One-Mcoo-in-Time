package dev.mcoo.time;

/** Shift in millimetres, tilt and the orientation of the tilt axes in degrees. */
public record ReplayMovements(double shiftX,double shiftY,double tiltX,double tiltY,double rotation) {
    public static final ReplayMovements ZERO=new ReplayMovements(0,0,0,0,0);
    public ReplayMovements {
        shiftX=limit(shiftX,12);shiftY=limit(shiftY,12);
        tiltX=limit(tiltX,8.5);tiltY=limit(tiltY,8.5);
        rotation=limit(rotation,180);
    }
    private static double limit(double value,double max){
        return Double.isFinite(value)?Math.clamp(value,-max,max):0;
    }
    ReplayMovements forLens(String id){
        if("SHIFT".equals(id))return this;
        if(!"TILT50".equals(id))return ZERO;
        return shiftX==0 && shiftY==0?this:new ReplayMovements(0,0,tiltX,tiltY,rotation);
    }
    ReplayMovements lerp(ReplayMovements b,double t){
        return new ReplayMovements(shiftX+(b.shiftX-shiftX)*t,shiftY+(b.shiftY-shiftY)*t,
                tiltX+(b.tiltX-tiltX)*t,tiltY+(b.tiltY-tiltY)*t,rotation+(b.rotation-rotation)*t);
    }
}
