package dev.mcoo.time;

import java.awt.*;
import java.util.List;
import java.util.Arrays;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import static org.lwjgl.glfw.GLFW.*;
import static dev.mcoo.time.Viewfinder.Setting.*;

/** Camera MENU: category → group → item → optional sub-menu → value. */
final class CameraMenu {
    enum Dial {
        PHOTO("静止影像"), MOVIE("动态影像"), SQ("S&Q");
        final String title;
        Dial(String title) { this.title=title; }
    }
    record Item(String name,String value,List<Item> children,IntFunction<String> option,
                int min,int max,int current,IntConsumer commit) {
        Item named(String label) {return new Item(label,value,children,option,min,max,current,commit);}
        boolean enabled() { return !children.isEmpty() || commit!=null; }
    }
    private static Item group(String name,Item... items) {
        return new Item(name,"›",List.of(items),null,0,0,0,null);
    }
    private static Item action(String name,String value,Runnable fn) {
        return new Item(name,value,List.of(),null,0,0,0,fn==null?null:i->fn.run());
    }
    static Item choice(String name,int current,int min,int max,IntFunction<String> label,IntConsumer commit) {
        return new Item(name,label.apply(current),List.of(),label,min,max,current,commit);
    }
    private static Item choices(String name,int current,String[] labels,IntConsumer commit) {
        return choice(name,current,0,labels.length-1,i->labels[i],commit);
    }
    private static Item toggle(String name,boolean current,IntConsumer commit) {
        return choices(name,current?1:0,new String[]{"关","开"},commit);
    }

    private static final String[] TABS={"拍摄","曝光/颜色","对焦","设置"};
    private static final Color[] COLORS={new Color(235,75,60),new Color(235,90,143),new Color(153,117,232),new Color(242,178,50)};
    private static final Color WHITE=new Color(245,245,246), DIM=new Color(170,176,182), DARK=new Color(22,23,26);
    boolean open;
    private int tab,section,row,sub,depth,draft;
    private Item edit;
    private Item[] fn;
    private boolean shortcuts;
    Item fnItem(Viewfinder v,int id){view=v;rebuild();return fn[id];}
    private List<Item> groups;
    private Viewfinder view;
    private final PresetMenu preset=new PresetMenu();
    private boolean alternate() {return !shortcuts && view.kit.digital() && view.kit.layout!=CameraKit.Layout.SONY;}

