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
        v.settings.click(440,77+48*row+45,false);
        check(v.settings.open && !v.probe.running(),"row gap activated action");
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
                v.session.optics.correctWarp=false;
                v.session.af.manualDistance(3f);
                click(5);check(v.probe.running(),"report started");
            }
        }
        if(ticks>=87){
            if(v.probe.lastReport==null && ticks<180)return;
            check(v.probe.lastReport!=null && java.nio.file.Files.exists(v.probe.lastReport.resolve("index.html")),"report missing");
            check(p.automatic()==null && mode==p.reference() && level==p.level(),"report changed calibration");
            for(String file:new String[]{"sensor.html","lens.html","sensor-sweep.csv","sensor-summary.csv","optics-mtf.csv"})
                check(java.nio.file.Files.isRegularFile(v.probe.lastReport.resolve(file)),file);
            for(String file:new String[]{"scene.csv","lens.csv"}){
                try(var rows=java.nio.file.Files.lines(v.probe.lastReport.resolve(file))){
                    check(rows.count()==102,file);
                }catch(java.io.IOException e){throw new AssertionError(e);}
            }
            check(v.session.white==white && kelvin==v.kelvin() && tint==v.session.ae.tint,"report changed WB");
            System.out.println("STABLE chart report "+v.probe.lastReport);
            v.onClose();System.out.println("STABLE done");mc.stop();
        }
    }
}
