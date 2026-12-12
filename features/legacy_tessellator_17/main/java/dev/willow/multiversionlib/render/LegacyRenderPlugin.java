package dev.willow.multiversionlib.render;

import cpw.mods.fml.relauncher.IFMLLoadingPlugin;
import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

import java.util.Map;

@IFMLLoadingPlugin.MCVersion("1.7.10")
@IFMLLoadingPlugin.TransformerExclusions("dev.willow.multiversionlib.render.LegacyRenderPlugin")
public final class LegacyRenderPlugin implements IFMLLoadingPlugin {
    @Override public String[] getASMTransformerClass() {
        return Boolean.getBoolean("wml.legacyTessellator") ? new String[]{Transformer.class.getName()} : new String[0];
    }
    @Override public String getModContainerClass() { return null; }
    @Override public String getSetupClass() { return null; }
    @Override public void injectData(Map<String, Object> data) {}
    @Override public String getAccessTransformerClass() { return null; }

    public static final class Transformer implements IClassTransformer {
        @Override public byte[] transform(String name, String transformedName, byte[] bytes) {
            if (bytes == null || !(transformedName.equals("net.minecraft.client.renderer.Tessellator")
                    || name.equals("bmh"))) return bytes;
            ClassReader reader = new ClassReader(bytes);
            ClassWriter writer = new ClassWriter(reader, 0);
            reader.accept(new ClassVisitor(Opcodes.ASM5, writer) {
                @Override public MethodVisitor visitMethod(int access, String method, String descriptor,
                                                           String signature, String[] exceptions) {
                    MethodVisitor parent = super.visitMethod(access, method, descriptor, signature, exceptions);
                    if (!descriptor.equals("()I") || !(method.equals("draw") || method.equals("func_78381_a")
                            || (method.equals("a") && name.equals("bmh")))) return parent;
                    return new MethodVisitor(Opcodes.ASM5, parent) {
                        @Override public void visitMethodInsn(int opcode, String owner, String call, String desc,
                                                              boolean isInterface) {
                            if (opcode == Opcodes.INVOKESTATIC && owner.equals("org/lwjgl/opengl/GL11")
                                    && call.equals("glDrawArrays") && desc.equals("(III)V")) {
                                super.visitMethodInsn(opcode, "dev/willow/multiversionlib/render/LegacyTessellator",
                                        "drawArrays", desc, false);
                            } else {
                                super.visitMethodInsn(opcode, owner, call, desc, isInterface);
                            }
                        }
                    };
                }
            }, 0);
            return writer.toByteArray();
        }
    }
}