    private Item rate(CameraKit k) {
        return choice("记录帧速率",Arrays.binarySearch(CameraKit.RATES,k.fps),0,CameraKit.RATES.length-1,
                i->CameraKit.RATES[i]+"p",i->k.fps=CameraKit.RATES[i]);
    }
    private void rebuild() {
        var v=view; var t=v.timing; var k=v.kit;
        Item scale=choice("界面大小",k.uiScale(),0,CameraKit.SCALES.length-1,CameraKit::scaleName,k::scale);
        Item flash=action("闪光灯 · F4",v.flash.summary(),()->{close();v.flash.show(v);});
        if(!k.digital()) {
            boolean instant=k.body==CameraKit.Body.INSTANT;
            Item media=action((instant?"相纸":"胶卷")+(k.locked()?" · 已锁定":" · 选择"),k.stock().name,()->{close();v.bag();v.equipment.show(instant?5:2);});
            Item timer=choices("自拍定时",v.drive,new String[]{"关","2 秒","10 秒"},i->v.drive=i);
            Item compensation=choice("曝光补偿",v.thirds,-12,12,i->String.format(java.util.Locale.ROOT,"%+.1f EV",i/3f),i->v.thirds=i);
            Item playback=action("回放相纸","Backspace",()->{close();v.playback();});
            Item change=action("更换机身",k.body.label,()->{close();v.bag();});
            Item sound=toggle("机械音效",k.sounds,i->k.sounds=i!=0);
            if(instant) {
                Item border=choices("相纸边框",k.border,InstantPrint.BORDERS,i->k.border=i);
                Item date=toggle("日期印记",k.stampDate,i->k.stampDate=i!=0);
                Item signature=action("签名落款",k.signature.isEmpty()?"未设置":"已设置",()->{close();v.editSignature();});
                groups=List.of(group("拍立得",media,playback,flash,compensation,timer,border,date,signature,sound,scale,change));
            } else {
                Item filmLens=action("更换镜头",k.lens.name,()->{close();v.bag();v.equipment.show(1);});
                Item meter=choices("测光方式",k.meter,CameraKit.FILM_METERS,v::meterMode);
                Item automatic=toggle("自动测光",k.filmAutoMeter,i->v.autoMeter(i!=0));
                Item manual=k.filmAutoMeter?choices("曝光方式",v.ae.fixedTime()?1:0,new String[]{"光圈优先 · A","手动曝光 · M"},i->v.mode(i==0?Exposure.Mode.A:Exposure.Mode.M)):action("曝光方式","手动曝光 · M",null);
                Item handheld=action("手持测光表","J  取出",()->{close();v.showMeter();});
                Item spot=choices("点测光直径",k.spot,new String[]{"小 · 5%","中 · 10%","大 · 20%"},i->{k.spot=i;v.meterMode(2);});
                Item screen=choices("对焦屏",k.screen,CameraKit.SCREENS,v::screen);
                Item finder=choices("取景方式",k.rangefinder?2:k.waist?1:0,new String[]{"单反 · 眼平","单反 · 腰平","旁轴 · 黄斑"},v::finder);
                Item gate=k.locked()?action("画幅 · 已锁定",k.gate.title,null):choice("胶片规格 / 画幅",k.gate.ordinal(),0,CameraKit.Gate.values().length-1,i->{var g=CameraKit.Gate.values()[i];return g.title+"   ·   "+g.frames+" 张";},v::filmGate);
                Item rolls=action("胶卷暗盒","Backspace",()->{close();v.playback();});
                Item rewind=k.locked() && !Capture.busy()?choices("提前收卷",0,new String[]{"取消 · 保留当前卷","确认封卷 · 剩余 "+k.remaining()+" 格全黑"},i->{
                    if(i==1){close();Capture.rewind();}
                }):action("提前收卷",Capture.busy()?"写入中":"无未完卷",null);
                Item advance=choices("过片方式",k.manualWind?0:1,new String[]{"手动 · V","自动"},i->{
                    if(i==1 && k.needsWind()){k.wind();v.mechanism.wind();}
                    k.manualWind=i==0;
                });
                groups=List.of(group("胶片相机",media,filmLens,gate,automatic,manual,handheld,v.apertureItem(),v.shutterItem(),compensation,meter,spot,flash,screen,finder,timer,rolls,advance,sound,scale,change,rewind));
            }
            return;
        }
        boolean still=v.dial==Dial.PHOTO;
        var a=v.ae;
        Item exposure=choices("照相模式",a.mode.ordinal(),Exposure.NAMES,i->v.mode(Exposure.Mode.values()[i]));
        Item follow=choices("对焦",t.continuous?1:0,new String[]{"首帧锁定","持续"},i->t.continuous=i!=0);
        Item ae=choices("AE跟踪灵敏度",t.ae,new String[]{"锁定","低","中","高"},i->t.ae=i);
        Item iso=choice("ISO",a.autoIso?0:v.sensitivity+1,0,Exposure.ISOS.length,i->i==0?"ISO AUTO":Exposure.isoName(i-1),i->{a.autoIso=i==0;if(i>0)v.sensitivity=i-1;});
        Item signal=choices("测光信号",a.signal,new String[]{"显示亮度","场景线性","高光优先"},i->{a.signal=i;if(k.meter==3)k.meter=0;});
        Item auto=group("ISO AUTO 设置",
                choice("最低 ISO",a.minIso,0,a.maxIso,Exposure::isoName,i->a.minIso=i),
                choice("最高 ISO",a.maxIso,a.minIso,Exposure.ISOS.length-1,Exposure::isoName,i->a.maxIso=i),
                choice("最小快门速度",a.minSpeed,0,Exposure.MINIMUM.length-1,i->i==0?"自动（焦距）":"1/"+Exposure.MINIMUM[i],i->a.minSpeed=i));
        Item zebra=choice("斑马线显示",a.zebra,0,Exposure.ZEBRA.length-1,i->i==0?"关":Exposure.ZEBRA[i]+"%",i->a.zebra=i);
        Item monitor=group("监看与色彩",choices("曝光监看",a.monitor,Exposure.MONITORS,i->a.monitor=i),zebra,
                choices("直方图",a.rgb?1:0,new String[]{"亮度","RGB 分通道"},i->{a.rgb=i==1;v.display=1;}),
                choices("构图辅助",a.guide,Exposure.GUIDES,i->{a.guide=i;v.grid=true;}),
                choice("自定义色温",a.customK/50,40,240,i->i*50+" K",i->{a.customK=i*50;v.white=Viewfinder.CUSTOM;}),
                choice("色偏 G / M",a.tint,-15,15,i->i==0?"中性":(i<0?"G ":"M ")+Math.abs(i),i->a.tint=i),
                action("焦点灰卡取样","Shift + W",()->{close();v.greyCard();}),
                k.action()?action("传感器","行动广角",null):choices("数码片幅",a.sensor,Exposure.SENSORS,i->{a.sensor=i;v.af.center();}));
        Item movie=choices("文件格式（动态影像）",k.log?1:0,new String[]{"H.264 MP4","S-Log3 MOV"},i->k.log=i==1);
        Item mode=group("照相模式",exposure);
        Item delay=choices(still?"拍摄模式":"自拍定时",v.driveIndex(),still?new String[]{"单张拍摄","自拍定时 2秒","自拍定时 10秒","低速连拍 3 fps","高速连拍 8 fps"}:new String[]{"关","2秒","10秒"},v::setDrive);
        Item steady=choices("取景防抖",t.stabilization,new String[]{"关","标准","仅俯仰"},i->t.stabilization=i);
        Item slow=group("慢门合成",choices("合成方式",t.trails?1:0,new String[]{"时间平均","光轨 · 变亮"},i->t.trails=i!=0),
                choice("减光镜",t.nd,0,TimedDrive.AUTO_ND,TimedDrive::ndLabel,i->t.nd=i),follow);
        {
            Item photo=choice("文件格式（静止影像）",k.selected().ordinal(),0,Capture.supportsHdr()?Capture.Format.values().length-1:1,
                    i->Capture.Format.values()[i].label,i->k.photo=Capture.Format.values()[i]);
            Item interval=group("间隔拍摄功能",toggle("间隔拍摄",t.intervalPhotos,i->{t.intervalPhotos=i==1;v.drive=t.burst=0;if(i==1)t.stack=TimedDrive.Stack.OFF;}),
                    choice("拍摄开始时间",t.delay,1,5999,i->i/60+"分 "+i%60+"秒",i->t.delay=i),
                    choice("拍摄间隔",t.interval,1,60,i->i+"秒",i->t.interval=i),
                    choice("拍摄次数",t.count,1,9999,i->i+"张",i->t.count=i),ae,follow);
            Item frame=group("静帧设置",
                    choices("渲染长边",t.size,new String[]{"窗口原生","1920 px","2560 px","3840 px","3840 → 1920","8K 分块","8K → 4K"},i->t.size=i),
                    choices("纵横比",t.aspect,TimedDrive.ASPECTS,v::aspect),
                    choices("多帧降噪",t.noise,new String[]{"关","4 帧","8 帧","16 帧"},i->{t.noise=i;if(i!=0)t.stack=TimedDrive.Stack.OFF;}),
                    choice("包围与合成",t.stack.ordinal(),0,TimedDrive.Stack.values().length-1,i->TimedDrive.Stack.values()[i].title,i->{
                        t.stack=TimedDrive.Stack.values()[i];
                        if(i!=0){t.noise=t.burst=0;t.intervalPhotos=false;}
                    }),
                    choice("曝光间隔",t.step,1,3,i->"±"+i+" EV",i->t.step=i),
                    choice("焦点张数",t.planes,3,15,i->i+" 张",i->t.planes=i),
                    choice("焦点范围",t.span,1,4,i->"距离 ÷"+(1<<i)+" 至 ×"+(1<<i),i->t.span=i));
            Item quality=group("影像质量/记录",photo,frame,movie,group("动态影像设置",rate(k)));
            Item grid=toggle("网格线显示",v.grid,i->v.grid=i!=0);
            int[] rates={1,2,4,8,15,24,25,30,50,60};
            Item sq=choices("拍摄模式（S&Q/延时）",t.slowQuick?0:1,new String[]{"慢和快动作","缩时摄影"},i->t.slowQuick=i==0);
            Item lapse=group("缩时摄影设置",rate(k),choice("间隔时间",t.lapseSeconds,1,60,i->i+"秒",i->t.lapseSeconds=i),
                    choice("拍摄帧数",t.lapseFrames,0,9999,i->i==0?"不限":i+"帧",i->t.lapseFrames=i),ae,follow);
            Item speed=group("慢和快设置",rate(k),choice("帧速率",Arrays.binarySearch(rates,t.captureRate),0,rates.length-1,
                    i->rates[i]+" fps",i->t.captureRate=rates[i]));
            Item bulb=group("BULB定时器设置",toggle("BULB定时器",t.bulbTimer,i->t.bulbTimer=i==1),
                    choice("曝光时间",t.bulbSeconds,2,900,i->i+"秒",i->t.bulbSeconds=i));
            var recipe=v.recipe;
            Item[] params=new Item[7];
            params[0]=choices("套用配方",Math.max(0,Arrays.asList(Recipe.PRESETS).indexOf(recipe)),Recipe.NAMES,i->v.recipe=Recipe.PRESETS[i]);
            for(int j=0;j<5;j++) {
                int n=j;
                params[j+1]=choice(Recipe.LABELS[j],recipe.values()[j],-10,10,i->String.format(java.util.Locale.ROOT,"%+d",i),i->v.recipe=v.recipe.with(n,i));
            }
            params[6]=choices("配方文件",0,new String[]{"—","导入","导出"},i->{if(i>0){close();v.recipeFile(i==2);}});
            Item grade=group("摄影配方",params);
            Item calibration=Capture.supportsHdr()?choice("光影线性校准",v.calibration(),-12,12,i->String.format(java.util.Locale.ROOT,"%+.1f EV",i/3.),v::calibrate):action("光影线性校准","无 HDR",null);
            var colorGroups=List.of(still?group("曝光",bulb,iso,auto):group("曝光",iso,auto),
                    group("曝光补偿",choice("曝光补偿",v.thirds,-12,12,i->String.format(java.util.Locale.ROOT,"%+.1f EV",i/3f),i->v.thirds=i)),
                    group("测光",choices("测光模式",k.meter,new String[]{"平均","中央重点","点测光","光影原生"},i->k.meter=i),signal,calibration),
                    group("白平衡",choice("白平衡 · W",v.white,0,Viewfinder.TEMPS.length-1,v::whiteName,i->v.white=i)),
                    group("颜色/色调",choices("创意外观",v.look,Viewfinder.LOOKS,i->v.look=i),grade),
                    group("监看与色彩",monitor.children().subList(0,4).toArray(Item[]::new)),
                    group("色温与片幅",monitor.children().subList(4,8).toArray(Item[]::new)));
            var af=v.af;
            Item beep=toggle("合焦提示音",k.focusSound,i->k.focusSound=i!=0);
            var focusGroups=List.of(group("AF/MF",choice("对焦模式",af.mode.ordinal(),0,Focus.Mode.values().length-1,
                    i->Focus.Mode.values()[i].label,i->af.select(Focus.Mode.values()[i])),
                    choice("AF跟踪灵敏度",af.sensitivity,0,4,i->Integer.toString(i+1),i->af.sensitivity=i),beep),
                    group("对焦区域",choice("对焦区域",af.area.ordinal(),0,Focus.Area.values().length-1,
                            i->Focus.Area.values()[i].label,i->af.cycleArea(i-af.area.ordinal()))),
                    group("被摄体识别",choice("识别目标",af.target.ordinal(),0,Focus.Target.values().length-1,
                            i->Focus.Target.values()[i].label,i->af.cycleTarget(i-af.target.ordinal()))),
                    group("峰值显示",toggle("峰值显示",af.peaking,i->{af.peaking=i!=0;v.focusBand=false;}),
                            toggle("景深范围 · Shift+K",v.focusBand,i->v.focusBand=i!=0)));
            Item lens=action("镜头与滤镜","L",()->jump(1)), glass=action("镜头特性","O",()->jump(2)), assist=action("对焦辅助","J",()->jump(3));
            Item bag=action("器材库","B",()->{close();v.bag();}), hiore=action("HiOre 快速拍摄","›",()->{close();v.hiore();});
            Item layout=k.action()?action("操作指南","/",()->{close();v.help=true;}):action("菜单样式",k.layout.title,()->{close();v.bag();v.equipment.styles();});
            var o=v.optics;
            Item corrections=group("镜头补偿",toggle("周边光量",o.correctShade,i->o.correctShade=i!=0),
                    toggle("横向色差",o.correctColor,i->o.correctColor=i!=0),toggle("畸变补偿",o.correctWarp,i->o.correctWarp=i!=0),
                    toggle("呼吸补偿",o.correctBreath,i->o.correctBreath=i!=0),action("最近对焦",o.minimum()+" m",null));
            Item[] bindings=new Item[5];
            for(int j=0;j<5;j++) {
                int n=j;
                bindings[n]=choices("按键  "+((n+6)%10),v.controls.button(n),Controls.BUTTONS,i->v.controls.assign(n,i));
            }
            Item buttons=group("自定义按键",bindings);
            Item stars=choices("星芒 · Shift+O",v.starLevel(),Optics.STARS,v::starLevel);
            Item optics=still && !k.action()?group("光学与色彩",flash,stars,glass,corrections,grade):group("光学与色彩",stars,glass,corrections,grade);
            Item playback=action("照片回放","Backspace",()->{close();v.playback();});
            if(shortcuts){
                Item color=group("色彩与配方",action("创意外观 · F5",Viewfinder.LOOKS[v.look],()->{close();v.colorPanel.show(v,false);}),
                        action("白平衡 · W",v.whiteName(v.white),()->{close();v.colorPanel.show(v,true);}),grade,stars,
                        action("滤镜与 ND","F10",()->{close();v.filters.show(v);}),monitor.children.get(4),monitor.children.get(5));
                groups=List.of(still?frame.named("静帧与画幅"):group("视频录制",movie,rate(k),withMode(speed,true),withMode(lapse,false)),
                        still?group("定时与慢门",delay,interval,slow,bulb,withMode(lapse,false),withMode(speed,true)):group("延时与慢动作",withMode(lapse,false),withMode(speed,true)),
                        color,group("对焦与监看",first(focusGroups,0),first(focusGroups,1),first(focusGroups,2),beep,focusGroups.get(3),monitor,auto));
                return;
            }
            Item user=alternate()?group("回放与记忆",playback,memory(1,false),memory(2,false),memory(3,false),
                    memory(1,true),memory(2,true),memory(3,true),hiore):group("回放与记忆",playback,
                    group("调用拍摄设置",memory(1,false),memory(2,false),memory(3,false)),
                    group("注册拍摄设置",memory(1,true),memory(2,true),memory(3,true)));
            if(!alternate()) {
                fn=new Item[]{exposure,v.shutterItem(),v.apertureItem(),iso,first(colorGroups,1),first(colorGroups,3),
                        first(colorGroups,4),still?delay:rate(k),still?photo:movie,grid,first(focusGroups,0),first(focusGroups,1),
                        first(focusGroups,3),zebra,steady,params[0],first(colorGroups,2),first(focusGroups,2),frame.children.get(1)};
                groups=switch(tab) {
                    case 0 -> still?List.of(quality,mode,group("拍摄模式",delay,interval),group("快门/闪光",flash,slow),group("拍摄显示",grid,steady)):
                            List.of(group("影像质量/记录",movie,group("动态影像设置",rate(k)),speed,lapse),
                                    v.dial==Dial.SQ?group("照相模式",exposure,sq):mode,group("拍摄选项",delay),group("快门/静音",slow));
                    case 1 -> colorGroups;
                    case 2 -> focusGroups;
                    default -> List.of(group("操作自定义",scale,layout,buttons,lens,glass,assist),group("器材",bag,hiore,corrections,stars,
                            action("输出目录","Ctrl + O",()->{close();v.folders.show(v);})),user);
                };
                return;
            }
            Item dial=choices("拍摄类型",v.dial==Dial.SQ?(t.slowQuick?2:3):v.dial.ordinal(),
                    new String[]{"照片","视频","慢和快动作","延时摄影"},i->{v.setDial(Dial.values()[Math.min(i,2)]);if(i>=2)t.slowQuick=i==2;});
            Item shutter=v.shutterItem(),aperture=v.apertureItem(),fps=rate(k);
            lapse=withMode(lapse,false); speed=withMode(speed,true);
            Item system=group("设置",scale,layout,bag,user,grid,group("镜头与光学",lens,optics),assist,buttons);
            Item focus=first(focusGroups,0),area=first(focusGroups,1),target=first(focusGroups,2),peak=first(focusGroups,3);
            Item ev=first(colorGroups,1), meter=colorGroups.get(2), wb=first(colorGroups,3),look=first(colorGroups,4);
            var rig=v.actionRig;
            boolean airplane=rig.aircraft;
            Item actionRig=group("运动防抖",choices("电子防抖",t.stabilization,ActionRig.STEADY,i->t.stabilization=i),
                    toggle("地平线锁定",rig.horizon,i->rig.horizon=i!=0),choices("镜头视角",rig.field,ActionRig.FIELD,i->rig.field=i),
                    choices(airplane?"飞机机位":"载具机位",rig.selected(),rig.mounts(),i->{
                        // The passenger may dismount while this picker is open.
                        if(airplane)rig.airMount=i;else rig.mount=i;
                    }));
            groups=switch(k.layout) {
                case DJI -> List.of(
                        group("控制中心",dial,actionRig,playback,bag,grid,peak,scale,monitor,layout,grade,auto,frame,beep),
                        group("拍摄参数",dial,still?photo:movie,still?delay.named("快门释放"):fps,interval,lapse,speed,bulb,slow,buttons),
                        group("PRO",exposure,shutter,aperture,iso,ev,wb,look,focus,area,target,meter,assist));
                case NIKON -> List.of(
                        group("照片拍摄菜单",photo.named("图像品质"),iso,wb,look.named("设定优化校准"),interval.named("间隔拍摄"),lapse.named("延时摄影视频"),delay.named("释放模式"),frame),
                        group("视频录制菜单",movie.named("视频文件类型"),fps,wb,look.named("设定优化校准"),speed,focus,area),
                        group("自定义设定",group("a  自动对焦",focus,area,target,focusGroups.get(0).children.get(1),beep),group("b  测光 / 曝光",meter,ev,exposure,auto),
                                group("d  拍摄 / 显示",grid,peak,bulb,slow,monitor,steady)),system.named("设定菜单"),
                        group("i",look.named("优化校准"),wb,still?photo.named("图像品质"):movie.named("视频格式"),still?delay.named("释放模式"):fps,meter,grid,
                                focus,area,target,iso,ev,dial));
                case ARRI -> List.of(
                        group("HOME",fps.named("FPS"),shutter.named("SHUTTER"),iso.named("EI"),slow.children.get(1).named("ND"),look.named("LOOK"),wb.named("WB")),
                        group("Recording",dial,movie,fps,photo,interval,lapse,speed,steady),
                        group("Monitoring",look,grid,peak,assist,focus,area,target,monitor,beep),
                        group("System",exposure,aperture,iso,wb,ev,meter,slow,auto),group("User",scale,layout,bulb,delay,bag,user,group("按键与镜头",buttons,lens,optics),frame));
                default -> throw new IllegalStateException();
            };
        }
    }
    private Item memory(int index,boolean store) {
        String slot="C"+index;
        String value=view.kit.memory.getProperty("memory."+slot+".mode","空");
        return action((store?"注册到 ":"调用 ")+slot,value,()->{close();view.memory(index,store);});
    }
    private static Item first(List<Item> groups,int idx) {return groups.get(idx).children.getFirst();}
    private Item withMode(Item group,boolean fast) {
        var items=new java.util.ArrayList<>(group.children);
        items.add(action("切换到此模式","›",()->{view.setDial(Dial.SQ);view.timing.slowQuick=fast;close();}));
        return group(group.name,items.toArray(Item[]::new));
    }
    private void jump(int page) {close();view.openMenu(page);}
    void rewind(Viewfinder v){show(v);row=items().size()-1;enter();}
    void show(Viewfinder v) {
        shortcuts=false;
        view=v;open=true;v.menu=false;edit=null;depth=v.kit.digital()?0:2;section=row=sub=0;rebuild();v.overlay.invalidate();
        if (alternate()) preset.open(v,groups,false,-1);
    }
    void quick(Viewfinder v,int section) {
        show(v);
        preset.open(v,groups,true,section);
    }
    void direct(Viewfinder v,int group){
        view=v;open=true;v.menu=false;edit=null;shortcuts=true;section=group;depth=2;row=sub=0;
        rebuild();v.overlay.invalidate();
    }
    private void handle(PresetMenu.Result result) {
        if(result==PresetMenu.Result.CLOSE) close();
        if(result==PresetMenu.Result.CHANGED && open) {rebuild();preset.refresh(groups);}
        view.overlay.invalidate();
    }
    private void close() {open=shortcuts=false;view.kit.save();view.overlay.invalidate();}
    private Item parent(){return groups.get(section).children.get(row);}
    private List<Item> items(){return depth==3 ? parent().children : groups.get(section).children;}
    private int index(){return depth==3?sub:row;}
    private void back() {
        if(edit!=null) edit=null;
        else if(!view.kit.digital()) close();
        else if(shortcuts && depth<=2)close();
        else if(depth>0) depth--;
        else close();
    }
    private void enter() {
        if(edit!=null) {edit.commit.accept(draft);edit=null;if(open)rebuild();return;}
        if(depth<2) {depth++;return;}
        Item item=items().get(index());
        if(!item.children.isEmpty()) {depth=3;sub=0;}
        else if(item.option!=null) {edit=item; draft=item.current;}
        else if(item.enabled()) item.commit.accept(0);
    }
    private void step(int d) {
        if(edit!=null) draft=Math.clamp(draft+d,edit.min,edit.max);
        else if(depth==0) {tab=Math.floorMod(tab+d,TABS.length); section=row=sub=0;rebuild();}
        else if(depth==1) {section=Math.floorMod(section+d,groups.size());row=0;}
        else if(depth==2) row=Math.floorMod(row+d,items().size());
        else sub=Math.floorMod(sub+d,items().size());
    }
    void scroll(int d,int x,int y) {
        if(alternate()) handle(preset.scroll(d));
        else {
            if(edit==null && view.kit.digital() && y>=77 && y<413){
                if(x>=349 && x<732)depth=Math.max(2,depth);
                else if(shortcuts || x>=145 && x<343)depth=1;
                else if(x>=8 && x<139)depth=0;
            }
            step(d);view.overlay.invalidate();
        }
    }
    void key(int key) {
        if(alternate()) {handle(preset.key(key));return;}
        if(!view.kit.digital() && edit==null) {
            int stride=view.kit.body==CameraKit.Body.FILM?3:1;
            switch(key) {
                case GLFW_KEY_ESCAPE, GLFW_KEY_TAB, GLFW_KEY_BACKSPACE -> close();
                case GLFW_KEY_UP -> step(-stride);
                case GLFW_KEY_DOWN -> step(stride);
                case GLFW_KEY_LEFT -> step(-1);
                case GLFW_KEY_RIGHT -> step(1);
                case GLFW_KEY_ENTER, GLFW_KEY_SPACE -> enter();
            }
            view.overlay.invalidate();return;
        }
        switch(key) {
            case GLFW_KEY_LEFT -> {if(shortcuts && depth==2 && edit==null)depth=1;else back();}
            case GLFW_KEY_ESCAPE, GLFW_KEY_BACKSPACE -> back();
            case GLFW_KEY_TAB -> { if(edit!=null) back(); else close(); }
            case GLFW_KEY_ENTER, GLFW_KEY_RIGHT, GLFW_KEY_SPACE -> enter();
            case GLFW_KEY_UP -> step(-1);
            case GLFW_KEY_DOWN -> step(1);
            case GLFW_KEY_PAGE_UP -> step(edit==null?-1:-10);
            case GLFW_KEY_PAGE_DOWN -> step(edit==null?1:10);
            case GLFW_KEY_HOME -> {if(edit!=null)draft=edit.min;}
            case GLFW_KEY_END -> {if(edit!=null)draft=edit.max;}
        }
        view.overlay.invalidate();
    }
    void click(int x,int y,boolean right) {
        if(alternate()) {handle(preset.click(x,y,right));return;}
        if(!view.kit.digital() && edit==null) {
            if(right || x<0 || x>=740 || y<0 || y>=470 || y>=420) close();
            else {
                int i=analogHit(x,y);
                if(i>=0) {row=i;enter();}
            }
            view.overlay.invalidate();return;
        }
        int i=(y-77)/48;
        if(right || y<0 || y>=470 || x<0 || x>=740) back();
        else if(edit!=null) {
            int delta=Math.floorDiv(y-222+24,48);
            if(x<410 || x>=730 || y<73 || y>=373)back();
            else if(Math.abs(delta)<=2 && draft+delta>=edit.min && draft+delta<=edit.max){draft+=delta;enter();}
        } else if(y<65 || y>=413) {
            if(x>630 || y>=413)back();
        } else if(y>=77) {
            if(shortcuts && x<347){if(i<groups.size()){section=i;depth=2;row=0;}}
            else if(x<142 && i<TABS.length) {tab=i;depth=1;section=row=0;rebuild();}
            else if(x>=142 && x<347 && i+offset(section,groups.size())<groups.size()) {section=i+offset(section,groups.size());depth=2;row=0;}
            else if(x>=347 && i+offset(index(),items().size())<items().size()) {
                i+=offset(index(),items().size());
                if(depth==3) sub=i; else {depth=2;row=i;}
                enter();
            }
        }
        view.overlay.invalidate();
    }
    private static int offset(int sel,int count){return Math.clamp(sel-3,0,Math.max(0,count-7));}
    private void label(Graphics2D g,String s,int x,int y,int size,Color c) {
        g.setFont(new Font("SansSerif",Font.BOLD,size)); g.setColor(c); g.drawString(s,x,y);
    }
    private void line(Graphics2D g,int column,int i,String name,String value,boolean selected) {
        int x=column==0?8:column==1?145:349, width=column==0?131:column==1?198:383, y=77+i*48;
        if(shortcuts && column==1){x=10;width=332;}
        boolean active=selected && column==Math.min(depth,2);
        g.setColor(active?COLORS[tab]:selected?new Color(67,69,74):new Color(36,38,42));g.fillRect(x,y,width,44);
        label(g,name,x+12,y+29,16,WHITE);
        if(!value.isEmpty()) {
            g.setFont(new Font("SansSerif",Font.BOLD,15));
            label(g,value,x+width-12-g.getFontMetrics().stringWidth(value),y+28,15,active?WHITE:DIM);
        }
    }
    void paint(Graphics2D g) {
        if(alternate()) {preset.paint(g);return;}
        if(!view.kit.digital()) paintAnalog(g);
        else {
        g.setColor(DARK);g.fillRoundRect(0,0,740,470,10,10);
        label(g,(shortcuts?"常用设置":"MENU   /   "+TABS[tab])+"   /   "+(depth==3?parent().name:groups.get(section).name),18,37,20,WHITE);
        label(g,view.dial.title,630,37,16,DIM);
        g.setColor(COLORS[tab]);g.fillRect(8,56,724,3);
        if(!shortcuts)for(int i=0;i<TABS.length;i++) line(g,0,i,TABS[i],"",i==tab);
        else {label(g,"← 返回分类    → 进入设置",22,324,15,DIM);label(g,"/ 常用功能    Ctrl + O 输出目录",22,355,15,DIM);}
        int base=offset(section,groups.size());
        for(int i=base;i<Math.min(groups.size(),base+7);i++) line(g,1,i-base,(i+1)+"   "+groups.get(i).name,"",i==section);
        var list=items();
        base=offset(index(),list.size());
        for(int i=base;i<Math.min(list.size(),base+7);i++) line(g,2,i-base,list.get(i).name,list.get(i).value,i==index());
        if(list.size()>7)label(g,(index()+1)+" / "+list.size()+"  ↕",530,37,14,DIM);
        }
        if(edit!=null) {
            g.setColor(new Color(0,0,0,180));g.fillRect(0,60,740,348);
            g.setColor(DARK);g.fillRect(410,73,320,300);
            label(g,edit.name,430,105,18,WHITE);
            for(int i=-2;i<=2;i++) {
                int n=draft+i,y=222+i*48;
                if(n<edit.min || n>edit.max) continue;
                if(i==0) {g.setColor(view.kit.digital()?COLORS[tab]:new Color(163,87,37));g.fillRect(420,y-22,300,44);}
                label(g,edit.option.apply(n),438,y+6,17,i==0?WHITE:DIM);
                if(n==edit.current) label(g,"✓",684,y+6,18,WHITE);
            }
        }
        label(g,edit==null?"点击 / Enter 进入     滚轮选择     右键 / Esc 返回     Tab 退出":"滚轮 调节     PgUp / PgDn 快调     点击 / Enter 确认     Esc 取消",18,445,15,view.kit.body==CameraKit.Body.INSTANT?DARK:DIM);
    }

