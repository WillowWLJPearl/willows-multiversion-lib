package dev.willow.multiversionlib.render.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.*;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * The old renderer changed signatures and intermediary names several times.
 * Identify its world pass by its float/long arguments and the vanilla hand profiler
 * marker; if that is absent use an unambiguous final depth clear. Do not patch
 * a guessed method on an unrecognized client.
 */
public final class LegacyLightingPlugin implements IMixinConfigPlugin {
    private static final Logger LOG=Logger.getLogger("willowsmultiversionlib");
    private static final String HOOK="dev/willow/multiversionlib/render/LegacyFabricLighting";
    public void onLoad(String pkg){}
    public String getRefMapperConfig(){return null;}
    public boolean shouldApplyMixin(String t,String m){
        MappingResolver mappings=FabricLoader.getInstance().getMappingResolver();
        String version=FabricLoader.getInstance().getModContainer("minecraft").get().getMetadata().getVersion().getFriendlyString();
        String id=version.startsWith("1.13")?"net.minecraft.class_4218":"net.minecraft.class_524";
        return t.equals(mappings.mapClassName("intermediary",id))||t.equals("net.minecraft.client.render.GameRenderer");
    }
    public void acceptTargets(Set<String> own,Set<String> other){}
    public List<String> getMixins(){return null;}
    public void preApply(String t,ClassNode node,String m,IMixinInfo info){}
    public void postApply(String t,ClassNode node,String m,IMixinInfo info){
        List<Site> markers=new ArrayList<>(),clears=new ArrayList<>();
        for(MethodNode method:node.methods){
            if((method.access&Opcodes.ACC_STATIC)!=0)continue;
            int partial="(FJ)V".equals(method.desc)?1:"(IFJ)V".equals(method.desc)?2:-1;
            if(partial<0)continue;
            for(AbstractInsnNode insn:method.instructions.toArray()){
                if(insn instanceof LdcInsnNode&&"hand".equals(((LdcInsnNode)insn).cst))
                    markers.add(new Site(method,insn,partial));
                if(!(insn instanceof IntInsnNode)||((IntInsnNode)insn).operand!=256)continue;
                AbstractInsnNode next=realNext(insn);
                if(next!=null&&(next.getOpcode()==Opcodes.ICONST_0||next.getOpcode()==Opcodes.ICONST_1))
                    next=realNext(next);
                if(!(next instanceof MethodInsnNode))continue;
                MethodInsnNode call=(MethodInsnNode)next;
                if(call.getOpcode()==Opcodes.INVOKESTATIC&&
                        ("(I)V".equals(call.desc)||"(IZ)V".equals(call.desc)))
                    clears.add(new Site(method,insn,partial));
            }
        }
        List<Site> candidates=markers.isEmpty()?clears:markers;
        if(candidates.size()!=1){
            LOG.severe("[WML] Legacy world lighting hook not installed: ambiguous render boundary ("+candidates.size()+")");
            return;
        }
        Site site=candidates.get(0);
        InsnList code=new InsnList();
        code.add(new VarInsnNode(Opcodes.FLOAD,site.partial));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC,HOOK,"render","(F)V",false));
        site.method.instructions.insertBefore(site.instruction,code);
        site.method.maxStack+=1;
        LOG.info("[WML] Legacy Fabric world lighting hook installed: "+node.name+"."+site.method.name+site.method.desc);
    }
    private static AbstractInsnNode realNext(AbstractInsnNode node){
        do{node=node.getNext();}while(node!=null&&node.getOpcode()<0);
        return node;
    }
    private static final class Site{
        final MethodNode method;final AbstractInsnNode instruction;final int partial;
        Site(MethodNode method,AbstractInsnNode instruction,int partial){this.method=method;this.instruction=instruction;this.partial=partial;}
    }
}
