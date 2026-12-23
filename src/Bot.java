package dev.tt2tg;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

class Bot {
    static final class Problem extends IOException {
        final int code;
        Problem(int code,String message){super(message);this.code=code;}
    }
    private final String secret;
    long blockedUntil;
    Bot(String secret){this.secret=secret;}
    static String randomCode(){
        byte[] bytes=new byte[18];
        new SecureRandom().nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
    static boolean validName(String name,String bot){
        return name.matches("[a-zA-Z][a-zA-Z0-9_]{0,63}") && !name.contains("__")
            && name.toLowerCase(Locale.ROOT).endsWith("_by_"+bot.toLowerCase(Locale.ROOT));
    }
    static JSONObject owner(JSONArray updates,String code,long now,long expires){
        if(now>=expires || code.length()!=24) return null;
        for(int i=0;i<updates.length();i++){
            JSONObject row=updates.optJSONObject(i);
            JSONObject m=row==null?null:row.optJSONObject("message");
            if(m==null || !("/start "+code).equals(m.optString("text"))) continue;
            JSONObject chat=m.optJSONObject("chat"),from=m.optJSONObject("from");
            if(chat!=null && from!=null && "private".equals(chat.optString("type"))
                && !from.optBoolean("is_bot") && from.optLong("id")>0 &&
                chat.optLong("id")==from.optLong("id")) return from;
        }
        return null;
    }
    static JSONObject args(Object... fields) throws JSONException {
        JSONObject o=new JSONObject();
        for(int i=0;i<fields.length;i+=2) o.put((String)fields[i],fields[i+1]);
        return o;
    }
    static void write(OutputStream out,String s)throws IOException {out.write(s.getBytes(StandardCharsets.UTF_8));}
    static void multipart(OutputStream out,String boundary,JSONObject data,byte[] media)throws Exception {
        Iterator<String> keys=data.keys();
        while(keys.hasNext()){
            String k=keys.next();
            write(out,"--"+boundary+"\r\nContent-Disposition: form-data; name=\""+k+"\"\r\n\r\n"+data.get(k)+"\r\n");
        }
        if(media!=null){
            boolean video=Media.type(media).equals("webm");
            write(out,"--"+boundary+"\r\nContent-Disposition: form-data; name=\"sticker\"; filename=\"item."+
                (video?"webm":"webp")+"\"\r\nContent-Type: "+(video?"video/webm":"image/webp")+"\r\n\r\n");
            out.write(media);write(out,"\r\n");
        }
        write(out,"--"+boundary+"--\r\n");
    }
    Object request(String method,JSONObject data,byte[] media)throws Problem {
        HttpsURLConnection c=null;
        try {
            if(!secret.matches("[0-9]{5,20}:[A-Za-z0-9_-]{20,100}")) throw new Problem(401,"Проверьте токен");
            if(Thread.currentThread().isInterrupted()) throw new Problem(0,"Остановлено");
            long wait=blockedUntil-System.currentTimeMillis();
            if(wait>0) throw new Problem(429,"Повторите через "+(1+wait/1000)+" с");
            c=(HttpsURLConnection)new URL("https://api.telegram.org/bot"+secret+"/"+method).openConnection();
            c.setInstanceFollowRedirects(false); c.setUseCaches(false);
            c.setRequestMethod("POST");c.setDoOutput(true);c.setConnectTimeout(10000);c.setReadTimeout(25000);
            String boundary="tt"+randomCode();
            c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
            ByteArrayOutputStream body=new ByteArrayOutputStream();
            multipart(body,boundary,data,media);
            c.setFixedLengthStreamingMode(body.size());
            try(OutputStream out=c.getOutputStream()){body.writeTo(out);}
            int status=c.getResponseCode();
            InputStream in=status>=400?c.getErrorStream():c.getInputStream();
            JSONObject reply=in==null?new JSONObject():new JSONObject(new String(Media.read(in,2<<20),StandardCharsets.UTF_8));
            if(status==200 && reply.optBoolean("ok")) return reply.get("result");
            int error=reply.optInt("error_code",status);
            String message="Telegram · ошибка "+error;
            String detail=reply.optString("description").toUpperCase(Locale.ROOT);
            if(error==401 || error==404) message="Проверьте токен или подключите бота заново";
            if(error==403) message="Нет доступа. Проверьте владельца набора и блокировку бота";
            if(error==409) message="Бота использует другой клиент. Создайте отдельного бота";
            if(error==400){
                message="Проверьте набор, имя и эмодзи";
                if(detail.contains("OCCUPIED") || detail.contains("ALREADY TAKEN")) message="Короткое имя занято";
                if(detail.contains("STICKERSET_INVALID") || detail.contains("NOT FOUND")) message="Набор не найден или удалён";
                if(detail.contains("FULL")) message="Набор заполнен";
            }
            if(error==429){
                JSONObject p=reply.optJSONObject("parameters");
                int sec=Math.max(1,p==null?60:p.optInt("retry_after",60));
                blockedUntil=System.currentTimeMillis()+1000L*sec;
                message="Лимит Telegram. Повторите через "+sec+" с";
            }
            throw new Problem(error,message);
        } catch(Problem e){throw e;}
        catch(Exception e){throw new Problem(0,"Ответ не получен. Проверьте сеть и состав набора");}
        finally {if(c!=null)c.disconnect();}
    }
    JSONObject info(String method)throws Exception{return (JSONObject)request(method,args(),null);}
    JSONObject get(String name)throws Exception{return (JSONObject)request("getStickerSet",args("name",name),null);}
    JSONObject upload(long owner,byte[] data)throws Exception {
        return (JSONObject)request("uploadStickerFile",args("user_id",owner,
            "sticker_format",Media.type(data).equals("webm")?"video":"static"),data);
    }
    void publish(long owner,String name,String title,String file,String emoji,boolean video)throws Exception {
        JSONObject sticker=args("sticker",file,"format",video?"video":"static","emoji_list",new JSONArray().put(emoji));
        JSONObject fields=args("name",name,"user_id",owner);
        if(title==null) request("addStickerToSet",fields.put("sticker",sticker),null);
        else request("createNewStickerSet",fields.put("title",title).put("stickers",new JSONArray().put(sticker)),null);
    }
}
