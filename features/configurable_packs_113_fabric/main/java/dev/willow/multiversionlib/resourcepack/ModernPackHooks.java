package dev.willow.multiversionlib.resourcepack;

import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.function.Predicate;
import java.util.logging.Logger;
import net.minecraft.client.MinecraftClient;
import net.minecraft.util.Identifier;
import net.minecraft.class_4454;
import net.minecraft.class_4455;
import net.minecraft.class_4465;

public final class ModernPackHooks{
    private static final Logger LOG=Logger.getLogger("willowsmultiversionlib");
    private static final Set<String> NONCONFIGURABLE=new HashSet<>();
    private ModernPackHooks(){}
    private static class_4455 clientType(){for(class_4455 type:class_4455.values())if("assets".equals(type.method_21331()))return type;return class_4455.values()[0];}
    public static PackConfiguration config(String id){
        if(id==null)return null;
        try{
            PackConfiguration direct=NativePackConfiguration.discover(id,dev.willow.multiversionlib.ClientRuntime.gameDirectory());
            if(direct!=null)return direct;
        }catch(IOException|RuntimeException e){LOG.warning("[WML] Pack discovery failed for "+id+": "+e);}
        if(id==null)return null;
        PackConfiguration cfg=NativePackConfiguration.existing(id);if(cfg!=null)return cfg;
        class_4465 pack=MinecraftClient.getInstance().method_18199().method_21348(id);
        if(pack==null)return null;
        try(class_4454 ignored=pack.method_21364()){
            cfg=NativePackConfiguration.existing(id);
            if(cfg==null)NONCONFIGURABLE.add(id);return cfg;
        }catch(Exception e){LOG.warning("[WML] Pack inspection failed for "+id+": "+e);return null;}
    }
    public static String entryId(Object row){
        try {
            for(Class<?> type=row.getClass();type!=null;type=type.getSuperclass())
                for(Field field:type.getDeclaredFields())if(class_4465.class.isAssignableFrom(field.getType())){
                    field.setAccessible(true);
                    class_4465 pack=(class_4465)field.get(row);
                    if(pack!=null)return pack.method_21365();
                }
        }catch(ReflectiveOperationException|RuntimeException e){LOG.warning("[WML] Cannot identify pack row: "+e);}
        return null;
    }
    public static class_4454 wrap(String id,class_4454 original){
        if(original==null)return null;
        MinecraftClient mc=MinecraftClient.getInstance();if(mc==null)return original;
        NativePackConfiguration.Extension extension=NativePackConfiguration.extension(id);
        PackConfiguration cfg;
        try{
            InputStream metadata=null;
            if(extension==null)try{metadata=original.method_21330("pack.mcmeta");}catch(IOException ignored){}
            try(InputStream in=metadata){cfg=NativePackConfiguration.resolve(id,in,dev.willow.multiversionlib.ClientRuntime.gameDirectory());}
        }catch(Exception e){LOG.warning("[WML] Invalid configurable metadata for "+id+": "+e);return original;}
        if(cfg==null)return original;
        Map<String,byte[]> overlays=extension==null?Collections.emptyMap():extension.assets;
        return (class_4454)Proxy.newProxyInstance(class_4454.class.getClassLoader(),new Class<?>[]{class_4454.class},(self,method,args)->{
            int count=args==null?0:args.length;
            if(count==2&&args[0]==clientType()&&args[1] instanceof Identifier){
                Identifier resource=(Identifier)args[1];String path=path(resource);
                if(method.getReturnType()==boolean.class)return cfg.allows(path)&&(overlays.containsKey(path)||original.method_5900(clientType(),resource));
                if(method.getReturnType()==InputStream.class){
                    if(!cfg.allows(path))throw new FileNotFoundException(path);
                    InputStream input=overlays.containsKey(path)?new ByteArrayInputStream(overlays.get(path)):original.method_5897(clientType(),resource);
                    return cfg.filterJson(path,input);
                }
            }
            if((count==4||count==5)&&args[0]==clientType()&&Collection.class.isAssignableFrom(method.getReturnType())){
                Set<Identifier> result=new LinkedHashSet<>();
                @SuppressWarnings("unchecked") Collection<Identifier> originalEntries=(Collection<Identifier>)invoke(original,method,args);
                for(Identifier resource:originalEntries)if(cfg.allows(path(resource)))result.add(resource);
                String root="assets/"+args[1]+"/",prefix=count==5?(String)args[2]:"";
                for(String path:overlays.keySet()){
                    if(!path.startsWith(root)||!cfg.allows(path))continue;
                    String relative=path.substring(root.length());
                    if(!prefix.isEmpty()&&!relative.equals(prefix)&&!relative.startsWith(prefix+"/"))continue;
                    Identifier resource=new Identifier((String)args[1],relative);
                    @SuppressWarnings("unchecked") Predicate<Object> predicate=(Predicate<Object>)args[count-1];
                    Object key=relative.substring(relative.lastIndexOf('/')+1);
                    int depth=count==5?(Integer)args[3]:(Integer)args[2];
                    String suffix=prefix.isEmpty()?relative:relative.substring(Math.min(relative.length(),prefix.length()+1));
                    if(suffix.chars().filter(c->c=='/').count()>depth)continue;
                    if(predicate.test(key))result.add(resource);
                }
                return result;
            }
            if(count==1&&args[0]==clientType()&&Set.class.isAssignableFrom(method.getReturnType())){
                Set<String> namespaces=new HashSet<>(original.method_21327(clientType()));
                for(String path:overlays.keySet())if(path.startsWith("assets/"))namespaces.add(path.split("/",3)[1]);return namespaces;
            }
            return invoke(original,method,args);
        });
    }
    private static Object invoke(Object original,Method method,Object[] args)throws Throwable{
        try{return method.invoke(original,args);}catch(InvocationTargetException e){throw e.getCause();}
    }
    private static String path(Identifier resource){return "assets/"+resource.getNamespace()+"/"+resource.getPath();}
}
