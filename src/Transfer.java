package dev.tt2tg;

import java.util.*;
import org.json.*;

// One writer per panel. Every set mutation has a durable write-ahead record.
final class Transfer {
    interface Hooks {
        void save()throws Exception;
        default void remember(JSONObject job,byte[] media)throws Exception{}
        default int reviewLimit(){return Integer.MAX_VALUE;}
        default long reviewMillis(){return Long.MAX_VALUE;}
        default void pause(int ms)throws Exception{Thread.sleep(ms);}
        default boolean stop(){return Thread.currentThread().isInterrupted();}
        default void progress(String phase,int i,int total){}
        default byte[] original(String id)throws Exception{throw new UnsupportedOperationException();}
        default byte[] convert(String id,byte[] raw,int mode)throws Exception{throw new UnsupportedOperationException();}
    }
    static final int GROUP=10;
    final Bot bot;
    final History h;
    final JSONObject data;
    final String name;
    final long owner;
    final Hooks hooks;
    final Verification checks;
    final StringBuilder trace=new StringBuilder();
    final List<JSONObject> jobs=new ArrayList<>();
    final Set<String> finished=new HashSet<>();
    int reads,uploads,creates,adds,added,duplicates,failed,waiting;
    String issue="";
    Bot.Problem rejected;

