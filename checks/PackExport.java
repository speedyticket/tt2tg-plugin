package dev.tt2tg;

// Frozen 0.3.5 exporter for regression tests and request-count comparisons only.

import java.util.*;
import org.json.*;

// One ordered operation on one immutable target. Only reads may be retried.
final class PackExport {
    interface Store { void save(boolean discardDraft)throws Exception; }
    interface Delay { void waitFor(int millis)throws InterruptedException; }
    private final Bot bot;
    final History history;
    final String name;
    private String title;
    private final long owner;
    private final Store store;
    private final Delay delay;
    private final StringBuilder trace=new StringBuilder();
    private final Map<Integer,String> added=new LinkedHashMap<>();
    private final Map<Integer,String> duplicates=new LinkedHashMap<>();
    private final Set<Integer> held=new LinkedHashSet<>();
    private final int selected;
    private int before=-1,after=-1,uploads,accepted,created;
    private boolean uncertain;
    Bot.Problem creationFailure;
    private final boolean review;
    private String error="";

    PackExport(Bot bot,History h,long owner,String name,String title,int selected,boolean review,Store store,Delay delay){
        this.bot=bot;history=h;this.owner=owner;this.name=name;this.title=title;
        if(review&&title!=null)throw new IllegalArgumentException();
        this.review=review;this.selected=selected;this.store=store;this.delay=delay;
    }
    void note(int index,String reason){
        trace.append(index==0?"":"№"+index+" · ").append(reason).append('\n');
    }
    static String reason(Exception e){
        return e instanceof Bot.Problem?e.getMessage():Report.reason(e);
    }
    private void read(int index,String stage)throws Exception{
        String prefix="getStickerSet · "+stage+" · ";
        try{
            history.sync(name,bot.get(name));
            after=history.count;
            note(index,prefix+after+" шт.");
        }catch(Exception e){
            note(index,prefix+reason(e));
            throw e;
        }
    }
    boolean prepare()throws Exception{
        if(title==null){
            read(0,"перед экспортом");
            boolean resolved=history.reconcile(bot);
            if(!history.verification.isEmpty())note(0,history.verification);
            store.save(false);
            if(!resolved){
                uncertain=true;
                note(0,"Прошлое добавление не подтверждено");
            }
        }else after=0;
        before=after;
        return !uncertain;
    }
    int heldCount(){return held.size();}
    boolean known(int index,String id){
        if(history.review(id)!=null){
            held.add(index);note(index,"Ждёт сверки · повторная отправка исключена");return false;
        }
        if(!history.known(id)||history.removed(id))return false;
        duplicates.put(index,id);note(index,"Дубликат · подтверждённая история");
        return true;
    }
    boolean sameSource(int index,String id,String hash)throws Exception{
        if(history.waitingHash(hash)){
            held.add(index);note(index,"Тот же файл уже ждёт сверки");return true;
        }
        String unique=history.duplicate(hash);
        if(unique==null)return false;
        duplicate(index,id,hash,unique,"совпадает исходный файл");
        return true;
    }
    private void duplicate(int index,String id,String hash,String unique,String reason)throws Exception{
        history.record(id,hash,unique);store.save(false);
        duplicates.put(index,id);note(index,"Дубликат · "+reason);
    }
    void send(int index,String id,String hash,byte[] media,String emoji,java.util.function.BooleanSupplier stopped)throws Exception{
        if(history.review(id)!=null||history.waitingHash(hash)){
            held.add(index);note(index,"Повтор до сверки исключён");return;
        }
        if(uncertain||history.data.has("pending"))throw new Bot.Problem(0,"Сначала обновите состав");
        JSONObject upload=bot.upload(owner,media);
        uploads++;
        String unique=History.identifier(upload,"file_unique_id"),file=History.identifier(upload,"file_id");
        boolean video="webm".equals(Media.type(media));
        note(index,"uploadStickerFile · "+(video?"WebM":"WebP"));
        if(stopped.getAsBoolean()){note(index,"Остановлено до публикации");return;}
        if(!review&&title==null)read(index,"до добавления");
        if(history.contains(unique,file)){
            duplicate(index,id,hash,unique,"file_unique_id уже в наборе");return;
        }
        if(review){
            note(index,"В текущем составе нет совпадения · только сверка");return;
        }
        if(history.count>=History.LIMIT)throw new Bot.Problem(400,"Набор заполнен");
        if(stopped.getAsBoolean()){note(index,"Остановлено до публикации");return;}
        int prior=history.count;
        history.begin(id,hash,unique,file,media);
        store.save(false);
        uncertain=true;
        after=-1;
        boolean acknowledged=false;
        try{
            bot.publish(owner,name,title,file,emoji,video);
            acknowledged=title==null;
            if(title==null){accepted++;note(index,"addStickerToSet · true");}
            else{created++;note(index,"createNewStickerSet · true");}
        }catch(Bot.Problem e){
            if(e.code>=400&&e.code<500&&e.code!=408){
                if(title!=null)creationFailure=e;
                history.data.remove("pending");uncertain=false;
                store.save(title!=null);
                throw e;
            }
            note(index,"Нет подтверждения запроса · "+reason(e));
        }
        title=null;
        int attempt=0;
        History.Check check=new History.Check();
        String lastCandidate=null;
        for(int ms:new int[]{0,400,900,1800}){
            if(ms>0)delay.waitFor(ms);
            try{
                read(index,"контроль "+(++attempt));
            }catch(Bot.Problem e){
                if(e.code==429||e.code==403||e.code==401||Thread.currentThread().isInterrupted())throw e;
                continue;
            }
            if(history.count<=prior){
                lastCandidate=null;
                note(index,history.contains(unique,file)?"Файл найден без роста набора · нужна сверка":"Количество не выросло, файл не найден");
                continue;
            }
            if(!history.reconcile(bot,check)){
                note(index,history.verification);
                String current=history.candidate(history.data.optJSONObject("pending"));
                if(acknowledged&&!check.blocked&&current!=null&&current.equals(lastCandidate)
                    &&(check.compared.contains(current)||check.failures>=2)&&history.defer()){
                    held.add(index);uncertain=false;
                    note(index,"Требуется сверка · продолжаю со следующим стикером");
                    store.save(false);
                    return;
                }
                lastCandidate=current;
                continue;
            }
            uncertain=false;
            added.put(index,id);
            note(index,history.verification+(attempt>1?" · контроль "+attempt:""));
            store.save(false);
            return;
        }
        store.save(false);
        throw new Bot.Problem(0,"Обновите состав набора перед повтором");
    }
    void fail(int index,Exception e){
        error=reason(e);note(index,error);
    }
    boolean skipped(int index){return duplicates.containsKey(index)||held.contains(index);}
    boolean full(){return !review&&history.count>=History.LIMIT;}
    boolean done(int index){
        String id=added.containsKey(index)?added.get(index):duplicates.get(index);
        return id!=null&&!history.removed(id);
    }
    private int present(Map<Integer,String> items){
        int n=0;
        for(int index:items.keySet())if(done(index))n++;
        return n;
    }
    private int unresolved(){return held.size()+(uncertain?1:0)+added.size()-present(added);}
    private static String number(int n){return n<0?"нет данных":String.valueOf(n);}
    String summary(){
        int n=present(added);
        if(creationFailure!=null)return "Набор не создан. "+creationFailure.getMessage()+
            "\nВыбор сохранён · "+selected+".";
        String result="Telegram принял запросов на добавление · "+accepted+
            (created>0?"\nСоздано наборов · "+created:"")+(n>0?"\nДобавлено "+n+". Совпадение подтверждено.":"");
        if(unresolved()>0)result+="\nНе подтверждено "+unresolved()+". Откройте «Сверить вручную».";
        if(after>=0&&before>=0)result+="\nВ наборе было "+before+", теперь "+after+".";
        else result+="\nИтоговый состав неизвестен.";
        result+="\nВыбрано "+selected+" · дубликаты "+present(duplicates);
        int remaining=selected-n-present(duplicates);
        if(remaining>0)result+=" · осталось "+remaining+"\nПричины пропусков в настройках → Диагностика.";
        if(review)result="Только сверка. Совпало "+present(duplicates)+" из "+selected+
            ". Без публикаций."+(remaining>0?" Проверьте выделенные стикеры вручную.":"");
        if(!error.isEmpty())result+="\n"+error;
        if(n>0||!held.isEmpty())result+="\nСравните «Состав с сервера» с набором по его ссылке.";
        return result.trim();
    }
    String diagnostics(){
        return (review?"Сверка истории":"Экспорт")+" · до "+number(before)+" · выбрано "+selected+" · отправлено файлов "+uploads+
            "\naddStickerToSet · успешно "+accepted+" · createNewStickerSet · успешно "+created+
            "\nПодтверждено новых "+present(added)+" · после "+number(after)+" · дубликаты "+present(duplicates)+
            " · не подтверждено "+unresolved()+"\n"+trace+missing();
    }
    private String missing(){
        StringBuilder text=new StringBuilder();
        for(int index=1;index<=selected;index++)if((added.containsKey(index)||duplicates.containsKey(index))&&!done(index))
            text.append("№").append(index).append(" · отсутствует при следующей проверке\n");
        return text.toString();
    }
}
