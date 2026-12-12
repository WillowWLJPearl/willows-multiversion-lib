package dev.willow.multiversionlib.resourcepack.mixin;

import dev.willow.multiversionlib.resourcepack.*;
import net.minecraft.resource.AbstractFileResourcePack;
import net.minecraft.resource.ResourcePack;
import net.minecraft.util.Identifier;
import java.io.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractFileResourcePack.class)
public abstract class FabricLegacyResourceMixin{
    @org.spongepowered.asm.mixin.Unique private PackConfiguration wml$config(){
        return FabricLegacyPackHooks.config(((ResourcePack)(Object)this).getName());
    }
    @org.spongepowered.asm.mixin.Unique private static String wml$path(Identifier id){
        return "assets/"+id.getNamespace()+"/"+id.getPath();
    }
    @Inject(method="contains",at=@At("HEAD"),cancellable=true,require=0)
    private void wml$contains(Identifier id,CallbackInfoReturnable<Boolean> ci){
        PackConfiguration cfg=wml$config();
        if(cfg!=null&&!cfg.allows(wml$path(id)))ci.setReturnValue(false);
    }
    @Inject(method="open",at=@At("RETURN"),cancellable=true,require=0)
    private void wml$open(Identifier id,CallbackInfoReturnable<InputStream> ci)throws IOException{
        PackConfiguration cfg=wml$config();
        if(cfg==null)return;
        InputStream input=ci.getReturnValue();
        String path=wml$path(id);
        if(!cfg.allows(path)){if(input!=null)input.close();throw new FileNotFoundException(path);}
        if(input!=null&&cfg.filtersJson(path))ci.setReturnValue(cfg.filterJson(path,input));
    }
}
