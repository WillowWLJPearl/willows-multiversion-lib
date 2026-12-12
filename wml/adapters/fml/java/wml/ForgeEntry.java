package wml.mod_${mod_id};

import ${fml}.common.Mod;
import ${fml}.common.event.FMLInitializationEvent;

@Mod(modid = "${mod_id}", name = "${mod_id}", version = "${mod_version}", useMetadata = true, dependencies = "${git_dependencies}"${factory})
public final class ForgeEntry {
    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ${registration}
        ${initializer}.init();
    }
}
