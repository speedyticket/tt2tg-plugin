package dev.tt2tg;

import java.util.*;
import org.json.*;

final class PackCheck {
    static final String KEY="sample_by_testbot";
    static final String BOT="TestBot";
    static final class Client extends Bot {
        final Queue<BotCheck.Exchange> responses=new ArrayDeque<>();
        final List<String> calls=new ArrayList<>();
        Client(Log log){super("123456:"+Bot.randomCode(),log);}
        @Override BotCheck.Exchange open(String method){
            calls.add(method);return responses.remove();
        }
        BotCheck.Exchange answer(Object result)throws Exception{
            BotCheck.Exchange reply=new BotCheck.Exchange(args("ok",true,"result",result).toString());
            responses.add(reply);return reply;
        }
        void reject(int status,String text)throws Exception{
            BotCheck.Exchange reply=new BotCheck.Exchange(args("ok",false,"description",text,"error_code",status).toString());
            reply.status=status;
            responses.add(reply);
        }
        void pack(String key)throws Exception{
            answer(args("name",key,"title","private-title","sticker_type","regular","stickers",
                new JSONArray().put(args("file_id","ref","file_unique_id","one"))));
        }
    }
    static void run()throws Exception{
        assert Packs.address("  sample ",BOT).equalsIgnoreCase(KEY);
        assert Packs.address("https://t.me/addstickers/"+KEY,BOT).equals(KEY);
        assert Packs.address(KEY,BOT).equals(KEY);
        String longKey="a".repeat(64-("_by_"+BOT).length())+"_by_"+BOT;
        for(String input:new String[]{"",KEY,longKey,"wrong!","sample_12345678_by_testbot"}){
            String fresh=Packs.alternative(input,BOT);
            assert Bot.validName(fresh,BOT)&&!fresh.equalsIgnoreCase(input);
        }
        JSONObject sets=Bot.args(KEY,Bot.args("pending","one"),"other",Bot.args("id","two"));
        JSONObject local=Packs.without(sets,KEY);
        assert sets.has(KEY)&&!local.has(KEY)&&local.getJSONObject("other").getString("id").equals("two");
        Bot.Log log=new Bot.Log();
        Client client=new Client(log);
        client.pack(KEY);
        assert Packs.lookup(client,KEY)!=null&&client.calls.equals(Arrays.asList("getStickerSet"));
        for(String text:new String[]{"STICKERSET_INVALID","Bad Request: sticker set not found"}){
            client.reject(400,text);
            assert Packs.lookup(client,KEY)==null;
        }
        for(int code:new int[]{400,401,403,404,500,-3}){
            client.reject(code,"private_detail");
            try{Packs.lookup(client,KEY);throw new AssertionError();}
            catch(Bot.Problem e){assert e.issue!=Bot.Issue.MISSING;}
        }
        client.pack("different_by_testbot");
        try{new Packs.Deletion(client,KEY,BOT);throw new AssertionError();}
        catch(Bot.Problem expected){}
        client.reject(400,"STICKERSET_INVALID");
        try{new Packs.Deletion(client,KEY,BOT);throw new AssertionError();}
        catch(Bot.Problem e){assert e.issue==Bot.Issue.MISSING;}
        client.pack(KEY);
        Packs.Deletion deletion=new Packs.Deletion(client,KEY,BOT);
        assert deletion.count==1&&deletion.key.equals(KEY)&&deletion.title.equals("private-title");
        try{deletion.confirm(client,"other");throw new AssertionError();}
        catch(Bot.Problem expected){}
        try{deletion.confirm(new Client(log),KEY);throw new AssertionError();}
        catch(Bot.Problem expected){}
        assert !client.calls.contains("deleteStickerSet");
        BotCheck.Exchange body=client.answer(true);
        deletion.confirm(client,KEY);
        assert body.body.toString("UTF-8").equals(Bot.args("name",KEY).toString());
        try{deletion.confirm(client,KEY);throw new AssertionError();}
        catch(Bot.Problem expected){}
        assert Collections.frequency(client.calls,"deleteStickerSet")==1;
        for(int status:new int[]{-3,403,200}){
            client.pack(KEY);
            deletion=new Packs.Deletion(client,KEY,BOT);
            if(status==200)client.answer(false);else client.reject(status,"private_detail");
            try{deletion.confirm(client,KEY);throw new AssertionError();}
            catch(Bot.Problem expected){}
            try{deletion.confirm(client,KEY);throw new AssertionError();}
            catch(Bot.Problem expected){}
        }
        assert Collections.frequency(client.calls,"deleteStickerSet")==4;
        // A name can still be refused after a negative getStickerSet lookup.
        client.reject(400,"STICKERSET_INVALID");
        assert Packs.lookup(client,KEY)==null;
        client.answer(Bot.args("file_id","private_file","file_unique_id","private_unique"));
        client.reject(400,"Bad Request: SHORT_NAME_OCCUPIED private_detail");
        History h=new History(Bot.args("title","private-title"));
        List<Boolean> discarded=new ArrayList<>();
        PackExport run=new PackExport(client,h,42,KEY,"private-title",6,false,discarded::add,ms->{});
        assert run.prepare();
        try{run.send(1,"item","hash",ExportCheck.IMAGE,"🙂",()->false);throw new AssertionError();}
        catch(Bot.Problem e){run.fail(1,e);assert e.issue==Bot.Issue.OCCUPIED;}
        assert run.creationFailure.issue==Bot.Issue.OCCUPIED&&!run.done(1)&&!h.data.has("pending");
        assert discarded.equals(Arrays.asList(false,true))&&run.summary().contains("Набор не создан");
        assert Collections.frequency(client.calls,"createNewStickerSet")==1&&client.responses.isEmpty();
        assert !log.summary().contains("private")&&!run.diagnostics().contains("private")&&!log.summary().contains(KEY);
        assert Bot.badRequest("createNewStickerSet","STICKERSET_NAME_INVALID").issue==Bot.Issue.ADDRESS;
        assert Bot.badRequest("createNewStickerSet","SHORT NAME IS ALREADY TAKEN").issue==Bot.Issue.OCCUPIED;
        assert Bot.badRequest("addStickerToSet","OCCUPIED").issue==Bot.Issue.OTHER;
        System.out.println("OK: pack address conflicts, local removal, deletion confirmation, timeout and rejected creation");
    }
}