    private Rectangle analogCell(int i) {
        return view.kit.body==CameraKit.Body.INSTANT ? new Rectangle(324,58+i*33,386,31)
                : new Rectangle(22+i%3*234,62+i/3*51,226,48);
    }
    private int analogHit(int x,int y) {
        for(int i=0;i<items().size();i++) if(analogCell(i).contains(x,y)) return i;
        return -1;
    }
    private void paintAnalog(Graphics2D g) {
        var k=view.kit;
        boolean instant=k.body==CameraKit.Body.INSTANT;
        Color paper=new Color(245,238,219),amber=new Color(245,178,69),ink=new Color(32,30,26);
        g.setColor(instant?paper:ink);g.fillRoundRect(0,0,740,470,18,18);
        label(g,instant?"拍立得    /    INSTANT":"胶片相机    /    "+k.gate.title,24,43,22,instant?ink:amber);
        label(g,"ISO "+k.stock().iso+"      剩余 "+k.remaining()+" / "+k.capacity(),490,42,18,instant?ink:WHITE);
        if(instant) {
            var imprint=InstantPrint.imprint(k,java.time.LocalDateTime.now());
            g.setColor(imprint.border());g.fillRect(25,76,267,326);
            g.setColor(ink);g.fillRect(42,93,233,233);
            for(int i=0;i<5;i++) {
                int shade=65+i*40;
                g.setColor(k.stock().chroma==0?new Color(shade,shade,shade):new Color[]{new Color(214,77,60),new Color(242,151,54),amber,new Color(72,158,114),new Color(68,129,179)}[i]);
                g.fillRect(42+i*46,93,47,233);
            }
            var preview=(Graphics2D)g.create();preview.translate(25,76);imprint.draw(preview,17,233);preview.dispose();
            label(g,"65 mm    F8    ·    1 : 1",66,390,15,imprint.border().getGreen()<100?WHITE:ink);
        } else {
            g.setColor(amber);for(int x=24;x<720;x+=26)g.fillRoundRect(x,51,14,6,3,3);
        }
        for(int i=0;i<items().size();i++) {
            var r=analogCell(i);var item=items().get(i);
            g.setColor(i==row?amber:instant?Color.WHITE:new Color(57,53,48));
            g.fillRoundRect(r.x,r.y,r.width,r.height,8,8);
            Color text=i==row||instant?ink:WHITE;
            label(g,item.name,r.x+14,r.y+(instant?23:18),14,text);
            label(g,item.value,r.x+(instant?179:14),r.y+(instant?23:39),instant?16:item.value.length()>13?15:17,text);
        }
    }
}
