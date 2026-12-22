package dev.mcoo.time;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

/** Fixed subject, dark and light patches, and a distant wall. Sandbox only. */
final class FlashTest {
    private static int frame;
    private static Viewfinder view;
    private static void tap(int code){var key=new KeyEvent(code,0,0);view.keyPressed(key);view.keyReleased(key);}
    private static void require(boolean value,String label){if(!value)throw new AssertionError(label);}
    private static void snap(String label){
        var mc=Minecraft.getInstance();
        net.minecraft.client.Screenshot.grab(mc.gameDirectory,"flash-"+label+".png",mc.gameRenderer.mainRenderTarget(),1,c->{});
    }
    private static void shoot(int steps,Flash.Gel gel,int speed){
        var flash=view.flash;
        flash.enabled=steps>=0;
        flash.steps=Math.max(0,steps);
        flash.gel=gel;
        view.shutterItem().commit().accept(speed);
        System.out.println("STABLE flash "+flash.summary()+" 1/"+view.shutter()+" f/"+view.aperture()+" ISO "+view.iso());
        var key=new KeyEvent(GLFW_KEY_SPACE,0,0);
        view.keyPressed(key);view.keyReleased(key);
    }
    static void tick(Minecraft mc){
        switch(++frame){
            case 10 -> {
                var server=mc.getSingleplayerServer();
                server.execute(()->{
                    var src=server.getPlayerList().getPlayers().getFirst().createCommandSourceStack();
                    for(String cmd:new String[]{"gamemode spectator @s","time set midnight","tp @s 1700.5 250 206.5 0 5",
                            "fill 1680 250 207 1720 262 225 air","fill 1680 249 205 1720 249 226 smooth_stone",
                            "fill 1680 250 225 1720 255 225 stone_bricks","fill 1702 250 211 1702 252 211 quartz_block",
                            "fill 1703 250 211 1703 252 211 black_concrete","fill 1696 250 214 1697 253 214 oak_planks",
                            "fill 1697 250 214 1697 251 214 red_wool","kill @e[tag=flash13]",
                            "summon minecraft:sheep 1700.5 250 211.5 {NoAI:1b,Silent:1b,Tags:[\"flash13\"],Rotation:[90f,0f]}"})
                        server.getCommands().performPrefixedCommand(src,cmd);
                });
            }
            case 50 -> {
                mc.setScreenAndShow(view=new Viewfinder());view.changeBody(CameraKit.Body.DIGITAL);
                view.kit.photo=Capture.supportsHdr()?Capture.Format.BOTH:Capture.Format.PNG;
                view.session.timing=new TimedDrive();view.kit.lens=LensSpec.SHIFT;view.fitLens();
                view.mode(Exposure.Mode.M);view.session.ae.autoIso=false;view.session.sensitivity=3;view.session.white=view.session.look=0;
                view.kit.meter=3;view.session.af.manualDistance(5);view.apertureItem().commit().accept(10);view.flash.beam=1;
            }
            case 78 -> shoot(-1,Flash.Gel.CLEAR,39);
            case 86 -> shoot(12,Flash.Gel.CLEAR,39);
            case 94 -> shoot(6,Flash.Gel.CLEAR,39);
            case 102 -> shoot(0,Flash.Gel.CLEAR,39);
            case 110 -> shoot(6,Flash.Gel.CTB,39);
            case 118 -> shoot(6,Flash.Gel.BLUE,39);
            case 126 -> shoot(-1,Flash.Gel.CLEAR,28);
            case 134 -> shoot(6,Flash.Gel.CLEAR,28);
            case 145,177,209 -> {
                double z=225-(frame==145?3.5:frame==177?7:14);
                var server=mc.getSingleplayerServer();
                server.execute(()->server.getCommands().performPrefixedCommand(
                        server.getPlayerList().getPlayers().getFirst().createCommandSourceStack(),
                        "tp @s 1710.5 250 "+z+" 0 0"));
                view.session.af.manualDistance((float)(225-z));
            }
            case 161,193,225 -> shoot(-1,Flash.Gel.CLEAR,39);
            case 168,200,232 -> shoot(6,Flash.Gel.CLEAR,39);
            case 243 -> {
                tap(293);tap(66);require(view.equipment.open,"F4 to bag");
                tap(264);require(view.flash.unit==FlashUnit.MINI,"mini");tap(265);tap(257);
                view.changeBody(CameraKit.Body.FILM);view.kit.reload();view.kit.wind();
                view.mode(Exposure.Mode.M);view.session.af.manualDistance(14);view.apertureItem().commit().accept(10);
                tap(66);tap(263);tap(265);require(view.flash.unit==FlashUnit.BULB,"film bulb");
            }
            case 254 -> {snap("bulb");tap(293);require(view.flash.open,"bag to F4");}
            case 262 -> {tap(257);shoot(0,Flash.Gel.CLEAR,39);}
            case 270 -> {
                require(view.kit.needsWind(),"bulb exposure");PhotoWriter.rewind();
                var server=mc.getSingleplayerServer();server.execute(()->server.getCommands().performPrefixedCommand(
                        server.getPlayerList().getPlayers().getFirst().createCommandSourceStack(),"tp @s 1700.5 250 208.5 0 6"));
            }
            case 280 -> {
                view.changeBody(CameraKit.Body.INSTANT);view.kit.reload();view.mode(Exposure.Mode.M);
                tap(66);tap(263);tap(264);require(view.flash.unit==FlashUnit.SOFT,"soft");tap(257);
            }
            case 295 -> shoot(0,Flash.Gel.CLEAR,39);
            case 398 -> {tap(293);tap(66);tap(265);require(view.flash.unit==FlashUnit.INSTANT,"strong");}
            case 408 -> {snap("instant");tap(257);shoot(0,Flash.Gel.CLEAR,39);}
            case 420 -> {
                view.changeBody(CameraKit.Body.FILM);require(view.flash.unit==FlashUnit.BULB,"reload bulb");
                view.changeBody(CameraKit.Body.ACTION);require(!view.flash.enabled,"action");
                view.changeBody(CameraKit.Body.INSTANT);require(view.flash.unit==FlashUnit.INSTANT,"reload strong");
                System.out.println("STABLE done");mc.stop();
            }
        }
    }
}
