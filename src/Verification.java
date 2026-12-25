package dev.tt2tg;

import java.util.*;
import org.json.*;

// No Telegram mutations here. An acknowledged request or a position is never proof.
final class Verification {
    final History h;
    final Bot bot;
    final Transfer.Hooks hooks;
    final Map<String,Integer> attempts=new HashMap<>();
    final StringBuilder trace;
    final Set<String> fresh=new HashSet<>();
    boolean freshOnly;
    int failures,requests;
    long started;
    static final String[] WHY={"Ещё не проверено","Нет кандидата","Кандидат уже связан",
        "Файл недоступен","Отложено","Разное содержимое","Конфликт данных","Нет исходного файла"};
    static String summary(JSONObject sets){
        int[] counts=new int[WHY.length];
        int total=0,legacy=0,video=0;
        for(Iterator<String> it=sets.keys();it.hasNext();){
            JSONObject data=sets.optJSONObject(it.next());if(data==null)continue;
            List<JSONObject> ops=new History(data).reviews();
            if(data.optJSONObject("pending")!=null)ops.add(data.optJSONObject("pending"));
            for(JSONObject op:ops){
                int code=op.optInt("why",0);
                counts[code>=0&&code<counts.length?code:0]++;total++;
                if(!op.has("state")||op.has("candidate"))legacy++;
                if("video".equals(op.optString("format")))video++;
            }
        }
        StringBuilder out=new StringBuilder("\nСверка · все наборы ").append(total)
            .append(" · старый формат ").append(legacy).append(" · видео ").append(video);
        for(int i=0;i<counts.length;i++)if(counts[i]>0)out.append("\n").append(WHY[i]).append(" · ").append(counts[i]);
        return out.toString();
    }

    Verification(History h,Bot bot,Transfer.Hooks hooks,StringBuilder trace){
        this.h=h;this.bot=bot;this.hooks=hooks;this.trace=trace;
    }

    // Migrate old single-operation journals without discarding the before snapshot.
    void migrate()throws Exception{
        JSONObject old=h.data.optJSONObject("pending");
        if(old!=null){
            String key="review:"+History.identifier(old,"id");
            if(h.data.has(key))throw new Bot.Problem(0,"Конфликт записей истории");
            h.data.put(key,old);h.data.remove("pending");
        }
    }

    void direct()throws Exception{
        migrate();
        for(JSONObject op:h.reviews()){
            try{
                History.identifier(op,"hash");History.identifier(op,"id");
                if(h.contains(History.identifier(op,"unique"),op.optString("file")))match(op,op.getString("unique"),"file_unique_id");
                else if(op.optInt("why")==6)op.remove("why");
            }catch(Bot.Problem conflict){op.put("why",6);}
        }
    }
    void match(JSONObject op,String remote,String proof)throws Exception{
        h.confirm(op,remote);
        op.put("state","confirmed").put("remote",remote);
        trace.append("Совпадение · ").append(proof).append('\n');
    }

    // Keep successful comparisons across process death. A transient failure is never cached as a mismatch.
    boolean budget(){
        return failures<4&&!hooks.stop()&&bot.blockedUntil<=System.currentTimeMillis()&&
            (freshOnly||requests<hooks.reviewLimit()&&Report.ms(started)<hooks.reviewMillis());
    }
    boolean unavailable(String uid,String file){
        JSONObject miss=h.data.optJSONObject("miss:"+uid);
        return attempts.containsKey(uid)||miss!=null&&miss.optLong("until")>System.currentTimeMillis()
            &&miss.optString("ref").equals(file);
    }
    void proof(String file,String uid)throws Exception{
        if(file==null||file.isEmpty()||uid.isEmpty()||h.data.has("proof:"+uid)||unavailable(uid,file))return;
        for(int n=0;n<2&&budget();n++){
            if(n>0)hooks.pause(450);
            if(!budget())return;
            attempts.put(uid,n+1);requests++;
            try{
                byte[] bytes=bot.reviewBytes(file,uid,freshOnly?Long.MAX_VALUE:hooks.reviewMillis()-Report.ms(started));
                h.data.put("proof:"+uid,Bot.args("sha",Media.hash(bytes),"pixels",Media.pixelHash(bytes)));
                h.data.remove("miss:"+uid);failures=0;
                return;
            }catch(Bot.Problem e){
                trace.append(Transfer.reason(e)).append('\n');
                if(e.code>=400&&e.code<500&&e.code!=408){
                    if(e.code==400||e.code==404)h.data.put("miss:"+uid,Bot.args("ref",file,"until",System.currentTimeMillis()+900000));
                    return;
                }
                failures++;
            }
        }
    }
    Set<String> possible(JSONObject op)throws Exception{
        if(!op.has("candidate"))return h.candidates(op);
        String only=op.getString("candidate");
        return h.present(only)?Collections.singleton(only):Collections.emptySet();
    }

