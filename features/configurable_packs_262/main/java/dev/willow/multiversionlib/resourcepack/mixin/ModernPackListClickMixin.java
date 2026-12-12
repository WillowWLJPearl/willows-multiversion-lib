package dev.willow.multiversionlib.resourcepack.mixin;

import dev.willow.multiversionlib.resourcepack.PackGearTarget;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractSelectionList.class)
abstract class ModernPackListClickMixin {
    // Capture the gear before vanilla can select, move or double-click the pack.
    // Versions that delegate directly to the entry still use its own hook.
    @Inject(method="mouseClicked",at=@At("HEAD"),cancellable=true,require=0)
    private void wml$packGear(MouseButtonEvent event,boolean twice,CallbackInfoReturnable<Boolean> ci){
        if(!((Object)this instanceof TransferableSelectionList list)||event.button()!=InputConstants.MOUSE_BUTTON_LEFT||
                !list.isMouseOver(event.x(),event.y()))return;
        for(Object entry:list.children()){
            if(entry instanceof PackGearTarget target&&target.wml$tryOpen(event.x(),event.y(),event.button())){
                ci.setReturnValue(true);return;
            }
        }
    }
}
