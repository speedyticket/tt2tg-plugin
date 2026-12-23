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
    int failures;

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
            if(h.contains(History.identifier(op,"unique"),op.optString("file")))match(op,op.getString("unique"),"file_unique_id");
        }
    }
    void match(JSONObject op,String remote,String proof)throws Exception{
        h.confirm(op,remote);
        op.put("state","confirmed").put("remote",remote);
        trace.append("Совпадение · ").append(proof).append('\n');
    }

    // Keep successful comparisons across process death. A transient failure is never cached as a mismatch.
    JSONObject proof(String file,String uid)throws Exception{
        String key="proof:"+uid;
        JSONObject cached=h.data.optJSONObject(key);
        if(cached!=null)return cached;
        if(file==null||file.isEmpty()||failures>=3||hooks.stop()||bot.blockedUntil>System.currentTimeMillis())return null;
        while(attempts.getOrDefault(uid,0)<2){
            int n=attempts.getOrDefault(uid,0);
            if(n>0)hooks.pause(450);
            if(hooks.stop())return null;
            attempts.put(uid,n+1);
            try{
                byte[] bytes=bot.stickerBytes(file,uid);
                JSONObject out=Bot.args("sha",Media.hash(bytes),"pixels",Media.pixelHash(bytes));
                h.data.put(key,out);
                return out;
            }catch(Bot.Problem e){
                trace.append(Transfer.reason(e)).append('\n');
                failures++;
                if(e.code>=400&&e.code<500&&e.code!=408||failures>=3)break;
            }
        }
        return null;
    }
    Set<String> possible(JSONObject op)throws Exception{
        if(!op.has("candidate"))return h.candidates(op);
        String only=op.getString("candidate");
        return h.present(only)?Collections.singleton(only):Collections.emptySet();
    }

    void recover()throws Exception{
        direct();
        List<JSONObject> todo=h.reviews();
        Set<String> exact=new HashSet<>();
        for(Iterator<String> it=h.data.keys();it.hasNext();){
            String k=it.next();
            if(k.startsWith("verifiedId:"))exact.add(h.data.optString(k));
        }
        for(JSONObject op:todo){
            if(hooks.stop())break;
            Set<String> options=possible(op);
            if(options.isEmpty())continue;
            String preferred=op.optString("hint");
            List<String> order=new ArrayList<>(options);
            order.removeAll(exact);
            if(order.isEmpty())continue;
            if(order.remove(preferred))order.add(0,preferred);
            String digest=op.optString("sentHash");
            String pixels=op.optString("pixels");
            // Compare cached fingerprints first. Download each changed document at most once.
            for(int pass=0;pass<2&&h.review(op.getString("id"))!=null;pass++){
                if(pass==1){
                    JSONObject source=proof(op.optString("file"),op.getString("unique"));
                    if(source==null)break;
                    digest=source.getString("sha");pixels=source.getString("pixels");
                }
                for(String remote:order){
                    if(hooks.stop())return;
                    JSONObject other=proof(h.reference(remote),remote);
                    if(other==null)continue;
                    boolean same=digest.equals(other.getString("sha"));
                    boolean still="static".equals(op.optString("format","static"));
                    if(same||(still&&!pixels.isEmpty()&&pixels.equals(other.getString("pixels")))){
                        match(op,remote,same?(pass==0?"SHA-256":"обе копии Telegram"):"все пиксели WebP");
                        exact.add(remote);break;
                    }
                }
            }
            hooks.save();
        }
        // Keep evidence only while there are unresolved comparisons.
        if(!h.needsReview()){
            for(Iterator<String> it=h.data.keys();it.hasNext();)if(it.next().startsWith("proof:"))it.remove();
        }
        hooks.save();
    }
}
