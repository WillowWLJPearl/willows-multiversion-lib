package wml.mod_${mod_id};

import net.minecraftforge.fml.common.Mod;

@Mod("${mod_id}")
public final class ForgeEntry {
    public ForgeEntry(${context}) {
        ${registration}
        ${initializer}.init();
    }
}