    Transfer(Bot bot,History h,long owner,String name,Hooks hooks)throws Exception{
        this.bot=bot;this.h=h;this.data=h.data;this.owner=owner;this.name=name;this.hooks=hooks;
        checks=new Verification(h,bot,hooks,trace);
        JSONArray queue=data.optJSONArray("queue");
        if(queue!=null)for(int i=0;i<queue.length();i++)jobs.add(queue.getJSONObject(i));
    }
    static String message(String text){
        return text.replaceFirst("^(?:getStickerSet|uploadStickerFile|addStickerToSet|createNewStickerSet|getFile|"+
            "deleteStickerFromSet|setStickerPositionInSet|setStickerSetTitle|setStickerEmojiList|replaceStickerInSet) · ","");
    }
    static String reason(Exception e){return e instanceof Bot.Problem?e.getMessage():Report.reason(e);}
    static boolean ready(JSONObject j){
        String s=j.optString("state");
        return s.equals("prepared")||s.equals("uploaded")||s.equals("temporary");
    }
    static boolean unfinished(JSONObject data){
        JSONArray q=data.optJSONArray("queue");
        if(q!=null)for(int i=0;i<q.length();i++){
            JSONObject job=q.optJSONObject(i);
            String state=job.optString("state");
            if(ready(job)||state.equals("sent")||state.equals("accepted"))return true;
        }
        return false;
    }
    void start(List<String> ids,String emoji,int mode,String scope)throws Exception{
        ensureFree();
        data.put("account",scope);
        for(String id:new LinkedHashSet<>(ids))jobs.add(Bot.args("id",id,"emoji",emoji,"mode",mode,"state","prepared"));
        persist();
    }
    void ensureFree()throws Exception{
        if(unfinished(data))throw new Bot.Problem(0,"Сначала продолжите предыдущий экспорт");
        jobs.clear();
    }
    void draft(Packs.Address address,String botName,String displayed,String title)throws Exception{
        address.verify(botName,displayed);
        if(!address.name.equals(name)||title.trim().isEmpty()||title.length()>64)throw new Bot.Problem(400,"Проверьте название и ссылку");
        data.put("title",title).put("creation","draft").put("preview",displayed).put("botName",botName);
    }
    void copy(String source,JSONObject pack,JSONObject mappings,String fallback)throws Exception{
        ensureFree();
        if(source.equalsIgnoreCase(name)||!draft())throw new Bot.Problem(400,"Выберите новый адрес");
        History original=new History(new JSONObject());
        original.sync(source,pack);
        if(original.count<1||original.count>History.LIMIT)throw new Bot.Problem(400,"Нужен набор из 1–120 стикеров");
        JSONArray items=pack.getJSONArray("stickers");
        for(int i=0;i<items.length();i++){
            JSONObject row=items.getJSONObject(i);
            String uid=row.getString("file_unique_id");
            String emoji=row.optString("emoji","");
            JSONArray links=new JSONArray();
            for(Iterator<String> it=mappings.keys();it.hasNext();){
                String k=it.next();
                if((k.startsWith("verifiedId:")||k.startsWith("verifiedSha:"))&&uid.equals(mappings.optString(k)))links.put(k);
            }
            jobs.add(Bot.args("id","copy:"+i+":"+uid,"hash","copy:"+uid,"links",links,
                "file",row.getString("file_id"),"unique",uid,"emoji",emoji.isEmpty()?fallback:emoji,
                "format",row.optBoolean("is_video")?"video":row.optBoolean("is_animated")?"animated":"static","state","uploaded"));
        }
        data.put("copy",source);
        persist();
    }
    void persist()throws Exception{
        JSONArray queue=new JSONArray();
        for(JSONObject j:jobs)queue.put(j);
        data.put("queue",queue);
        hooks.save();
    }
    boolean draft(){return "draft".equals(data.optString("creation"));}
    boolean blocked(){return bot.blockedUntil>System.currentTimeMillis()||data.optLong("retryAt")>System.currentTimeMillis();}
    void problem(Bot.Problem e)throws Exception{
        issue=reason(e);trace.append(issue).append('\n');
        if(e.code==429){
            data.put("retryAt",Math.max(System.currentTimeMillis()+1000,bot.blockedUntil));hooks.save();
        }
    }
    void sync()throws Exception{
        for(int i=0;;i++){
            try{
                reads++;JSONObject pack=bot.get(name);
                accept(pack);return;
            }catch(Bot.Problem e){
                if(e.issue==Bot.Issue.MISSING&&!data.has("creation")){h.missing();hooks.save();}
                problem(e);
                if(i>=1||hooks.stop()||blocked()||e.code>=400&&e.code<500&&!(e.issue==Bot.Issue.MISSING&&data.has("creation")))throw e;
                hooks.pause(550);
            }
        }
    }
    void accept(JSONObject pack)throws Exception{
        h.sync(name,pack);
        trace.append("getStickerSet · ").append(h.count).append(" шт.\n");
        checks.migrate();
        JSONArray live=h.snapshot();
        for(JSONObject j:jobs){
            String state=j.optString("state");
            if(state.equals("sent")||state.equals("accepted")){
                String id=j.getString("id");
                checks.fresh.add(id);
                if(!j.has("sourceScope")&&data.has("account"))j.put("sourceScope",data.optString("account"));
                j.put("state","verify");
                data.put("review:"+id,j);
            }
            JSONObject op=h.review(j.optString("id"));
            if(op!=null&&j.has("position")&&!op.has("hint")){
                int index=j.getInt("position");
                if(index<live.length())op.put("hint",live.getString(index));
            }
        }
        checks.direct();
        update();
        hooks.save();
    }
    void update()throws Exception{
        added=duplicates=failed=waiting=0;
        finished.clear();
        for(JSONObject j:jobs){
            if("alias".equals(j.optString("state"))){
                String target=j.getString("of");
                if(finished.contains(target))duplicate(j,data.getString("verifiedId:"+target));
                else if(h.review(target)!=null){
                    JSONObject original=h.review(target);
                    JSONArray links=original.optJSONArray("links");
                    if(links==null)original.put("links",links=new JSONArray());
                    links.put("verifiedId:"+j.getString("id")).put("verifiedSha:"+j.getString("hash"));
                    j.put("state","held");
                }
            }
            String id=j.getString("id"),state=j.getString("state");
            if(state.equals("held")&&h.review(id)==null&&h.known(id)&&!h.removed(id)){
                j.put("state","duplicate").put("remote",data.getString("verifiedId:"+id));state="duplicate";
            }
            if(state.equals("verify")&&h.review(id)==null&&h.known(id)&&!h.removed(id)){
                j.put("state","confirmed").put("remote",data.getString("verifiedId:"+id));state="confirmed";
            }
            if(state.equals("confirmed")||state.equals("duplicate")){
                j.remove("previous");j.remove("links");
                if(h.present(j.optString("remote"))){
                    finished.add(id);
                    if(state.equals("duplicate"))duplicates++;else added++;
                }else failed++;
            }else if(state.equals("failed"))failed++;
            else if(!ready(j))waiting++;
        }
        // A lost creation response can only be recovered through a proven member.
        if("accepted".equals(data.optString("creation"))||
           "unknown".equals(data.optString("creation"))&&added>0)data.remove("creation");
    }
    void recover()throws Exception{
        checks.freshOnly=false;
        if(draft())return;
        if(blocked())throw new Bot.Problem(429,"Telegram попросил подождать. Обновите позже");
        sync();
        verify();
    }
    void verify()throws Exception{
        if(h.needsReview()&&!hooks.stop()&&!blocked()){
            hooks.progress("Завершаю",0,0);
            checks.recover();
            update();
        }
        if(!unfinished(data)&&!data.has("creation")){
            data.remove("queue");data.remove("copy");data.remove("account");
        }
        hooks.save();
    }
    void duplicate(JSONObject j,String uid)throws Exception{
        h.confirm(j,uid);
        j.put("state","duplicate").put("remote",uid);
    }
    boolean skip(JSONObject j)throws Exception{
        String id=j.getString("id");
        if(h.review(id)!=null||j.has("hash")&&h.waitingHash(j.getString("hash"))){
            j.put("state","held");return true;
        }
        if(h.known(id)&&!h.removed(id)){
            j.put("state","duplicate").put("remote",data.getString("verifiedId:"+id));return true;
        }
        if(j.has("hash")){
            String uid=h.duplicate(j.getString("hash"));
            if(uid!=null){duplicate(j,uid);return true;}
        }
        if(j.has("unique"))for(JSONObject op:h.reviews()){
            if(j.getString("unique").equals(op.optString("unique"))){
                j.put("state","held");return true;
            }
        }
        if(j.has("unique")&&h.contains(j.getString("unique"),j.getString("file"))){
            duplicate(j,j.getString("unique"));return true;
        }
        return false;
    }
    void upload(JSONObject j,byte[] raw)throws Exception{
        String id=j.getString("id");
        if(hooks.stop())return;
        byte[] bytes=hooks.convert(id,raw,j.getInt("mode"));
        boolean video="webm".equals(Media.type(bytes));
        if(hooks.stop())return;
        j.put("sentHash",Media.hash(bytes)).put("format",video?"video":"static");
        if(!video)j.put("pixels",Media.pixelHash(bytes));
        hooks.remember(j,bytes);
        uploads++;
        JSONObject f=bot.upload(owner,bytes);
        String file=History.identifier(f,"file_id"),uid=History.identifier(f,"file_unique_id");
        j.put("file",file).put("unique",uid).put("state","uploaded");
    }
    void prepare()throws Exception{
        int slots=History.LIMIT-h.count;
        Map<String,JSONObject> hashes=new HashMap<>(),uids=new HashMap<>();
        for(int i=0;i<jobs.size()&&!hooks.stop();i++){
            JSONObject j=jobs.get(i);
            if(!ready(j)||skip(j))continue;
            if(slots==0){issue="Набор заполнен";j.put("state","failed");continue;}
            hooks.progress("Подготовка",i+1,jobs.size());
            JSONObject alias=null;
            try{
                if(!j.has("file")){
                    byte[] raw=hooks.original(j.getString("id"));
                    j.put("hash",Media.hash(raw));
                    if(skip(j))continue;
                    alias=hashes.get(j.getString("hash"));
                    if(alias==null)upload(j,raw);
                }
                if(hooks.stop()&&!j.has("file"))break;
                if(alias==null&&skip(j))continue;
                if(alias==null)alias=uids.get(j.getString("unique"));
                if(alias!=null)j.put("state","alias").put("of",alias.getString("id"));
                else {
                    hashes.put(j.getString("hash"),j);
                    uids.put(j.getString("unique"),j);
                    slots--;
                }
            }catch(Bot.Problem e){
                problem(e);
                if(e.code!=400){j.put("state","temporary");hooks.save();throw e;}
                j.put("state","failed");
            }catch(Exception e){
                issue=e instanceof Motion.LongClip?"Анимация длиннее 3 секунд":reason(e);
                trace.append("№").append(i+1).append(" · ").append(issue).append('\n');
                j.put("state","failed");
            }
            hooks.save();
        }
    }

