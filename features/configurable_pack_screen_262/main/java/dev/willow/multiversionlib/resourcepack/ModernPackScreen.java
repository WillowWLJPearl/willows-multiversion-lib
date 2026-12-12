package dev.willow.multiversionlib.resourcepack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.*;

public final class ModernPackScreen extends Screen{
    private final Screen parent;
    private final String id;
    private final PackConfiguration config;
    private Map<String,Boolean> draft;
    private int page,rows;
    private String error;
    public ModernPackScreen(Screen parent,String id,PackConfiguration config){
        super(Component.literal("Configure resource pack"));
        this.parent=parent;this.id=id;this.config=config;draft=config.snapshot();
    }
    @Override protected void init(){
        clearWidgets();
        rows=Math.max(1,(height-90)/21);
        int last=Math.max(0,(config.categories().size()-1)/rows);page=Math.min(page,last);
        int w=Math.min(width-20,320),left=(width-w)/2;
        for(int i=page*rows;i<Math.min(config.categories().size(),(page+1)*rows);i++){
            var node=config.categories().get(i);int indent=Math.min(node.depth*12,w/3);
            boolean on=Boolean.TRUE.equals(draft.get(node.id));
            Button button=addRenderableWidget(Button.builder(Component.literal((on?"[x] ":"[ ] ")+node.label),b->{config.toggle(node,draft);init();})
                .bounds(left+indent,30+(i-page*rows)*21,w-indent,20).build());
            button.active=node.parent==null||config.effective(node.parent,draft);
        }
        addRenderableWidget(Button.builder(Component.literal("<"),b->{page--;init();}).bounds(left,height-54,36,20).build()).active=page>0;
        addRenderableWidget(Button.builder(Component.literal(">"),b->{page++;init();}).bounds(left+w-36,height-54,36,20).build()).active=page<last;
        addRenderableWidget(Button.builder(Component.literal("Reset"),b->{draft=config.defaults();init();}).bounds(width/2-50,height-54,100,20).build());
        int half=(w-4)/2;
        addRenderableWidget(Button.builder(Component.literal("Done"),b->save()).bounds(left,height-30,half,20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"),b->onClose()).bounds(left+half+4,height-30,half,20).build());
    }
    private void save(){
        try{
            NativePackConfiguration.saveLatest(id,config,draft);
            Minecraft client=Minecraft.getInstance();
            client.gui.setScreen(parent);
            if(NativePackConfiguration.isSelected(id,client.getResourcePackRepository().getSelectedIds()))client.reloadResourcePacks();
        }catch(java.io.IOException e){error="Could not save settings";}
    }
    @Override public void onClose(){Minecraft.getInstance().gui.setScreen(parent);}
    @Override public void extractRenderState(GuiGraphicsExtractor graphics,int x,int y,float tick){
        super.extractRenderState(graphics,x,y,tick);
        graphics.centeredText(font,"Configure resource pack",width/2,8,0xFFFFFFFF);
        graphics.centeredText(font,id,width/2,19,0xFFAAAAAA);
        if(error!=null)graphics.centeredText(font,error,width/2,height-65,0xFFFF7777);
    }
}
