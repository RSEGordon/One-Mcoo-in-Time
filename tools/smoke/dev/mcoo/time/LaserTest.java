package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

final class LaserTest {
    private static int time;
    private static Viewfinder view;
    private static void commands(Minecraft mc,String... lines){
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            var src=server.getPlayerList().getPlayers().getFirst().createCommandSourceStack();
            for(var line:lines)server.getCommands().performPrefixedCommand(src,line);
        });
    }
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
        System.out.println("STABLE laser "+message);
    }
    static void tick(Minecraft mc){
        switch(++time){
            case 10 -> {
                var axis=new Vec3(0,0,-1);
                check(LaserDamage.inside(new Vec3(0,0,-4),axis,5)
                    && !LaserDamage.inside(new Vec3(.04,0,-4),axis,5)
                    && !LaserDamage.inside(new Vec3(0,0,4),axis,5)
                    && !LaserDamage.inside(new Vec3(0,0,-6),axis,5),"axis, radius and range");
                commands(mc,"gamemode spectator @s","tp @s 2000.5 250 206.5 0 0","kill @e[tag=omt_laser_test]");
            }
            case 60 -> {
                var eye=mc.gameRenderer.mainCamera().position();
                commands(mc,"setblock 2000 251 209 stone",
                    "summon block_display 2000.4375 "+(eye.y-.0625)+" 212.5 {Tags:[omt_laser_test],block_state:{Name:'minecraft:quartz_block'},brightness:{block:15,sky:15},transformation:{scale:[0.125f,0.125f,0.0625f],translation:[0f,0f,0f],left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f]}}");
                mc.setScreenAndShow(view=new Viewfinder());
                view.changeBody(CameraKit.Body.DIGITAL);
                LaserDamage.repair(view);
            }
            case 100 -> {
                check(LaserDamage.defect(view.kit)==0,"wall blocks");
                commands(mc,"setblock 2000 251 209 air");
            }
            case 135 -> {
                check(LaserDamage.defect(view.kit)!=0,"digital hit");
                commands(mc,"setblock 2000 251 209 stone");
            }
            case 150 -> {
                view.kit.memory.setProperty("memory.media.folder","LaserLab");
                view.kit.photo=Capture.Format.PNG;
                view.shutterButton();
                System.out.println("STABLE laser photo "+Capture.albumRoot());
            }
            case 190 -> {
                check(!Capture.busy(),"capture completed");
                commands(mc,"setblock 2000 251 209 air");
                view.changeBody(CameraKit.Body.FILM);
            }
            case 215 -> {
                check(LaserDamage.defect(view.kit)==0,"film unaffected");
                view.changeBody(CameraKit.Body.ACTION);
                check(LaserDamage.defect(view.kit)==0,"independent action sensor");
            }
            case 245 -> {
                check(LaserDamage.defect(view.kit)!=0,"action hit");
                view.bag();
                check(view.equipment.hit(410,330)==86,"repair button");
                view.equipment.choose(view,86);
                check(LaserDamage.defect(view.kit)==0,"action repair");
                view.changeBody(CameraKit.Body.DIGITAL);
                check(LaserDamage.defect(view.kit)!=0,"digital retained");
                LaserDamage.repair(view);
                commands(mc,"kill @e[tag=omt_laser_test]");
                view.onClose();
            }
            case 255 -> mc.stop();
        }
    }
}
