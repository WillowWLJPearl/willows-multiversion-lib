package dev.willow.multiversionlib.resourcepack;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Mods can extend an existing pack without copying or changing its identity. */
public final class NativePackConfiguration {
    private static final Map<String,Extension> EXTENSIONS=new ConcurrentHashMap<>();
    private static final Map<String,PackConfiguration> CONFIGS=new ConcurrentHashMap<>();
    private NativePackConfiguration(){}
    public static final class Extension {
        public final byte[] metadata;
        public final Map<String,byte[]> assets;
        private Extension(byte[] metadata,Map<String,byte[]> assets){
            this.metadata=metadata.clone();
            this.assets=Collections.unmodifiableMap(new LinkedHashMap<>(assets));
        }
    }
    public static void register(String packId,byte[] metadata,Map<String,byte[]> assets){
        EXTENSIONS.put(packId,new Extension(metadata,assets));
        CONFIGS.remove(packId);
    }
    public static Extension extension(String packId){return EXTENSIONS.get(packId);}
    public static PackConfiguration existing(String id){return CONFIGS.get(id);}
    public static synchronized PackConfiguration resolve(String id,InputStream metadata,Path game)throws IOException{
        PackConfiguration cached=CONFIGS.get(id);if(cached!=null)return cached;
        Extension ext=extension(id);
        if(ext==null&&metadata==null)return null;
        Path file=game.resolve("config/wml-resourcepacks").resolve(UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8))+".json");
        try(InputStream in=ext==null?metadata:new ByteArrayInputStream(ext.metadata)){
            PackConfiguration cfg=PackConfiguration.load(in,file);
            if(cfg!=null)CONFIGS.put(id,cfg);
            return cfg;
        }
    }
    public static boolean enabled(String id,String category){
        PackConfiguration cfg=existing(id);
        if(cfg==null)return true;
        Map<String,Boolean> state=cfg.snapshot();
        for(PackConfiguration.Category c:cfg.categories())if(c.id.equals(category))return cfg.effective(c,state);
        return false;
    }
}
