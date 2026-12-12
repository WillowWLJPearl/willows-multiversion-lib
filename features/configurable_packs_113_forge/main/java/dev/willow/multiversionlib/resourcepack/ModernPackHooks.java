package dev.willow.multiversionlib.resourcepack;

import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Predicate;
import java.util.logging.Logger;
import net.minecraft.client.Minecraft;
import net.minecraft.util.ResourceLocation;
import net.minecraft.resources.*;

public final class ModernPackHooks{
    private static final Logger LOG=Logger.getLogger("willowsmultiversionlib");
    private static final Set<String> NONCONFIGURABLE=new HashSet<>();
    private ModernPackHooks(){}
    public static PackConfiguration config(String id){
        if(id==null)return null;
        try{
            PackConfiguration direct=NativePackConfiguration.discover(id,dev.willow.multiversionlib.ClientRuntime.gameDirectory());
            if(direct!=null)return direct;
        }catch(IOException|RuntimeException e){LOG.warning("[WML] Pack discovery failed for "+id+": "+e);}
        if(id==null)return null;
        PackConfiguration cfg=NativePackConfiguration.existing(id);if(cfg!=null)return cfg;
        ResourcePackInfo pack=Minecraft.getInstance().getResourcePackList().getPackInfo(id);
        if(pack==null)return null;
        try(IResourcePack original=pack.getResourcePack()){
            try(InputStream in=NativePackConfiguration.extension(id)==null?original.getRootResourceStream("pack.mcmeta"):null){
                cfg=NativePackConfiguration.resolve(id,in,dev.willow.multiversionlib.ClientRuntime.gameDirectory());
            }
            if(cfg==null)NONCONFIGURABLE.add(id);return cfg;
        }catch(Exception e){LOG.warning("[WML] Pack inspection failed for "+id+": "+e);return null;}
    }
    public static String entryId(Object row){
        try {
            for(Class<?> type=row.getClass();type!=null;type=type.getSuperclass())
                for(Field field:type.getDeclaredFields())if(ResourcePackInfo.class.isAssignableFrom(field.getType())){
                    field.setAccessible(true);
                    ResourcePackInfo pack=(ResourcePackInfo)field.get(row);
                    if(pack!=null)return pack.getName();
                }
        }catch(ReflectiveOperationException|RuntimeException e){LOG.warning("[WML] Cannot identify pack row: "+e);}
        return null;
    }
    public static IResourcePack wrap(String id,IResourcePack original){
        if(original==null)return null;
        Minecraft mc=Minecraft.getInstance();if(mc==null)return original;
        NativePackConfiguration.Extension extension=NativePackConfiguration.extension(id);
        PackConfiguration cfg;
        try{
            InputStream metadata=null;
            if(extension==null)try{metadata=original.getRootResourceStream("pack.mcmeta");}catch(IOException ignored){}
            try(InputStream in=metadata){cfg=NativePackConfiguration.resolve(id,in,dev.willow.multiversionlib.ClientRuntime.gameDirectory());}
        }catch(Exception e){LOG.warning("[WML] Invalid configurable metadata for "+id+": "+e);return original;}
        if(cfg==null)return original;
        Map<String,byte[]> overlays=extension==null?Collections.emptyMap():extension.assets;
        return (IResourcePack)Proxy.newProxyInstance(IResourcePack.class.getClassLoader(),new Class<?>[]{IResourcePack.class},(self,method,args)->{
            int count=args==null?0:args.length;
            if(count==2&&args[0]==ResourcePackType.CLIENT_RESOURCES&&args[1] instanceof ResourceLocation){
                ResourceLocation resource=(ResourceLocation)args[1];String path=path(resource);
                if(method.getReturnType()==boolean.class)return cfg.allows(path)&&(overlays.containsKey(path)||original.resourceExists(ResourcePackType.CLIENT_RESOURCES,resource));
                if(method.getReturnType()==InputStream.class){
                    if(!cfg.allows(path))throw new FileNotFoundException(path);
                    InputStream input=overlays.containsKey(path)?new ByteArrayInputStream(overlays.get(path)):original.getResourceStream(ResourcePackType.CLIENT_RESOURCES,resource);
                    return cfg.filterJson(path,input);
                }
            }
            if((count==4||count==5)&&args[0]==ResourcePackType.CLIENT_RESOURCES&&Collection.class.isAssignableFrom(method.getReturnType())){
                Set<ResourceLocation> result=new LinkedHashSet<>();
                @SuppressWarnings("unchecked") Collection<ResourceLocation> originalEntries=(Collection<ResourceLocation>)invoke(original,method,args);
                for(ResourceLocation resource:originalEntries)if(cfg.allows(path(resource)))result.add(resource);
                String root=count==5?"assets/"+args[1]+"/":"assets/",prefix=count==5?(String)args[2]:(String)args[1];
                for(String path:overlays.keySet()){
                    if(!path.startsWith(root)||!cfg.allows(path))continue;
                    String relative=path.substring(root.length());
                    String namespace=count==5?(String)args[1]:relative.substring(0,relative.indexOf('/'));
                    if(count==4)relative=relative.substring(relative.indexOf('/')+1);
                    if(!prefix.isEmpty()&&!relative.equals(prefix)&&!relative.startsWith(prefix+"/"))continue;
                    ResourceLocation resource=new ResourceLocation(namespace,relative);
                    @SuppressWarnings("unchecked") Predicate<Object> predicate=(Predicate<Object>)args[count-1];
                    Object key=relative.substring(relative.lastIndexOf('/')+1);
                    int depth=count==5?(Integer)args[3]:(Integer)args[2];
                    String suffix=prefix.isEmpty()?relative:relative.substring(Math.min(relative.length(),prefix.length()+1));
                    if(suffix.chars().filter(c->c=='/').count()>depth)continue;
                    if(predicate.test(key))result.add(resource);
                }
                return result;
            }
            if(count==1&&args[0]==ResourcePackType.CLIENT_RESOURCES&&Set.class.isAssignableFrom(method.getReturnType())){
                Set<String> namespaces=new HashSet<>(original.getResourceNamespaces(ResourcePackType.CLIENT_RESOURCES));
                for(String path:overlays.keySet())if(path.startsWith("assets/"))namespaces.add(path.split("/",3)[1]);return namespaces;
            }
            return invoke(original,method,args);
        });
    }
    private static Object invoke(Object original,Method method,Object[] args)throws Throwable{
        try{return method.invoke(original,args);}catch(InvocationTargetException e){throw e.getCause();}
    }
    private static String path(ResourceLocation resource){return "assets/"+resource.getNamespace()+"/"+resource.getPath();}
}
