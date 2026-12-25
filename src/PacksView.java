package dev.tt2tg;

import android.app.*;
import android.graphics.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;
import static dev.tt2tg.Dark.*;

final class PacksView {
    final Panel p;
    String source="",title="",prefix="",emoji;
    JSONObject reusable;
    PacksView(Panel p){this.p=p;emoji=p.prefs.getString("emoji","🙂");}

    AlertDialog sheet(String heading,LinearLayout content){
        ScrollView scroll=new ScrollView(p.a);scroll.addView(content);
        return Dark.menu(p.a).setTitle(heading).setView(scroll).setNegativeButton("Закрыть",null).create();
    }
    Button primary(LinearLayout parent,String text,Runnable action){
        Button b=p.button(parent,text,action);style(b,PINK,p.dp(14));b.setTextSize(15);
        return b;
    }
    void show(){
        Sheet s=new Sheet(p);s.page("Мои наборы",null);
        List<String> keys=new ArrayList<>();
        for(Iterator<String> it=p.sets.keys();it.hasNext();)keys.add(it.next());
        keys.sort(Comparator.comparingInt(k->k.equals(p.name)?0:1));
        for(String key:keys){
            JSONObject data=p.sets.optJSONObject(key);
            boolean active=key.equals(p.name);
            LinearLayout row=p.row(s.body);row.setMinimumHeight(p.dp(76));
            ImageView image=new ImageView(p.a);row.addView(image,p.dp(48),p.dp(50));
            LinearLayout labels=p.column();labels.setPadding(p.dp(14),0,p.dp(4),0);
            row.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
            TextView title=p.label(labels,data.optString("title",key),17);
            title.setPadding(0,0,0,p.dp(3));title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
            TextView count=p.label(labels,summary(data),14);
            count.setTextColor(MUTED);count.setPadding(0,0,0,0);
            if(active)s.icon(row,CHECK,PINK,42).setContentDescription("Активный набор");
            Icon more=s.icon(row,MORE,WHITE,44);
            more.setContentDescription("Действия · "+data.optString("title"));
            ((LinearLayout.LayoutParams)more.getLayoutParams()).rightMargin=-p.dp(10);
            more.setOnClickListener(v->{if(!s.leaving&&!p.busy)actions(s,key);});
            s.tap(row,()->s.exit(()->{
                if(data.has("creation")){p.choose(key);p.status.setText("Продолжите экспорт через меню набора");}
                else if(active)new ServerView(p,key).show();
                else{p.choose(key);p.sync(false);}
            }));
            image.post(()->cover(s,image,key,data));
        }
        if(!keys.isEmpty())s.divider();
        s.item(PLUS,"Создать набор",()->s.exit(()->create("")));
        s.item(LINK,"Подключить по ссылке",()->{
            s.page("Подключить по ссылке",null);
            EditText link=p.input(s.body,"","https://t.me/addstickers/…");
            s.item(CHECK,"Подключить",()->{
                String bot=p.prefs.getString("username","");
                String key=p.existing(Packs.address(link.getText().toString(),bot));
                if(!Bot.validName(key,bot)){link.setError("Проверьте ссылку и владельца бота");return;}
                s.exit(()->p.attachPack(key));
            });
        });
        s.open();
    }
    String summary(JSONObject data){
        if(data.has("missing"))return "Не найден";
        if(data.has("creation"))return "Создание";
        return data.optString("count","—")+" из "+History.LIMIT;
    }
    void actions(Sheet s,String key){
        JSONObject data=p.sets.optJSONObject(key);
        s.page(data.optString("title",key),summary(data));
        if(Transfer.unfinished(data))s.item(REFRESH,"Продолжить экспорт",()->s.exit(()->{p.choose(key);p.resume();}));
        if(!data.has("creation")){
            if(!key.equals(p.name))s.item(EDIT,"Редактировать",()->s.exit(()->new ServerView(p,key).show()));
            s.item(PLANE,"Открыть в Telegram",()->s.exit(()->p.link(key,false)));
            s.item(LINK,"Скопировать ссылку",()->s.exit(()->{p.link(key,true);p.status.setText("Ссылка скопирована");}));
            s.item(COPY,"Создать копию",()->s.exit(()->create(key)));
        }
        s.link(MORE,"Ещё",()->extras(s,key));
    }
    void extras(Sheet s,String key){
        JSONObject data=p.sets.optJSONObject(key);
        boolean active=key.equals(p.name);
        History h=active?p.history:new History(data);
        s.page("Ещё",null);
        if(!data.has("creation")){
            s.item(EDIT,"Переименовать",()->{
                s.page("Переименовать",null);
                String title=data.optString("title");
                EditText field=p.input(s.body,title,"Название набора");
                s.info("t.me/addstickers/"+key);
                s.item(CHECK,"Сохранить",()->{
                    String name=field.getText().toString().trim();
                    if(name.isEmpty()||name.length()>64){field.setError("От 1 до 64 символов");return;}
                    s.exit(()->p.task("Переименовываю…",()->{
                        PackEdit edit=new PackEdit(p.transfer(h,key));
                        PackEdit.View view=edit.read();
                        if(!view.title.equals(title))throw PackEdit.conflict();
                        String result=edit.change(view,null,name);
                        return ()->{p.apply();p.status.setText(result);};
                    }));
                });
            });
            if(active)s.item(CHECK,"Выбрать новые",()->s.exit(()->p.sync(true)));
        }
        if(!"draft".equals(data.optString("creation")))
            s.item(REFRESH,"Обновить состав",()->s.exit(()->refresh(key,h)));
        s.link(INFO,"Сведения о наборе",()->{
            s.page("Сведения о наборе",null);
            s.info(p.details(data,key));
            s.item(LINK,"Скопировать ссылку",()->s.exit(()->p.link(key,true)));
        });
        if(h.needsReview()){
            int n=h.reviews().size()+(data.has("pending")?1:0);
            s.item(LOG,"Сверить вручную",String.valueOf(n),true,()->s.exit(()->new ServerView(p,key).review()));
        }
        if(active)for(Favourites f:p.all)if(h.legacy(f.id)){
            s.item(LOG,"Восстановить историю",()->s.exit(p::legacyAudit));break;
        }
        s.divider();
        s.item(REMOVE,"Убрать из TT2TG",()->s.exit(()->p.forget(key,"",null)));
        if(!data.has("creation"))s.danger(TRASH,"Удалить из Telegram",()->s.exit(()->p.deletePack(key)));
    }
    void refresh(String key,History h){
        p.task("Обновляю набор…",()->{
            try{p.transfer(h,key).recover();}
            catch(Bot.Problem e){if(e.issue==Bot.Issue.MISSING&&!h.data.has("creation"))return ()->p.missing(key);throw e;}
            return ()->{if(h==p.history){p.verified=true;p.apply();}p.status.setText(summary(h.data));};
        });
    }
    void cover(Dialog d,ImageView image,String key,JSONObject data){
        if(!d.isShowing()||p.closed||data.has("creation")||data.has("missing"))return;
        JSONObject cached=data.optJSONObject("cover");
        p.gallery.focus.execute(()->{
            if(!d.isShowing()||p.closed)return;
            try{
                JSONObject file=cached;
                Bot bot=p.bot();
                if(file==null){
                    History snapshot=new History(new JSONObject());
                    snapshot.sync(key,bot.get(key));file=snapshot.data.optJSONObject("cover");
                }
                if(file==null||!d.isShowing())return;
                String cache=p.scope+"|cover|"+file.getString("file_unique_id");
                Bitmap known=p.gallery.library.thumbs.get(cache);
                Bitmap tile=known!=null?known:Media.tile(bot.downloadSticker(file.getString("file_id"),file.getString("file_unique_id"),true));
                if(!p.closed)p.gallery.library.thumbs.put(cache,tile);
                p.ui(()->{if(d.isShowing())image.setImageBitmap(tile);});
            }catch(Exception e){p.plugin.telegram.add("Обложка · "+Transfer.reason(e));}
        });
    }

