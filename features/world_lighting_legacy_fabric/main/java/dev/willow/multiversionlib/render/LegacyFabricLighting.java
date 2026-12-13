package dev.willow.multiversionlib.render;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Logger;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;
import net.minecraft.client.MinecraftClient;
import org.lwjgl.opengl.GL11;

/** Legacy Yarn members are resolved from a build-generated intermediary table. */
public final class LegacyFabricLighting {
    private static final Logger LOG=Logger.getLogger("willowsmultiversionlib");
    private static final MappingResolver MAP=FabricLoader.getInstance().getMappingResolver();
    private static Access access;
    private static boolean failed;
    private LegacyFabricLighting(){}

    public static void render(float partial){
        if(!WorldLighting.active()||failed)return;
        try{
            if(access==null)access=new Access();
            Object mc=MinecraftClient.getInstance();
            Object camera=access.camera.get(mc);
            Object world=access.world.get(mc);
            if(camera==null||world==null)return;
            double x=interpolate(camera,access.x,access.lastX,partial),
                   y=interpolate(camera,access.y,access.lastY,partial),
                   z=interpolate(camera,access.z,access.lastZ,partial);
            FloatBuffer model=Renderer.allocate(64).asFloatBuffer(),projection=Renderer.allocate(64).asFloatBuffer();
            IntBuffer viewport=Renderer.allocate(64).asIntBuffer();
            // The reflective LWJGL 2/3 method spelling avoids loading a removed entry point.
            access.glFloat.invoke(null,GL11.GL_MODELVIEW_MATRIX,model);
            access.glFloat.invoke(null,GL11.GL_PROJECTION_MATRIX,projection);
            access.glInteger.invoke(null,GL11.GL_VIEWPORT,viewport);
            if(viewport.get(2)<=0||viewport.get(3)<=0)return;
            float[] m=new float[16],p=new float[16];
            model.get(m);projection.get(p);
            VolumetricLighting.Frame frame=CameraMatrices.frame(viewport.get(2),viewport.get(3),x,y,z,m,p);
            if(frame!=null)WorldLighting.renderWorld(frame,(bx,by,bz)->access.opaque(world,bx,by,bz));
        }catch(ReflectiveOperationException|RuntimeException|LinkageError failure){
            failed=true;
            LOG.warning("[WML] Legacy Fabric world lighting disabled: "+failure);
        }
    }
    private static double interpolate(Object entity,Field pos,Field last,float partial)throws IllegalAccessException{
        double now=pos.getDouble(entity),old=last==null?now:last.getDouble(entity);
        return old+(now-old)*partial;
    }

