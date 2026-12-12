package dev.willow.multiversionlib.resourcepack;

import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Predicate;
import java.util.logging.Logger;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.Pack;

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
        Pack pack=Minecraft.getInstance().getResourcePackRepository().getPack(id);
        if(pack==null)return null;
        try(PackResources ignored=pack.open()){
            cfg=NativePackConfiguration.existing(id);
            if(cfg==null)NONCONFIGURABLE.add(id);return cfg;
        }catch(Exception e){LOG.warning("[WML] Pack inspection failed for "+id+": "+e);return null;}
    }
    public static String entryId(Object row){
        // Pre-1.19.4 pack entries have no public getPackId method.
        // Locate the underlying Pack by its runtime type, not a mapped field name.
        try{
            for(Class<?> type=row.getClass();type!=null;type=type.getSuperclass())
                for(Field field:type.getDeclaredFields()){
                    if(!net.minecraft.client.gui.screens.packs.PackSelectionModel.Entry.class.isAssignableFrom(field.getType()))continue;
                    field.setAccessible(true);Object entry=field.get(row);if(entry==null)continue;
                    for(Class<?> parent=entry.getClass();parent!=null;parent=parent.getSuperclass())
                        for(Field f:parent.getDeclaredFields())if(f.getType()==Pack.class){
                            f.setAccessible(true);Pack pack=(Pack)f.get(entry);
                            if(pack!=null)return pack.getId();
                        }
                }
        }catch(ReflectiveOperationException|RuntimeException e){LOG.warning("[WML] Could not identify pack row: "+e);}
        return null;
    }
    public static PackResources wrap(String id,PackResources original){
        if(original==null)return null;
        Minecraft mc=Minecraft.getInstance();if(mc==null)return original;
        NativePackConfiguration.Extension extension=NativePackConfiguration.extension(id);
        PackConfiguration cfg;
        try{
            InputStream metadata=null;
            if(extension==null)try{metadata=original.getRootResource("pack.mcmeta");}catch(IOException ignored){}
            try(InputStream in=metadata){cfg=NativePackConfiguration.resolve(id,in,mc.gameDirectory.toPath());}
        }catch(Exception e){LOG.warning("[WML] Invalid configurable metadata for "+id+": "+e);return original;}
        if(cfg==null)return original;
        PackClientSmoke116.packWrapped(id);
        Map<String,byte[]> overlays=extension==null?Collections.emptyMap():extension.assets;
        return (PackResources)Proxy.newProxyInstance(PackResources.class.getClassLoader(),new Class<?>[]{PackResources.class},(self,method,args)->{
            int count=args==null?0:args.length;
            if(count==2&&args[0]==PackType.CLIENT_RESOURCES&&args[1] instanceof ResourceLocation){
                ResourceLocation resource=(ResourceLocation)args[1];String path=path(resource);
                if(method.getReturnType()==boolean.class)return cfg.allows(path)&&(overlays.containsKey(path)||original.hasResource(PackType.CLIENT_RESOURCES,resource));
                if(method.getReturnType()==InputStream.class){
                    if(!cfg.allows(path))throw new FileNotFoundException(path);
                    InputStream input=overlays.containsKey(path)?new ByteArrayInputStream(overlays.get(path)):original.getResource(PackType.CLIENT_RESOURCES,resource);
                    return cfg.filterJson(path,input);
                }
            }
            if((count==4||count==5)&&args[0]==PackType.CLIENT_RESOURCES&&Collection.class.isAssignableFrom(method.getReturnType())){
                Set<ResourceLocation> result=new LinkedHashSet<>();
                @SuppressWarnings("unchecked") Collection<ResourceLocation> originalEntries=(Collection<ResourceLocation>)invoke(original,method,args);
                for(ResourceLocation resource:originalEntries)if(cfg.allows(path(resource)))result.add(resource);
                String root="assets/"+args[1]+"/",prefix=(String)args[2];
                for(String path:overlays.keySet()){
                    if(!path.startsWith(root)||!cfg.allows(path))continue;
                    String relative=path.substring(root.length());
                    if(!prefix.isEmpty()&&!relative.equals(prefix)&&!relative.startsWith(prefix+"/"))continue;
                    ResourceLocation resource=new ResourceLocation((String)args[1],relative);
                    @SuppressWarnings("unchecked") Predicate<Object> predicate=(Predicate<Object>)args[count-1];
                    Object key=count==5?relative.substring(relative.lastIndexOf('/')+1):resource;
                    if(count==5&&relative.substring(Math.min(relative.length(),prefix.length())).chars().filter(c->c=='/').count()>(Integer)args[3]+1)continue;
                    if(predicate.test(key))result.add(resource);
                }
                return result;
            }
            if(count==1&&args[0]==PackType.CLIENT_RESOURCES&&Set.class.isAssignableFrom(method.getReturnType())){
                Set<String> namespaces=new HashSet<>(original.getNamespaces(PackType.CLIENT_RESOURCES));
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
