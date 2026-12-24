package dev.mcoo.time;

import net.minecraft.client.Minecraft;


/** Exercise the actual Tab menu buttons, persistence and rollback in the disposable client. */
final class AutoInputTest {
    private static int ticks,level,white,kelvin,tint;
    private static boolean mode;
    private static Viewfinder v;
    private static InputProfile p;
    private static InputCalibration.Gain measured;
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static void click(int row){
        v.settings.show(v);
        v.settings.click(55,77+48+12,false);
        v.settings.click(192,77+48*2+12,false);
        v.settings.click(440,77+48*row+12,false);
        check(!v.settings.open,"menu action");
    }
    static void tick(Minecraft mc){
        ticks++;
        if(ticks==50){
            mc.setScreenAndShow(v=new Viewfinder());
            v.changeBody(CameraKit.Body.DIGITAL);v.kit.layout=CameraKit.Layout.SONY;
            p=IrisReplay.profile();
            if(p==null){
                var meter=new MenuCatalog(v,()->{},false,false,1).groups().get(2);
                check(!meter.children().get(4).enabled(),"unsupported input");
                System.out.println("STABLE unsupported disabled");v.onClose();System.out.println("STABLE done");mc.stop();return;
            }
            p.automatic(null);mode=p.reference();level=p.level();
            v.session.white=CameraSession.CUSTOM;v.session.ae.customK=4200;v.session.ae.tint=-3;
            white=v.session.white;kelvin=v.kelvin();tint=v.session.ae.tint;
            v.countdown=System.nanoTime()+1000000000L;
            click(4);check(!v.probe.running(),"countdown guard");v.countdown=0;
            click(4);check(v.probe.running(),"start "+v.notice);
        }
        if(ticks==65 || ticks==80){
            System.out.println("STABLE result "+p.id+" "+v.notice+" "+p.automatic());
            check(!v.probe.running() && p.automatic()!=null && p.reference(),"probe failed "+v.notice);
            check(v.session.white==white && kelvin==v.kelvin() && tint==v.session.ae.tint,"changed white balance");
            check(p.automatic().equals(new InputProfile(v.kit.memory,p.id).automatic()),"storage");
            if(ticks==65){measured=p.automatic();click(4);}
            else{
                check(measured.equals(p.automatic()),"drift");
                click(5);
                check(p.automatic()==null && mode==p.reference() && level==p.level(),"rollback");
                System.out.println("STABLE restored "+mode+" "+level);
            }
        }
        if(ticks==87){
            v.onClose();System.out.println("STABLE done");mc.stop();
        }
    }
}
