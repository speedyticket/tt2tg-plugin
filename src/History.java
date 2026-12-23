package dev.tt2tg;

import java.util.*;
import org.json.*;

final class History {
    static final int LIMIT=120;
    final JSONObject data;
    private final Map<String,String> files=new HashMap<>();
    private final Set<String> live=new HashSet<>();
    int count;
    History(JSONObject data){this.data=data;}

    static String identifier(JSONObject file,String key)throws Bot.Problem{
        Object value=file.opt(key);
        if(!(value instanceof String)||((String)value).trim().isEmpty())
            throw new Bot.Problem(0,"Telegram не вернул "+key);
        return (String)value;
    }
    void sync(String name,JSONObject pack)throws Exception{
        if(!name.equalsIgnoreCase(pack.getString("name")))
            throw new Bot.Problem(0,"Telegram вернул другой набор");
        if(!"regular".equals(pack.getString("sticker_type"))) throw new Bot.Problem(400,"Нужен обычный стикерпак");
        JSONArray stickers=pack.getJSONArray("stickers");
        Map<String,String> snapshot=new HashMap<>();
        for(int i=0;i<stickers.length();i++){
            JSONObject row=stickers.getJSONObject(i);
            String unique=identifier(row,"file_unique_id");
            String prior=snapshot.put(identifier(row,"file_id"),unique);
            if(prior!=null&&!prior.equals(unique))throw new Bot.Problem(0,"Противоречивые идентификаторы Telegram");
        }
        data.put("title",pack.getString("title")).put("count",stickers.length()).put("synced",System.currentTimeMillis());
        count=stickers.length();
        files.clear();files.putAll(snapshot);
        live.clear();live.addAll(files.values());
    }
    // Old id/sha pairs may have been guessed from an unrelated change in the set.
    boolean legacy(String id){return data.has("id"+id)&&!known(id);}
    boolean known(String id){return data.has("verifiedId:"+id);}
    boolean removed(String id){return known(id)&&!live.contains(data.optString("verifiedId:"+id));}
    String duplicate(String hash){
        String unique=data.optString("verifiedSha:"+hash);
        return live.contains(unique)?unique:null;
    }
    boolean contains(String unique,String file)throws Bot.Problem{
        // A file_id can rotate. A conflicting pair must never override file_unique_id.
        if(files.containsKey(file)&&!unique.equals(files.get(file)))
            throw new Bot.Problem(0,"Идентификаторы файла не совпали");
        return live.contains(unique);
    }
    void record(String id,String hash,String remote)throws Exception{
        if(!live.contains(remote))throw new Bot.Problem(0,"Файл отсутствует в наборе");
        data.put("verifiedId:"+id,remote).put("verifiedSha:"+hash,remote);
    }
    boolean reconcile()throws Exception{
        JSONObject p=data.optJSONObject("pending");
        if(p==null)return true;
        String unique=identifier(p,"unique");
        if(!contains(unique,p.optString("file")))return false;
        record(p.getString("id"),p.getString("hash"),unique);
        data.remove("pending");
        return true;
    }
}
