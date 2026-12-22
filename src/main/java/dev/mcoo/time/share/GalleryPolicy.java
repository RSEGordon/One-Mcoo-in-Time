package dev.mcoo.time.share;

import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import static net.minecraft.commands.Commands.*;
import static dev.mcoo.time.share.MediaPacket.*;

/** Policy is server-authoritative. Missing or invalid optional features stay off. */
final class GalleryPolicy {
    private enum Feature {
        SHARE("share",SHARING),WALL("wall",HANGING),PRINT("print",PRINTING);
        final String key;final int bit;
        Feature(String key,int bit){this.key=key;this.bit=bit;}
    }
    private static Path file;
    static int flags;
    static boolean enabled(int bit){return (flags&bit)!=0;}
    static void load(Path root){
        file=root.resolve("settings.properties");flags=SHARING;
        if(!Files.exists(file))return;
        try(var in=Files.newInputStream(file)){
            var p=new Properties();p.load(in);flags=0;
            for(var f:Feature.values())if(Boolean.parseBoolean(p.getProperty(f.key,"false")))flags|=f.bit;
        }catch(IOException|IllegalArgumentException e){flags=0;org.slf4j.LoggerFactory.getLogger("OMT").warn("Gallery disabled: invalid settings",e);}
    }
    static void register(){
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,env)->{
            var root=literal("omt").executes(c->status(c.getSource()));
            root.then(literal("status").executes(c->status(c.getSource())));
            for(var feature:Feature.values()){
                var node=literal(feature.key).requires(hasPermission(LEVEL_GAMEMASTERS));
                for(boolean on:new boolean[]{true,false})node.then(literal(on?"on":"off").executes(c->set(c.getSource(),feature,on)));
                root.then(node);
            }
            dispatcher.register(root);
        });
    }
    private static int status(CommandSourceStack src){
        StringBuilder line=new StringBuilder("OMT  /  ");
        for(var f:Feature.values())line.append(f.key).append(enabled(f.bit)?" 开   ":" 关   ");
        src.sendSuccess(()->Component.literal(line+" | /omt <share|wall|print> <on|off>"),false);return 1;
    }
    private static int set(CommandSourceStack src,Feature feature,boolean on){
        int next=on?flags|feature.bit:flags&~feature.bit;
        var props=new Properties();
        for(var f:Feature.values())props.setProperty(f.key,Boolean.toString((next&f.bit)!=0));
        try{
            Files.createDirectories(file.getParent());var tmp=Files.createTempFile(file.getParent(),"policy-",".tmp");
            try{
                try(var out=Files.newOutputStream(tmp)){props.store(out,"One Mcoo in Time /omt");}
                Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);
            }finally{Files.deleteIfExists(tmp);}
        }catch(IOException e){src.sendFailure(Component.literal("无法保存 OMT 配置，未更改开关"));return 0;}
        flags=next;GalleryServer.changed(src.getServer());return status(src);
    }
}
