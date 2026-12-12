package dev.willow.multiversionlib.resourcepack;

import dev.willow.multiversionlib.ClientRuntime;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;
import java.util.zip.*;

/** The legacy Fabric adapter uses the same pack metadata and saved preferences. */
public final class FabricLegacyPackHooks {
    private static final Logger LOG=Logger.getLogger("willowsmultiversionlib");
    private static final Map<Path,Entry> CACHE=new HashMap<>();
    private FabricLegacyPackHooks(){}
    private static final class Entry {
        final long stamp,size; final PackConfiguration config;
        Entry(long stamp,long size,PackConfiguration config){this.stamp=stamp;this.size=size;this.config=config;}
    }
    public static synchronized PackConfiguration config(String name){
        if(name==null)return null;
        Path game=ClientRuntime.gameDirectory();if(game==null)return null;
        Path root=game.resolve("resourcepacks").toAbsolutePath().normalize();
        Path pack=root.resolve(name).normalize();
        if(!root.equals(pack.getParent()))return null;
        boolean folder=Files.isDirectory(pack);
        Path metadata=folder?pack.resolve("pack.mcmeta"):pack;
        if(!Files.isRegularFile(metadata))return null;
        try{
            long stamp=Files.getLastModifiedTime(metadata).toMillis(),size=Files.size(metadata);
            Entry cached=CACHE.get(pack);if(cached!=null&&cached.stamp==stamp&&cached.size==size)return cached.config;
            Path settings=game.resolve("config/wml-resourcepacks").resolve(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8))+".json");
            PackConfiguration cfg=null;
            if(folder){
                try(InputStream in=Files.newInputStream(metadata)){cfg=PackConfiguration.load(in,settings);}
            }else try(ZipFile zip=new ZipFile(pack.toFile())){
                ZipEntry meta=zip.getEntry("pack.mcmeta");
                if(meta!=null)try(InputStream in=zip.getInputStream(meta)){cfg=PackConfiguration.load(in,settings);}
            }
            CACHE.put(pack,new Entry(stamp,size,cfg));
            return cfg;
        }catch(IOException|RuntimeException e){
            LOG.warning("[WML] Cannot configure "+name+": "+e);
            return null;
        }
    }
}
