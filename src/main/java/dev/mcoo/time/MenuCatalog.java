package dev.mcoo.time;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import static dev.mcoo.time.CameraMenu.*;

/** A single snapshot of live settings shared by the layouts, quick guide and Fn. */
final class MenuCatalog {
    private final Viewfinder view;
    private final Runnable close;
    private final EnumMap<SettingId,Item> settings=new EnumMap<>(SettingId.class);
    private List<Item> groups;

    Item setting(SettingId id){return java.util.Objects.requireNonNull(settings.get(id),id.name());}
    List<Item> groups(){return groups;}

    private Item rate(CameraKit k) {
        return choice("记录帧速率",Arrays.binarySearch(CameraKit.RATES,k.fps),0,CameraKit.RATES.length-1,
                i->CameraKit.RATES[i]+"p",i->k.fps=CameraKit.RATES[i]);
    }
    MenuCatalog(Viewfinder view,Runnable close,boolean shortcuts,boolean alternate,int tab) {
        this.view=view;
        this.close=close;
        var v=view; var t=v.session.timing; var k=v.kit;
        Item scale=choice("界面大小",k.uiScale(),0,CameraKit.SCALES.length-1,CameraKit::scaleName,k::scale);
        Item flash=action("闪光灯 · F4",v.flash.summary(),()->{close.run();v.flash.show(v);});
        if(!k.digital()) {
            boolean instant=k.body==CameraKit.Body.INSTANT;
            Item media=action((instant?"相纸":"胶卷")+(k.locked()?" · 已锁定":" · 选择"),k.stock().name,()->{close.run();v.bag();v.equipment.show(instant?5:2);});
            Item timer=choices("自拍定时",v.session.drive,new String[]{"关","2 秒","10 秒"},i->v.session.drive=i);
            Item compensation=choice("曝光补偿",v.session.thirds,-12,12,i->String.format(java.util.Locale.ROOT,"%+.1f EV",i/3f),i->v.session.thirds=i);
            Item playback=action("回放相纸","Backspace",()->{close.run();v.playback();});
            Item change=action("更换机身",k.body.label,()->{close.run();v.bag();});
            Item sound=toggle("机械音效",k.sounds,i->k.sounds=i!=0);
            if(instant) {
                Item border=choices("相纸边框",k.border,InstantPrint.BORDERS,i->k.border=i);
                Item date=toggle("日期印记",k.stampDate,i->k.stampDate=i!=0);
                Item signature=action("签名落款",k.signature.isEmpty()?"未设置":"已设置",()->{close.run();v.editSignature();});
                Item automatic=action("自动平均测光","F8 · 泛焦 · "+v.shutterItem().value(),null);
                Item autoFlash=toggle("低于 1/60 秒自动闪光",k.ui.flag("paperAutoFlash"),i->k.ui.put("paperAutoFlash",i!=0));
                Item chemistry=group("显影环境",
                        choice("环境温度",k.ui.get("paperTemp",21,5,35),5,35,i->i+" °C",i->k.ui.put("paperTemp",i)),
                        choices("滚轮与布药不均",k.ui.get("rollers",0,0,3),new String[]{"关","轻","中","重"},i->k.ui.put("rollers",i)),
                        choices("早期受光",k.ui.get("paperLight",0,0,3),new String[]{"遮光","轻","中","强"},i->k.ui.put("paperLight",i)));
                groups=List.of(group("拍立得",media,playback,group("闪光灯",flash,autoFlash),automatic,compensation,timer,chemistry,group("相纸外观",border,date,signature),sound,scale,change));
            } else {
                Item filmLens=action("更换镜头",k.lens.name,()->{close.run();v.bag();v.equipment.show(1);});
                Item meter=choices("测光方式",k.meter,CameraKit.FILM_METERS,v::meterMode);
                Item automatic=toggle("自动测光",k.filmAutoMeter,i->v.autoMeter(i!=0));
                Item manual=k.filmAutoMeter?choices("曝光方式",v.session.ae.fixedTime()?1:0,new String[]{"光圈优先 · A","手动曝光 · M"},i->v.mode(i==0?Exposure.Mode.A:Exposure.Mode.M)):action("曝光方式","手动曝光 · M",null);
                Item handheld=action("手持测光表","J  取出",()->{close.run();v.showMeter();});
                Item spot=choices("点测光直径",k.spot,new String[]{"小 · 5%","中 · 10%","大 · 20%"},i->{k.spot=i;v.meterMode(2);});
                Item screen=choices("对焦屏",k.screen,CameraKit.SCREENS,v::screen);
                Item gate=k.locked()?action("画幅 · 已锁定",k.gate.title,null):choice("胶片规格 / 画幅",k.gate.ordinal(),0,Gate.values().length-1,i->{var g=Gate.values()[i];return g.title+"   ·   "+g.frames+" 张";},v::filmGate);
                Item rolls=action("胶卷暗盒","Backspace",()->{close.run();v.playback();});
                Item rewind=k.locked() && !Capture.busy()?choices("提前收卷",0,new String[]{"取消 · 保留当前卷","确认封卷 · 剩余 "+k.remaining()+" 格未曝光"},i->{
                    if(i==1){close.run();PhotoWriter.rewind();}
                }):action("提前收卷",Capture.busy()?"写入中":"无未完卷",null);
                Item advance=choices("过片方式",k.manualWind?0:1,new String[]{"手动 · V","自动"},i->{
                    if(i==1 && k.needsWind()){k.wind();v.mechanism.wind();}
                    k.manualWind=i==0;
                });
                Item lab=group("胶片实验",
                        choice("片面起伏",k.ui.get("curl",0,0,5),0,5,i->i==0?"关":i*20+" μm",i->k.ui.put("curl",i)),
                        choice("下卷 · 过期年数",FilmChemistry.expiry,0,20,i->i+" 年",i->FilmChemistry.expiry=i),
                        choice("下卷 · 模拟存放",FilmChemistry.storage,0,365,i->i+" 天",i->FilmChemistry.storage=i),
                        toggle("下卷 · 走片划痕",FilmChemistry.scratched,i->FilmChemistry.scratched=i!=0),
                        action("上一格再曝光",FilmChemistry.repeat==null?"仅下一次":"取消叠加",()->{
                            close.run();
                            if(FilmChemistry.repeat!=null)FilmChemistry.repeat=null;else FilmRoll.back(v,true);
                        }),
                        choices("打开后盖",0,new String[]{"取消","确认漏光 · 不可逆"},i->{if(i==1){close.run();FilmRoll.back(v,false);}}));
                groups=List.of(group("胶片相机",media,filmLens,gate,automatic,manual,handheld,v.apertureItem(),v.shutterItem(),compensation,meter,spot,flash,screen,toggle("单反 · 反光板预升",v.mirrorLock,i->v.mirrorLock=i!=0),timer,rolls,lab,advance,group("机身设置",sound,scale,action(k.gate.roll120()?"120 · 卷标感光度":"135 · 模拟 DX 读取","ISO "+k.film.iso+" · "+k.gate.frames+" 张",null)),change,rewind));
            }
            return;
        }
        boolean still=v.session.dial==Dial.PHOTO;
        var a=v.session.ae;
        Item exposure=choices("照相模式",a.mode.ordinal(),Exposure.NAMES,i->v.mode(Exposure.Mode.values()[i]));
        Item follow=k.action()?action("镜头","固定泛焦",null):choices("对焦",t.continuous?1:0,new String[]{"首帧锁定","持续"},i->t.continuous=i!=0);
        Item ae=choices("AE跟踪灵敏度",t.ae,new String[]{"锁定","低","中","高"},i->t.ae=i);
        Item iso=choice("ISO",a.autoIso?0:v.session.sensitivity+1,0,Exposure.ISOS.length,i->i==0?"ISO AUTO":Exposure.isoName(i-1),i->{a.autoIso=i==0;if(i>0)v.session.sensitivity=i-1;});
        Item signal=choices("测光信号",a.signal,new String[]{"显示亮度","场景线性","高光优先"},i->{a.signal=i;if(k.meter==3)k.meter=0;});
        Item auto=group("ISO AUTO 设置",
                choice("最低 ISO",a.minIso,0,a.maxIso,Exposure::isoName,i->a.minIso=i),
                choice("最高 ISO",a.maxIso,a.minIso,Exposure.ISOS.length-1,Exposure::isoName,i->a.maxIso=i),
                choice("最小快门速度",a.minSpeed,0,Exposure.MINIMUM.length-1,i->i==0?"自动（焦距）":"1/"+Exposure.MINIMUM[i],i->a.minSpeed=i));
        Item zebra=choice("斑马线显示",a.zebra,0,Exposure.ZEBRA.length-1,i->i==0?"关":Exposure.ZEBRA[i]+"%",i->a.zebra=i);
        Item kelvin=choice("自定义色温",a.customK/50,40,240,i->i*50+" K",i->{a.customK=i*50;v.session.white=CameraSession.CUSTOM;});
        Item tint=choice("色偏 G / M",a.tint,-15,15,i->i==0?"中性":(i<0?"G ":"M ")+Math.abs(i),i->a.tint=i);
        var cine=v.cine;
        Item cinema=group("视频 · 手动曝光",
                choice("快门角 · M 档",cine.angle,0,CineControls.ANGLES.length-1,
                        i->i==0?"使用快门速度":CineControls.ANGLES[i]+"°",i->{cine.angle=i;if(i>0 && v.videoFraming()){v.mode(Exposure.Mode.M);v.session.ae.autoIso=false;}}),
                choice("模拟逐行读取 · 横摇",cine.readout,0,40,i->i==0?"全局":i+" ms",i->cine.readout=i),
                choices("安全框",cine.guide,new String[]{"关","1.85:1","2.39:1","90% / 80%"},i->cine.guide=i),
                action("标记焦点 A",cine.a>0?cine.a+" m":"当前距离",()->cine.mark(v.session.af,false)),
                action("标记焦点 B",cine.b>0?cine.b+" m":"当前距离",()->cine.mark(v.session.af,true)),
                choice("拉焦时长",cine.seconds,1,30,i->i+" s",i->cine.seconds=i),
                action("A → B","平滑拉焦",()->{close.run();cine.pull(v,false);}),
                action("B → A","平滑拉焦",()->{close.run();cine.pull(v,true);}));
        Item monitorOptions=group("监看与色彩",choices("曝光监看",a.monitor,Exposure.MONITORS,i->a.monitor=i),zebra,
                choice("监看 EI",a.ei,-9,9,i->"EI "+Math.round(v.iso()*Math.pow(2,i/3.))+" · "+i+"/3 EV",i->a.ei=i),
                toggle("当前 LUT 仅用于监看",a.monitorLut,i->a.monitorLut=i!=0),
                choices("直方图",a.rgb?1:0,new String[]{"亮度","RGB 分通道"},i->{a.rgb=i==1;v.display=1;}),
                choices("构图辅助",a.guide,Exposure.GUIDES,i->{a.guide=i;v.session.grid=true;}));
        if(!k.action() && !still && (!alternate || shortcuts)){
            var options=new java.util.ArrayList<>(monitorOptions.children());
            options.addAll(0,cinema.children());
            monitorOptions=group("监看与色彩",options.toArray(Item[]::new));
        }
        Item colorOptions=group("色温与片幅",kelvin,tint,
                action("焦点灰卡取样","Shift + W",()->{close.run();v.greyCard();}),
                k.action()?action("传感器","行动广角",null):choices("数码片幅",a.sensor,Exposure.SENSORS,i->{a.sensor=i;v.session.af.center();}));
        Item monitor=group("监看与色彩",java.util.stream.Stream.concat(
                monitorOptions.children().stream(),colorOptions.children().stream()).toArray(Item[]::new));
        Item movie=choices("录像格式 / Log 曲线",k.videoIndex(),CameraCurve.MOVIES,k::videoIndex);
        Item movieSize=choice("录像长边",k.videoSize(),0,CameraKit.VIDEO_EDGES.length-1,CameraKit::videoSizeName,k::videoSize);
        Item movieAspect=choices("录像长宽比",k.videoAspect(),VideoFrame.NAMES,v::videoAspect);
        Item mode=group("照相模式",exposure);
        Item delay=choices(still?"拍摄模式":"自拍定时",v.driveIndex(),still?new String[]{"单张拍摄","自拍定时 2秒","自拍定时 10秒","低速连拍 3 fps","高速连拍 8 fps"}:new String[]{"关","2秒","10秒"},v::setDrive);
        Item steady=choices("取景防抖",t.stabilization,new String[]{"关","标准","仅俯仰"},i->t.stabilization=i);
        Item nd=choice("减光镜",t.nd,0,TimedDrive.AUTO_ND,TimedDrive::ndLabel,i->t.nd=i);
        Item slow=group("慢门合成",choices("合成方式",t.trails?1:0,new String[]{"时间平均","光轨 · 变亮"},i->t.trails=i!=0),
                nd,follow);
        {
            Item photo=choice("文件格式（静止影像）",k.selected().ordinal(),0,Capture.supportsHdr()?Capture.Format.values().length-1:Capture.Format.TIFF.ordinal(),
                    i->Capture.Format.values()[i].label,i->k.photo=Capture.Format.values()[i]);
            Item interval=group("间隔拍摄功能",toggle("间隔拍摄",t.intervalPhotos,i->{t.intervalPhotos=i==1;v.session.drive=t.burst=0;if(i==1)t.stack=TimedDrive.Stack.OFF;}),
                    choice("拍摄开始时间",t.delay,1,5999,i->i/60+"分 "+i%60+"秒",i->t.delay=i),
                    choice("拍摄间隔",t.interval,1,60,i->i+"秒",i->t.interval=i),
                    choice("拍摄次数",t.count,1,9999,i->i+"张",i->t.count=i),ae,follow);
        Item aspect=choices("纵横比",t.aspect,TimedDrive.ASPECTS,v::aspect);
            Item frame=group("静帧设置",
                    toggle("Bayer 暗帧减除 ≥ 1 秒",k.ui.get("darkFrame",0,0,1)==1,i->k.ui.put("darkFrame",i)),
                    choices("渲染长边",t.size,new String[]{"窗口原生","1920 px","2560 px","3840 px","3840 → 1920","8K 分块","8K → 4K"},i->t.size=i),
                    aspect,
                    choices("多帧降噪",t.noise,new String[]{"关","4 帧","8 帧","16 帧"},i->{t.noise=i;if(i!=0)t.stack=TimedDrive.Stack.OFF;}),
                    choice("包围与合成",t.stack.ordinal(),0,k.action()?TimedDrive.Stack.HDR.ordinal():TimedDrive.Stack.values().length-1,i->TimedDrive.Stack.values()[i].title,i->{
                        t.stack=TimedDrive.Stack.values()[i];
                        if(i!=0){t.noise=t.burst=0;t.intervalPhotos=false;}
                    }),
                    choice("曝光间隔",t.step,1,3,i->"±"+i+" EV",i->t.step=i),
                    choice("焦点张数",t.planes,3,15,i->i+" 张",i->t.planes=i),
                    choice("焦点范围",t.span,1,4,i->"距离 ÷"+(1<<i)+" 至 ×"+(1<<i),i->t.span=i));
            if(k.action())frame=group("静帧设置",frame.children().stream().skip(1).limit(5).toArray(Item[]::new));
            var stillItems=new java.util.ArrayList<>(frame.children());
            stillItems.add(0,photo);
            stillItems.add(1,choice("照片 / 录像共用 Log",CameraCurve.ALL.indexOf(k.curve),0,CameraCurve.ALL.size()-1,
                    i->CameraCurve.ALL.get(i).label(),k::curveIndex));
            stillItems.add(2,movie);
            stillItems.add(3,movieSize);
            stillItems.add(4,movieAspect);
            Item stillPage=group("静帧与画幅",stillItems.toArray(Item[]::new));
            Item quality=group("影像质量/记录",photo,frame,movie,group("动态影像设置",rate(k),movieSize,movieAspect));
            Item grid=toggle("网格线显示",v.session.grid,i->v.session.grid=i!=0);
            int[] rates={1,2,4,8,15,24,25,30,50,60};
            Item sq=choices("拍摄模式（S&Q/延时）",t.slowQuick?0:1,new String[]{"慢和快动作","缩时摄影"},i->t.slowQuick=i==0);
            Item lapse=group("缩时摄影设置",rate(k),choice("间隔时间",t.lapseSeconds,1,60,i->i+"秒",i->t.lapseSeconds=i),
                    choice("拍摄帧数",t.lapseFrames,0,9999,i->i==0?"不限":i+"帧",i->t.lapseFrames=i),ae,follow);
            Item speed=group("慢和快设置",rate(k),choice("帧速率",Arrays.binarySearch(rates,t.captureRate),0,rates.length-1,
                    i->rates[i]+" fps",i->t.captureRate=rates[i]));
            Item bulb=group("BULB定时器设置",toggle("BULB定时器",t.bulbTimer,i->t.bulbTimer=i==1),
                    choice("曝光时间",t.bulbSeconds,2,900,i->i+"秒",i->t.bulbSeconds=i));
            var recipe=v.session.recipe;
            Item[] params=new Item[7];
            Item recipeChoice=choices("套用配方",Math.max(0,Arrays.asList(Recipe.PRESETS).indexOf(recipe)),Recipe.NAMES,i->v.session.recipe=Recipe.PRESETS[i]);
            params[0]=recipeChoice;
            for(int j=0;j<5;j++) {
                int n=j;
                params[j+1]=choice(Recipe.LABELS[j],recipe.values()[j],-10,10,i->String.format(java.util.Locale.ROOT,"%+d",i),i->v.session.recipe=v.session.recipe.with(n,i));
            }
            params[6]=choices("配方文件",0,new String[]{"—","导入","导出"},i->{if(i>0){close.run();v.recipeFile(i==2);}});
            Item grade=group("摄影配方",params);
            Item calibration=Capture.supportsHdr()?choice("光影线性校准",v.calibration(),-12,12,i->String.format(java.util.Locale.ROOT,"%+.1f EV",i/3.),v::calibrate):action("光影线性校准","无 HDR",null);
            Item ev=choice("曝光补偿",v.session.thirds,-12,12,i->String.format(java.util.Locale.ROOT,"%+.1f EV",i/3f),i->v.session.thirds=i);
            Item metering=choices("测光模式",k.meter,new String[]{"平均","中央重点","点测光","光影原生"},i->k.meter=i);
            var profile=Capture.supportsHdr()?IrisReplay.profile():null;
            var alignment=profile==null?null:profile.automatic();
            Item measure=profile==null?action("光影一键标定","需要兼容的 HDR 光影",null):
                    action("光影一键标定",alignment==null?"Bloom 前 · 自动检测":"重新标定 · "+profile.label(),
                            ()->{close.run();v.probe.start(profile);});
            Item input=profile==null?action("HDR 输入基准","无 HDR",null):alignment!=null?
                    group("HDR 输入基准",action("光影取样","Bloom 前 · 自动",null),
                            action("光影配置",profile.label(),null),
                            action("RGB 修正 · EV",String.format(java.util.Locale.ROOT,"%+.3f / %+.3f / %+.3f",
                                    profile.ev(0),profile.ev(1),profile.ev(2)),null),
                            action("手动定标","请先撤销自动标定",null)):
                    group("HDR 输入基准",
                        choices("光影取样",profile.reference()?1:0,new String[]{"原取样","Bloom 前"},i->{close.run();v.inputMode(profile,i);}),
                        action("光影配置",profile.label(),null),
                        action("18% 灰卡定标",profile.reference()?"曝光和白平衡":"请选 Bloom 前",
                                profile.reference()?()->{close.run();v.greyCard(profile);}:null),
                        action("复位输入增益",String.format(java.util.Locale.ROOT,"%+.3f EV",profile.level()/1000.),
                                profile.reference()?()->{close.run();v.inputMode(profile,2);}:null));
            Item report=action("摄影实验室",profile==null?"需要兼容 HDR 光影":"复测并导出报告",
                    profile==null?null:()->{close.run();v.probe.report(profile);});
            Item folder=action("实验室报告","打开文件夹",()->{close.run();v.probe.reveal();});
            Item meter=alignment==null?group("测光",metering,signal,calibration,input,measure,report,folder):
                    group("测光",metering,signal,calibration,input,measure,
                            action("撤销自动标定","恢复手动设置",()->{close.run();v.probe.undo(profile);}),report,folder);
            Item wb=choice("白平衡 · W",v.session.white,0,CameraSession.TEMPS.length-1,v::whiteName,i->v.session.white=i);
            Item look=choices("创意外观",v.session.look,CameraSession.LOOKS,i->v.session.look=i);
            var colorGroups=List.of(still?group("曝光",bulb,iso,auto):group("曝光",iso,auto),
                    group("曝光补偿",ev),meter,group("白平衡",wb),group("颜色/色调",look,grade),monitorOptions,colorOptions);
            var af=v.session.af;
            Item beep=toggle("合焦提示音",k.focusSound,i->k.focusSound=i!=0);
            Item recSound=toggle("录制起止提示音",k.ui.get("recSound",1,0,1)==1,i->k.ui.put("recSound",i));
            Item shutterSound=choices("数码快门音",k.shutterSound,new String[]{"关闭","轻声","标准"},i->k.shutterSound=i);
            Item focus=choice("对焦模式",af.mode.ordinal(),0,Focus.Mode.values().length-1,
                    i->Focus.Mode.values()[i].label,i->af.select(Focus.Mode.values()[i]));
            Item tracking=choice("AF跟踪灵敏度",af.sensitivity,0,4,Integer::toString,i->af.sensitivity=i);
            Item area=choice("对焦区域",af.area.ordinal(),0,Focus.Area.values().length-1,
                    i->Focus.Area.values()[i].label,i->af.cycleArea(i-af.area.ordinal()));
            Item target=choice("识别目标",af.target.ordinal(),0,Focus.Target.values().length-1,
                    i->Focus.Target.values()[i].label,i->af.cycleTarget(i-af.target.ordinal()));
            Item peak=toggle("峰值显示",af.peaking,i->{af.peaking=i!=0;v.focusBand=false;});
            Item peaking=group("峰值显示",peak,toggle("景深范围 · Shift+K",v.focusBand,i->v.focusBand=i!=0));
            var focusGroups=List.of(group("AF/MF",focus,tracking,beep),group("对焦区域",area),group("被摄体识别",target),peaking);
            Item lens=action("镜头与滤镜","L",()->jump(1)), glass=action("镜头特性","O",()->jump(2)), assist=action("对焦辅助","J",()->jump(3));
            Item bag=action("器材库","B",()->{close.run();v.bag();}), hiore=action("HiOre 快速拍摄","›",()->{close.run();v.hiore();});
            Item layout=k.action()?action("操作指南","/",()->{close.run();v.help=true;}):action("菜单样式",k.layout.title,()->{close.run();v.bag();v.equipment.styles();});
            var o=v.session.optics;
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
            Item playback=action("照片回放","Backspace",()->{close.run();v.playback();});
            if(shortcuts){
                Item color=group("色彩与配方",action("创意外观 · F5",CameraSession.LOOKS[v.session.look],()->{close.run();v.colorPanel.show(v,false);}),
                        action("白平衡 · W",v.whiteName(v.session.white),()->{close.run();v.colorPanel.show(v,true);}),grade,stars,
                        action("滤镜与 ND","F10",()->{close.run();v.filters.show(v);}),kelvin,tint);
                groups=List.of(still?stillPage:group("视频录制",movie,rate(k),movieSize,movieAspect,withMode(speed,true),withMode(lapse,false)),
                        still?group("定时与慢门",delay,interval,slow,bulb,withMode(lapse,false),withMode(speed,true)):group("延时与慢动作",withMode(lapse,false),withMode(speed,true)),
                        color,k.action()?group("运动与监看",follow,steady,recSound,monitor,auto):
                                group("对焦与监看",focus,area,target,beep,shutterSound,recSound,peaking,monitor,auto));
                return;
            }
            Item user=alternate?group("回放与记忆",playback,memory(1,false),memory(2,false),memory(3,false),
                    memory(1,true),memory(2,true),memory(3,true),hiore):group("回放与记忆",playback,
                    group("调用拍摄设置",memory(1,false),memory(2,false),memory(3,false)),
                    group("注册拍摄设置",memory(1,true),memory(2,true),memory(3,true)));
            if(!alternate) {
                settings.put(SettingId.MODE,exposure);
                settings.put(SettingId.SHUTTER,v.shutterItem());
                settings.put(SettingId.APERTURE,v.apertureItem());
                settings.put(SettingId.ISO,iso);
                settings.put(SettingId.EV,ev);
                settings.put(SettingId.WB,wb);
                settings.put(SettingId.LOOK,look);
                settings.put(SettingId.DRIVE,still?delay:rate(k));
                settings.put(SettingId.FORMAT,still?photo:movie);
                settings.put(SettingId.GRID,grid);
                settings.put(SettingId.FOCUS,focus);
                settings.put(SettingId.AREA,area);
                settings.put(SettingId.PEAKING,peak);
                settings.put(SettingId.ZEBRA,zebra);
                settings.put(SettingId.STABILIZATION,steady);
                settings.put(SettingId.RECIPE,recipeChoice);
                settings.put(SettingId.METER,metering);
                settings.put(SettingId.TARGET,target);
                settings.put(SettingId.ASPECT,aspect);
                groups=switch(tab) {
                    case 0 -> still?List.of(quality,mode,group("拍摄模式",delay,interval),group("快门/闪光",flash,slow,shutterSound),group("拍摄显示",grid,steady)):
                            List.of(group("影像质量/记录",movie,group("动态影像设置",rate(k),movieSize,movieAspect),speed,lapse),
                                    v.session.dial==Dial.SQ?group("照相模式",exposure,sq):mode,group("拍摄选项",delay),group("快门/静音",slow));
                    case 1 -> colorGroups;
                    case 2 -> focusGroups;
                    default -> List.of(group("操作自定义",scale,layout,buttons,lens,glass,assist),group("器材",bag,hiore,corrections,stars,
                            action("输出目录","Ctrl + O",()->{close.run();v.folders.show(v);})),user);
                };
                return;
            }
            Item dial=choices("拍摄类型",v.session.dial==Dial.SQ?(t.slowQuick?2:3):v.session.dial.ordinal(),
                    new String[]{"照片","视频","慢和快动作","延时摄影"},i->{v.setDial(Dial.values()[Math.min(i,2)]);if(i>=2)t.slowQuick=i==2;});
            Item shutter=v.shutterItem(),aperture=v.apertureItem(),fps=rate(k);
            lapse=withMode(lapse,false); speed=withMode(speed,true);
            Item system=group("设置",scale,layout,bag,user,grid,group("镜头与光学",lens,optics),assist,buttons);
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
                        group("控制中心",dial,actionRig,playback,bag,grid,recSound,scale,monitor,layout,grade,auto,frame),
                        group("拍摄参数",dial,still?photo:movie,still?delay.named("快门释放"):fps,movieSize,movieAspect,interval,lapse,speed,bulb,slow,buttons),
                        group("PRO",exposure,shutter,aperture,iso,ev,wb,look,follow,actionRig,meter));
                case NIKON -> List.of(
                        group("照片拍摄菜单",photo.named("图像品质"),iso,wb,look.named("设定优化校准"),interval.named("间隔拍摄"),lapse.named("延时摄影视频"),delay.named("释放模式"),frame,shutterSound),
                        group("视频录制菜单",movie.named("视频文件类型"),cinema,fps,movieSize,movieAspect,wb,look.named("设定优化校准"),speed,focus,area),
                        group("自定义设定",group("a  自动对焦",focus,area,target,tracking,beep),group("b  测光 / 曝光",meter,ev,exposure,auto),
                                group("d  拍摄 / 显示",grid,peak,bulb,slow,monitor,steady)),system.named("设定菜单"),
                        group("i",look.named("优化校准"),wb,still?photo.named("图像品质"):movie.named("视频格式"),still?delay.named("释放模式"):fps,meter,grid,
                                focus,area,target,iso,ev,dial));
                case ARRI -> List.of(
                        group("HOME",fps.named("FPS"),shutter.named("SHUTTER"),iso.named("EI"),nd.named("ND"),look.named("LOOK"),wb.named("WB")),
                        group("Recording",dial,movie,cinema,fps,movieSize,movieAspect,photo,interval,lapse,speed,steady),
                        group("Monitoring",look,grid,peak,assist,focus,area,target,monitor,beep,shutterSound),
                        group("System",exposure,aperture,iso,wb,ev,meter,slow,auto),group("User",scale,layout,bulb,delay,bag,user,group("按键与镜头",buttons,lens,optics),frame));
                default -> throw new IllegalStateException();
            };
        }
    }
    private Item memory(int index,boolean store) {
        String slot="C"+index;
        String value=view.kit.memory.getProperty("memory."+slot+".mode","空");
        return action((store?"注册到 ":"调用 ")+slot,value,()->{close.run();view.memory(index,store);});
    }
    private Item withMode(Item group,boolean fast) {
        var items=new java.util.ArrayList<>(group.children());
        items.add(action("切换到此模式","›",()->{view.setDial(Dial.SQ);view.session.timing.slowQuick=fast;close.run();}));
        return group(group.name(),items.toArray(Item[]::new));
    }
    private void jump(int page) {close.run();view.openMenu(page);}
}
