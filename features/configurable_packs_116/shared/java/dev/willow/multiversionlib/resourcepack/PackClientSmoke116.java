package dev.willow.multiversionlib.resourcepack;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.network.chat.TranslatableComponent;
import java.lang.reflect.Constructor;
import java.util.function.*;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.Pack;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.lang.reflect.Field;
import java.util.*;

public final class PackClientSmoke116 {
    private static final boolean ENABLED="1".equals(System.getenv("WML_PACK_SMOKE"));
    private static final String NAME="wml-smoke-test";
    private static final String ID="file/"+NAME;
    private static final ResourceLocation ASSET=new ResourceLocation("wml","smoke.txt");
    private static boolean started,drawn,wrapped;
    private PackClientSmoke116(){}
    public static void gearDrawn(String id){if(ENABLED&&ID.equals(id))drawn=true;}
    public static void packWrapped(String id){if(ENABLED&&ID.equals(id))wrapped=true;}
    public static void tick(Minecraft client){
        if(!ENABLED||started||!(client.screen instanceof TitleScreen))return;
        started=true;
        try{
            Path game=client.gameDirectory.toPath(), folder=game.resolve("resourcepacks").resolve(NAME);
            Path asset=folder.resolve("assets/wml/smoke.txt");
            Files.createDirectories(asset.getParent());
            Files.write(asset,"test".getBytes(StandardCharsets.UTF_8));
            // Read native format rather than assuming a single format across the range.
            int format=5;
            // All 1.16–1.18 accept a pack with mismatched version in the list.
            Files.write(folder.resolve("pack.mcmeta"),("{\"pack\":{\"pack_format\":"+format+",\"description\":\"WML smoke\"},\"wml_configurable\":{\"version\":1,\"categories\":[{\"id\":\"test\",\"resources\":[\"assets/wml/*\"]}]}}").getBytes(StandardCharsets.UTF_8));
            client.getResourcePackRepository().reload();
            Pack pack=client.getResourcePackRepository().getPack(ID);
            require(pack!=null,"fixture discovered in native repository");
            PackConfiguration cfg=ModernPackHooks.config(ID);
            require(cfg!=null,"metadata discovered");
            Map<String,Boolean> state=cfg.snapshot();state.put("test",true);cfg.save(state);
            try(PackResources resources=pack.open()){
                require(wrapped,"native Pack.open intercepted");
                require(resources.hasResource(PackType.CLIENT_RESOURCES,ASSET),"enabled resource visible");
                try(InputStream input=resources.getResource(PackType.CLIENT_RESOURCES,ASSET)){
                    require(input.read()=='t',"enabled resource readable");
                }
            }
            Screen screen=createPackScreen(client,game.resolve("resourcepacks").toFile());
            client.setScreen(screen);
            TransferableSelectionList.PackEntry row=null;
            for(Field field:PackSelectionScreen.class.getDeclaredFields()){
                if(field.getType()!=TransferableSelectionList.class)continue;
                field.setAccessible(true);
                TransferableSelectionList list=(TransferableSelectionList)field.get(screen);
                if(list==null)continue;
                for(Object entry:list.children())if(entry instanceof TransferableSelectionList.PackEntry&&ID.equals(ModernPackHooks.entryId(entry)))
                    row=(TransferableSelectionList.PackEntry)entry;
            }
            require(row!=null,"native GUI row found");
            row.render(new PoseStack(),0,40,40,200,32,62,43,true,0);
            require(drawn,"gear rendered on icon hover");
            require(row.mouseClicked(62,43,0),"gear click consumed");
            require(client.screen instanceof ModernPackScreen,"configuration screen opened");
            ModernPackScreen settings=(ModernPackScreen)client.screen;
            int panel=Math.min(settings.width-20,320),left=(settings.width-panel)/2;
            require(settings.mouseClicked(left+10,40,0),"category toggle clicked");
            require(settings.mouseClicked(left+10,settings.height-20,0),"Done clicked");
            require(!cfg.snapshot().get("test"),"UI saved disabled category");
            require(!(client.screen instanceof ModernPackScreen),"Done returned to pack selection");
            try(PackResources resources=pack.open()){
                require(!resources.hasResource(PackType.CLIENT_RESOURCES,ASSET),"disabled resource hidden");
            }
            require(!NativePackConfiguration.discover(ID,game).snapshot().get("test"),"saved state observed");
            System.out.println("WML_PACK_CLIENT_SMOKE_PASS");
            System.out.flush();
            client.stop();
        }catch(Throwable failure){
            failure.printStackTrace();System.err.println("WML_PACK_CLIENT_SMOKE_FAIL");System.err.flush();
            client.stop();
        }
    }
    // 1.16/1.16.1 used a model factory; 1.16.2+ accepts the repository.
    private static Screen createPackScreen(Minecraft client, File directory)throws Exception{
        Object repository=client.getResourcePackRepository();
        for(Constructor<?> ctor:PackSelectionScreen.class.getConstructors()){
            Class<?>[] types=ctor.getParameterTypes();
            if(types.length==5&&types[1].isInstance(repository))
                return (Screen)ctor.newInstance(client.screen,repository,(Consumer<Object>)r->{},directory,new TextComponent("WML smoke"));
            if(types.length==4&&Function.class.isAssignableFrom(types[2])){
                Function<Runnable,Object> factory=update->{
                    try{
                        for(Constructor<?> model:PackSelectionModel.class.getConstructors()){
                            Class<?>[] p=model.getParameterTypes();
                            if(p.length==4&&p[2].isInstance(repository))
                                return model.newInstance(update,(BiConsumer<Object,Object>)(pack,textures)->{},repository,(Consumer<Object>)r->{});
                        }
                        throw new IllegalStateException("No early pack model constructor");
                    }catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
                };
                return (Screen)ctor.newInstance(client.screen,new TranslatableComponent("options.resourcepack"),factory,directory);
            }
        }
        throw new IllegalStateException("No supported pack screen constructor");
    }
    private static void require(boolean value,String name){if(!value)throw new AssertionError(name);}
}
