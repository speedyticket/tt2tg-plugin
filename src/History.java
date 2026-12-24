package dev.tt2tg;

import java.util.*;
import org.json.*;

final class History {
    static final int LIMIT=120;
    final JSONObject data;
    private final Map<String,String> files=new LinkedHashMap<>();
    private final Set<String> live=new LinkedHashSet<>();
    int count;
    String verification="";
    History(JSONObject data){
        this.data=data;
        JSONArray cached=data.optJSONArray("members");
        if(cached!=null)for(int i=0;i<cached.length();i++)live.add(cached.optString(i));
        count=live.size();
    }

    static String identifier(JSONObject file,String key)throws Bot.Problem{
        Object value=file.opt(key);
        if(!(value instanceof String)||((String)value).trim().isEmpty())
            throw new Bot.Problem(0,"Telegram не вернул "+key);
        return (String)value;
    }
    void missing()throws Exception{
        count=0;live.clear();files.clear();
        data.put("missing",true).put("count",0);
        data.remove("cover");data.remove("synced");data.remove("members");
    }
    void sync(String name,JSONObject pack)throws Exception{
        if(!name.equalsIgnoreCase(pack.getString("name")))
            throw new Bot.Problem(0,"Telegram вернул другой набор");
        if(!"regular".equals(pack.getString("sticker_type"))) throw new Bot.Problem(400,"Нужен обычный стикерпак");
        JSONArray stickers=pack.getJSONArray("stickers");
        Map<String,String> snapshot=new LinkedHashMap<>();
        for(int i=0;i<stickers.length();i++){
            JSONObject row=stickers.getJSONObject(i);
            if(row.has("set_name")&&!name.equalsIgnoreCase(row.optString("set_name")))
                throw new Bot.Problem(0,"Стикер принадлежит другому набору");
            String unique=identifier(row,"file_unique_id");
            String prior=snapshot.put(identifier(row,"file_id"),unique);
            if(prior!=null&&!prior.equals(unique))throw new Bot.Problem(0,"Противоречивые идентификаторы Telegram");
        }
        data.remove("missing");data.remove("editing");
        data.put("title",pack.getString("title")).put("count",stickers.length()).put("synced",System.currentTimeMillis());
        JSONObject cover=pack.optJSONObject("thumbnail");
        if(stickers.length()>0){
            JSONObject first=stickers.getJSONObject(0);
            if(cover==null){
                JSONObject thumb=first.optJSONObject("thumbnail");
                if(thumb!=null)cover=thumb;
                else if(!first.optBoolean("is_video")&&!first.optBoolean("is_animated"))cover=first;
            }
        }
        data.remove("cover");
        if(cover!=null)data.put("cover",Bot.args("file_id",cover.optString("file_id"),"file_unique_id",cover.optString("file_unique_id")));
        count=stickers.length();
        files.clear();files.putAll(snapshot);
        live.clear();live.addAll(files.values());
        data.put("members",snapshot());
    }
    // Old id/sha pairs may have been guessed from an unrelated change in the set.
    boolean legacy(String id){return data.has("id"+id)&&!known(id);}
    boolean automatic(String id){return !known(id)&&!legacy(id)&&!data.has("skip:"+id)&&review(id)==null;}
    boolean needsReview(){return data.has("pending")||!reviews().isEmpty();}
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
    static final class Check {
        final Set<String> compared=new HashSet<>();
        int failures;
        boolean blocked;
        String reason="";
    }
    JSONArray snapshot(){
        JSONArray result=new JSONArray();
        for(String key:live)result.put(key);
        return result;
    }
    boolean present(String unique){return live.contains(unique);}
    List<String> order(){return new ArrayList<>(live);}
    Set<String> candidates(JSONObject p)throws Exception{
        int prior=p.optInt("before",-1);
        JSONArray previous=p.optJSONArray("previous");
        Set<String> result=new LinkedHashSet<>();
        if(prior<0||(previous==null&&prior!=0))return result;
        result.addAll(live);
        if(previous!=null)for(int i=0;i<previous.length();i++)result.remove(previous.getString(i));
        return result;
    }
    String candidate(JSONObject op)throws Exception{
        if(op==null)return null;
        if(op.has("candidate"))return live.contains(op.optString("candidate"))?op.getString("candidate"):null;
        Set<String> added=candidates(op);
        if(op.has("hint")&&added.contains(op.optString("hint")))return op.getString("hint");
        if(count!=op.optInt("before",-1)+1||live.size()!=count||added.size()!=1)return null;
        return added.iterator().next();
    }
    String reference(String unique){
        for(Map.Entry<String,String> file:files.entrySet())if(file.getValue().equals(unique))return file.getKey();
        return null;
    }
    boolean reconcile()throws Exception{return reconcile(null);}
    boolean reconcile(Bot bot)throws Exception{return reconcile(bot,new Check());}
    boolean reconcile(Bot bot,Check check)throws Exception{
        verification="";
        JSONObject p=data.optJSONObject("pending");
        if(p==null)return true;
        String unique=identifier(p,"unique"),file=p.optString("file");
        if(contains(unique,file)){
            finish(p,unique,"Совпал file_unique_id");
            return true;
        }
        verification=check.reason.isEmpty()?"Ожидаемый идентификатор не найден":check.reason;
        if(bot==null||check.blocked||check.failures>=2)return false;
        Set<String> added=candidates(p);
        if(added.isEmpty())return false;
        if(added.size()>3){
            verification="Нужна ручная сверка · новых файлов "+added.size();
            return false;
        }
        String digest=p.optString("sentHash");
        byte[] source=null;
        for(String candidate:added){
            if(check.compared.contains(candidate))continue;
            try{
                byte[] remote=bot.stickerBytes(reference(candidate),candidate);
                if(digest.equals(Media.hash(remote))){
                    finish(p,candidate,"Совпали файлы по SHA-256 при разных идентификаторах");
                    return true;
                }
                // Compare both Telegram copies, including uploads made before 0.3.3.
                if(!file.isEmpty()){
                    if(source==null)source=bot.stickerBytes(file,unique);
                    if(Arrays.equals(source,remote)){
                        finish(p,candidate,"Совпали обе копии файла Telegram");return true;
                    }
                    if(Media.samePixels(source,remote)){
                        finish(p,candidate,"Совпали размеры и все пиксели WebP");return true;
                    }
                }
                // A failed download is not a comparison. Only cache completed comparisons.
                check.compared.add(candidate);
                check.reason=verification="Разные идентификаторы и содержимое файлов";
            }catch(Bot.Problem e){
                check.failures++;
                check.blocked=(e.code>=400&&e.code<500&&e.code!=408)||Thread.currentThread().isInterrupted();
                check.reason=verification="Файлы не сверены · "+e.getMessage();
                return false;
            }
        }
        return false;
    }

