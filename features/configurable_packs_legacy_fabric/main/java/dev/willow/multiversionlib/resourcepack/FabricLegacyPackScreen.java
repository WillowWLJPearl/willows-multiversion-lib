package dev.willow.multiversionlib.resourcepack;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ResourcePackScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import java.io.IOException;
import java.util.*;

public final class FabricLegacyPackScreen extends Screen{
    private final ResourcePackScreen parent;
    private final String name;
    private final PackConfiguration config;
    private final List<?> available,selected;
    private Map<String,Boolean> draft;
    private int page,rows;
    private String error;
    public FabricLegacyPackScreen(ResourcePackScreen parent,String name,PackConfiguration config){
        this.parent=parent;this.name=name;this.config=config;draft=config.snapshot();
        available=new ArrayList<>(parent.getAvailablePacks());
        selected=new ArrayList<>(parent.getSelectedPacks());
    }
    @Override public void init(){
        buttons.clear();
        rows=Math.max(1,(height-89)/21);
        int last=Math.max(0,(config.categories().size()-1)/rows);page=Math.min(page,last);
        int w=Math.min(300,width-20),left=(width-w)/2;
        ButtonWidget title=new ButtonWidget(9,left,6,w,20,"Configure: "+name);
        title.active=false;buttons.add(title);
        for(int i=page*rows;i<Math.min(config.categories().size(),(page+1)*rows);i++){
            PackConfiguration.Category cat=config.categories().get(i);
            int indent=Math.min(cat.depth*12,w/3);
            boolean on=Boolean.TRUE.equals(draft.get(cat.id));
            ButtonWidget button=new ButtonWidget(100+i,left+indent,30+(i-page*rows)*21,w-indent,20,
                (on?"[x] ":"[ ] ")+cat.label);
            button.active=cat.parent==null||config.effective(cat.parent,draft);
            buttons.add(button);
        }
        ButtonWidget prev=new ButtonWidget(3,left,height-54,36,20,"<");prev.active=page>0;buttons.add(prev);
        ButtonWidget next=new ButtonWidget(4,left+w-36,height-54,36,20,">");next.active=page<last;buttons.add(next);
        buttons.add(new ButtonWidget(2,width/2-50,height-54,100,20,"Reset"));
        int half=(w-4)/2;
        buttons.add(new ButtonWidget(0,left,height-30,half,20,"Done"));
        buttons.add(new ButtonWidget(1,left+half+4,height-30,half,20,"Cancel"));
        if(error!=null){ButtonWidget warning=new ButtonWidget(8,left,height-76,w,20,error);warning.active=false;buttons.add(warning);}
    }
    @Override public void buttonClicked(ButtonWidget button){
        if(!button.active)return;
        if(button.id==0){
            try{config.save(draft);back(true);}catch(IOException e){error="Could not save settings";init();}
        }else if(button.id==1)back(false);
        else if(button.id==2){draft=config.defaults();init();}
        else if(button.id==3){page--;init();}
        else if(button.id==4){page++;init();}
        else if(button.id>=100){config.toggle(config.categories().get(button.id-100),draft);init();}
    }
    @SuppressWarnings({"rawtypes","unchecked"})
    private void back(boolean saved){
        if(saved)client.reloadResources();
        client.setScreen(parent);
        List a=parent.getAvailablePacks(),s=parent.getSelectedPacks();
        a.clear();a.addAll(available);s.clear();s.addAll(selected);
    }
    @Override public void keyPressed(char c,int key){if(key==1)back(false);}
    @Override public void render(int x,int y,float tick){
        renderBackground();super.render(x,y,tick);
    }
}