    private static final class Access{
        final List<Member> members=new ArrayList<>();
        final Field camera,world,x,y,z,lastX,lastY,lastZ;
        final Method glFloat,glInteger;
        final Constructor<?> blockPos;
        final Method loaded,block,stateBlock,opaque;
        final boolean loadedChunks;
        Access()throws ReflectiveOperationException{
            try(InputStream in=LegacyFabricLighting.class.getResourceAsStream("/wml/legacy-world-members.tsv")){
                if(in==null)throw new IllegalStateException("Legacy world mappings resource missing");
                try(BufferedReader br=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){
                    for(String line;(line=br.readLine())!=null;){
                        String[] parts=line.split("\t",-1);
                        if(parts.length==5)members.add(new Member(parts));
                    }
                }
            }catch(java.io.IOException e){throw new IllegalStateException(e);}
            // These are the version-specific camera IDs used by the existing legacy camera integration.
            camera=requiredField(MinecraftClient.class,new String[]{"renderViewEntity","cameraEntity","focusedEntity","viewEntity"},"",true);
            world=requiredField(MinecraftClient.class,new String[]{"world","theWorld","clientWorld"},"",false);
            Class<?> entity=camera.getType();
            x=requiredField(entity,new String[]{"x","posX"},"D",false);
            y=requiredField(entity,new String[]{"y","posY"},"D",false);
            z=requiredField(entity,new String[]{"z","posZ"},"D",false);
            lastX=field(entity,new String[]{"lastRenderX","lastTickPosX","prevX","lastX"},"D",false);
            lastY=field(entity,new String[]{"lastRenderY","lastTickPosY","prevY","lastY"},"D",false);
            lastZ=field(entity,new String[]{"lastRenderZ","lastTickPosZ","prevZ","lastZ"},"D",false);
            glFloat=gl("glGetFloat","glGetFloatv",FloatBuffer.class);
            glInteger=gl("glGetInteger","glGetIntegerv",IntBuffer.class);
            Class<?> worldType=world.getType();
            Class<?> pos=null;
            for(Member member:members)if(member.kind.equals("C")&&
                    (member.named.endsWith("/BlockPos")||member.named.endsWith("/BlockPosition"))){
                try{pos=type(member.owner);break;}catch(ClassNotFoundException ignored){}
            }
            blockPos=pos==null?null:pos.getConstructor(int.class,int.class,int.class);
            Class<?>[] args=pos==null?new Class<?>[]{int.class,int.class,int.class}:new Class<?>[]{pos};
            Method candidate=method(worldType,new String[]{"isBlockLoaded","isChunkLoaded","blockExists","isPosLoaded","isLoaded"},args,boolean.class);
            boolean chunks=false;
            if(candidate==null){
                candidate=method(worldType,new String[]{"isChunkLoaded","chunkExists","isChunkPresent"},new Class<?>[]{int.class,int.class},boolean.class);
                chunks=true;
            }
            loaded=candidate;
            loadedChunks=chunks;
            block=method(worldType,new String[]{"getBlockState","getBlock"},args,null);
            Class<?> state=block==null?Object.class:block.getReturnType();
            Method solid=method(state,new String[]{"isOpaqueCube","isFullOpaque","isOpaque","isFullCube"},new Class<?>[0],boolean.class);
            if(solid==null&&pos!=null)
                solid=methodWorldPos(state,new String[]{"isFullOpaque","isSolidRender","isOpaqueCube"},worldType,pos);
            if(solid!=null){stateBlock=null;opaque=solid;}
            else{
                stateBlock=method(state,new String[]{"getBlock"},new Class<?>[0],null);
                opaque=stateBlock==null?null:method(stateBlock.getReturnType(),
                        new String[]{"isOpaqueCube","isOpaque","isFullCube"},new Class<?>[0],boolean.class);
            }
            if(loaded==null||block==null||opaque==null)
                LOG.warning("[WML] Legacy Fabric block shadow mapping unavailable; skip block shadows rather than loading unknown chunks");
        }
        boolean opaque(Object world,int x,int y,int z){
            if(loaded==null||block==null||opaque==null||y<0||y>=256)return false;
            try{
                Object pos=blockPos==null?null:blockPos.newInstance(x,y,z);
                Object[] args=blockPos==null?new Object[]{x,y,z}:new Object[]{pos};
                if(!Boolean.TRUE.equals(loaded.invoke(world,loadedChunks?new Object[]{x>>4,z>>4}:args)))return false;
                Object state=block.invoke(world,args);
                if(state==null)return false;
                if(stateBlock!=null)state=stateBlock.invoke(state);
                return Boolean.TRUE.equals(opaque.invoke(state,opaque.getParameterCount()==0?new Object[0]:new Object[]{world,pos}));
            }catch(ReflectiveOperationException|RuntimeException failure){
                throw new IllegalStateException("Legacy block query failed",failure);
            }
        }
        private Field requiredField(Class<?> type,String[] names,String desc,boolean view)throws NoSuchFieldException{
            Field f=field(type,names,desc,view);
            if(f==null)throw new NoSuchFieldException(type.getName()+" "+Arrays.toString(names));
            return f;
        }
        private Field field(Class<?> owner,String[] names,String desc,boolean view){
            for(String name:names)for(Member m:members)if(m.kind.equals("F")&&m.named.equals(name)&&
                    (desc.isEmpty()||desc.equals(m.desc))){
                try{
                    Class<?> c=type(m.owner);
                    if(!c.isAssignableFrom(owner))continue;
                    Field f=c.getDeclaredField(MAP.mapFieldName("intermediary",m.owner.replace('/','.'),m.id,m.desc));
                    f.setAccessible(true);return f;
                }catch(ReflectiveOperationException|RuntimeException ignored){}
            }
            if(view)for(String[] pair:new String[][]{{"field_3806","Lnet/minecraft/class_871;"},{"field_10309","Lnet/minecraft/class_864;"}})
                try{
                    Field f=owner.getDeclaredField(MAP.mapFieldName("intermediary","net.minecraft.class_1600",pair[0],pair[1]));
                    f.setAccessible(true);return f;
                }catch(ReflectiveOperationException|RuntimeException ignored){}
            return null;
        }
        private Method method(Class<?> owner,String[] names,Class<?>[] args,Class<?> result){
            for(String name:names)for(Member m:members)if(m.kind.equals("M")&&m.named.equals(name)){
                try{
                    Class<?> c=type(m.owner);
                    if(!c.isAssignableFrom(owner))continue;
                    Method f=c.getDeclaredMethod(MAP.mapMethodName("intermediary",m.owner.replace('/','.'),m.id,m.desc),args);
                    if(result!=null&&f.getReturnType()!=result)continue;
                    f.setAccessible(true);return f;
                }catch(ReflectiveOperationException|RuntimeException ignored){}
            }
            return null;
        }
        private Method methodWorldPos(Class<?> owner,String[] names,Class<?> world,Class<?> pos){
            for(String name:names)for(Member m:members)if(m.kind.equals("M")&&m.named.equals(name)){
                try{
                    Class<?> c=type(m.owner);
                    if(!c.isAssignableFrom(owner))continue;
                    String runtime=MAP.mapMethodName("intermediary",m.owner.replace('/','.'),m.id,m.desc);
                    for(Method f:c.getDeclaredMethods()){
                        Class<?>[] a=f.getParameterTypes();
                        if(f.getName().equals(runtime)&&a.length==2&&a[0].isAssignableFrom(world)&&a[1]==pos&&f.getReturnType()==boolean.class){
                            f.setAccessible(true);return f;
                        }
                    }
                }catch(ReflectiveOperationException|RuntimeException ignored){}
            }
            return null;
        }
        private static Method gl(String old,String modern,Class<?> buffer)throws NoSuchMethodException{
            try{return GL11.class.getMethod(old,int.class,buffer);}
            catch(NoSuchMethodException e){return GL11.class.getMethod(modern,int.class,buffer);}
        }
    }
    private static Class<?> type(String intermediary)throws ClassNotFoundException{
        return Class.forName(MAP.mapClassName("intermediary",intermediary.replace('/','.')),false,LegacyFabricLighting.class.getClassLoader());
    }
    private static final class Member{
        final String kind,owner,id,desc,named;
        Member(String[] p){kind=p[0];owner=p[1];id=p[2];desc=p[3];named=p[4];}
    }
}