    void checkLink()throws Exception{
        String botName=data.getString("botName");
        String suffix="_by_"+botName;
        if(!name.endsWith(suffix))throw new Bot.Problem(400,"Проверьте ссылку");
        Packs.Address addr=new Packs.Address(name.substring(0,name.length()-suffix.length()),botName);
        addr.verify(botName,data.getString("preview"));
    }

    // Only explicit rejection permits retry. For an ambiguous response keep sent until sync.
    boolean publish(List<JSONObject> part,boolean create,int offset)throws Exception{
        if(create)checkLink();
        JSONArray inputs=new JSONArray(),previous=h.snapshot();
        int position=h.count+offset;
        for(JSONObject j:part){
            inputs.put(Bot.input(j.getString("file"),j.getString("format"),j.getString("emoji")));
            j.put("state","sent").put("before",h.count).put("previous",previous).put("position",position++);
        }
        if(create)data.put("creation","unknown");
        hooks.save();
        try{
            if(create)creates++;else adds++;
            bot.publishBatch(owner,name,create?data.getString("title"):null,inputs);
        }catch(Bot.Problem e){
            problem(e);
            if(e.code<400||e.code>=500||e.code==408)return false;
            for(JSONObject j:part)j.put("state","uploaded");
            if(create)data.put("creation","draft");
            if(e.issue==Bot.Issue.MEDIA){
                if(part.size()==1)part.get(0).put("state","failed");
                hooks.save();
                if(part.size()>1)return publish(part.subList(0,part.size()/2),true,0);
                return false;
            }
            if(create&&e.code==400)rejected=e;
            hooks.save();
            throw e;
        }
        for(JSONObject j:part)j.put("state","accepted");
        if(create)data.put("creation","accepted");
        hooks.save();
        return true;
    }

