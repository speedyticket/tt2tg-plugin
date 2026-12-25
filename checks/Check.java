package dev.tt2tg;

import java.util.*;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import org.json.*;

public class Check {
    public static class Image {
        public List<String> urlList;
        Image(String which){urlList=Arrays.asList("https://img.tiktokcdn.com/"+which);}
    }
    public static class Base {
        public Long id;
        public Image image=new Image("base");
    }
    public static class Item {
        public Base stickerBase=new Base();
        public Image currentImage(){return new Image("original");}
        public Image currentThumbnail(){return new Image("small");}
    }
    static class Recorder extends Bot {
        String method;JSONObject sent;
        Recorder(){super("");}
        @Override Object request(String method,JSONObject fields,byte[] media){
            this.method=method;sent=fields;return true;
        }
    }
    static List<byte[]> ivf(String path)throws Exception{
        ByteBuffer b=ByteBuffer.wrap(Files.readAllBytes(Paths.get(path))).order(ByteOrder.LITTLE_ENDIAN);
        b.position(32);
        List<byte[]> result=new ArrayList<>();
        while(b.hasRemaining()){
            byte[] frame=new byte[b.getInt()];b.getLong();b.get(frame);result.add(frame);
        }
        return result;
    }
    public static void main(String[] args)throws Exception{
        CompatibilityCheck.run();
        NetworkCheck.run();
        BotCheck.run();
        ExportCheck.run();
        BatchCheck.run();
        EditCheck.run();
        PolishCheck.run();
        PackCheck.run();
        CacheCheck.run();
        List<Item> input=new ArrayList<>();
        for(long i=1;i<=1500;i++){Item item=new Item();item.stickerBase.id=i;input.add(item);input.add(item);}
        List<Favourites> rows=StickerModels.parse(input);
        assert rows.size()==1500 && rows.get(1499).id.equals("1500");
        assert rows.get(0).urls.get(0).endsWith("original") && rows.get(0).previews.get(0).endsWith("small");
        assert !Favourites.safe("https://evil.tiktokcdn.com.invalid/");
        assert !Favourites.safe("https://x@cdn.tiktokcdn.com/");
        assert !Favourites.safe("http://x.tiktokcdn.com/");
        byte[] gif="GIF89a".getBytes();
        assert Media.moving(gif) && Media.type(gif).equals("gif");
        byte[] single=Base64.getDecoder().decode("R0lGODlhAQABAIAAAAAAAP///ywAAAAAAQABAAACAUwAOw==");
        assert !Media.moving(single) && Media.gifFrames(single)==1;
        byte[] multiple=Webm.join(Arrays.copyOf(single,single.length-1),Arrays.copyOfRange(single,19,single.length));
        assert Media.moving(multiple) && Media.gifFrames(multiple)==2;
        assert !Media.moving(new byte[]{-1,-40,-1});
        assert Media.moving("RIFF1234WEBPANIM1234".getBytes());
        assert Media.moving("\211PNG\r\n\032\n0000acTL".getBytes("ISO-8859-1"));
        assert Media.hash("abc".getBytes()).startsWith("ba7816bf");
        String code=Bot.randomCode();
        long user=6000000001L;
        JSONObject m=Bot.args("chat",Bot.args("type","private","id",user),"from",Bot.args("id",user),"text","/start "+code);
        JSONArray updates=new JSONArray().put(Bot.args("message",m));
        assert Bot.owner(updates,code,10,11).getLong("id")==user;
        assert Bot.owner(updates,code,11,11)==null;
        assert Bot.owner(updates,Bot.randomCode(),1,11)==null;
        m.getJSONObject("chat").put("type","group");
        assert Bot.owner(updates,code,1,11)==null;
        assert Bot.validName("my_1_by_minebot","MineBot") && !Bot.validName("1_by_minebot","minebot");
        assert !Bot.validName("a__b_by_minebot","minebot");
        Recorder bot=new Recorder();
        bot.publish(user,"a_by_minebot","Набор","ref","🙂",true);
        assert bot.method.equals("createNewStickerSet") && bot.sent.getLong("user_id")==user;
        assert bot.sent.getJSONArray("stickers").getJSONObject(0).getString("format").equals("video");
        bot.publish(user,"a_by_minebot",null,"ref","🙂",false);
        assert bot.method.equals("addStickerToSet") && bot.sent.getJSONObject("sticker").getString("format").equals("static");
        ByteArrayOutputStream body=new ByteArrayOutputStream();
        Bot.multipart(body,"test",bot.sent,null);
        assert body.toString("UTF-8").contains("🙂") && body.toString("UTF-8").endsWith("--test--\r\n");
        History h=new History(new JSONObject());
        JSONObject set=Bot.args("name","target","title","Pack","sticker_type","regular","stickers",new JSONArray().put(Bot.args("file_unique_id","u","file_id","ref")));
        h.sync("target",set);h.data.put("pending",Bot.args("id","123","hash","h","unique","u"));
        assert h.reconcile() && h.known("123") && !h.removed("123") && "u".equals(h.duplicate("h"));
        History other=new History(new JSONObject());
        assert !other.known("123");
        h.sync("target",set.put("stickers",new JSONArray()));
        assert h.removed("123") && h.duplicate("h")==null;
        h.data.put("pending",Bot.args("id","2","hash","j","unique","z"));
        assert !h.reconcile();
        try{Webm.mux(512,512,3001,Arrays.asList(gif),Arrays.asList(gif));throw new AssertionError();}
        catch(IOException expected){}
        if(args.length==3)Files.write(Paths.get(args[2]),Webm.mux(512,256,1000,ivf(args[0]),ivf(args[1])));
        System.out.println("OK: 1500 favourites, media, linking, requests, history, container limits");
    }
}
