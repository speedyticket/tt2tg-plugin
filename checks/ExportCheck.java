package dev.tt2tg;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.*;
import org.json.*;

final class ExportCheck {
    static final String SET="private_by_examplebot";
    static final byte[] VIDEO={26,69,-33,-93},IMAGE="RIFF1234WEBP".getBytes();
    static final class Server extends Bot {
        JSONArray rows=new JSONArray();
        List<String> writes=new ArrayList<>(),formats=new ArrayList<>();
        String uploaded="new",visibleLater,replyName=SET;
        int delay,reads,uploads;
        boolean unrelated,noChange,loseResponse,failRead,forbid;
        int comparisons;
        boolean reidentify;
        int timeouts;
        boolean normalize;
        final Map<String,byte[]> digests=new HashMap<>();
        Server(){super("");}
        @Override byte[] stickerBytes(String file,String unique)throws Exception{
            comparisons++;
            if(timeouts-->0)throw new Problem(0,"getFile · Истекло время ожидания");
            assert file.equals("rotated-"+unique)||file.equals("file-"+unique);
            if(!digests.containsKey(unique))throw new Problem(400,"getFile · файл недоступен");
            return digests.get(unique);
        }
        void append(String id){rows.put(args("file_unique_id",id,"file_id","rotated-"+id));}
        @Override Object request(String method,JSONObject fields,byte[] media)throws Problem{
            if(method.equals("getStickerSet")){
                assert SET.equals(fields.getString("name"));reads++;
                if(failRead&&!writes.isEmpty()){failRead=false;throw new Problem(503,"ошибка");}
                if(visibleLater!=null&&delay--<=0){append(visibleLater);visibleLater=null;}
                return args("name",replyName,"title","private-title","sticker_type","regular","stickers",rows);
            }
            assert fields.getLong("user_id")==42;
            if(method.equals("uploadStickerFile")){
                uploads++;formats.add(fields.getString("sticker_format"));
                digests.put(uploaded,normalize?new byte[]{9,8,7}:media);
                return args("file_id","file-"+uploaded,"file_unique_id",uploaded);
            }
            assert SET.equals(fields.getString("name"));
            boolean create=method.equals("createNewStickerSet");
            assert create||method.equals("addStickerToSet");
            JSONObject sticker=create?fields.getJSONArray("stickers").getJSONObject(0):fields.getJSONObject("sticker");
            assert sticker.getString("format").equals(formats.get(uploads-1));
            assert sticker.getString("sticker").equals("file-"+uploaded);
            writes.add(method+" "+uploaded);
            if(forbid)throw new Problem(400,"отказ");
            if(reidentify){
                visibleLater="published-"+uploaded;
                digests.put(visibleLater,digests.get(uploaded));
            }else if(unrelated){append("stranger");digests.put("stranger",VIDEO);}
            else if(!noChange)visibleLater=uploaded;
            if(loseResponse)throw new Problem(0,"таймаут");
            return true;
        }
    }
    static final class Session {
        final Server bot=new Server();
        final List<Integer> waits=new ArrayList<>();
        String saved="{}";
        PackExport start(int size,boolean create)throws Exception{
            History h=new History(new JSONObject(saved));
            PackExport run=new PackExport(bot,h,42,SET,create?"new title":null,size,false,
                discard->saved=discard?"{}":h.data.toString(),waits::add);
            assert run.prepare();
            return run;
        }
        void send(PackExport run,int index,String id,byte[] data)throws Exception{
            bot.uploaded=id;
            run.send(index,"source-"+id,"hash-"+id,data,"🙂",()->false);
        }
    }
    static SharedPreferences prefs(Map<String,Integer> disk){
        ClassLoader loader=ExportCheck.class.getClassLoader();
        SharedPreferences.Editor editor=(SharedPreferences.Editor)Proxy.newProxyInstance(loader,
            new Class[]{SharedPreferences.Editor.class},(p,m,a)->{
                if(m.getName().equals("putInt")){disk.put((String)a[0],(Integer)a[1]);return p;}
                if(m.getName().equals("apply"))return null;
                throw new AssertionError(m);
            });
        return (SharedPreferences)Proxy.newProxyInstance(loader,new Class[]{SharedPreferences.class},(p,m,a)->{
            if(m.getName().equals("edit"))return editor;
            if(m.getName().equals("getInt"))return disk.getOrDefault(a[0],(Integer)a[1]);
            throw new AssertionError(m);
        });
    }
    static void run()throws Exception{
        Session s=new Session();s.bot.append("initial");
        PackExport run=s.start(3,false);
        s.send(run,1,"first",IMAGE);
        assert run.done(1)&&run.history.count==2&&run.summary().contains("Добавлено 1");
        s.send(run,2,"second",VIDEO);s.send(run,3,"third",IMAGE);
        assert s.bot.writes.equals(Arrays.asList("addStickerToSet first","addStickerToSet second","addStickerToSet third"));
        assert s.bot.formats.equals(Arrays.asList("static","video","static"));
        assert run.summary().contains("было 1, теперь 4")&&run.summary().contains("Добавлено 3");
        String log=run.diagnostics();
        for(String raw:new String[]{SET,"private-title","first","file-","source-","hash-","rotated-"})
            assert !log.contains(raw);
        assert log.contains("отправлено файлов 3")&&log.contains("addStickerToSet · успешно 3");
        run=s.start(3,false);
        assert run.known(1,"source-first")&&run.sameSource(2,"alias","hash-second");
        s.send(run,3,"third",IMAGE);
        assert s.bot.writes.size()==3&&s.bot.uploads==4&&run.diagnostics().contains("дубликаты 3");
        s.bot.rows.remove(1);
        run=s.start(1,false);
        assert run.history.removed("source-first")&&!run.known(1,"source-first");
        assert !run.sameSource(1,"alias","hash-first");

        for(boolean unrelated:new boolean[]{false,true}){
            s=new Session();s.bot.noChange=true;s.bot.unrelated=unrelated;
            run=s.start(1,false);
            if(unrelated){
                s.send(run,1,"missing",IMAGE);
                assert !run.done(1)&&run.heldCount()==1&&run.history.review("source-missing")!=null;
                assert !run.history.known("source-missing")&&!run.summary().contains("Добавлено");
                s.send(run,1,"missing",IMAGE);
                assert s.bot.uploads==1&&s.bot.writes.size()==1;
                continue;
            }
            try{s.send(run,1,"missing",IMAGE);throw new AssertionError();}
            catch(Bot.Problem expected){}
            assert !run.done(1)&&!run.history.known("source-missing")&&!run.summary().contains("Добавлено");
            assert run.diagnostics().contains("addStickerToSet · успешно 1")&&run.diagnostics().contains("не подтверждено 1");
            assert s.waits.equals(Arrays.asList(400,900,1800))&&s.bot.writes.size()==1;
            assert new JSONObject(s.saved).has("pending");
            try{s.send(run,1,"missing",IMAGE);throw new AssertionError();}
            catch(Bot.Problem expected){}
            assert s.bot.uploads==1;
            s.bot.append("missing");
            run=s.start(1,false);
            assert run.known(1,"source-missing")&&!new JSONObject(s.saved).has("pending")&&s.bot.writes.size()==1;
        }
        s=new Session();s.bot.delay=2;
        run=s.start(1,false);s.send(run,1,"late",IMAGE);
        assert s.waits.equals(Arrays.asList(400,900))&&run.done(1)&&s.bot.writes.size()==1;
        s=new Session();s.bot.loseResponse=true;s.bot.failRead=true;
        run=s.start(1,false);s.send(run,1,"lost",IMAGE);
        assert run.done(1)&&s.bot.writes.size()==1&&run.diagnostics().contains("addStickerToSet · успешно 0");
        s=new Session();s.bot.append("wrong");
        s.saved=Bot.args("idsource-real","wrong","shahash-real","wrong").toString();
        run=s.start(1,false);
        assert run.history.legacy("source-real")&&!run.known(1,"source-real")&&!run.sameSource(1,"source-real","hash-real");
        s.send(run,1,"real",IMAGE);
        assert run.done(1)&&"real".equals(run.history.duplicate("hash-real"));
        s.bot.replyName="another";
        try{s.start(1,false);throw new AssertionError();}
        catch(Bot.Problem expected){}
        assert s.bot.writes.size()==1;
        s=new Session();run=s.start(2,true);
        s.send(run,1,"a",IMAGE);s.send(run,2,"b",VIDEO);
        assert s.bot.writes.equals(Arrays.asList("createNewStickerSet a","addStickerToSet b"));
        s=new Session();s.bot.forbid=true;run=s.start(1,false);
        try{s.send(run,1,"rejected",IMAGE);throw new AssertionError();}
        catch(Bot.Problem expected){}
        assert !new JSONObject(s.saved).has("pending")&&!run.done(1);
        // A previous success is still counted when the next operation stalls.
        s=new Session();run=s.start(2,false);
        s.send(run,1,"first",IMAGE);s.bot.noChange=true;
        try{s.send(run,2,"second",VIDEO);throw new AssertionError();}
        catch(Bot.Problem expected){}
        assert run.done(1)&&!run.done(2)&&run.summary().contains("Добавлено 1");
        assert run.summary().contains("Не подтверждено 1");
        Session stalled=s;
        History restart=new History(new JSONObject(s.saved));
        run=new PackExport(s.bot,restart,42,SET,null,1,false,
            discard->stalled.saved=restart.data.toString(),ms->{});
        assert !run.prepare()&&s.bot.writes.size()==2;
        assert restart.known("source-first")&&!restart.known("source-second");
        // Process death after the write but before the first successful control read.
        Session interrupted=new Session();
        interrupted.bot.delay=1;
        History h=new History(new JSONObject());
        run=new PackExport(interrupted.bot,h,42,SET,null,1,false,
            discard->interrupted.saved=h.data.toString(),ms->{throw new InterruptedException();});
        assert run.prepare();
        try{interrupted.send(run,1,"resume",IMAGE);throw new AssertionError();}
        catch(InterruptedException expected){}
        assert new JSONObject(interrupted.saved).has("pending");
        run=interrupted.start(1,false);
        assert run.known(1,"source-resume")&&interrupted.bot.writes.size()==1;
        // An old guessed link can be repaired without modifying the Telegram set.
        s=new Session();s.bot.append("a");
        History legacy=new History(Bot.args("idsource-a","foreign","idsource-b","a"));
        run=new PackExport(s.bot,legacy,42,SET,null,2,true,discard->{},ms->{});
        assert run.prepare();
        s.send(run,1,"a",IMAGE);s.send(run,2,"b",IMAGE);
        assert s.bot.writes.isEmpty()&&legacy.known("source-a")&&legacy.legacy("source-b");
        assert run.done(1)&&!run.done(2)&&legacy.count==1;
        s=new Session();run=s.start(2,false);
        s.send(run,1,"first",IMAGE);s.bot.rows.remove(0);s.send(run,2,"second",IMAGE);
        assert !run.done(1)&&run.done(2)&&run.diagnostics().contains("не подтверждено 1");
        s=new Session();run=s.start(1,false);
        s.bot.rows.put(Bot.args("file_id","file-b","file_unique_id","other"));
        try{s.send(run,1,"b",IMAGE);throw new AssertionError();}
        catch(Bot.Problem expected){}
        assert s.bot.writes.isEmpty()&&!run.done(1);
        // A 0.3.2 creation was accepted but Telegram returned a different sticker ID.
        s=new Session();s.bot.append("published-old");
        s.saved=Bot.args("pending",Bot.args("id","source-old","hash","hash-old","file","file-old",
            "unique","old","before",0)).toString();
        s.bot.digests.put("old",IMAGE);s.bot.digests.put("published-old",IMAGE);
        s.bot.reidentify=true;
        run=s.start(42,false);
        assert s.bot.comparisons==2&&s.bot.uploads==0&&s.bot.writes.isEmpty();
        assert run.known(1,"source-old")&&!new JSONObject(s.saved).has("pending");
        assert run.history.duplicate("hash-old").equals("published-old");
        for(int i=2;i<=42;i++)s.send(run,i,"next"+i,i%2==0?VIDEO:IMAGE);
        assert s.bot.uploads==41&&s.bot.writes.size()==41&&run.history.count==42;
        assert run.summary().contains("Добавлено 41")&&run.diagnostics().contains("SHA-256");
        assert !run.diagnostics().contains("published-old")&&!run.diagnostics().contains(Media.hash(IMAGE));
        assert s.bot.comparisons==43;
        // New creations persist the exact sent bytes' digest before attempting the write.
        s=new Session();s.bot.reidentify=true;run=s.start(2,true);
        s.send(run,1,"first",IMAGE);s.send(run,2,"second",VIDEO);
        assert run.done(1)&&run.done(2)&&s.bot.comparisons==2;
        assert s.bot.writes.equals(Arrays.asList("createNewStickerSet first","addStickerToSet second"));
        // Unrelated changes with the same count increase must still fail closed.
        s=new Session();s.bot.unrelated=true;run=s.start(1,true);
        try{s.send(run,1,"first",IMAGE);throw new AssertionError();}
        catch(Bot.Problem expected){}
        assert !run.done(1)&&s.bot.comparisons==2&&new JSONObject(s.saved).has("pending");
        assert run.diagnostics().contains("Разные идентификаторы и содержимое файлов");
        s.bot.digests.clear();
        History unresolved=new History(new JSONObject(s.saved));
        unresolved.sync(SET,s.bot.get(SET));
        assert !unresolved.reconcile(s.bot)&&unresolved.data.has("pending");
        assert unresolved.verification.contains("недоступен");
        unresolved.resolve(unresolved.data.getJSONObject("pending"),null,false);
        History reopened=new History(new JSONObject(unresolved.data.toString()));
        assert !reopened.known("source-first")&&!reopened.automatic("source-first")&&reopened.automatic("other");
        assert !reopened.data.has("pending");
        System.out.println("OK: 0.3.2 recovery, one existing + 41 new stickers, different IDs, mismatched files and manual skip");
        recovery();
        Map<String,Integer> disk=new HashMap<>();
        assert ClipPolicy.read(prefs(disk))==0;
        for(int mode:new int[]{1,2,0}){
            ClipPolicy.select(prefs(disk),mode);
            assert ClipPolicy.read(prefs(new HashMap<>(disk)))==mode;
        }
        System.out.println("OK: pack selection, ordered writes, video, duplicates, delays, concurrent edits, recovery, clip settings");
    }
    static void recovery()throws Exception{
        Session s=new Session();s.bot.reidentify=true;s.bot.append("first");
        s.saved=Bot.args("verifiedId:source-first","first").toString();
        PackExport run=s.start(42,false);
        assert run.known(1,"source-first");
        s.send(run,2,"second",VIDEO);
        s.bot.timeouts=1;s.bot.reidentify=false;s.bot.unrelated=true;
        s.send(run,3,"third",IMAGE);
        assert s.bot.comparisons==4&&s.bot.writes.size()==2;
        assert run.history.count==3&&run.done(2)&&!run.done(3)&&run.heldCount()==1;
        assert run.diagnostics().contains("Истекло время ожидания")&&run.diagnostics().contains("Разные идентификаторы");
        assert !run.history.automatic("source-third")&&!run.history.known("source-third");
        s.bot.unrelated=false;s.bot.reidentify=true;
        for(int i=4;i<=42;i++)s.send(run,i,"next"+i,IMAGE);
        assert s.bot.writes.size()==41&&s.bot.uploads==41&&run.history.count==42;
        assert run.summary().contains("Добавлено 40")&&run.summary().contains("Не подтверждено 1");
        run=s.start(1,false);
        assert !run.known(1,"source-third")&&run.skipped(1)&&run.history.waitingHash("hash-third");
        s.send(run,1,"third",IMAGE);
        assert s.bot.uploads==41&&s.bot.writes.size()==41;
        History h=run.history;
        JSONObject op=h.review("source-third");
        assert h.candidate(op).equals("stranger");
        assert !h.known("source-third");
        try{h.resolve(op,"first",true);throw new AssertionError();}
        catch(Bot.Problem expected){}
        assert !h.known("source-third");
        s.bot.rows.remove(2);
        h.sync(SET,s.bot.get(SET));
        try{h.resolve(op,"stranger",true);throw new AssertionError();}
        catch(Bot.Problem expected){}
        assert h.needsReview();
        h.resolve(op,null,false);
        assert !h.needsReview()&&!h.automatic("source-third")&&!h.known("source-third");

        // A failed getFile read must allow another read, never another publication.
        s=new Session();s.bot.reidentify=true;s.bot.timeouts=1;
        run=s.start(1,false);s.send(run,1,"timeout",IMAGE);
        assert run.done(1)&&s.bot.comparisons==2&&s.bot.writes.size()==1;
        assert run.diagnostics().contains("контроль 2")&&run.diagnostics().contains("SHA-256");
        s=new Session();s.bot.normalize=true;s.bot.reidentify=true;
        run=s.start(1,false);s.send(run,1,"normalized",IMAGE);
        assert run.done(1)&&s.bot.comparisons==2&&run.diagnostics().contains("обе копии");

        // A real 0.3.3 pending row can be manually linked only to the same live candidate.
        s=new Session();s.bot.append("a");s.bot.append("b");s.bot.append("c");
        s.saved=Bot.args("pending",Bot.args("id","source-third","hash","third-hash","unique","upload",
            "before",2,"previous",new JSONArray().put("a").put("b"),"file","file-upload","sentHash",Media.hash(IMAGE))).toString();
        h=new History(new JSONObject(s.saved));h.sync(SET,s.bot.get(SET));
        op=h.data.getJSONObject("pending");
        assert h.candidate(op).equals("c")&&h.reference("c").equals("rotated-c");
        h.resolve(op,"c",true);
        assert h.known("source-third")&&!h.removed("source-third")&&!h.needsReview()&&s.bot.writes.isEmpty();
        System.out.println("OK: 0.3.3 pending, getFile retry, 42 selections, normalization, manual comparison and restart");
    }
}
