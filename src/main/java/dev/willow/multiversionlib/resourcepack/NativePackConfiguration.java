package dev.willow.multiversionlib.resourcepack;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.zip.*;
import java.util.logging.Logger;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Mods can extend an existing pack without copying or changing its identity. */
public final class NativePackConfiguration {
    private static final Map<String,Extension> EXTENSIONS=new ConcurrentHashMap<>();
    private static final Map<String,PackConfiguration> CONFIGS=new ConcurrentHashMap<>();
    private static final Logger LOG=Logger.getLogger("willowsmultiversionlib");
    private static final Map<String,String> DISCOVERED=new ConcurrentHashMap<>();
    private NativePackConfiguration(){}
    private static String key(String id){
        if(id==null)return "";
        if(id.equals("builtin/programmer_art")||id.equals("minecraft:programmer_art"))return "programmer_art";
        return id.startsWith("file/")?id.substring(5):id;
    }
    public static final class Extension {
        public final byte[] metadata;
        public final Map<String,byte[]> assets;
        private Extension(byte[] metadata,Map<String,byte[]> assets){
            this.metadata=metadata.clone();
            this.assets=Collections.unmodifiableMap(new LinkedHashMap<>(assets));
        }
    }
    public static synchronized void register(String packId,byte[] metadata,Map<String,byte[]> assets){
        String id=key(packId);
        Extension previous=EXTENSIONS.put(id,new Extension(metadata,assets));
        if(previous==null||!Arrays.equals(previous.metadata,metadata)){
            CONFIGS.remove(id);
            DISCOVERED.remove(id);
        }
    }
    /** Save edits made before a native pack's schema was refreshed. */
    public static synchronized void saveLatest(String id,PackConfiguration opened,Map<String,Boolean> draft)throws IOException{
        PackConfiguration current=existing(id);
        if(current==null||current==opened){opened.save(draft);return;}
        Map<String,Boolean> merged=current.snapshot();
        for(Map.Entry<String,Boolean> entry:draft.entrySet())
            if(merged.containsKey(entry.getKey()))merged.put(entry.getKey(),entry.getValue());
        current.save(merged);
    }
    public static boolean isSelected(String id,Collection<String> selected){
        String normalized=key(id);
        for(String candidate:selected)if(normalized.equals(key(candidate)))return true;
        return false;
    }
    public static Extension extension(String packId){return EXTENSIONS.get(key(packId));}
    public static PackConfiguration existing(String id){return CONFIGS.get(key(id));}
    public static synchronized PackConfiguration resolve(String id,InputStream metadata,Path game)throws IOException{
        id=key(id);
        PackConfiguration cached=CONFIGS.get(id);if(cached!=null)return cached;
        Extension ext=extension(id);
        if(ext==null&&metadata==null)return null;
        Path file=game.resolve("config/wml-resourcepacks").resolve(UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8))+".json");
        try(InputStream in=ext==null?metadata:new ByteArrayInputStream(ext.metadata)){
            PackConfiguration cfg=PackConfiguration.load(in,file);
            if(cfg!=null){CONFIGS.put(id,cfg);LOG.info("[WML] Configurable pack metadata loaded: "+id+" ("+cfg.categories().size()+" categories)");}
            return cfg;
        }
    }
    /** Read actual local metadata or a registered native extension, independently of any GUI or Pack.open mixin. */
    public static synchronized PackConfiguration discover(String rawId,Path game)throws IOException{
        if(rawId==null||game==null)return null;
        String id=key(rawId);
        if(extension(id)!=null)return resolve(id,null,game);
        Path root=game.resolve("resourcepacks").toAbsolutePath().normalize();
        Path pack=root.resolve(id).normalize();
        if(!root.equals(pack.getParent()))return existing(id);
        boolean folder=Files.isDirectory(pack);
        Path metadata=folder?pack.resolve("pack.mcmeta"):pack;
        if(!Files.isRegularFile(metadata))return existing(id);
        String stamp=Files.getLastModifiedTime(metadata).toMillis()+":"+Files.size(metadata);
        if(stamp.equals(DISCOVERED.get(id)))return existing(id);
        // Re-read replaced archives, including ones that gain metadata while the game is open.
        CONFIGS.remove(id);
        PackConfiguration config=null;
        if(folder){
            try(InputStream in=Files.newInputStream(metadata)){config=resolve(id,in,game);}
        }else try(ZipFile zip=new ZipFile(pack.toFile())){
            ZipEntry entry=zip.getEntry("pack.mcmeta");
            if(entry!=null)try(InputStream in=zip.getInputStream(entry)){config=resolve(id,in,game);}
        }
        DISCOVERED.put(id,stamp);
        return config;
    }
    public static boolean enabled(String id,String category){
        PackConfiguration cfg=existing(id);
        if(cfg==null)return true;
        Map<String,Boolean> state=cfg.snapshot();
        for(PackConfiguration.Category c:cfg.categories())if(c.id.equals(category))return cfg.effective(c,state);
        return false;
    }
}
