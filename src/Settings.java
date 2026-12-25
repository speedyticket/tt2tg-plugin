package dev.tt2tg;

import android.widget.*;
import static dev.tt2tg.Dark.*;

final class Settings {
    final Panel p;
    final Sheet s;
    final String[] modes={"Пропустить","Обрезать","Ускорить"};
    TextView emoji,duration;
    Settings(Panel p){this.p=p;s=new Sheet(p);}
    String botName(){
        String name=p.prefs.getString("username","");
        return name.isEmpty()?"Подключить":"@"+name;
    }
    void show(){
        s.page("Настройки",null);
        s.item(PLANE,"Telegram",botName(),true,this::telegram);
        emoji=s.item(FACE,"Эмодзи",p.prefs.getString("emoji","🙂"),true,this::face);
        s.toggle("Автовоспроизведение",p.gallery.autoplay,(button,value)->{
            p.gallery.autoplay=value;
            p.prefs.edit().putBoolean("autoplay",value).apply();
            p.gallery.noMotion.clear();
            if(!value)p.gallery.releaseMotion();
            p.gallery.schedule();
        });
        duration=s.item(VIDEO,"Длинные анимации",modes[ClipPolicy.read(p.prefs)],true,this::clips);
        s.link(SLIDERS,"Дополнительно",this::advanced);
        s.open();
    }
    void face(){
        s.page("Эмодзи",null);
        EditText field=p.input(s.body,emoji.getText().toString(),"Эмодзи");
        field.setSelectAllOnFocus(true);
        s.item(CHECK,"Сохранить",()->{
            String value=field.getText().toString().trim();
            if(value.isEmpty()){field.setError("Укажите эмодзи");return;}
            p.prefs.edit().putString("emoji",value).apply();
            emoji.setText(value);s.back();
        });
    }
    void clips(){
        s.page("Длинные анимации",null);s.info("Для стикеров длиннее трёх секунд");
        int selected=ClipPolicy.read(p.prefs);
        for(int i=0;i<modes.length;i++){
            int index=i;
            LinearLayout row=s.line(VIDEO,modes[i],WHITE);
            if(i==selected)s.icon(row,CHECK,PINK,44);
            s.tap(row,()->{
                ClipPolicy.select(p.prefs,index);duration.setText(modes[index]);s.back();
            });
        }
    }
    void telegram(){
        s.page("Telegram",null);
        if(p.owner!=0){
            String profile=p.prefs.getString("profile","").replaceFirst("^@[^ ]+ · ","").trim();
            s.item(PLANE,"Бот",botName(),false,null);
            s.item(USER,"Пользователь",profile.isEmpty()?String.valueOf(p.owner):profile,false,null);
            s.info(p.connected()?"Бот привязан":"Для подключения нужен токен");
            s.divider();
        }
        if(!p.connected())s.item(PLANE,"Подключить бота",()->s.exit(()->p.connect(true)));
        else s.item(REFRESH,"Проверить подключение",()->s.exit(()->p.task("Проверяю Telegram…",()->{
            String username=p.bot().check(true).getString("username");
            return ()->p.status.setText("Соединение установлено · @"+username);
        })));
        if(p.owner!=0){
            s.item(EDIT,"Сменить бота",()->s.exit(p::connect));
            s.danger(EXIT,"Отключить",()->s.confirm("Отключить Telegram?",
                "Токен будет удалён. История наборов сохранится для повторного подключения этого бота.",
                "Отключить",()->disconnect(false)));
        }
    }
    void disconnect(boolean wipe){
        p.plugin.bot=null;p.plugin.telegram.clear();p.plugin.lastExport="";
        android.content.SharedPreferences.Editor edit=p.prefs.edit();
        if(wipe)edit.clear();
        else for(String key:new String[]{"owner","bot","username","profile","sealed"})edit.remove(key);
        edit.apply();p.session();
        p.task("Отключаю Telegram…",()->{
            Vault.clear();
            if(wipe)p.gallery.library.clear();
            return ()->p.status.setText("Telegram отключён");
        });
    }
    void advanced(){
        s.page("Дополнительно",null);
        TextView size=s.item(STORAGE,"Хранилище и кэш","…",true,this::storage);
        p.gallery.focus.execute(()->{
            String value=android.text.format.Formatter.formatShortFileSize(p.a,p.gallery.library.files.used());
            p.ui(()->size.setText(value));
        });
        s.item(LOG,"Диагностика",()->s.exit(p::diagnose));
        s.link(USER,"Локальные данные",this::data);
        s.divider();
        s.item(INFO,"TT2TG",Release.VERSION,false,null);
    }
    void storage(){
        s.page("Хранилище и кэш",null);
        TextView disk=s.item(STORAGE,"На диске","…",false,null);
        p.gallery.focus.execute(()->{
            String value=android.text.format.Formatter.formatShortFileSize(p.a,p.gallery.library.files.used());
            p.ui(()->disk.setText(value));
        });
        s.item(PACK,"Миниатюры в памяти",android.text.format.Formatter.formatShortFileSize(p.a,p.gallery.library.thumbs.size()),false,null);
        s.item(TRASH,"Очистить кэш",()->s.confirm("Очистить кэш?",
            "Кэш всех аккаунтов и локальные копии для сверки будут удалены. История и наборы сохранятся.",
            "Очистить",()->p.task("Очистка…",()->{p.gallery.library.clear();return ()->p.status.setText("Кэш очищен");})));
    }
    void data(){
        s.page("Локальные данные",null);
        if(p.owner!=0)s.danger(REMOVE,"Сбросить историю",()->s.confirm("Сбросить историю?",
            "Будут удалены записи текущего бота, включая очередь и незавершённые сверки. Наборы останутся в Telegram.",
            "Сбросить",()->{p.prefs.edit().remove(p.scope).remove(p.scope+".last").apply();p.session();}));
        s.danger(TRASH,"Удалить данные TT2TG",()->s.confirm("Удалить локальные данные?",
            "Будут удалены токен, настройки, история, очереди и кэш всех аккаунтов. Наборы Telegram останутся.",
            "Удалить данные",()->disconnect(true)));
    }
}
