package wml.mod_${mod_id};

import net.neoforged.fml.common.Mod;

@Mod("${mod_id}")
public final class NeoEntry {
    public NeoEntry(${context}) {
        ${registration}
        ${initializer}.init();
    }
}
