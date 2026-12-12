package dev.willow.multiversionlib.resourcepack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import java.util.*;

public final class ModernPackScreen extends GuiScreen{
    private final GuiScreen parent;
    private final String id;
    private final PackConfiguration config;
    private Map<String,Boolean> draft;
    private int page,rows;
    private String error;
    public ModernPackScreen(GuiScreen parent,String id,PackConfiguration config){
        this.parent=parent;this.id=id;this.config=config;draft=config.snapshot();
    }
    private int panelWidth(){return Math.min(width-20,320);}
    private int left(){return (width-panelWidth())/2;}
    @Override protected void initGui(){
        rows=Math.max(1,(height-90)/21);
        page=Math.min(page,Math.max(0,(config.categories().size()-1)/rows));
    }
    @Override public void drawScreen(int x,int y,float tick){
        drawDefaultBackground();
        drawCenteredString(Minecraft.getInstance().fontRenderer,"Configure resource pack",width/2,8,0xFFFFFF);
        drawCenteredString(Minecraft.getInstance().fontRenderer,id,width/2,19,0xAAAAAA);
        int w=panelWidth(),l=left();
        for(int i=page*rows;i<Math.min(config.categories().size(),(page+1)*rows);i++){
            PackConfiguration.Category c=config.categories().get(i);int indent=Math.min(c.depth*12,w/3);
            boolean on=Boolean.TRUE.equals(draft.get(c.id));
            boolean active=c.parent==null||config.effective(c.parent,draft);
            drawButton(l+indent,30+(i-page*rows)*21,w-indent,(on?"[x] ":"[ ] ")+c.label,active,x,y);
        }
        drawButton(l,height-54,36,"<",page>0,x,y);
        drawButton(l+w-36,height-54,36,">",(page+1)*rows<config.categories().size(),x,y);
        drawButton(width/2-50,height-54,100,"Reset",true,x,y);
        int half=(w-4)/2;
        drawButton(l,height-30,half,"Done",true,x,y);
        drawButton(l+half+4,height-30,half,"Cancel",true,x,y);
        if(error!=null)drawCenteredString(Minecraft.getInstance().fontRenderer,error,width/2,height-65,0xFF7777);
    }
    private void drawButton(int x,int y,int w,String text,boolean active,int mx,int my){
        boolean hover=inside(mx,my,x,y,w);
        drawRect(x,y,x+w,y+20,0xFFAAAAAA);
        drawRect(x+1,y+1,x+w-1,y+19,!active?0xFF303030:hover?0xFF666666:0xFF424242);
        drawCenteredString(Minecraft.getInstance().fontRenderer,text,x+w/2,y+6,active?0xFFFFFF:0x888888);
    }
    private static boolean inside(double x,double y,int l,int t,int w){return x>=l&&x<l+w&&y>=t&&y<t+20;}
    @Override public boolean keyPressed(int key,int scan,int modifiers){
        if(key==256){onClose();return true;}return super.keyPressed(key,scan,modifiers);
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        if(button!=0)return false;int l=left(),w=panelWidth(),half=(w-4)/2;
        if(inside(x,y,l,height-30,half)){
            try{
                NativePackConfiguration.saveLatest(id,config,draft);
                Minecraft client=Minecraft.getInstance();client.displayGuiScreen(parent);
                client.refreshResources();
            }catch(java.io.IOException e){error="Could not save settings";}
            return true;
        }
        if(inside(x,y,l+half+4,height-30,half)){onClose();return true;}
        if(inside(x,y,l,height-54,36)&&page>0){page--;return true;}
        if(inside(x,y,l+w-36,height-54,36)&&(page+1)*rows<config.categories().size()){page++;return true;}
        if(inside(x,y,width/2-50,height-54,100)){draft=config.defaults();return true;}
        for(int i=page*rows;i<Math.min(config.categories().size(),(page+1)*rows);i++){
            PackConfiguration.Category c=config.categories().get(i);int indent=Math.min(c.depth*12,w/3);
            if(inside(x,y,l+indent,30+(i-page*rows)*21,w-indent)){
                if(c.parent==null||config.effective(c.parent,draft))config.toggle(c,draft);return true;
            }
        }
        return false;
    }
    public void onClose(){Minecraft.getInstance().displayGuiScreen(parent);}
}
