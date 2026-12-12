package dev.willow.multiversionlib.resourcepack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screen.ResourcePacksScreen;
import net.minecraft.client.gui.widget.list.AbstractResourcePackList;
import net.minecraft.client.resources.ClientResourcePackInfo;
import net.minecraft.resources.IResourcePack;
import net.minecraft.resources.ResourcePackInfo;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import java.lang.reflect.Field;
import java.util.*;
import java.util.function.Supplier;
import java.util.logging.Logger;

/** Forge before built-in Mixin support: decorate suppliers and native list entries. */
public final class LegacyPackHooks{
    private static final Logger LOG=Logger.getLogger("willowsmultiversionlib");
    private static final Map<ResourcePackInfo,Boolean> WRAPPED=Collections.synchronizedMap(new IdentityHashMap<ResourcePackInfo,Boolean>());
    private static boolean first=true;
    public static void register(){MinecraftForge.EVENT_BUS.register(new LegacyPackHooks());}
    @SubscribeEvent public void onTick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getInstance();
        if(mc==null||mc.getResourcePackRepository()==null)return;
        boolean reload=false;
        WRAPPED.keySet().retainAll(mc.getResourcePackRepository().getAvailable());
        for(ResourcePackInfo pack:mc.getResourcePackRepository().getAvailable())if(attach(pack)&&mc.getResourcePackRepository().getSelected().contains(pack))reload=true;
        first=false;if(reload)mc.reloadResourcePacks();
    }
    private static boolean attach(ResourcePackInfo profile){
        if(WRAPPED.containsKey(profile))return false;
        String id=profile.getId();
        try{
            for(Field field:ResourcePackInfo.class.getDeclaredFields()){
                if(!Supplier.class.isAssignableFrom(field.getType()))continue;
                field.setAccessible(true);
                @SuppressWarnings("unchecked") Supplier<IResourcePack> supplier=(Supplier<IResourcePack>)field.get(profile);
                if(supplier==null)continue;
                field.set(profile,(Supplier<IResourcePack>)()->ModernPackHooks.wrap(id,supplier.get()));
                WRAPPED.put(profile,Boolean.TRUE);
                return true;
            }
        }catch(ReflectiveOperationException|RuntimeException e){LOG.warning("[WML] Cannot attach resource-pack supplier: "+e);}
        return false;
    }
    @SubscribeEvent public void init(GuiScreenEvent.InitGuiEvent.Post event){
        if(!(event.getGui() instanceof ResourcePacksScreen))return;
        ResourcePacksScreen screen=(ResourcePacksScreen)event.getGui();
        for(Field field:ResourcePacksScreen.class.getDeclaredFields()){
            if(!AbstractResourcePackList.class.isAssignableFrom(field.getType()))continue;
            try{
                field.setAccessible(true);
                AbstractResourcePackList list=(AbstractResourcePackList)field.get(screen);
                if(list==null)continue;
                @SuppressWarnings("unchecked") List<AbstractResourcePackList.ResourcePackEntry> rows=(List<AbstractResourcePackList.ResourcePackEntry>)(List<?>)list.children();
                for(int i=0;i<rows.size();i++){
                    AbstractResourcePackList.ResourcePackEntry row=rows.get(i);
                    if(row instanceof GearRow)continue;
                    ClientResourcePackInfo profile=profile(row);
                    if(profile==null)continue;
                    attach(profile);
                    PackConfiguration cfg=ModernPackHooks.config(profile.getId());
                    if(cfg!=null)rows.set(i,new GearRow(list,screen,profile,cfg));
                }
            }catch(ReflectiveOperationException|RuntimeException e){LOG.warning("[WML] Cannot decorate resource-pack list: "+e);}
        }
    }
    private static ClientResourcePackInfo profile(Object row){
        for(Class<?> type=row.getClass();type!=null;type=type.getSuperclass())
            for(Field field:type.getDeclaredFields())if(ClientResourcePackInfo.class.isAssignableFrom(field.getType())){
                try{field.setAccessible(true);return (ClientResourcePackInfo)field.get(row);}
                catch(ReflectiveOperationException|RuntimeException e){LOG.warning("[WML] Cannot inspect pack row: "+e);}
            }
        return null;
    }
    private static final class GearRow extends AbstractResourcePackList.ResourcePackEntry{
        private final ResourcePacksScreen parent;
        private final String id;
        private final PackConfiguration config;
        private int x,y;
        private boolean visible;
        GearRow(AbstractResourcePackList list,ResourcePacksScreen screen,ClientResourcePackInfo pack,PackConfiguration cfg){
            super(list,screen,pack);parent=screen;id=pack.getId();config=cfg;
        }
        @Override public void render(int index,int y,int x,int w,int h,int mx,int my,boolean hovered,float tick){
            super.render(index,y,x,w,h,mx,my,hovered,tick);
            this.x=x;this.y=y;visible=true;
            if(mx>=x&&mx<x+32&&my>=y&&my<y+32)drawGear(x+19,y+1,mx>=x+19&&my>=y+1&&my<y+14);
        }
        @Override public boolean mouseClicked(double mx,double my,int button){
            if(visible&&button==0&&mx>=x+19&&mx<x+32&&my>=y+1&&my<y+14){
                PackConfiguration current=ModernPackHooks.config(id);
                if(current!=null){Minecraft.getInstance().setScreen(new ModernPackScreen(parent,id,current));return true;}
            }
            return super.mouseClicked(mx,my,button);
        }
    }
    private static void drawGear(int x,int y,boolean hovered){
        // Use the vanilla GUI batch renderer rather than an OpenGL fixed-function context.
        int c=hovered?0xFFFFFFFF:0xFFBBBBBB;
        net.minecraft.client.gui.AbstractGui.fill(x,y,x+13,y+13,0xE0202020);
        net.minecraft.client.gui.AbstractGui.fill(x+4,y+2,x+9,y+11,c);
        net.minecraft.client.gui.AbstractGui.fill(x+2,y+4,x+11,y+9,c);
        net.minecraft.client.gui.AbstractGui.fill(x+3,y+3,x+5,y+5,c);
        net.minecraft.client.gui.AbstractGui.fill(x+8,y+3,x+10,y+5,c);
        net.minecraft.client.gui.AbstractGui.fill(x+3,y+8,x+5,y+10,c);
        net.minecraft.client.gui.AbstractGui.fill(x+8,y+8,x+10,y+10,c);
        net.minecraft.client.gui.AbstractGui.fill(x+5,y+5,x+8,y+8,0xFF202020);
    }
}
