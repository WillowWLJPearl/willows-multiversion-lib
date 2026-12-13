package dev.willow.multiversionlib.render;

import @EVENT_PACKAGE@.SubscribeEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.Entity;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
@POSITION_IMPORT@

/** Client-only Forge world render event for 1.7.10 through 1.12.2. */
public final class WorldLightingHooks {
    public static void register() { MinecraftForge.EVENT_BUS.register(new WorldLightingHooks()); }

    // Forge event accessors changed during the legacy era; these names are not Minecraft mappings.
    private static float partialTicks(RenderWorldLastEvent event) {
        try {
            try { return ((Number)event.getClass().getMethod("getPartialTicks").invoke(event)).floatValue(); }
            catch(NoSuchMethodException oldForge) { return event.getClass().getField("partialTicks").getFloat(event); }
        } catch(ReflectiveOperationException e) { throw new IllegalStateException("Could not read world partial ticks",e); }
    }

    @SubscribeEvent public void onWorld(RenderWorldLastEvent event) {
        if(!WorldLighting.active()) return;
        Minecraft mc=Minecraft.getMinecraft();
        Entity camera=@CAMERA@;
        if(camera==null || mc.@WORLD@==null) return;
        double t=@PARTIAL@;
        VolumetricLighting.Frame frame=LegacyWorldFrame.capture(
                camera.lastTickPosX+(camera.posX-camera.lastTickPosX)*t,
                camera.lastTickPosY+(camera.posY-camera.lastTickPosY)*t,
                camera.lastTickPosZ+(camera.posZ-camera.lastTickPosZ)*t);
        if(frame==null) return;
        WorldLighting.renderWorld(frame,(x,y,z) -> {
            if(y<0 || y>=256) return false;
            @BLOCK_QUERY@
        });
    }
}
