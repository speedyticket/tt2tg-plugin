package dev.tt2tg;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

class Bot {
    enum Issue { OTHER, MISSING, OCCUPIED, ADDRESS, MEDIA }
    static final class Problem extends IOException {
        final int code;
        final Issue issue;
        Problem(int code,String message){this(code,message,Issue.OTHER);}
        Problem(int code,String message,Issue issue){super(message);this.code=code;this.issue=issue;}
    }

    // Only known categories may reach the UI or the diagnostic log.
    static Problem badRequest(String method,String detail){
        String tag=detail.replaceAll("[ _-]+","_");
        if(method.equals("createNewStickerSet")){
            if(tag.contains("OCCUPIED")||tag.contains("ALREADY_TAKEN")||tag.contains("ALREADY_IN_USE"))
                return new Problem(400,"Telegram не разрешил использовать этот адрес",Issue.OCCUPIED);
            if(tag.contains("SHORT_NAME")||tag.contains("STICKERSET_NAME")||tag.contains("STICKER_SET_NAME"))
                return new Problem(400,"Telegram отклонил короткое имя. Проверьте адрес и суффикс бота",Issue.ADDRESS);
            if(tag.contains("TITLE"))return new Problem(400,"Telegram отклонил название набора. Укажите от 1 до 64 символов");
        }
        if(tag.contains("STICKERSET_INVALID")||tag.contains("STICKER_SET_NOT_FOUND")||tag.contains("STICKERSET_NOT_FOUND"))
            return new Problem(400,"Telegram не нашёл набор",Issue.MISSING);
        if(tag.contains("EMOJI"))return new Problem(400,"Проверьте эмодзи. Попробуйте один обычный эмодзи");
        if(tag.contains("USER_ID")||tag.contains("PEER_ID")||tag.contains("USER_NOT_FOUND"))
            return new Problem(400,"Проверьте владельца и запустите бота в Telegram");
        if(tag.contains("OWNER")||tag.contains("FORBIDDEN")||tag.contains("RIGHTS"))
            return new Problem(400,"У бота нет прав на этот набор");
        if(tag.contains("FULL"))return new Problem(400,"Набор заполнен");
        if(tag.contains("DIMENSIONS"))return new Problem(400,"Telegram отклонил размеры стикера",Issue.MEDIA);
        if(tag.contains("TOO_BIG")||tag.contains("TOO_LARGE")||tag.contains("VIDEO_BIG"))
            return new Problem(400,"Превышен размер файла стикера",Issue.MEDIA);
        if(tag.contains("VIDEO")||tag.contains("WEBM"))return new Problem(400,"Telegram отклонил видео WebM",Issue.MEDIA);
        if(tag.contains("FILE")||tag.contains("FORMAT")||tag.contains("PNG")||tag.contains("WEBP")||tag.contains("INPUTSTICKER"))
            return new Problem(400,"Telegram отклонил файл или формат стикера",Issue.MEDIA);
        return new Problem(400,"Telegram отклонил запрос · код 400");
    }
    private final String secret;
    volatile long blockedUntil;
    static final class Log {
        private final ArrayDeque<String> lines=new ArrayDeque<>();
        synchronized void add(String line){
            if(lines.size()==10)lines.removeFirst();
            lines.addLast(line);
        }
        synchronized void clear(){lines.clear();}
        synchronized String summary(){return lines.isEmpty()?"Telegram · нет запросов":"Telegram\n"+String.join("\n",lines);}
    }
    private final Log log;
    Bot(String secret){this(secret,new Log());}
    Bot(String secret,Log log){this.secret=clean(secret);this.log=log;}
    static String clean(String value){
        return value.replaceAll("[\\s\\p{Z}\\p{Cf}]","").replaceFirst("^bot(?=[0-9])","");
    }
    static String start(String username,String code){return "https://t.me/"+username+"?start="+code;}
    HttpsURLConnection open(String method)throws IOException{
        if(method.isEmpty())return (HttpsURLConnection)new URL("https://api.telegram.org/").openConnection();
        return (HttpsURLConnection)new URL("https://api.telegram.org/bot"+secret+"/"+method).openConnection();
    }
    void probe()throws Problem{
        long start=System.nanoTime();
        HttpsURLConnection c=null;
        try{
            c=open("");c.setUseCaches(false);c.setInstanceFollowRedirects(false);
            c.setConnectTimeout(10000);c.setReadTimeout(10000);
            int status=c.getResponseCode();
            log.add("HTTPS · HTTP "+status+" · "+Report.ms(start)+" мс");
        }catch(Exception e){
            String reason=Report.reason(e);
            log.add("HTTPS · "+e.getClass().getSimpleName()+" · "+reason+" · "+Report.ms(start)+" мс");
            throw new Problem(0,"Telegram · "+reason);
        }finally{if(c!=null)try{c.disconnect();}catch(RuntimeException ignored){}}
    }
    JSONObject check(boolean probe)throws Exception{
        if(probe)probe();
        JSONObject me=info("getMe");
        JSONObject hook=info("getWebhookInfo");
        if(!hook.getString("url").isEmpty()){
            log.add("Привязка · активен webhook");
            throw new Problem(409,"У бота активен webhook. Используйте отдельного бота");
        }
        if(probe)request("getUpdates",args("limit",1,"timeout",0),null);
        log.add(probe?"Проверка пройдена · доступ к обновлениям есть":"Готов к привязке");
        return me;
    }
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
        int status=0,error=0;
        String stage="токен",result="OK",exception="";
        long began=System.nanoTime();
        try {
            if(!secret.matches("[0-9]{5,20}:[A-Za-z0-9_-]{20,100}"))throw new Problem(401,"Неверный формат токена");
            if(Thread.currentThread().isInterrupted())throw new Problem(0,"Остановлено");
            long wait=blockedUntil-System.currentTimeMillis();
            if(wait>0)throw new Problem(429,"Повторите через "+(1+wait/1000)+" с");
            stage="подготовка";
            c=open(method);
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);
            c.setRequestMethod("POST");c.setDoOutput(true);c.setConnectTimeout(timeout(12000));
            c.setReadTimeout(timeout(media==null?20000:45000));
            c.setRequestProperty("Accept","application/json");
            c.setRequestProperty("Accept-Encoding","identity");
            ByteArrayOutputStream body=new ByteArrayOutputStream();
            if(media==null){
                c.setRequestProperty("Content-Type","application/json; charset=utf-8");
                write(body,data.toString());
            }else{
                String boundary="tt"+randomCode();
                c.setRequestProperty("Content-Type","multipart/form-data; boundary="+boundary);
                multipart(body,boundary,data,media);
            }
            c.setFixedLengthStreamingMode(body.size());
            stage="соединение";
            try(OutputStream out=c.getOutputStream()){stage="отправка";body.writeTo(out);}
            stage="HTTP";status=c.getResponseCode();
            if(status>=300 && status<400)throw new Problem(status,"Неожиданное перенаправление API");
            stage="чтение";
            InputStream in=status>=400?c.getErrorStream():c.getInputStream();
            byte[] raw=in==null?new byte[0]:Media.read(in,4<<20);
            stage="JSON";
            JSONObject reply;
            try{
                reply=new JSONObject(new String(raw,StandardCharsets.UTF_8));
            }catch(JSONException bad){
                if(status!=401 && status!=404 && status!=429)throw bad;
                reply=new JSONObject();
                exception="JSONException";
            }
            if(status==200 && reply.optBoolean("ok")){
                Object answer=reply.get("result");
                if(method.equals("getMe")){
                    JSONObject me=reply.getJSONObject("result");
                    if(!me.optBoolean("is_bot")||me.optLong("id")<=0||!me.optString("username","").matches("[a-zA-Z0-9_]{1,32}"))
                        throw new Problem(0,"Неверные данные бота");
                }else if(method.equals("getWebhookInfo"))reply.getJSONObject("result").getString("url");
                else if(method.equals("getUpdates"))reply.getJSONArray("result");
                else if(method.equals("uploadStickerFile")||method.equals("getStickerSet")||method.equals("getFile"))reply.getJSONObject("result");
                else if(!Boolean.TRUE.equals(answer))throw new Problem(0,"Telegram не подтвердил операцию");
                return answer;
            }
            stage="Bot API";
            error=reply.optInt("error_code",status);
            String message="Telegram · ошибка "+error;
            String detail=reply.optString("description").toUpperCase(Locale.ROOT);
            if(error==401 || error==404) message="Проверьте токен или подключите бота заново";
            if(error==403) message="Нет доступа. Проверьте владельца набора и блокировку бота";
            if(error==409) message="Бота использует другой клиент. Создайте отдельного бота";
            if(error>=500)message="Сервис Telegram временно недоступен";
            if(error==400)throw badRequest(method,detail);
            if(error==429){
                JSONObject p=reply.optJSONObject("parameters");
                int sec=Math.max(1,p==null?60:p.optInt("retry_after",60));
                blockedUntil=System.currentTimeMillis()+1000L*sec;
                message="Лимит Telegram. Повторите через "+sec+" с";
            }
            throw new Problem(error,message);
        } catch(Problem e){
            result=e.getMessage();
            throw new Problem(e.code,method+" · "+result,e.issue);
        }catch(Exception e){
            exception=e.getClass().getSimpleName();
            result=e instanceof JSONException?"Неверный ответ JSON":Report.reason(e);
            throw new Problem(0,method+" · "+result+(status==0?"":" (HTTP "+status+")"));
        }finally{
            log.add(method+" · "+stage+" · HTTP "+(status==0?"—":status)
                +(error==0?"":" · API "+error)+" · "+result
                +(exception.isEmpty()?"":" · "+exception)+" · "+((System.nanoTime()-began)/1000000)+" мс");
            if(c!=null)try{c.disconnect();}catch(RuntimeException ignored){}
        }
    }
    JSONObject info(String method)throws Exception{return (JSONObject)request(method,args(),null);}
    JSONObject get(String name)throws Exception{return (JSONObject)request("getStickerSet",args("name",name),null);}
    HttpsURLConnection openFile(String path)throws IOException{
        return (HttpsURLConnection)new URL("https://api.telegram.org/file/bot"+secret+"/"+path).openConnection();
    }
    // A reference obtained from Telegram is resolved only on the Bot API host.
    // Limit only the current read-only comparison. Never shorten an export or another worker's request.
    private final ThreadLocal<Long> reviewDeadline=new ThreadLocal<>();
    private int timeout(int normal)throws Problem{
        Long deadline=reviewDeadline.get();
        if(deadline==null)return normal;
        long ms=(deadline-System.nanoTime())/1000000;
        if(ms<=0||Thread.currentThread().isInterrupted())throw new Problem(0,"Сверка отложена");
        return (int)Math.min(normal,ms);
    }
    byte[] reviewBytes(String file,String unique,long millis)throws Exception{
        if(millis>=60000)return stickerBytes(file,unique);
        reviewDeadline.set(System.nanoTime()+millis*1000000L);
        try{return stickerBytes(file,unique);}
        finally{reviewDeadline.remove();}
    }
    byte[] stickerBytes(String file,String unique)throws Exception{
        return downloadSticker(file,unique,false);
    }
    byte[] downloadSticker(String file,String unique,boolean thumbnail)throws Exception{
        JSONObject meta=(JSONObject)request("getFile",args("file_id",file),null);
        if(!unique.equals(History.identifier(meta,"file_unique_id")))
            throw new Problem(0,"getFile · другой идентификатор файла");
        String path=meta.optString("file_path","");
        int limit=1<<20;
        if(!path.matches("[A-Za-z0-9_-]+/[A-Za-z0-9_-]+[.][A-Za-z0-9]+")||meta.optLong("file_size")>limit)
            throw new Problem(0,"getFile · недопустимый путь или размер");
        HttpsURLConnection c=null;
        try{
            if(Thread.currentThread().isInterrupted())throw new Problem(0,"Остановлено");
            c=openFile(path);c.setInstanceFollowRedirects(false);c.setUseCaches(false);
            c.setConnectTimeout(timeout(12000));c.setReadTimeout(timeout(20000));
            c.setRequestProperty("Accept-Encoding","identity");
            int status=c.getResponseCode();
            if(status!=200)throw new Problem(status,"Сверка файла · HTTP "+status);
            byte[] bytes=Media.read(c.getInputStream(),limit);
            String type=Media.type(bytes);
            boolean allowed="webp".equals(type)||"webm".equals(type)||thumbnail&&("jpg".equals(type)||"png".equals(type));
            if(!allowed||meta.optLong("file_size",bytes.length)!=bytes.length)
                throw new Problem(0,"Сверка файла · неверный размер или формат");
            return bytes;
        }catch(Problem e){throw e;}
        catch(Exception e){throw new Problem(0,"Сверка файла · "+Report.reason(e));}
        finally{if(c!=null)try{c.disconnect();}catch(RuntimeException ignored){}}
    }
    void deleteSet(String name)throws Exception{
        if(!Boolean.TRUE.equals(request("deleteStickerSet",args("name",name),null)))
            throw new Problem(0,"Telegram не подтвердил удаление");
    }
    JSONObject upload(long owner,byte[] data)throws Exception {
        return (JSONObject)request("uploadStickerFile",args("user_id",owner,
            "sticker_format",Media.type(data).equals("webm")?"video":"static"),data);
    }
    void publish(long owner,String name,String title,String file,String emoji,boolean video)throws Exception {
        publishBatch(owner,name,title,new JSONArray().put(input(file,video?"video":"static",emoji)));
    }
    static JSONObject input(String file,String format,String emoji)throws Exception{
        return args("sticker",file,"format",format,"emoji_list",new JSONArray().put(emoji));
    }
    void publishBatch(long owner,String name,String title,JSONArray items)throws Exception{
        if(items.length()<1||items.length()>(title==null?1:50))throw new Problem(400,"Неверный размер группы");
        JSONObject fields=args("name",name,"user_id",owner);
        Object result=title==null?request("addStickerToSet",fields.put("sticker",items.getJSONObject(0)),null):
            request("createNewStickerSet",fields.put("title",title).put("stickers",items),null);
        if(!Boolean.TRUE.equals(result))throw new Problem(0,"Нет подтверждения Telegram");
    }
}
