package dev.mcoo.time;

import org.joml.Matrix4f;
import org.joml.Vector4f;
import static dev.mcoo.time.ReplayStarTrails.*;

final class StarTrailRegression {
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }

    static void run(){
        var projection=new Matrix4f().perspective((float)Math.toRadians(70),16f/9f,.05f,512);
        var view=new Matrix4f().rotateX(.28f).rotateY(-.53f).translate(-500,100,1000);
        var pan=new Matrix4f().rotateX(-1).rotateY(1);
        check(new Settings(-100,200,-4,Float.NaN).equals(new Settings(-90,100,0,70)),"Trail control limits");
        begin(new Settings(-45,26,70,85));
        try{
            check(orbit(projection,pan).equals(new Vector4f()),"Do not lock the pole while warming up");
            arm(0);
            var start=orbit(projection,view);
            check(start.w==0 && Math.abs(softness()-.85f)<1e-5,"Start with points");
            var screen=projection.transform(view.transform(new Vector4f(start)));
            check(Math.abs(screen.x/screen.w+.48f)<1e-5 && Math.abs(screen.y/screen.w+.40f)<1e-5,"Top-left coordinates");
            commit();commit();
            check(orbit(projection,pan).equals(new Vector4f()),"Progress draws must not see the trail");
            arm(3);
            var middle=orbit(projection,pan);
            check(Math.abs(middle.w+Math.PI/8)<1e-5 && middle.x==start.x && middle.y==start.y && middle.z==start.z,
                    "Camera movement changed the pole or extra draws advanced the sweep");
            commit();
            arm(3);
            check(Math.abs(orbit(projection,pan).w+Math.PI/4)<1e-5,"Full reverse sweep");
        }finally{finish();}
        arm(3);
        check(orbit(projection,view).equals(new Vector4f()) && softness()==0,"Cancelled export leaked into another job");
        begin(Settings.DEFAULT);
        arm(1);
        check(orbit(projection,pan).w==0 && orbit(projection,pan).isFinite(),"Single frame");
        finish();

        String stub="""
                uniform mat4 gbufferModelViewInverse;
                const float starFactor = 1024.0;
                void update(){starCoord *= 0.2;}
                void main(){
                    vec2 starCoord = GetStarCoord(viewPos.xyz, 0.5);
                    vec3 starColor = GetStars(starCoord, VdotU, VdotS);
                    starColor += GetShootingStars(starCoord, VdotU, VdotS);
                }
                """;
        String plain=StarTrailShader.adapt(stub);
        check(plain.contains("omtSweep(starCoord, viewPos.xyz") && plain.contains("GetStars(original, up, sun ")
                && plain.contains("GetShootingStars(starCoord, VdotU, VdotS)") && !plain.contains("sizeMult"),"Unbound star call");
        String multi=stub.replace("0.2;","0.2 / (1.5 * sizeMult);")
                .replace("VdotS);","VdotS, 1.0, 0.0);")
                .replace("starColor +=", "starColor = max(starColor, GetStars(starCoord,VdotU,VdotS,0.66,0.0)); starColor +=");
        String result=StarTrailShader.adapt(multi);
        check(result.contains("1.5 * sizeMult") && result.indexOf("omtSweep(starCoord")!=result.lastIndexOf("omtSweep(starCoord")
                && result.equals(StarTrailShader.adapt(result)),"Layered stars / re-entry");
        for(String unsupported:new String[]{"void main(){}",multi.replace("sizeMult","other"),stub.replace("1024.0","512.0"),
                stub.replace("viewPos.xyz","ray"),stub.replace("GetStars(","NoStars(")})
            check(unsupported.equals(StarTrailShader.adapt(unsupported)),"Unknown star shader was modified");
        System.out.println("Flashback star trails: frame lifetime, pole, arc and sky adapters passed");
    }
}
