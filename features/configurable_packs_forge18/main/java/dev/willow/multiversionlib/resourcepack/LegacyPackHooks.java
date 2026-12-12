package dev.willow.multiversionlib.resourcepack;

import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.resources.*;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;
import java.util.zip.*;
import org.lwjgl.opengl.GL11;

/** Legacy Forge adapter: filter each local pack before vanilla merges its resources. */
public final class LegacyPackHooks {
    private static final Logger LOG=Logger.getLogger("willowsmultiversionlib");
    private static final Map<IResourcePack,PackConfiguration> WRAPPED=new WeakHashMap<>();
    private boolean started;
    public static void register(){
        LegacyPackHooks hooks=new LegacyPackHooks();
        MinecraftForge.EVENT_BUS.register(hooks);
        if(FMLCommonHandler.instance().bus()!=MinecraftForge.EVENT_BUS)FMLCommonHandler.instance().bus().register(hooks);
    }
    @SubscribeEvent public void onTick(TickEvent.ClientTickEvent event){
        if(started||event.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getMinecraft();
        if(mc.getResourcePackRepository()==null)return;
        started=true;
        boolean reload=false;
        for(Object obj:mc.getResourcePackRepository().getRepositoryEntries()){
            ResourcePackRepository.Entry entry=(ResourcePackRepository.Entry)obj;
            if(wrap(entry)!=null)reload=true;
        }
        if(reload)mc.refreshResources();

    }
    private static PackConfiguration wrap(ResourcePackRepository.Entry entry){
        IResourcePack original=entry.getResourcePack();
        PackConfiguration existing=WRAPPED.get(original);
        if(existing!=null)return existing;
        try{
            Path root=Minecraft.getMinecraft().getResourcePackRepository().getDirResourcepacks().toPath().toAbsolutePath().normalize();
            String name=entry.getResourcePackName();
            Path pack=root.resolve(name).normalize();
            if(!root.equals(pack.getParent()))return null;
            Path settings=root.resolveSibling("config").resolve("wml-resourcepacks").resolve(
                UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)).toString()+".json");
            PackConfiguration config;
            if(Files.isDirectory(pack)){
                try(InputStream in=Files.newInputStream(pack.resolve("pack.mcmeta"))){config=PackConfiguration.load(in,settings);}
            }else if(Files.isRegularFile(pack)){
                try(ZipFile zip=new ZipFile(pack.toFile())){
                    ZipEntry meta=zip.getEntry("pack.mcmeta");if(meta==null)return null;
                    try(InputStream in=zip.getInputStream(meta)){config=PackConfiguration.load(in,settings);}
                }
            }else return null;
            if(config==null)return null;
            IResourcePack proxy=(IResourcePack)Proxy.newProxyInstance(IResourcePack.class.getClassLoader(),
                new Class<?>[]{IResourcePack.class,Closeable.class},(self,method,args)->{
                    if(method.getDeclaringClass()==Object.class){
                        if(method.getName().equals("hashCode"))return System.identityHashCode(self);
                        if(method.getName().equals("equals"))return self==args[0];
                        if(method.getName().equals("toString"))return "WML configurable "+name;
                    }
                    if(method.getDeclaringClass()==Closeable.class){
                        if(original instanceof Closeable)((Closeable)original).close();return null;
                    }
                    if(args!=null&&args.length==1&&args[0] instanceof ResourceLocation){
                        ResourceLocation id=(ResourceLocation)args[0];
                        String path="assets/"+id.getResourceDomain()+"/"+id.getResourcePath();
                        if(method.getReturnType()==boolean.class&&!config.allows(path))return false;
                        if(method.getReturnType()==InputStream.class){
                            if(!config.allows(path))throw new FileNotFoundException(path);
                            return config.filterJson(path,original.getInputStream(id));
                        }
                    }
                    try{return method.invoke(original,args);}
                    catch(InvocationTargetException ex){throw ex.getCause();}
                });
            for(Field field:ResourcePackRepository.Entry.class.getDeclaredFields()){
                if(field.getType()!=IResourcePack.class)continue;
                field.setAccessible(true);
                if(field.get(entry)!=original)continue;
                field.set(entry,proxy);WRAPPED.put(proxy,config);
                LOG.info("[WML] Configurable resource pack: "+name);
                return config;
            }
        }catch(IOException|ReflectiveOperationException|RuntimeException ex){
            LOG.warning("[WML] Cannot configure "+entry.getResourcePackName()+": "+ex);
        }
        return null;
    }
    @SubscribeEvent public void initGui(GuiScreenEvent.InitGuiEvent.Post event){
        Object gui=LegacyGuiEventAccess.screen(event,GuiScreenEvent.class);
        if(!(gui instanceof GuiScreenResourcePacks))return;
        GuiScreenResourcePacks screen=(GuiScreenResourcePacks)gui;
        decorate(screen,screen.getAvailableResourcePacks());
        decorate(screen,screen.getSelectedResourcePacks());
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private static void decorate(GuiScreenResourcePacks screen,List entries){
        for(int i=0;i<entries.size();i++){
            Object row=entries.get(i);
            if(!(row instanceof ResourcePackListEntryFound)||row instanceof GearEntry)continue;
            ResourcePackRepository.Entry entry=repositoryEntry((ResourcePackListEntryFound)row);
            if(entry==null)continue;
            PackConfiguration config=wrap(entry);
            if(config!=null)entries.set(i,new GearEntry(screen,entry,config));
        }
    }
    private static ResourcePackRepository.Entry repositoryEntry(ResourcePackListEntryFound found){
        // The MCP name of this accessor changes between mapping snapshots.
        for(Field field:ResourcePackListEntryFound.class.getDeclaredFields()){
            if(field.getType()!=ResourcePackRepository.Entry.class)continue;
            try{field.setAccessible(true);return (ResourcePackRepository.Entry)field.get(found);}
            catch(ReflectiveOperationException|RuntimeException e){LOG.warning("[WML] Cannot read pack entry: "+e);}
        }
        return null;
    }
    private static final class GearEntry extends ResourcePackListEntryFound{
        private final GuiScreenResourcePacks parent;
        private final ResourcePackRepository.Entry entry;
        private final PackConfiguration config;
        GearEntry(GuiScreenResourcePacks parent,ResourcePackRepository.Entry entry,PackConfiguration config){
            super(parent,entry);this.parent=parent;this.entry=entry;this.config=config;
        }
        @Override public void drawEntry(int index,int x,int y,int width,int height,int mx,int my,boolean selected){
            super.drawEntry(index,x,y,width,height,mx,my,selected);
            if(mx>=x&&mx<x+32&&my>=y&&my<y+32){
                int gx=x+19,gy=y+1;
                Gui.drawRect(gx,gy,gx+13,gy+13,0xE0202020);
                int color=mx>=gx&&my<gy+13?0xFFFFFFFF:0xFFBBBBBB;
                Gui.drawRect(gx+4,gy+2,gx+9,gy+11,color);
                Gui.drawRect(gx+2,gy+4,gx+11,gy+9,color);
                Gui.drawRect(gx+3,gy+3,gx+5,gy+5,color);
                Gui.drawRect(gx+8,gy+3,gx+10,gy+5,color);
                Gui.drawRect(gx+3,gy+8,gx+5,gy+10,color);
                Gui.drawRect(gx+8,gy+8,gx+10,gy+10,color);
                Gui.drawRect(gx+5,gy+5,gx+8,gy+8,0xFF202020);
                GL11.glColor4f(1,1,1,1);
            }
        }
        @Override public boolean mousePressed(int index,int mx,int my,int button,int x,int y){
            if(button==0&&x>=19&&x<32&&y>=1&&y<14){
                Minecraft.getMinecraft().displayGuiScreen(new ConfigScreen(parent,entry,config));return true;
            }
            return super.mousePressed(index,mx,my,button,x,y);
        }
    }
    private static final class ConfigScreen extends GuiScreen{
        private final GuiScreenResourcePacks parent;
        private final ResourcePackRepository.Entry entry;
        private final PackConfiguration config;
        private final List<?> available,selected;
        private Map<String,Boolean> draft;
        private int page,rows;
        private String error;
        ConfigScreen(GuiScreenResourcePacks parent,ResourcePackRepository.Entry entry,PackConfiguration config){
            this.parent=parent;this.entry=entry;this.config=config;draft=config.snapshot();
            available=new ArrayList<>(parent.getAvailableResourcePacks());selected=new ArrayList<>(parent.getSelectedResourcePacks());
        }
        @Override public void initGui(){
            buttonList.clear();
            rows=Math.max(1,(height-89)/21);
            int last=Math.max(0,(config.categories().size()-1)/rows);page=Math.min(page,last);
            int w=Math.min(300,width-20),left=(width-w)/2;
            for(int i=page*rows;i<Math.min(config.categories().size(),(page+1)*rows);i++){
                PackConfiguration.Category cat=config.categories().get(i);
                int indent=Math.min(cat.depth*12,w/3);
                boolean on=Boolean.TRUE.equals(draft.get(cat.id));
                GuiButton button=new GuiButton(100+i,left+indent,30+(i-page*rows)*21,w-indent,20,
                    (on?"[x] ":"[ ] ")+cat.label);
                button.enabled=cat.parent==null||config.effective(cat.parent,draft);
                buttonList.add(button);
            }
            GuiButton prev=new GuiButton(3,left,height-54,36,20,"<");prev.enabled=page>0;buttonList.add(prev);
            GuiButton next=new GuiButton(4,left+w-36,height-54,36,20,">");next.enabled=page<last;buttonList.add(next);
            buttonList.add(new GuiButton(2,width/2-50,height-54,100,20,"Reset"));
            int half=(w-4)/2;
            buttonList.add(new GuiButton(0,left,height-30,half,20,"Done"));
            buttonList.add(new GuiButton(1,left+half+4,height-30,half,20,"Cancel"));
        }
        @Override protected void actionPerformed(GuiButton button){
            if(!button.enabled)return;
            if(button.id==0){
                try{config.save(draft);back(true);}catch(IOException ex){error="Could not save settings";}
            }else if(button.id==1)back(false);
            else if(button.id==2){draft=config.defaults();initGui();}
            else if(button.id==3){page--;initGui();}
            else if(button.id==4){page++;initGui();}
            else if(button.id>=100){config.toggle(config.categories().get(button.id-100),draft);initGui();}
        }
        @SuppressWarnings({"rawtypes","unchecked"})
        private void back(boolean saved){
            if(saved&&mc.getResourcePackRepository().getRepositoryEntries().contains(entry))mc.refreshResources();
            mc.displayGuiScreen(parent);
            // Returning from a child screen must not undo pack selections made
            // in the parent but not yet committed by its Done button.
            List a=parent.getAvailableResourcePacks(),s=parent.getSelectedResourcePacks();
            a.clear();a.addAll(available);s.clear();s.addAll(selected);
            if(saved)parent.markChanged();
        }
        @Override protected void keyTyped(char c,int key)throws IOException{
            if(key==1)back(false);else super.keyTyped(c,key);
        }
        @Override public void drawScreen(int x,int y,float tick){
            drawDefaultBackground();
            drawCenteredString(fontRendererObj,"Configure resource pack",width/2,8,0xFFFFFF);
            drawCenteredString(fontRendererObj,fontRendererObj.trimStringToWidth(entry.getResourcePackName(),width-20),width/2,19,0xAAAAAA);
            if(error!=null)drawCenteredString(fontRendererObj,error,width/2,height-65,0xFF7777);
            super.drawScreen(x,y,tick);
        }
    }
}