    // Deferred rows are explicitly unverified. Keep them out of automatic and repeated sends.
    JSONObject review(String id){return data.optJSONObject("review:"+id);}
    List<JSONObject> reviews(){
        List<JSONObject> result=new ArrayList<>();
        for(Iterator<String> it=data.keys();it.hasNext();){
            String key=it.next();
            if(key.startsWith("review:")&&data.optJSONObject(key)!=null)result.add(data.optJSONObject(key));
        }
        return result;
    }
    boolean waitingHash(String hash){
        for(JSONObject op:reviews())if(hash.equals(op.optString("hash")))return true;
        return false;
    }
    boolean defer()throws Exception{
        JSONObject p=data.optJSONObject("pending");
        String remote=candidate(p);
        if(remote==null)return false;
        JSONObject op=new JSONObject(p.toString());
        op.remove("previous");op.put("candidate",remote);
        data.put("review:"+identifier(p,"id"),op);
        data.remove("pending");
        return true;
    }
    void confirm(JSONObject op,String remote)throws Exception{
        String id=identifier(op,"id");
        record(id,identifier(op,"hash"),remote);
        JSONArray links=op.optJSONArray("links");
        if(links!=null)for(int i=0;i<links.length();i++){
            String key=links.getString(i);
            if(key.startsWith("verifiedId:")||key.startsWith("verifiedSha:"))data.put(key,remote);
        }
        data.remove("review:"+id);
    }
    void resolve(JSONObject op,String remote,boolean matched)throws Exception{
        String id=identifier(op,"id");
        boolean pending=data.optJSONObject("pending")==op;
        if(!pending&&review(id)!=op)throw new Bot.Problem(0,"Обновите список проверок");
        if(matched){
            if(remote==null||!remote.equals(candidate(op)))throw new Bot.Problem(0,"Состав изменился. Откройте сверку снова");
            confirm(op,remote);
        }else data.put("skip:"+id,true);
        data.remove(pending?"pending":"review:"+id);
    }
}
