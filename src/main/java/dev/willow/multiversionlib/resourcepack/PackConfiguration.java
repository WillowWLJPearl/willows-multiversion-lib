package dev.willow.multiversionlib.resourcepack;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/** Loader-independent, opt-in resource-pack section filtering. */
public final class PackConfiguration {
    public static final String SECTION = "wml_configurable";
    public static final class Category {
        public final String id, label;
        public final Category parent;
        public final int depth;
        public final boolean defaultEnabled;
        private final List<Pattern> resources;
        private final Map<String,List<Pattern>> json;
        private Category(JsonObject node, Category parent) {
            this.id=node.get("id").getAsString();
            if(!id.matches("[a-zA-Z0-9_.-]{1,100}"))throw new IllegalArgumentException("Invalid category id "+id);
            label=node.has("label")?node.get("label").getAsString():id;
            this.parent=parent;depth=parent==null?0:parent.depth+1;
            if(depth>12)throw new IllegalArgumentException("Too many nesting levels");
            defaultEnabled=!node.has("default")||node.get("default").getAsBoolean();
            resources=patterns(node.get("resources"));
            json=new LinkedHashMap<>();
            if(node.has("json_entries"))for(Map.Entry<String,JsonElement> row:node.getAsJsonObject("json_entries").entrySet())
                json.put(row.getKey(),patterns(row.getValue()));
        }
    }
    private final List<Category> categories=new ArrayList<>();
    private final Map<String,Boolean> defaults=new LinkedHashMap<>();
    private volatile Map<String,Boolean> values;
    private final Path saveFile;
    private PackConfiguration(JsonObject schema,Path saveFile)throws IOException{
        if(!schema.has("version")||schema.get("version").getAsInt()!=1)throw new IOException("Unsupported configurable pack metadata version");
        this.saveFile=saveFile;
        for(JsonElement node:schema.getAsJsonArray("categories"))add(node.getAsJsonObject(),null);
        if(categories.isEmpty())throw new IOException("No configurable categories");
        Map<String,Boolean> loaded=new LinkedHashMap<>(defaults);
        if(Files.isRegularFile(saveFile)){
            try(Reader in=Files.newBufferedReader(saveFile,StandardCharsets.UTF_8)){
                JsonObject saved=new JsonParser().parse(in).getAsJsonObject();
                for(String id:defaults.keySet())if(saved.has(id)&&saved.get(id).isJsonPrimitive())
                    loaded.put(id,saved.get(id).getAsBoolean());
            }catch(RuntimeException ignored){/* Invalid preferences revert to the pack defaults. */}
        }
        values=Collections.unmodifiableMap(loaded);
    }
    public static PackConfiguration load(InputStream metadata,Path saveFile)throws IOException{
        try{
            JsonObject root=new JsonParser().parse(new InputStreamReader(metadata,StandardCharsets.UTF_8)).getAsJsonObject();
            if(!root.has(SECTION))return null;
            return new PackConfiguration(root.getAsJsonObject(SECTION),saveFile);
        }catch(RuntimeException ex){throw new IOException("Invalid "+SECTION+" metadata",ex);}
    }
    private void add(JsonObject node,Category parent){
        Category category=new Category(node,parent);
        if(defaults.containsKey(category.id))throw new IllegalArgumentException("Duplicate category "+category.id);
        categories.add(category);defaults.put(category.id,category.defaultEnabled);
        if(node.has("children"))for(JsonElement child:node.getAsJsonArray("children"))add(child.getAsJsonObject(),category);
    }
    private static List<Pattern> patterns(JsonElement list){
        List<Pattern> result=new ArrayList<>();
        if(list==null)return result;
        for(JsonElement element:list.getAsJsonArray()){
            String value=element.getAsString();
            StringBuilder regex=new StringBuilder("^");
            for(int i=0;i<value.length();i++){
                char ch=value.charAt(i);
                if(ch=='*')regex.append(".*");
                else if(ch=='?')regex.append(".");
                else regex.append(Pattern.quote(String.valueOf(ch)));
            }
            result.add(Pattern.compile(regex.append('$').toString()));
        }
        return result;
    }
    public List<Category> categories(){return Collections.unmodifiableList(categories);}
    public Map<String,Boolean> snapshot(){return new LinkedHashMap<>(values);}
    public Map<String,Boolean> defaults(){return new LinkedHashMap<>(defaults);}
    public boolean effective(Category category,Map<String,Boolean> state){
        for(Category node=category;node!=null;node=node.parent)
            if(!Boolean.TRUE.equals(state.get(node.id)))return false;
        return true;
    }
    /** Turning a parent on enables all descendants; turning it off remembers child choices. */
    public void toggle(Category node,Map<String,Boolean> state){
        boolean enable=!Boolean.TRUE.equals(state.get(node.id));
        state.put(node.id,enable);
        if(enable)for(Category child:categories)
            for(Category p=child.parent;p!=null;p=p.parent)if(p==node){state.put(child.id,true);break;}
    }
    public synchronized void save(Map<String,Boolean> state)throws IOException{
        Map<String,Boolean> next=new LinkedHashMap<>(defaults);
        for(String id:defaults.keySet())if(state.containsKey(id))next.put(id,Boolean.TRUE.equals(state.get(id)));
        JsonObject json=new JsonObject();for(Map.Entry<String,Boolean> row:next.entrySet())json.addProperty(row.getKey(),row.getValue());
        Files.createDirectories(saveFile.toAbsolutePath().getParent());
        Path temp=Files.createTempFile(saveFile.toAbsolutePath().getParent(),"pack-config-",".tmp");
        try{
            Files.write(temp,new GsonBuilder().setPrettyPrinting().create().toJson(json).getBytes(StandardCharsets.UTF_8));
            try{Files.move(temp,saveFile,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(temp,saveFile,StandardCopyOption.REPLACE_EXISTING);}
            values=Collections.unmodifiableMap(next);
        }finally{Files.deleteIfExists(temp);}
    }
    private static boolean matches(List<Pattern> patterns,String value){
        for(Pattern pattern:patterns)if(pattern.matcher(value).matches())return true;return false;
    }
    private Category match(String path,String key){
        Category best=null;
        for(Category node:categories){
            List<Pattern> rules=key==null?node.resources:node.json.get(path);
            if(rules!=null&&matches(rules,key==null?path:key)&&(best==null||node.depth>best.depth))best=node;
        }
        return best;
    }
    public boolean allows(String path){
        if(!path.startsWith("assets/"))return true;
        Category node=match(path,null);
        return node==null||effective(node,values);
    }
    public boolean filtersJson(String path){
        for(Category node:categories)if(node.json.containsKey(path))return true;return false;
    }
    /** Removes only disabled top-level JSON keys. Unmatched keys remain untouched. */
    public InputStream filterJson(String path,InputStream input)throws IOException{
        if(!filtersJson(path))return input;
        try(InputStream in=input){
            JsonObject json=new JsonParser().parse(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();
            JsonObject output=new JsonObject();Map<String,Boolean> state=values;
            for(Map.Entry<String,JsonElement> row:json.entrySet()){
                Category node=match(path,row.getKey());
                if(node==null||effective(node,state))output.add(row.getKey(),row.getValue());
            }
            return new ByteArrayInputStream(output.toString().getBytes(StandardCharsets.UTF_8));
        }catch(RuntimeException ex){throw new IOException("Cannot filter "+path,ex);}
    }
}
