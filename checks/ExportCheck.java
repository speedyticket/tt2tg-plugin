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
        Server(){super("");}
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
            if(unrelated)append("stranger");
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
        Map<String,Integer> disk=new HashMap<>();
        assert ClipPolicy.read(prefs(disk))==0;
        for(int mode:new int[]{1,2,0}){
            ClipPolicy.select(prefs(disk),mode);
            assert ClipPolicy.read(prefs(new HashMap<>(disk)))==mode;
        }
        System.out.println("OK: pack selection, ordered writes, video, duplicates, delays, concurrent edits, recovery, clip settings");
    }
}