    void create(String from){
        source=from;
        if(source.isEmpty()&&p.selected.isEmpty()){p.status.setText("Сначала выберите стикеры");return;}
        if(!source.isEmpty())title=p.sets.optJSONObject(source).optString("title","");
        form("",false);
    }
    void restore(Transfer run){
        JSONObject data=run.data;
        String suffix="_by_"+data.optString("botName");
        prefix=run.name.substring(0,run.name.length()-suffix.length());
        source=data.optString("copy","");
        title=data.optString("title");
        if(!run.jobs.isEmpty())emoji=run.jobs.get(0).optString("emoji",emoji);
        if(Transfer.unfinished(data))reusable=data;
    }
    void form(String message,boolean taken){
        String bot=p.prefs.getString("username","");
        boolean copy=!source.isEmpty();
        LinearLayout body=p.column();
        AlertDialog dialog=sheet(copy?"Копия набора":"Новый набор",body);
        p.label(body,copy?"Оригинал сохранится в Telegram":"Выбрано · "+p.selected.size(),13).setTextColor(MUTED);
        EditText heading=p.input(body,title,"Название набора");
        p.label(body,"Короткое имя",13).setTextColor(MUTED);
        LinearLayout line=p.row(body);
        EditText address=p.input(line,prefix,"memes");
        address.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        address.setTextDirection(View.TEXT_DIRECTION_LTR);
        TextView suffix=p.label(line,"_by_"+bot,13);suffix.setTextColor(MUTED);
        suffix.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        suffix.setMaxWidth(p.a.getResources().getDisplayMetrics().widthPixels/2);
        TextView preview=p.label(body,"",14);preview.setTextColor(WHITE);
        preview.setTextDirection(View.TEXT_DIRECTION_LTR);preview.setTextIsSelectable(true);
        TextView error=p.label(body,message,14);error.setTextColor(PINK);
        LinearLayout variants=p.row(body);
        if(taken)for(String alt:Packs.suggestions(prefix,bot)){
            Button b=p.button(variants,alt,()->{address.setText(alt);address.setSelection(alt.length());});
            b.setSingleLine(true);b.setEllipsize(TextUtils.TruncateAt.END);style(b,BLACK,p.dp(12));
        }
        Runnable repaint=()->{
            String value=address.getText().toString();
            preview.setText(value.isEmpty()?"":new Packs.Address(value,bot).url);
            error.setVisibility(error.length()>0?View.VISIBLE:View.GONE);
        };
        repaint.run();
        address.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){
                variants.setVisibility(View.GONE);error.setText("");repaint.run();
            }
            public void afterTextChanged(Editable s){}
        });
        EditText face=copy?null:p.input(body,emoji,"Эмодзи");
        if(!copy&&reusable==null){
            Button clips=p.button(body,p.clipLabel(),()->{});
            clips.setOnClickListener(v->p.clipMenu(clips));
        }
        primary(body,copy?"Создать копию":"Создать набор",()->{
            prefix=address.getText().toString();title=heading.getText().toString().trim();
            if(face!=null)emoji=face.getText().toString().trim();
            Packs.Address target=new Packs.Address(prefix,bot);
            String displayed=preview.getText().toString();
            try{
                target.verify(bot,displayed);
                if(title.isEmpty()||title.length()>64)throw new Bot.Problem(400,"Название должно содержать от 1 до 64 символов");
                if(emoji.isEmpty())throw new Bot.Problem(400,"Укажите эмодзи");
            }catch(Bot.Problem e){error.setText(e.getMessage());error.setVisibility(View.VISIBLE);return;}
            dialog.dismiss();
            submit(target,displayed);
        });
        dialog.show();
    }
    void submit(Packs.Address address,String displayed){
        p.task("Проверяю адрес…",()->{
            String key=address.name;
            try{
                String username=p.prefs.getString("username","");
                address.verify(username,displayed);
                if(p.sets.has(p.existing(key))||Packs.lookup(p.bot(),key)!=null)
                    return ()->form("Адрес занят. Введите другой или выберите вариант",true);
                if(p.stop)return ()->form("",false);
                History h=new History(reusable==null?new JSONObject():reusable);
                Transfer run=p.transfer(h,key);
                run.draft(address,username,displayed,title);
                if(reusable!=null){
                    if(source.isEmpty())for(JSONObject j:run.jobs)j.put("emoji",emoji);
                    run.persist();
                }else if(!source.isEmpty())run.copy(source,p.bot().get(source),p.sets.getJSONObject(source),emoji);
                else run.start(p.ids(p.selected),emoji,ClipPolicy.read(p.prefs),p.report.scope);
                if(source.isEmpty())p.prefs.edit().putString("emoji",emoji).apply();
                return p.execute(run,this);
            }catch(Exception e){
                if(p.sets.has(key))throw e;
                return ()->form(Transfer.reason(e),false);
            }
        });
    }
    void result(Transfer run){
        int n=run.added;
        String unit=n%10==1&&n%100!=11?"стикер":n%10>=2&&n%10<=4&&(n%100<12||n%100>14)?"стикера":"стикеров";
        String headline=n>0?"Добавлено "+n+" "+unit:run.duplicates==run.jobs.size()?"Уже в наборе":"Экспорт завершён";
        LinearLayout body=p.column();
        p.label(body,run.data.optString("title")+" · "+run.h.count+" из 120",16);
        if(run.waiting>0)p.label(body,"Ещё проверяем · "+run.waiting,14);
        if(run.failed>0)p.label(body,"Пропущено · "+run.failed+"  "+Transfer.message(run.issue),14);
        if(n>0)p.label(body,"Telegram может отобразить изменения с задержкой",13).setTextColor(MUTED);
        AlertDialog dialog=Dark.menu(p.a).setTitle(headline).setView(body).create();
        primary(body,"Открыть в Telegram",()->{dialog.dismiss();p.link(run.name,false);});
        if(run.h.count>=History.LIMIT&&!p.selected.isEmpty())p.button(body,"Создать ещё один набор",()->{dialog.dismiss();new PacksView(p).create("");});
        p.button(body,"Готово",dialog::dismiss);
        dialog.show();
    }
}
