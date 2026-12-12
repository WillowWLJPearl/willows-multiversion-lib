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
    public static void main(String[] args)throws Exception{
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
            System.out.println("PASS: parent/child gating, JSON keys, animation metadata, persistence and ordinary packs");
        }finally{Files.deleteIfExists(file);Files.deleteIfExists(root);}
    }
}
