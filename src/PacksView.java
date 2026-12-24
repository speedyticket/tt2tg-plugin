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
        LinearLayout body=p.column();
        AlertDialog d=sheet("Мои наборы",body);
        List<String> keys=new ArrayList<>();
        for(Iterator<String> it=p.sets.keys();it.hasNext();)keys.add(it.next());
        keys.sort(Comparator.comparingInt(k->k.equals(p.name)?0:1));
        for(String key:keys){
            JSONObject data=p.sets.optJSONObject(key);
            boolean active=key.equals(p.name);
            boolean creating=data.has("creation"),resume=Transfer.unfinished(data);
            LinearLayout card=p.column();
            card.setBackground(shape(BLACK,p.dp(16)));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=p.dp(10);body.addView(card,lp);
            LinearLayout top=p.row(card);
            ImageView image=new ImageView(p.a);top.addView(image,p.dp(46),p.dp(46));
            image.setBackground(shape(GRAY,p.dp(12)));
            TextView label=p.label(top,data.optString("title",key),16);
            label.setPadding(p.dp(10),0,0,0);label.setMaxLines(2);label.setEllipsize(TextUtils.TruncateAt.END);
            if(!creating)p.icon(top,MORE,"Действия с набором",()->{d.dismiss();p.choose(key);p.packMenu();});
            else if(data.has("synced")&&new History(data).needsReview())
                p.icon(top,MORE,"Сверить",()->{d.dismiss();p.choose(key);new ServerView(p).review();});
            else p.icon(top,MORE,"Убрать запись",()->{d.dismiss();p.forget(key,"",null);});
            p.label(card,(active?"Активный · ":"")+(data.has("missing")?"Не найден":creating?"Создание":data.optString("count","—")+" из 120")+
                (resume?" · Есть очередь":""),13).setTextColor(active?PINK:MUTED);
            LinearLayout actions=p.row(card);
            if(resume)p.button(actions,"Продолжить",()->{d.dismiss();p.choose(key);p.resume();}).setTextColor(PINK);
            else if(creating)p.button(actions,"Обновить",()->{d.dismiss();p.choose(key);p.sync(false);});
            else if(!active)p.button(actions,"Выбрать",()->{d.dismiss();p.choose(key);p.sync(false);}).setTextColor(PINK);
            if(!creating){
                p.button(actions,"Стикеры",()->{d.dismiss();new ServerView(p,key).show();});
                p.button(actions,"Telegram",()->{d.dismiss();p.link(key,false);});
            }
            d.getWindow().getDecorView().post(()->cover(d,image,key,data));
        }
        primary(body,"Создать набор",()->{d.dismiss();create("");});
        p.button(body,"Подключить по ссылке",()->{
            d.dismiss();
            LinearLayout form=p.column();
            EditText link=p.input(form,"","https://t.me/addstickers/…");
            p.ask("Набор этого бота",null,form,"Подключить",()->{
                String bot=p.prefs.getString("username","");
                String key=p.existing(Packs.address(link.getText().toString(),bot));
                if(!Bot.validName(key,bot)){p.status.setText("Проверьте ссылку и бота");return;}
                p.attachPack(key);
            });
        });
        d.show();
    }

    void cover(Dialog d,ImageView image,String key,JSONObject data){
        if(!d.isShowing()||p.closed||data.has("creation")||data.has("missing"))return;
        JSONObject cached=data.optJSONObject("cover");
        p.classifier.execute(()->{
            if(!d.isShowing()||p.closed)return;
            try{
                JSONObject file=cached;
                Bot bot=p.bot();
                if(file==null){
                    History snapshot=new History(new JSONObject());
                    snapshot.sync(key,bot.get(key));file=snapshot.data.optJSONObject("cover");
                }
                if(file==null||!d.isShowing())return;
                Bitmap tile=Media.tile(bot.downloadSticker(file.getString("file_id"),file.getString("file_unique_id"),true));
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
