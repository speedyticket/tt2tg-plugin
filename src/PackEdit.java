package dev.tt2tg;

import java.util.*;
import org.json.*;

// A view is immutable for the duration of a command. Only file_unique_id survives a refresh.
final class PackEdit {
    final Transfer transfer;
    View current;
    PackEdit(Transfer transfer){
        this.transfer=transfer;
        // Opening or editing one pack should not download unrelated historical comparisons.
        transfer.checks.freshOnly=true;
    }
    static Bot.Problem conflict(){return new Bot.Problem(0,"Набор изменился. Проверьте обновлённый список");}

    static final class View {
        final String title;
        final List<String> order=new ArrayList<>();
        final Map<String,JSONObject> rows=new LinkedHashMap<>();
        View(JSONObject pack)throws Exception{
            title=pack.getString("title");
            JSONArray list=pack.getJSONArray("stickers");
            for(int i=0;i<list.length();i++){
                JSONObject row=list.getJSONObject(i);
                String id=History.identifier(row,"file_unique_id");
                if(rows.put(id,row)!=null)throw conflict();
                order.add(id);
            }
        }
        String file(String id)throws Exception{
            if(!rows.containsKey(id))throw conflict();
            return History.identifier(rows.get(id),"file_id");
        }
        void check(Collection<String> ids)throws Exception{
            if(ids.isEmpty()||!rows.keySet().containsAll(ids))throw conflict();
            if(new HashSet<>(ids).size()>=order.size())
                throw new Bot.Problem(400,"Оставьте хотя бы один стикер в наборе");
        }
    }

    View read()throws Exception{
        if(transfer.blocked())throw new Bot.Problem(429,"Дождитесь окончания паузы Telegram");
        JSONObject pack;
        try{pack=transfer.bot.get(transfer.name);}
        catch(Bot.Problem e){
            if(e.issue==Bot.Issue.MISSING&&!transfer.data.has("creation")){
                transfer.h.missing();transfer.hooks.save();
            }
            if(e.code==429)transfer.problem(e);
            throw e;
        }
        transfer.accept(pack);
        current=new View(pack);
        return current;
    }
    void fresh(View base)throws Exception{
        fresh(base.title,base.order);
    }
    void fresh(String title,List<String> before)throws Exception{
        if(!read().order.equals(before)||!title.equals(current.title))throw conflict();
        if(transfer.data.has("creation")||Transfer.unfinished(transfer.data))throw new Bot.Problem(0,"Сначала завершите экспорт");
    }
    void call(String method,JSONObject fields)throws Exception{
        if(transfer.hooks.stop())throw new Bot.Problem(0,"Остановлено");
        if(transfer.blocked())throw new Bot.Problem(429,"Дождитесь окончания паузы Telegram");
        transfer.data.put("editing",method);
        transfer.hooks.save();
        if(!Boolean.TRUE.equals(transfer.bot.request(method,fields,null)))throw new Bot.Problem(0,"Нет ответа Telegram");
    }
    String finish(Bot.Problem failure)throws Exception{
        if(failure!=null)transfer.problem(failure);
        if(transfer.blocked())throw new Bot.Problem(429,"Пауза Telegram. Обновите набор позже");
        read();
        return failure==null?"":" · "+Transfer.message(failure.getMessage());
    }
    // A changed order or membership invalidates the indices and intent of the remaining writes.
    boolean checkpoint(List<String> expected)throws Exception{
        read();
        return current.order.equals(expected);
    }
    String delete(View base,Set<String> ids)throws Exception{
        return delete(base.title,base.order,ids);
    }
    String delete(String title,List<String> before,Set<String> ids)throws Exception{
        fresh(title,before);current.check(ids);
        List<String> expected=new ArrayList<>(before);
        int i=0;
        Bot.Problem error=null;
        for(String id:ids){
            if(i>0&&(expected.size()==2||i%Transfer.GROUP==0)&&!checkpoint(expected))throw conflict();
            transfer.hooks.progress("Удаление",++i,ids.size());
            try{
                call("deleteStickerFromSet",Bot.args("sticker",current.file(id)));
                expected.remove(id);
            }
            catch(Bot.Problem e){error=e;break;}
        }
        String extra=finish(error);
        if(!transfer.hooks.stop()&&(error==null||error.code==0||error.code>=500)&&
            !Collections.disjoint(ids,current.order)){
            transfer.hooks.pause(650);
            read();
        }
        int gone=0;
        for(String id:ids)if(!current.rows.containsKey(id))gone++;
        return "Удалено "+gone+" из "+ids.size()+(gone==ids.size()?"":extra);
    }

