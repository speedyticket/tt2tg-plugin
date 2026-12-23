package dev.tt2tg;

import java.util.*;
import org.json.*;

final class BatchCheck {
    static final String BOT="ExampleBot",NAME="memes_by_ExampleBot";
    static final Packs.Address LINK=new Packs.Address("memes",BOT);
    static byte[] raw(String id){return ("RIFF0000WEBP"+id).getBytes();}
    static JSONObject sticker(String id){return Bot.args("file_unique_id",id,"file_id","f"+id);}
    static JSONObject pack(String key,JSONArray items){
        return Bot.args("name",key,"title","Example","sticker_type","regular","stickers",items);
    }
    static class Death extends Error{}
    static final class Fake extends Bot implements Transfer.Hooks {
        Fake(){super("");}
        JSONArray rows=new JSONArray();
        List<JSONObject> sent=new ArrayList<>();
        Map<String,byte[]> files=new HashMap<>();
        boolean lost,foreign,rotate,noChange,occupied,rate,die,exists;
        int reads,writes,uploads,creates,downloads,timeouts,delay;
        String bad="",death="",disk="{}";
        Transfer run;
        History h;
        public void save()throws Exception{
            disk=h.data.toString();
            if(!death.isEmpty()&&disk.contains("\"state\":\""+death+"\"")){death="";throw new Death();}
        }
        public void pause(int ms){assert ms>0;}
        public byte[] original(String id){return raw(id);}
        public byte[] convert(String id,byte[] media,int mode){return media;}
        @Override byte[] stickerBytes(String ref,String uid)throws Exception{
            downloads++;
            if(timeouts-->0)throw new Problem(0,"Timeout");
            if(!files.containsKey(uid))throw new Problem(400,"Missing");
            return files.get(uid);
        }
        @Override Object request(String method,JSONObject fields,byte[] media)throws Problem{
            if(method.equals("getStickerSet")){
                reads++;
                if(!exists)throw new Problem(400,"Missing",Issue.MISSING);
                return pack(NAME,delay-->0?new JSONArray():rows);
            }
            if(method.equals("uploadStickerFile")){
                uploads++;
                String id=new String(media).substring(12);
                files.put(id,media);
                return sticker(id);
            }
            boolean create=method.equals("createNewStickerSet");
            assert create||method.equals("addStickerToSet");
            assert fields.getString("name").equals(NAME);
            if(rate){rate=false;blockedUntil=System.currentTimeMillis()+20000;throw new Problem(429,"Limit");}
            if(occupied)throw new Problem(400,"Occupied",Issue.OCCUPIED);
            JSONArray batch=create?fields.getJSONArray("stickers"):new JSONArray().put(fields.getJSONObject("sticker"));
            assert batch.length()<=50&&batch.length()>0&&exists!=create;
            for(int i=0;i<batch.length();i++)if(batch.getJSONObject(i).getString("sticker").equals("f"+bad))
                throw new Problem(400,"Bad file",Issue.MEDIA);
            if(create){creates++;exists=true;}
            writes++;
            for(int i=0;i<batch.length();i++){
                JSONObject input=batch.getJSONObject(i);
                sent.add(input);
                String id=input.getString("sticker").substring(1);
                String uid=rotate?"r"+id:id;
                if(rotate)files.put(uid,files.get(id));
                if(foreign){uid="stranger";files.put(uid,raw("x"));}
                if(!noChange)rows.put(sticker(uid));
            }
            if(die){die=false;throw new Death();}
            if(lost){lost=false;throw new Problem(0,"Timeout");}
            return true;
        }
        void restart()throws Exception{
            h=new History(new JSONObject(disk));run=new Transfer(this,h,42,NAME,this);
        }
        void init(boolean create,int size)throws Exception{
            restart();
            if(create)run.draft(LINK,BOT,LINK.url,"Example");
            else exists=true;
            List<String> ids=new ArrayList<>();
            for(int i=1;i<=size;i++)ids.add("s"+i);
            run.start(ids,"🙂",1,"scope");
        }
        void order(int size,int omit){
            int index=0;
            for(int i=1;i<=size;i++)if(i!=omit)assert sent.get(index++).getString("sticker").equals("fs"+i);
            assert sent.size()==index;
        }
    }

