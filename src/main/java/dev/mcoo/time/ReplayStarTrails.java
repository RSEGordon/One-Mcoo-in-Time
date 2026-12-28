package dev.mcoo.time;

import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Each export has one world-space rotation axis. Only the optional framing mode needs a camera. */
public final class ReplayStarTrails {
    private ReplayStarTrails(){}

    public record Settings(float degrees,float x,float y,float softness,boolean worldAxis,float elevation) {
        // Complementary Unbound's default sunPathRotation is -40 degrees.
        // The normal to its daily path points 40 degrees above world north (-Z).
        public static final Settings DEFAULT=new Settings(45,50,40,70,true,40);

        /** Preserve the original four-argument API for explicit first-frame compositions. */
        public Settings(float degrees,float x,float y,float softness){
            this(degrees,x,y,softness,false,40);
        }
        public Settings {
            degrees=Float.isFinite(degrees)?Math.clamp(degrees,-90,90):45;
            x=Float.isFinite(x)?Math.clamp(x,0,100):50;
            y=Float.isFinite(y)?Math.clamp(y,0,100):40;
            softness=Float.isFinite(softness)?Math.clamp(softness,0,100):70;
            elevation=Float.isFinite(elevation)?Math.clamp(elevation,-90,90):40;
        }
        private Vector3f axis(){
            if(!worldAxis)return null;
            if(Math.abs(elevation)==90)return new Vector3f(0,Math.signum(elevation),0);
            double a=Math.toRadians(elevation);
            return new Vector3f(0,(float)Math.sin(a),(float)-Math.cos(a)).normalize();
        }
    }

    // Only touched on the render thread. Flashback also renders dummy frames and UI
    // between output frames; do not let those advance the sweep or set the pole.
    private static Settings settings;
    private static Vector3f pole;
    private static int frame;
    private static boolean armed;
    private static float angle;

    public static boolean available(){return IrisReplay.supportsStarTrails();}
    public static boolean inJob(){return settings!=null;}
    public static boolean drawMesh(){
        return armed && IrisReplay.starMode()==StarTrailShader.Mode.MESH;
    }
    public static void begin(Settings choice){
        settings=choice;
        pole=choice==null?null:choice.axis();
        frame=0;
        armed=false;
    }
    public static void arm(int total){
        if(settings==null)return;
        // progressOutOf is populated at the end of frame 0, not at job creation.
        angle=(float)Math.toRadians(settings.degrees())*Math.min(1f,frame/(float)Math.max(1,total-1));
        armed=true;
    }
    public static void commit(){
        if(armed)frame++;
        armed=false;
    }
    public static void finish(){begin(null);}

    public static Vector4f orbit(Matrix4fc projection,Matrix4fc view){
        if(!armed || projection==null || view==null)return new Vector4f();
        if(pole==null){
            var ray=new Vector3f(settings.x()*.02f-1,1-settings.y()*.02f,0);
            projection.invert(new Matrix4f()).transformProject(ray);
            view.invert(new Matrix4f()).transformDirection(ray).normalize();
            if(!ray.isFinite())return new Vector4f();
            pole=ray;
        }
        return new Vector4f(pole,angle);
    }
    public static float worldMode(){return armed && settings.worldAxis()?1f:0f;}
    public static float softness(){return armed?settings.softness()*.01f:0;}
}
