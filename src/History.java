package dev.tt2tg;

import java.util.*;
import org.json.*;

final class History {
    static final int LIMIT=120;
    final JSONObject data;
    private final Map<String,String> files=new HashMap<>();
    private final Set<String> live=new HashSet<>();
    int count;
    String verification="";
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
    boolean automatic(String id){return !known(id)&&!legacy(id)&&!data.has("skip:"+id);}
    void skipPending(JSONObject op)throws Exception{
        if(op==null||data.optJSONObject("pending")!=op)throw new Bot.Problem(0,"Обновите набор");
        data.put("skip:"+identifier(op,"id"),true);
        data.remove("pending");
    }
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
        data.remove("skip:"+id);
    }
    void begin(String id,String hash,String unique,String file,byte[] media)throws Exception{
        if(data.has("pending"))throw new Bot.Problem(0,"Сначала проверьте прошлое добавление");
        JSONArray previous=new JSONArray();
        for(String key:live)previous.put(key);
        data.put("pending",Bot.args("id",id,"hash",hash,"unique",unique,"file",file,"before",count,
            "sentHash",Media.hash(media),"previous",previous));
    }
    private void finish(JSONObject p,String unique,String proof)throws Exception{
        record(p.getString("id"),p.getString("hash"),unique);
        data.remove("pending");verification=proof;
    }
    boolean reconcile()throws Exception{return reconcile(null);}
    boolean reconcile(Bot bot)throws Exception{return reconcile(bot,new HashSet<>());}
    boolean reconcile(Bot bot,Set<String> checked)throws Exception{
        verification="";
        JSONObject p=data.optJSONObject("pending");
        if(p==null)return true;
        String unique=identifier(p,"unique");
        String file=p.optString("file");
        if(contains(unique,file)){
            finish(p,unique,"Совпал file_unique_id");
            return true;
        }
        int prior=p.optInt("before",-1);
        verification="Ожидаемый идентификатор не найден";
        if(bot==null||prior<0||count<=prior)return false;
        JSONArray previous=p.optJSONArray("previous");
        // Version 0.3.2 saved the uploaded file reference but no digest or snapshot.
        // For creation the previous set was empty. Never guess a mapping by count.
        if(previous==null&&prior!=0)return false;
        Set<String> candidates=new LinkedHashSet<>(live);
        if(previous!=null)for(int i=0;i<previous.length();i++)candidates.remove(previous.getString(i));
        if(candidates.isEmpty()||candidates.size()>3){
            verification="Нужна ручная сверка · новых файлов "+candidates.size();
            return false;
        }
        candidates.removeAll(checked);
        if(candidates.isEmpty())return false;
        checked.addAll(candidates);
        String digest=p.optString("sentHash");
        try{
            if(digest.isEmpty()){
                if(file.isEmpty())return false;
                digest=bot.stickerHash(file,unique);
                p.put("sentHash",digest);
            }
            for(Map.Entry<String,String> entry:files.entrySet()){
                String candidate=entry.getValue();
                if(!candidates.contains(candidate))continue;
                if(digest.equals(bot.stickerHash(entry.getKey(),candidate))){
                    finish(p,candidate,"Совпали файлы по SHA-256 при разных идентификаторах");
                    return true;
                }
            }
            verification="Разные идентификаторы и содержимое файлов";
        }catch(Bot.Problem e){
            verification="Файлы не сверены · "+e.getMessage();
        }
        return false;
    }
}
