package dev.willow.multiversionlib.resourcepack;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public final class PackConfigurationTest {
    private static InputStream json(String text){return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));}
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static final class PublicGuiEvent {
        public final Object gui;
        public PublicGuiEvent(Object gui){this.gui=gui;}
    }
    public static final class GetterGuiEvent {
        private final Object gui;
        public GetterGuiEvent(Object gui){this.gui=gui;}
        public Object getGui(){return gui;}
    }
    public static void main(String[] args)throws Exception{
        Object screen=new Object();
        check(LegacyGuiEventAccess.screen(new PublicGuiEvent(screen),PublicGuiEvent.class)==screen,"Forge 1.7/1.8 public gui field");
        check(LegacyGuiEventAccess.screen(new GetterGuiEvent(screen),GetterGuiEvent.class)==screen,"Forge 1.10 private gui field with getter");
        Path root=Files.createTempDirectory("wml-configurable-pack");
        Path file=root.resolve("config.json");
        String metadata="{\"wml_configurable\":{\"version\":1,\"categories\":["+
            "{\"id\":\"items\",\"resources\":[\"assets/minecraft/textures/items/*\"],\"children\":["+
            "{\"id\":\"eggs\",\"resources\":[\"assets/minecraft/textures/items/egg*\"]},"+
            "{\"id\":\"clock\",\"resources\":[\"assets/minecraft/textures/items/clock*\"]}]},"+
            "{\"id\":\"sounds\",\"json_entries\":{\"assets/minecraft/sounds.json\":[\"*\"]},\"children\":["+
            "{\"id\":\"baby\",\"json_entries\":{\"assets/minecraft/sounds.json\":[\"baby_*\"]}}]}]}}";
        try{
            PackConfiguration config=PackConfiguration.load(json(metadata),file);
            check(PackConfiguration.load(json("{\"pack\":{}}"),file)==null,"ordinary pack is not configurable");
            Map<String,Boolean> draft=config.snapshot();
            draft.put("eggs",false);draft.put("clock",false);draft.put("baby",false);config.save(draft);
            check(config.allows("assets/minecraft/textures/items/apple.png"),"parent resources remain on with all children off");
            check(!config.allows("assets/minecraft/textures/items/egg.png"),"child filtered");
            check(!config.allows("assets/minecraft/textures/items/clock.png.mcmeta"),"animation metadata filtered together");
            try(InputStream result=config.filterJson("assets/minecraft/sounds.json",json("{\"adult_moo\":{},\"baby_moo\":{}}"))){
                JsonObject sounds=new JsonParser().parse(new InputStreamReader(result,StandardCharsets.UTF_8)).getAsJsonObject();
                check(sounds.has("adult_moo")&&!sounds.has("baby_moo"),"only baby sound entries removed");
            }
            config.toggle(config.categories().get(0),draft);config.save(draft);
            check(!config.allows("assets/minecraft/textures/items/apple.png"),"parent off hides own resources");
            config.toggle(config.categories().get(0),draft);config.save(draft);
            check(config.allows("assets/minecraft/textures/items/egg.png"),"reenabling parent enables children");
            PackConfiguration reloaded=PackConfiguration.load(json(metadata),file);
            check(reloaded.snapshot().equals(config.snapshot()),"settings persist");
            check(reloaded.allows("assets/minecraft/textures/blocks/stone.png"),"unmatched files remain available");
            Path folder=root.resolve("resourcepacks/smoke-folder");
            Files.createDirectories(folder);
            Files.copy(json(metadata),folder.resolve("pack.mcmeta"));
            PackConfiguration direct=NativePackConfiguration.discover("file/smoke-folder",root);
            check(direct!=null,"folder pack discovered without game hooks");
            check(direct==NativePackConfiguration.discover("smoke-folder",root),"file ID aliases share state");
            Path zip=root.resolve("resourcepacks/smoke.zip");
            try(java.util.zip.ZipOutputStream archive=new java.util.zip.ZipOutputStream(Files.newOutputStream(zip))){
                archive.putNextEntry(new java.util.zip.ZipEntry("pack.mcmeta"));
                archive.write(metadata.getBytes(StandardCharsets.UTF_8));archive.closeEntry();
            }
            check(NativePackConfiguration.discover("file/smoke.zip",root)!=null,"ZIP metadata discovered without game hooks");
            NativePackConfiguration.register("builtin/programmer_art",metadata.getBytes(StandardCharsets.UTF_8),Collections.emptyMap());
            PackConfiguration nativePack=NativePackConfiguration.discover("programmer_art",root);
            check(nativePack!=null,"native metadata discovered without game hooks");
            check(nativePack==NativePackConfiguration.discover("minecraft:programmer_art",root),"native aliases share settings");
            NativePackConfiguration.register("programmer_art",metadata.getBytes(StandardCharsets.UTF_8),Collections.singletonMap("assets/wml/extra",new byte[]{1}));
            check(nativePack==NativePackConfiguration.discover("builtin/programmer_art",root),"asset refresh keeps current config");
            String expanded=metadata.replace("{\"id\":\"items\"","{\"id\":\"extra\",\"resources\":[\"assets/wml/*\"]},{\"id\":\"items\"");
            NativePackConfiguration.register("programmer_art",expanded.getBytes(StandardCharsets.UTF_8),Collections.emptyMap());
            PackConfiguration updated=NativePackConfiguration.discover("programmer_art",root);
            check(updated!=nativePack&&updated.snapshot().containsKey("extra"),"schema update replaces cache");
            Map<String,Boolean> openDraft=nativePack.snapshot();openDraft.put("items",false);
            NativePackConfiguration.saveLatest("builtin/programmer_art",nativePack,openDraft);
            check(!updated.snapshot().get("items")&&updated.snapshot().get("extra"),"open GUI saves into current schema");
            check(NativePackConfiguration.isSelected("builtin/programmer_art",Collections.singleton("minecraft:programmer_art")),"native reload uses canonical ID");
            System.out.println("PASS: parent/child gating, JSON keys, animation metadata, persistence, folder/ZIP/native discovery and ordinary packs");
        }finally{
            try(java.util.stream.Stream<Path> paths=Files.walk(root)){
                for(Path path:(Iterable<Path>)paths.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(path);
            }
        }
    }
}