    boolean matches(JSONObject op,List<String> order,Set<String> exact)throws Exception{
        String uid=op.getString("unique");
        JSONObject source=h.data.optJSONObject("proof:"+uid);
        boolean ready=false,missing=false,deferred=false;
        for(String remote:order){
            if(exact.contains(remote))continue;
            JSONObject other=h.data.optJSONObject("proof:"+remote);
            if(other==null){
                if(unavailable(remote,h.reference(remote)))missing=true;else deferred=true;
                continue;
            }
            ready=true;
            for(int pass=0;pass<(source==null?1:2);pass++){
                String hash=pass==0?op.optString("sentHash"):source.optString("sha");
                String pixels=(pass==0?op:source).optString("pixels");
                boolean same=!hash.isEmpty()&&hash.equals(other.optString("sha"));
                boolean still="static".equals(op.optString("format","static"));
                if(same||still&&!pixels.isEmpty()&&pixels.equals(other.optString("pixels"))){
                    match(op,remote,same?(pass==0?"SHA-256":"обе копии Telegram"):"все пиксели WebP");
                    exact.add(remote);return true;
                }
            }
        }
        boolean needSource=ready&&source==null;
        boolean absent=needSource&&(op.optString("file").isEmpty()||unavailable(uid,op.optString("file")));
        op.put("why",absent?7:missing?3:deferred||needSource?4:ready?5:2);
        return false;
    }
    // One preferred candidate per row before deeper comparisons. Resume after the last actual request.
    void recover()throws Exception{
        started=System.nanoTime();
        direct();
        List<JSONObject> todo=h.reviews();
        todo.sort(Comparator.comparing(op->op.optString("id")));
        Set<String> exact=new HashSet<>();
        for(Iterator<String> it=h.data.keys();it.hasNext();){
            String k=it.next();
            if(k.startsWith("verifiedId:"))exact.add(h.data.optString(k));
        }
        Map<JSONObject,List<String>> rows=new LinkedHashMap<>();
        int depth=0;
        for(JSONObject op:todo){
            if(op.optInt("why")==6||freshOnly&&!fresh.contains(op.optString("id")))continue;
            List<String> order=new ArrayList<>(possible(op));
            if(order.isEmpty()){op.put("why",1);continue;}
            order.removeAll(exact);
            if(order.isEmpty()){op.put("why",2);continue;}
            String hint=op.optString("hint");
            if(order.remove(hint))order.add(0,hint);
            if(matches(op,order,exact))continue;
            rows.put(op,order);depth=Math.max(depth,order.size());
        }
        Map<String,String> work=new LinkedHashMap<>();
        for(int depthIndex=0;depthIndex<depth;depthIndex++){
            for(Map.Entry<JSONObject,List<String>> entry:rows.entrySet()){
                if(depthIndex>=entry.getValue().size())continue;
                String remote=entry.getValue().get(depthIndex);
                if(!work.containsKey(remote))work.put(remote,h.reference(remote));
                JSONObject op=entry.getKey();
                if(h.data.has("proof:"+remote))work.putIfAbsent(op.getString("unique"),op.optString("file"));
            }
        }
        List<String> files=new ArrayList<>(work.keySet());
        if(!freshOnly)Collections.rotate(files,-1-files.indexOf(h.data.optString("reviewCursor")));
        for(String uid:files){
            if(!budget())break;
            int before=requests;
            proof(work.get(uid),uid);
            if(!freshOnly&&requests!=before)h.data.put("reviewCursor",uid);
            if(requests!=before&&requests%8==0)hooks.save();
        }
        for(Map.Entry<JSONObject,List<String>> entry:rows.entrySet()){
            JSONObject op=entry.getKey();
            if(matches(op,entry.getValue(),exact))continue;
            if(op.optInt("why")==4&&budget()){
                for(String remote:entry.getValue())if(!exact.contains(remote)&&h.data.has("proof:"+remote)){
                    proof(op.optString("file"),op.getString("unique"));
                    matches(op,entry.getValue(),exact);break;
                }
            }
        }
        if(!h.needsReview()){
            h.data.remove("reviewCursor");
            for(Iterator<String> it=h.data.keys();it.hasNext();){
                String key=it.next();
                if(key.startsWith("proof:")||key.startsWith("miss:"))it.remove();
            }
        }
        hooks.save();
    }
}
