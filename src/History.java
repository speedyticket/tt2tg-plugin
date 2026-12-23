package dev.tt2tg;

import java.util.*;
import org.json.*;

final class History {
    final JSONObject data;
    final Set<String> live=new LinkedHashSet<>();
    History(JSONObject data){this.data=data;}
    void sync(JSONObject pack)throws Exception{
        if(!"regular".equals(pack.getString("sticker_type"))) throw new Bot.Problem(400,"Нужен обычный стикерпак");
        JSONArray stickers=pack.getJSONArray("stickers");
        live.clear();
        for(int i=0;i<stickers.length();i++) live.add(stickers.getJSONObject(i).getString("file_unique_id"));
        data.put("title",pack.getString("title"));
    }
    boolean known(String id){return data.has("id"+id);}
    boolean removed(String id){return known(id) && !live.contains(data.optString("id"+id));}
    boolean duplicate(String hash){return live.contains(data.optString("sha"+hash));}
    void record(String id,String hash,String remote)throws Exception{
        data.put("id"+id,remote).put("sha"+hash,remote);
        data.remove("pending");
    }
    boolean reconcile()throws Exception {
        JSONObject p=data.optJSONObject("pending");
        if(p==null) return true;
        String unique=p.getString("unique");
        if(!live.contains(unique)) return false;
        record(p.getString("id"),p.getString("hash"),unique);
        return true;
    }
}