    static final class Move {
        final String id;final int pos;
        Move(String id,int pos){this.id=id;this.pos=pos;}
    }
    // Leave a longest common subsequence in place. Insert every other item once before its successor.
    static List<Move> moves(List<String> from,List<String> to)throws Exception{
        int n=from.size();
        if(n!=to.size()||new HashSet<>(to).size()!=n||!from.containsAll(to))throw conflict();
        int[][] dp=new int[n+1][n+1];
        for(int i=n-1;i>=0;i--)for(int j=n-1;j>=0;j--)
            dp[i][j]=from.get(i).equals(to.get(j))?1+dp[i+1][j+1]:Math.max(dp[i+1][j],dp[i][j+1]);
        Set<String> keep=new HashSet<>();
        for(int i=0,j=0;i<n&&j<n;){
            if(from.get(i).equals(to.get(j))){keep.add(from.get(i++));j++;}
            else if(dp[i+1][j]>=dp[i][j+1])i++;else j++;
        }
        List<String> work=new ArrayList<>(from);
        List<Move> result=new ArrayList<>();
        for(int i=n-1;i>=0;i--){
            String id=to.get(i);
            if(keep.contains(id))continue;
            work.remove(id);
            int pos=i==n-1?work.size():work.indexOf(to.get(i+1));
            work.add(pos,id);result.add(new Move(id,pos));
        }
        return result;
    }
    String reorder(View base,List<String> target)throws Exception{
        fresh(base);
        List<Move> plan=moves(current.order,target);
        if(plan.isEmpty())return "Порядок не изменился";
        List<String> expected=new ArrayList<>(current.order);
        Bot.Problem error=null;
        int i=0;
        for(Move m:plan){
            if(i>0&&i%Transfer.GROUP==0&&!checkpoint(expected))throw conflict();
            transfer.hooks.progress("Порядок",++i,plan.size());
            try{
                call("setStickerPositionInSet",Bot.args("sticker",current.file(m.id),"position",m.pos));
                expected.remove(m.id);expected.add(m.pos,m.id);
            }
            catch(Bot.Problem e){error=e;break;}
        }
        String extra=finish(error);
        return current.order.equals(target)?"Порядок сохранён":"Порядок изменился не полностью"+extra;
    }
    String change(View base,String id,String value)throws Exception{
        fresh(base);
        boolean title=id==null;
        if(value.isEmpty()||title&&value.length()>64)throw new Bot.Problem(400,"Проверьте введённое значение");
        if(!title){
            current.file(id);
            if(!current.rows.get(id).optString("emoji").equals(base.rows.get(id).optString("emoji")))throw conflict();
        }
        Bot.Problem error=null;
        try{
            if(title)call("setStickerSetTitle",Bot.args("name",transfer.name,"title",value));
            else call("setStickerEmojiList",Bot.args("sticker",current.file(id),"emoji_list",new JSONArray().put(value)));
        }catch(Bot.Problem e){error=e;}
        String extra=finish(error);
        boolean ok=title?current.title.equals(value):current.rows.containsKey(id)&&value.equals(current.rows.get(id).optString("emoji"));
        return ok?"Сохранено":"Изменение не подтверждено"+extra;
    }
    String replace(View base,String old,String source,int mode,String emoji)throws Exception{
        if(base.order.size()<2)throw new Bot.Problem(400,"Сначала добавьте второй стикер");
        base.file(old);
        if(Transfer.unfinished(transfer.data))throw new Bot.Problem(0,"Сначала завершите экспорт");
        byte[] raw=transfer.hooks.original(source);
        String hash=Media.hash(raw);
        byte[] bytes=transfer.hooks.convert(source,raw,mode);
        JSONObject upload=transfer.bot.upload(transfer.owner,bytes);
        String uid=History.identifier(upload,"file_unique_id"),file=History.identifier(upload,"file_id");
        fresh(base);
        if(!current.rows.get(old).optString("emoji").equals(base.rows.get(old).optString("emoji")))throw conflict();
        if(transfer.h.present(uid)||transfer.h.duplicate(hash)!=null||transfer.h.known(source)&&!transfer.h.removed(source)
            ||transfer.h.review(source)!=null||transfer.h.waitingHash(hash))throw new Bot.Problem(400,"Этот стикер уже есть в наборе или ожидает проверки");
        String format=Media.type(bytes).equals("webm")?"video":"static";
        JSONObject fields=Bot.args("user_id",transfer.owner,"name",transfer.name,"old_sticker",current.file(old),
            "sticker",Bot.input(file,format,emoji));
        if(transfer.hooks.stop()||transfer.blocked())throw new Bot.Problem(0,"Замена остановлена");
        transfer.data.put("review:"+source,Bot.args("id",source,"hash",hash,"unique",uid,"file",file,
            "sentHash",Media.hash(bytes),"previous",transfer.h.snapshot(),"before",transfer.h.count,"format",format));
        transfer.checks.fresh.add(source);
        JSONObject op=transfer.h.review(source);
        if("static".equals(format))op.put("pixels",Media.pixelHash(bytes));
        transfer.hooks.remember(op,bytes);
        Bot.Problem error=null;
        try{call("replaceStickerInSet",fields);}
        catch(Bot.Problem e){
            error=e;
            if(e.code>=400&&e.code<500&&e.code!=408)transfer.data.remove("review:"+source);
        }
        String extra=finish(error);
        int index=base.order.indexOf(old);
        JSONObject pending=transfer.h.review(source);
        if(pending!=null&&!current.rows.containsKey(old)&&index<current.order.size())
            pending.put("hint",current.order.get(index));
        transfer.verify();
        return !current.rows.containsKey(old)&&index<current.order.size()&&transfer.h.review(source)==null&&
            current.order.get(index).equals(transfer.data.optString("verifiedId:"+source))?"Стикер заменён":"Замена не подтверждена"+extra;
    }
}
