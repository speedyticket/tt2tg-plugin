package dev.tt2tg;

import java.nio.file.*;
import java.util.*;
import org.json.*;
import static dev.tt2tg.BatchCheck.*;

final class PolishCheck {
    static void run()throws Exception{
        reviews();media();selection();
    }
    static void reviews()throws Exception{
        Fake f=new Fake();f.exists=true;f.restart();
        for(int i=1;i<=37;i++){
            String id="secret"+i,remote="remote"+i;
            f.h.data.put("review:"+id,Bot.args("id",id,"hash","original"+i,"candidate",remote,
                "file","file"+i,"unique","upload"+i,"sentHash",Media.hash(raw(id))));
            f.rows.put(sticker(remote));f.files.put(remote,raw(id));
        }
        f.save();f.restart();f.timeouts=100;f.run.recover();
        assert f.h.reviews().size()==37&&f.downloads==4;
        String cursor=f.h.data.getString("reviewCursor");
        f.restart();f.run.recover();
        assert !cursor.equals(f.h.data.getString("reviewCursor"));
        f.timeouts=0;
        for(int i=0;i<5;i++){
            f.restart();
            for(int j=0;j<4;j++)f.files.remove(f.h.reviews().get(j).getString("candidate"));
            f.run.recover();
            if(i==0)assert f.h.reviews().size()==4;
        }
        assert f.downloads==45&&f.writes==0;
        String report=Verification.summary(Bot.args(NAME,f.h.data));
        assert report.contains("Файл недоступен · 4")&&!report.contains(NAME)&&!report.contains("secret")&&!report.contains("remote");
        f.init(false,1);f.run.run();
        assert f.writes==1&&f.run.added==1&&f.downloads==45&&f.h.reviews().size()==4;
        System.out.println("OK: 37 reviews, rotating timeout cursor, 33 verified, 4 unavailable, no repeats, isolated append");

        f=new Fake();f.exists=true;f.restart();
        for(String kind:new String[]{"static","video"}){
            String uid="new"+kind;
            f.rows.put(sticker(uid));f.files.put("up"+kind,raw("x"));
            f.h.data.put("review:"+kind,Bot.args("id",kind,"hash","raw"+kind,"candidate",uid,
                "unique","up"+kind,"file","old"+kind,"format",kind,"pixels","full"));
            f.h.data.put("proof:"+uid,Bot.args("sha","other","pixels","full"));
        }
        f.run.recover();
        assert f.h.known("static")&&!f.h.known("video")&&f.h.review("video")!=null;
    }
    static void media()throws Exception{
        Path root=Files.createTempDirectory("review");
        LocalFiles cache=new LocalFiles(root.toFile(),4096);
        try{
            byte[] data=raw("test");
            String hash=Media.hash(data),key=Media.hash(raw("key"));
            JSONObject op=Bot.args("sentHash",hash);
            ReviewSource.remember(op,"account",key,data,cache);
            assert Arrays.equals(data,ReviewSource.saved(op,"account",new LocalFiles(root.toFile(),4096)));
            assert ReviewSource.saved(op,"other",cache)==null&&ReviewSource.key(op,"other").isEmpty();
            assert ReviewSource.key(op,"account").equals(key);
            cache.write(ReviewSource.path("account",hash),raw("wrong"));
            assert ReviewSource.saved(op,"account",cache)==null;
            assert ReviewSource.matches(data,hash)&&!ReviewSource.matches(raw("other"),hash);
            assert ReviewSource.key(Bot.args("cacheKey",key),"account").isEmpty();
            System.out.println("OK: review cache, account isolation, stale content, legacy keys");
        }finally{cache.clear();Files.delete(root);}
    }
    static void selection(){
        for(int count:new int[]{50,200,1000}){
            Numbers model=new Numbers();
            List<String> ids=new ArrayList<>();
            for(int i=0;i<count;i++)ids.add("s"+i);
            List<String> chosen=new ArrayList<>();
            chosen.add("s6");model.sync(chosen,id->id);
            int changed=0;
            for(String key:ids.subList(0,24))if(model.get(key)!=null)changed++;
            assert changed==1;
            model.sync(ids,id->id);
            ids.remove(6);model.sync(ids,id->id);
            assert model.get("s6")==null&&model.get("s7")==7;
            Collections.reverse(ids);model.sync(ids,id->id);
            for(int i=0;i<ids.size();i++)assert model.get(ids.get(i))==i+1;
            model.sync(Collections.<String>emptyList(),id->id);
            assert model.ranks.isEmpty();
            System.out.println("Selection model: "+count+" items, "+changed+" badge changed in 24 visible, renumber OK");
        }
    }
}
