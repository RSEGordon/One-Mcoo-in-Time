package dev.mcoo.time.share;

import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import static net.minecraft.commands.Commands.*;
import static com.mojang.brigadier.arguments.IntegerArgumentType.*;
import static dev.mcoo.time.share.MediaPacket.*;

/** Policy is server-authoritative. Missing or invalid optional features stay off. */
final class GalleryPolicy {
    private enum Feature {
        SHARE("share",SHARING),WALL("wall",HANGING),PRINT("print",PRINTING),DIRECT("direct",DIRECTING);
        final String key;final int bit;
        Feature(String key,int bit){this.key=key;this.bit=bit;}
    }
    private static Path file;
    static int flags;
    private static int sharePerPlayer=24,shareGlobal=128,wallPerPlayer=24,wallGlobal=128;
    static boolean enabled(int bit){return (flags&bit)!=0;}
    static int perPlayer(boolean wall){return wall?wallPerPlayer:sharePerPlayer;}
    static int global(boolean wall){return wall?wallGlobal:shareGlobal;}
    static void load(Path root){
        file=root.resolve("settings.properties");flags=SHARING|DIRECTING;sharePerPlayer=wallPerPlayer=24;shareGlobal=wallGlobal=128;
        if(!Files.exists(file))return;
        try(var in=Files.newInputStream(file)){
            var p=new Properties();p.load(in);flags=0;
            for(var f:Feature.values())if(Boolean.parseBoolean(p.getProperty(f.key,f==Feature.DIRECT?"true":"false")))flags|=f.bit;
            sharePerPlayer=limit(p,"share.per-player",24);shareGlobal=limit(p,"share.global",128);
            wallPerPlayer=limit(p,"wall.per-player",24);wallGlobal=limit(p,"wall.global",128);
        }catch(IOException|IllegalArgumentException e){flags=0;org.slf4j.LoggerFactory.getLogger("OMT").warn("Gallery disabled: invalid settings",e);}
    }
    static void register(){
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,env)->{
            var root=literal("omt").executes(c->status(c.getSource()));
            root.then(literal("status").executes(c->status(c.getSource())));
            for(var feature:Feature.values()){
                var node=literal(feature.key).requires(hasPermission(LEVEL_GAMEMASTERS));
                node.then(literal("true").executes(c->set(c.getSource(),feature,true)));
                node.then(literal("false").executes(c->set(c.getSource(),feature,false)));
                root.then(node);
            }
            var limits=literal("limit").requires(hasPermission(LEVEL_GAMEMASTERS));
            for(var feature:new Feature[]{Feature.SHARE,Feature.WALL})
                limits.then(literal(feature.key)
                        .then(argument("per-player",integer(0,1_000_000))
                        .then(argument("global",integer(0,1_000_000))
                        .executes(c->setLimits(c.getSource(),feature,getInteger(c,"per-player"),getInteger(c,"global"))))));
            root.then(limits);
            dispatcher.register(root);
        });
    }
    private static int status(CommandSourceStack src){
        String line=String.format(java.util.Locale.ROOT,"OMT  share=%s  wall=%s  print=%s  direct=%s  |  share-limit=%d/player,%d/global  wall-limit=%d/player,%d/global",
                enabled(SHARING),enabled(HANGING),enabled(PRINTING),enabled(DIRECTING),sharePerPlayer,shareGlobal,wallPerPlayer,wallGlobal);
        src.sendSuccess(()->Component.literal(line+"\n/omt <share|wall|print|direct> <true|false>\n/omt limit <share|wall> <per-player> <global>"),false);return 1;
    }
    private static int set(CommandSourceStack src,Feature feature,boolean on){
        int next=on?flags|feature.bit:flags&~feature.bit;
        int old=flags;flags=next;
        if(!save()){flags=old;src.sendFailure(Component.literal("无法保存 OMT 配置，未更改开关"));return 0;}
        GalleryServer.changed(src.getServer());return status(src);
    }
    private static int setLimits(CommandSourceStack src,Feature feature,int perPlayer,int global){
        int oldPer=perPlayer(feature==Feature.WALL),oldGlobal=global(feature==Feature.WALL);
        if(feature==Feature.WALL){wallPerPlayer=perPlayer;wallGlobal=global;}else{sharePerPlayer=perPlayer;shareGlobal=global;}
        if(!save()){
            if(feature==Feature.WALL){wallPerPlayer=oldPer;wallGlobal=oldGlobal;}else{sharePerPlayer=oldPer;shareGlobal=oldGlobal;}
            src.sendFailure(Component.literal("无法保存 OMT 配置，未更改数量限制"));return 0;
        }
        GalleryServer.changed(src.getServer());return status(src);
    }
    private static boolean save(){
        var props=new Properties();
        for(var f:Feature.values())props.setProperty(f.key,Boolean.toString(enabled(f.bit)));
        props.setProperty("share.per-player",Integer.toString(sharePerPlayer));props.setProperty("share.global",Integer.toString(shareGlobal));
        props.setProperty("wall.per-player",Integer.toString(wallPerPlayer));props.setProperty("wall.global",Integer.toString(wallGlobal));
        try{
            Files.createDirectories(file.getParent());var tmp=Files.createTempFile(file.getParent(),"policy-",".tmp");
            try{try(var out=Files.newOutputStream(tmp)){props.store(out,"One Mcoo In Time /omt");}Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
            finally{Files.deleteIfExists(tmp);}return true;
        }catch(IOException e){org.slf4j.LoggerFactory.getLogger("OMT").warn("Unable to save gallery policy",e);return false;}
    }
    private static int limit(Properties p,String key,int fallback){
        try{return Math.clamp(Integer.parseInt(p.getProperty(key,Integer.toString(fallback))),0,1_000_000);}
        catch(NumberFormatException e){return fallback;}
    }
}