    List<JSONObject> next(int limit)throws Exception{
        List<JSONObject> part=new ArrayList<>();
        for(JSONObject j:jobs){
            if(part.size()>=limit)break;
            if("uploaded".equals(j.optString("state"))&&!skip(j))part.add(j);
        }
        return part;
    }
    void run()throws Exception{
        checks.freshOnly=true;
        if(blocked())throw new Bot.Problem(429,"Telegram попросил подождать. Продолжите позже");
        if(!draft()){
            sync();
            if(data.has("creation")){
                verify();
                if(data.has("creation"))return;
            }
        }else checkLink();
        prepare();
        while(!hooks.stop()&&!blocked()){
            boolean create=draft();
            List<JSONObject> part=next(create?50:Math.min(GROUP,History.LIMIT-h.count));
            if(part.isEmpty())break;
            if(create){
                hooks.progress("Создаю набор",part.size(),jobs.size());
                publish(part,true,0);
                if(draft())continue;
            }else{
                int offset=0;
                for(JSONObject j:part){
                    if(hooks.stop())break;
                    hooks.progress("Добавляю",adds+1,jobs.size());
                    if(publish(Collections.singletonList(j),false,offset))offset++;
                    else if("sent".equals(j.optString("state")))break;
                }
            }
            if(hooks.stop())break;
            sync();
            if(data.has("creation")){
                verify();
                if(data.has("creation"))return;
            }
        }
        if(hooks.stop()){hooks.save();return;}
        if(!draft()&&h.count>=History.LIMIT){
            for(JSONObject j:jobs)if(ready(j)){
                issue="Набор заполнен";j.put("state","failed");
            }
        }
        if(!draft()){
            if(h.needsReview()&&waiting>0&&!blocked()){
                // Retry a lagging snapshot only when documents have not appeared at all.
                for(JSONObject op:h.reviews())if(checks.fresh.contains(op.optString("id"))&&checks.possible(op).isEmpty()){
                    hooks.pause(650);
                    if(!hooks.stop())sync();
                    break;
                }
            }
            verify();
        }
        update();
        hooks.save();
    }
    String diagnostics(){
        return "Экспорт · "+jobs.size()+" · uploadStickerFile "+uploads+" · createNewStickerSet "+creates+
            " · addStickerToSet "+adds+" · getStickerSet "+reads+"\nДобавлено "+added+" · дубликаты "+duplicates+
            " · сверка "+waiting+" · ошибки "+failed+"\n"+trace;
    }
}
