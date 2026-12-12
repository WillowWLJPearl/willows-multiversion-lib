package dev.willow.multiversionlib.resourcepack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreenResourcePacks;
import net.minecraft.client.gui.widget.list.AbstractGuiResourcePackList;
import net.minecraft.client.resources.ResourcePackInfoClient;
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
    private static final Set<ResourcePackInfo> WRAPPED=Collections.newSetFromMap(new WeakHashMap<ResourcePackInfo,Boolean>());
    private static boolean first=true;
    private static int mouseX,mouseY;
    @SubscribeEvent public void beforeDraw(GuiScreenEvent.DrawScreenEvent.Pre event){mouseX=event.getMouseX();mouseY=event.getMouseY();}
    public static void register(){MinecraftForge.EVENT_BUS.register(new LegacyPackHooks());}
    @SubscribeEvent public void onTick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;
        Minecraft mc=Minecraft.getInstance();
        if(mc==null||mc.getResourcePackList()==null)return;
        boolean reload=false;
        for(ResourcePackInfo pack:mc.getResourcePackList().getPackInfos())if(attach(pack)&&mc.getResourcePackList().func_198979_c().contains(pack))reload=true;
        if(first){first=false;if(reload)mc.refreshResources();}
    }
    private static boolean attach(ResourcePackInfo profile){
        if(WRAPPED.contains(profile))return false;
        String id=profile.getName();
        try{
            for(Field field:ResourcePackInfo.class.getDeclaredFields()){
                if(!Supplier.class.isAssignableFrom(field.getType()))continue;
                field.setAccessible(true);
                @SuppressWarnings("unchecked") Supplier<IResourcePack> supplier=(Supplier<IResourcePack>)field.get(profile);
                if(supplier==null)continue;
                field.set(profile,(Supplier<IResourcePack>)()->ModernPackHooks.wrap(id,supplier.get()));
                WRAPPED.add(profile);
                return true;
            }
        }catch(ReflectiveOperationException|RuntimeException e){LOG.warning("[WML] Cannot attach resource-pack supplier: "+e);}
        return false;
    }
    @SubscribeEvent public void init(GuiScreenEvent.InitGuiEvent.Post event){
        if(!(event.getGui() instanceof GuiScreenResourcePacks))return;
        GuiScreenResourcePacks screen=(GuiScreenResourcePacks)event.getGui();
        for(Field field:GuiScreenResourcePacks.class.getDeclaredFields()){
            if(!GuiResourcePackList.class.isAssignableFrom(field.getType()))continue;
            try{
                field.setAccessible(true);
                GuiResourcePackList list=(GuiResourcePackList)field.get(screen);
                if(list==null)continue;
                @SuppressWarnings("unchecked") List<ResourcePackListEntryFound> rows=findRows(list);
                if(rows==null)continue;
                for(int i=0;i<rows.size();i++){
                    ResourcePackListEntryFound row=rows.get(i);
                    if(row instanceof GearRow)continue;
                    ResourcePackInfoClient profile=row.func_195017_i();
                    attach(profile);
                    PackConfiguration cfg=ModernPackHooks.config(profile.getName());
                    if(cfg!=null)rows.set(i,new GearRow(list,screen,profile,cfg));
                }
            }catch(ReflectiveOperationException|RuntimeException e){LOG.warning("[WML] Cannot decorate resource-pack list: "+e);}
        }
    }
    @SuppressWarnings("unchecked")
    private static List<ResourcePackListEntryFound> findRows(GuiResourcePackList list)throws ReflectiveOperationException{
        for(Class<?> type=list.getClass();type!=null;type=type.getSuperclass())
            for(Field f:type.getDeclaredFields())if(List.class.isAssignableFrom(f.getType())){
                f.setAccessible(true);Object value=f.get(list);
                if(value instanceof List&&!((List<?>)value).isEmpty()&&((List<?>)value).get(0) instanceof ResourcePackListEntryFound)
                    return (List<ResourcePackListEntryFound>)value;
            }
        return null;
    }
    private static final class GearRow extends ResourcePackListEntryFound{
        private final GuiScreenResourcePacks parent;
        private final String id;
        private final PackConfiguration config;
        private int x,y;
        private boolean visible;
        GearRow(GuiResourcePackList list,GuiScreenResourcePacks screen,ResourcePackInfoClient pack,PackConfiguration cfg){
            super(screen,pack);parent=screen;id=pack.getName();config=cfg;
        }
        @Override public void func_194999_a(int x,int y,int w,int h,boolean hovered,float tick){
            super.func_194999_a(x,y,w,h,hovered,tick);
            int mx=mouseX,my=mouseY;
            this.x=x;this.y=y;visible=true;
            if(mx>=x&&mx<x+32&&my>=y&&my<y+32)drawGear(x+19,y+1,mx>=x+19&&my>=y+1&&my<y+14);
        }
        @Override public boolean mouseClicked(double mx,double my,int button){
            if(visible&&button==0&&mx>=x+19&&mx<x+32&&my>=y+1&&my<y+14){
                PackConfiguration current=ModernPackHooks.config(id);
                if(current!=null){Minecraft.getInstance().displayGuiScreen(new ModernPackScreen(parent,id,current));return true;}
            }
            return super.mouseClicked(mx,my,button);
        }
    }
    private static void drawGear(int x,int y,boolean hovered){
        // Use the vanilla GUI batch renderer rather than an OpenGL fixed-function context.
        int c=hovered?0xFFFFFFFF:0xFFBBBBBB;
        net.minecraft.client.gui.Gui.drawRect(x,y,x+13,y+13,0xE0202020);
        net.minecraft.client.gui.Gui.drawRect(x+4,y+2,x+9,y+11,c);
        net.minecraft.client.gui.Gui.drawRect(x+2,y+4,x+11,y+9,c);
        net.minecraft.client.gui.Gui.drawRect(x+3,y+3,x+5,y+5,c);
        net.minecraft.client.gui.Gui.drawRect(x+8,y+3,x+10,y+5,c);
        net.minecraft.client.gui.Gui.drawRect(x+3,y+8,x+5,y+10,c);
        net.minecraft.client.gui.Gui.drawRect(x+8,y+8,x+10,y+10,c);
        net.minecraft.client.gui.Gui.drawRect(x+5,y+5,x+8,y+8,0xFF202020);
    }
}