    static void benchmark(int n,boolean create,int expected)throws Exception{
        ExportCheck.Session old=new ExportCheck.Session();
        if(!create)old.bot.append("seed");
        PackExport before=old.start(n,create);
        for(int i=1;i<=n;i++)old.send(before,i,"s"+i,raw("s"+i));
        int baseline=old.bot.reads+old.bot.uploads+old.bot.writes.size();
        Fake f=new Fake();if(!create)f.rows.put(sticker("seed"));
        f.init(create,n);f.run.run();
        assert f.run.added==n&&f.uploads==n&&f.downloads==0;
        assert f.creates==(create?1:0)&&f.writes==(create?1+Math.max(0,n-50):n);
        f.order(n,0);
        int now=f.reads+f.uploads+f.writes;
        System.out.println((create?"create ":"append ")+n+" requests (excluding address lookup): "+baseline+" -> "+now);
        assert now==expected&&baseline>now;
        f.init(false,n);f.run.run();assert f.run.duplicates==n&&f.uploads==n;
    }
    static void recovery()throws Exception{
        for(String stage:new String[]{"prepared","uploaded","sent","accepted","confirmed","wire"}){
            Fake f=new Fake();f.death=stage;f.die=stage.equals("wire");
            try{f.init(true,6);f.run.run();throw new AssertionError(stage);}
            catch(Death expected){}
            f.restart();
            if(stage.equals("sent")){
                // A crash between journal commit and send is indistinguishable from a lost reply.
                try{f.run.run();throw new AssertionError();}catch(Bot.Problem expected){}
                assert f.writes==0&&f.h.data.has("creation");continue;
            }
            if(Transfer.unfinished(f.h.data))f.run.run();else f.run.recover();
            assert f.uploads==6&&f.writes==1&&f.h.known("s6"):stage;
        }
        for(boolean create:new boolean[]{true,false}){
            Fake f=new Fake();f.lost=true;f.rotate=true;f.timeouts=1;
            f.init(create,51);f.run.run();f.order(51,0);
            assert f.run.added==51&&f.creates==(create?1:0)&&f.downloads==52;
            f.restart();f.run.recover();assert !f.h.needsReview()&&f.downloads==52;
        }
        Fake f=new Fake();f.rotate=true;f.timeouts=10;f.init(true,42);f.run.run();
        assert f.h.needsReview()&&f.run.added<42&&f.sent.size()==42;
        f.timeouts=0;f.restart();f.run.recover();
        assert !f.h.needsReview()&&f.h.known("s42")&&f.writes==1;
        f=new Fake();f.init(false,1);f.foreign=true;f.run.run();
        assert f.run.added==0&&f.h.needsReview()&&!f.h.known("s1");
        f.init(false,1);f.run.run();assert f.sent.size()==1&&!f.h.known("s1");
        f=new Fake();f.init(false,1);f.noChange=true;f.run.run();assert f.run.waiting==1&&f.run.added==0;
        f=new Fake();f.init(true,1);f.delay=1;f.run.run();assert f.run.added==1;
        f=new Fake();f.init(false,1);f.rate=true;
        try{f.run.run();throw new AssertionError();}catch(Bot.Problem e){assert e.code==429;}
        assert f.writes==0&&f.h.data.has("retryAt");
        f.restart();f.blockedUntil=0;f.h.data.put("retryAt",0);f.run.run();assert f.uploads==1&&f.writes==1;
        f=new Fake();f.init(true,42);f.bad="s8";f.run.run();f.order(42,8);
        assert f.creates==1&&f.run.added==41&&f.uploads==42;
        f=new Fake();for(int i=0;i<119;i++)f.rows.put(sticker("old"+i));
        f.init(false,6);f.run.run();assert f.rows.length()==120&&f.uploads==1&&f.run.added==1;
        f.rows.remove(119);f.rows.put(sticker("owner"));f.init(false,1);f.run.run();
        assert f.h.removed("s1")&&f.run.added==0&&f.uploads==1;
    }
    static void races()throws Exception{
        Fake f=new Fake();f.init(false,4);f.die=true;
        try{f.run.run();throw new AssertionError();}catch(Death expected){}
        f.restart();
        try{f.run.start(Collections.singletonList("s1"),"🙂",1,"scope");throw new AssertionError();}
        catch(Bot.Problem expected){}
        f.run.run();f.order(4,0);assert f.uploads==4;
        // A simultaneous owner removal can hide a legitimate addition in the count.
        f=new Fake();f.exists=true;f.rows.put(sticker("old"));f.restart();
        f.h.sync(NAME,pack(NAME,f.rows));f.h.begin("a","hashA","oldA","foldA",raw("a"));f.save();
        f.rows.remove(0);f.rows.put(sticker("newA"));f.files.put("newA",raw("a"));
        f.restart();f.run.recover();assert f.h.known("a");
        // Mismatched documents remain unresolved, but never block independent jobs.
        f=new Fake();f.init(false,1);f.foreign=true;f.run.run();int reads=f.downloads;
        f.restart();f.run.recover();assert f.downloads==reads&&f.h.needsReview();
        f.foreign=false;f.init(false,42);f.run.run();
        assert f.run.added==41&&f.h.needsReview()&&f.sent.size()==42;
        assert !f.run.diagnostics().contains(NAME)&&!f.run.diagnostics().contains("stranger");
        f=new Fake();f.init(true,3);f.lost=true;f.foreign=true;f.run.run();
        assert f.run.added==0&&f.h.data.has("creation");
        f.restart();f.run.recover();assert f.writes==1;
        f=new Fake();f.init(true,51);f.lost=true;f.die=true;
        try{f.run.run();throw new AssertionError();}catch(Death expected){}
        f.restart();f.run.recover();assert f.writes==1&&Transfer.unfinished(f.h.data);
        f.run.run();f.order(51,0);assert f.creates==1&&f.uploads==51;
    }
    static void migration()throws Exception{
        Fake f=new Fake();f.exists=true;f.restart();
        f.h.begin("a","hashA","oldA","foldA",raw("a"));
        f.rows.put(sticker("newA"));f.h.sync(NAME,pack(NAME,f.rows));assert f.h.defer();
        f.h.begin("b","hashB","oldB","foldB",raw("b"));f.rows.put(sticker("newB"));
        f.files.put("newA",raw("a"));f.files.put("newB",raw("b"));
        f.save();f.restart();f.run.recover();
        assert f.h.known("a")&&f.h.known("b")&&!f.h.needsReview()&&f.writes==0;
    }
    static void copy()throws Exception{
        Fake f=new Fake();f.restart();
        f.run.draft(LINK,BOT,LINK.url,"Copy");
        JSONArray items=new JSONArray();
        for(int i=1;i<=51;i++)items.put(sticker("s"+i).put("is_video",i==2).put("is_animated",i==3).put("emoji",i==2?"✨":"🙂"));
        JSONObject original=pack("source",items);
        String snapshot=original.toString();
        f.run.copy("source",original,Bot.args("verifiedId:tt","s2","verifiedSha:raw","s2"),"💚");
        f.run.run();f.order(51,0);
        assert f.uploads+f.downloads==0&&f.writes==2&&snapshot.equals(original.toString());
        assert f.sent.get(1).getString("format").equals("video")&&f.sent.get(2).getString("format").equals("animated");
        assert f.sent.get(1).getJSONArray("emoji_list").getString(0).equals("✨");
        assert f.h.known("tt")&&f.h.duplicate("raw").equals("s2");
    }
    static void run()throws Exception{
        assert Packs.suggestions("memes",BOT).equals(Arrays.asList("memes2","memes3","memes4"));
        for(String invalid:new String[]{"","1foo","foo_","a__x","a".repeat(60),NAME,"me mes","📎"}){
            Packs.Address a=new Packs.Address(invalid,BOT);
            try{a.verify(BOT,a.url);throw new AssertionError(invalid);}catch(Bot.Problem expected){}
        }
        Fake f=new Fake();f.init(true,2);f.h.data.put("preview",LINK.url+"2");
        try{f.run.run();throw new AssertionError();}catch(Bot.Problem expected){}
        assert f.writes+f.uploads==0;
        f=new Fake();f.occupied=true;f.init(true,2);
        try{f.run.run();throw new AssertionError();}catch(Bot.Problem e){assert e.issue==Bot.Issue.OCCUPIED;}
        assert f.run.draft()&&f.run.rejected!=null&&f.run.name.equals(NAME);
        benchmark(42,true,44);benchmark(51,true,55);benchmark(42,false,90);
        migration();recovery();races();copy();
        System.out.println("OK: durable batching, limits, retries, migration, conflicts, exact names and file_id copy");
    }
}
