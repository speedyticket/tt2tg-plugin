package dev.tt2tg;

import android.app.*;
import static dev.tt2tg.Dark.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.text.InputType;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

final class Panel {
    final Main plugin;
    final Activity a;
    final SharedPreferences prefs;
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Gallery gallery;
    final List<Favourites> all=new ArrayList<>(), shown=new ArrayList<>(), selected=new ArrayList<>();
    final Map<String,String> formats=new HashMap<>();
    final Map<String,Integer> numbers=new HashMap<>();
    final Dialog dialog;
    volatile Report report=new Report();
    final ExecutorService classifier=Executors.newSingleThreadExecutor();
    volatile int scanId;
    final TextView status,count;
    final GridView grid;
    final Button cancel,send,toggle;
    final Map<String,Button> chips=new LinkedHashMap<>();
    final Tiles tiles=new Tiles();
    String name="";volatile String filter="Все";
    final TextView target;
    volatile boolean closed,stop,busy;
    JSONObject sets=new JSONObject();
    String scope,savedSets;
    long owner;
    History history;
    boolean verified;
    Editor editor;
    String linkedPack,returning;
    final Application.ActivityLifecycleCallbacks lifecycle=new Application.ActivityLifecycleCallbacks(){
        public void onActivityPaused(Activity activity){
            // Also handle switching apps from the recent apps screen, without a TT2TG link.
            if(activity!=a||closed)return;
            if(editor!=null)editor.returning=true;
            else returning=linkedPack==null?name:linkedPack;
            linkedPack=null;
        }
        public void onActivityResumed(Activity activity){if(activity==a)grid.post(Panel.this::resumeVisible);}
        public void onActivityCreated(Activity activity,android.os.Bundle state){}
        public void onActivityStarted(Activity activity){}
        public void onActivityStopped(Activity activity){}
        public void onActivityDestroyed(Activity activity){if(activity==a)release();}
        public void onActivitySaveInstanceState(Activity activity,android.os.Bundle state){}
    };

    void resumeVisible(){
        if(closed||busy)return;
        if(editor!=null){editor.resumeVisible();return;}
        if(returning==null||!dialog.getWindow().getDecorView().hasWindowFocus())return;
        String key=returning;returning=null;
        if(!connected()||!sets.has(key)||sets.optJSONObject(key).has("creation"))return;
        if(key.equals(name))sync(false);
        else task("Обновляю набор…",()->{
            transfer(new History(sets.getJSONObject(key)),key).recover();
            return ()->status.setText("Набор обновлён");
        });
    }

    Panel(Main plugin,Activity a,SharedPreferences prefs){
        this.plugin=plugin;this.a=a;this.prefs=prefs;
        LinearLayout root=column();
        root.setBackgroundColor(BLACK);
        LinearLayout header=row(root);
        count=label(header,"Стикеры",21);
        count.setTypeface(Typeface.DEFAULT_BOLD);
        icon(header,REFRESH,"Обновить",this::refresh);
        icon(header,SETTINGS,"Настройки",this::settings);
        icon(header,CLOSE,"Закрыть",this::close);
        LinearLayout picker=row(root);picker.setBackground(shape(GRAY,dp(14)));
        target=label(picker,"Мои наборы",15);
        target.setSingleLine();target.setEllipsize(android.text.TextUtils.TruncateAt.END);
        target.setPadding(dp(14),0,0,0);
        target.setOnClickListener(v->{if(!busy)guard(this::packs);});
        icon(picker,DOWN,"Выбрать набор",this::packs);
        LinearLayout tools=row(root);
        for(String title:new String[]{"Все","Новые","В наборе","Статика","Анимация"}){
            Button chip=button(tools,title,()->selectFilter(title));
            chip.setLayoutParams(new LinearLayout.LayoutParams(0,dp(36),title.length()+3));
            chip.setPadding(0,0,0,0);chip.setSingleLine(true);
            chip.setAutoSizeTextTypeUniformWithConfiguration(8,13,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            chips.put(title,chip);
        }
        grid=new GridView(a);
        grid.setNumColumns(4);grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        grid.setVerticalScrollBarEnabled(false);
        gallery=new Gallery(this);
        grid.setAdapter(tiles);
        grid.setOnItemClickListener((v,item,pos,id)->{
            if(busy)return;
            Favourites f=shown.get(pos);
            if(!selected.remove(f))selected.add(f);
            mark();
        });
        grid.setOnItemLongClickListener((v,item,pos,id)->{if(!busy)gallery.preview(shown.get(pos));return true;});
        root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        status=label(root,"",13);status.setTextColor(MUTED);status.setMaxLines(2);status.setEllipsize(android.text.TextUtils.TruncateAt.END);status.setVisibility(View.GONE);
        status.setOnClickListener(v->{if(!busy)diagnose();});
        status.addTextChangedListener(new android.text.TextWatcher(){
            final Runnable hide=()->status.setVisibility(View.GONE);
            public void beforeTextChanged(CharSequence s,int x,int y,int z){}
            public void afterTextChanged(android.text.Editable s){}
            public void onTextChanged(CharSequence s,int x,int y,int z){
                status.removeCallbacks(hide);status.setVisibility(s.length()>0?View.VISIBLE:View.GONE);
                if(!busy)status.postDelayed(hide,5000);
            }
        });
        LinearLayout actions=row(root);
        toggle=button(actions,"Выбрать все",()->{
            if(!selected.isEmpty())selected.clear();else selected.addAll(shown);
            mark();
        });
        toggle.setLayoutParams(new LinearLayout.LayoutParams(dp(94),dp(48)));
        style(toggle,BLACK,dp(12));
        icon(actions,SAVE,"Скачать оригиналы",()->runSelection(false));
        send=button(actions,"В Telegram",()->runSelection(true));
        style(send,PINK,dp(13));send.setTextSize(15);
        send.setLayoutParams(new LinearLayout.LayoutParams(0,dp(48),1));
        cancel=button(actions,"Стоп",()->{});
        cancel.setOnClickListener(v->{stop=true;status.setText("Завершаю текущую операцию…");});
        cancel.setVisibility(View.GONE);
        dialog=new Dialog(a,android.R.style.Theme_Material_NoActionBar){
            public void onWindowFocusChanged(boolean focus){
                super.onWindowFocusChanged(focus);
                if(focus)grid.post(Panel.this::resumeVisible);
            }
        };
        dialog.setContentView(root);
        Window window=dialog.getWindow();
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(BLACK));
        window.setStatusBarColor(BLACK);window.setNavigationBarColor(BLACK);
        if(android.os.Build.VERSION.SDK_INT>=30){
            window.setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,insets)->{
                Insets safe=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(safe.left+dp(12),safe.top+dp(6),safe.right+dp(12),safe.bottom+dp(10));
                return insets;
            });
        }
        dialog.setOnDismissListener(d->close());
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View v){}
            public void onViewDetachedFromWindow(View v){release();}
        });
        dialog.setCanceledOnTouchOutside(false);
    }
    void show(){
        dialog.show();
        dialog.getWindow().setLayout(-1,-1);
        session();
        a.registerActivityLifecycleCallbacks(lifecycle);
        watchNetwork();refresh();
    }
    void close(){
        release();
        if(dialog.isShowing())dialog.dismiss();
    }
    void release(){
        if(closed)return;
        a.unregisterActivityLifecycleCallbacks(lifecycle);
        if(editor!=null)editor.window.dismiss();
        closed=stop=true;worker.shutdownNow();classifier.shutdownNow();gallery.close();
        if(listener!=null)try{network.unregisterNetworkCallback(listener);}catch(RuntimeException ignored){}
        plugin.release(this);
    }
    int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    LinearLayout column(){
        LinearLayout v=new LinearLayout(a);v.setOrientation(LinearLayout.VERTICAL);
        v.setPadding(dp(12),dp(10),dp(12),dp(10));return v;
    }
    LinearLayout row(LinearLayout parent){
        LinearLayout v=new LinearLayout(a);v.setGravity(Gravity.CENTER_VERTICAL);parent.addView(v,new LinearLayout.LayoutParams(-1,-2));return v;
    }
    void icon(LinearLayout parent,int type,String description,Runnable click){
        Dark.Icon icon=new Dark.Icon(a,type,description);
        icon.setOnClickListener(v->{if(!closed && (!busy || type==CLOSE))guard(click);});
        parent.addView(icon,dp(44),dp(48));
    }
    void add(LinearLayout parent,View v){
        boolean row=parent.getOrientation()==LinearLayout.HORIZONTAL;
        parent.addView(v,new LinearLayout.LayoutParams(row?0:-1,-2,row?1:0));
    }
    TextView label(LinearLayout parent,String text,int size){
        TextView t=new TextView(a);t.setTextColor(WHITE);t.setText(text);t.setTextSize(size);t.setPadding(4,8,4,8);add(parent,t);return t;
    }
    Button button(LinearLayout parent,String text,Runnable action){
        Button b=new Button(a);style(b,GRAY,dp(12));b.setText(text);b.setTextSize(13);b.setAllCaps(false);
        b.setPadding(2,2,2,2);b.setOnClickListener(v->{if(!busy && !closed)guard(action);});
        add(parent,b);return b;
    }
    EditText input(LinearLayout p,String text,String hint){
        EditText e=new EditText(a);e.setTextColor(WHITE);e.setHintTextColor(MUTED);e.setBackgroundTintList(android.content.res.ColorStateList.valueOf(PINK));e.setSingleLine();e.setHint(hint);e.setText(text);add(p,e);return e;
    }
    void guard(Runnable action){try{action.run();}catch(Exception ignored){status.setText(Report.reason(ignored));}}
    void ui(Runnable action){
        a.runOnUiThread(()->{if(!closed && plugin.active && !a.isFinishing() && !a.isDestroyed())guard(action);});
    }
    void ask(String title,String message,View view,String ok,Runnable action){
        AlertDialog.Builder b=Dark.menu(a).setTitle(title).setNegativeButton("Отмена",null);
        if(message!=null)b.setMessage(message);
        if(view!=null){ScrollView scroll=new ScrollView(a);scroll.addView(view);b.setView(scroll);}
        if(action!=null)b.setPositiveButton(ok,(d,w)->{if(!closed && !busy)guard(action);});
        AlertDialog child=b.create();
        if(view!=null)child.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        child.show();
    }
    interface Job {Runnable execute()throws Exception;}
    void task(String text,Job job){
        if(busy||closed)return;
        busy=true;stop=false;send.setVisibility(View.GONE);cancel.setVisibility(View.VISIBLE);status.setText(text);
        worker.execute(()->{
            try {
                Runnable next=job.execute();
                ui(()->{finish();next.run();});
            }catch(Exception|LinkageError|OutOfMemoryError ex){
                String msg=ex instanceof Bot.Problem?ex.getMessage():Report.reason(ex);
                if(!(ex instanceof Bot.Problem))report.count("Операция · "+msg);
                ui(()->{finish();status.setText(msg);});
            }
        });
    }
    void finish(){
        busy=false;send.setVisibility(View.VISIBLE);cancel.setVisibility(View.GONE);status.setText("");mark();
        if(returning!=null||editor!=null&&editor.returning)grid.post(this::resumeVisible);
    }
    void refresh(){
        task("Читаю избранное…",()->{
            Report snapshot=new Report();snapshot.resumeAt=report.resumeAt;
            List<Favourites> list;
            try {list=Favourites.read(a.getApplicationContext().getClassLoader(),snapshot);}
            catch(Exception|LinkageError ex){
                snapshot.count(Report.reason(ex));
                return ()->{status.setText("Нет доступа к избранному · проверьте версию 47.9.3 и откройте ⭐");recover();};
            }
            snapshot.listMs=Report.ms(snapshot.start);
            Map<String,Favourites> byId=new HashMap<>();
            Map<String,String> ready=new HashMap<>();
            for(Favourites f:list){
                byId.put(f.id,f);
                String kind=gallery.library.kinds.get(f.key);if(kind!=null)ready.put(f.id,kind);
            }
            return ()->{
                int pos=grid.getFirstVisiblePosition();
                int top=grid.getChildCount()==0?0:grid.getChildAt(0).getTop();
                List<Favourites> previous=new ArrayList<>(selected);
                selected.clear();
                if(snapshot.scope.equals(report.scope))for(Favourites old:previous){
                    if(byId.containsKey(old.id))selected.add(byId.get(old.id));
                }
                report=snapshot;scanId++;gallery.reset();
                all.clear();all.addAll(list);
                formats.clear();formats.putAll(ready);apply();
                if(pos>=0&&pos<list.size())grid.setSelectionFromTop(pos,top);
                status.setText(list.isEmpty()?"Откройте ⭐ в TikTok, прокрутите и вернитесь":"");
                recover();
            };
        });
    }
    void mark(){
        numbers.clear();
        for(int i=0;i<selected.size();i++)numbers.put(selected.get(i).id,i+1);
        android.text.SpannableString head=new android.text.SpannableString("Стикеры  "+all.size());
        head.setSpan(new android.text.style.ForegroundColorSpan(MUTED),9,head.length(),0);
        head.setSpan(new android.text.style.RelativeSizeSpan(.72f),9,head.length(),0);
        count.setText(head);
        boolean resume=history!=null&&Transfer.unfinished(history.data);
        target.setText(history==null?"Мои наборы · Выбрать":history.data.optString("title",name)+"  ·  "+
            (history.data.has("missing")?"Не найден":history.data.has("creation")?"Создание":history.data.optString("count","—")+" / 120"));
        boolean deleting=filter.equals("В наборе");
        style(send,deleting?0xffba203e:PINK,dp(13));
        send.setText(deleting?"Удалить из набора":resume?"Продолжить экспорт":(history==null?"Создать набор":"Добавить")+
            (selected.isEmpty()?"":" · "+selected.size()));
        toggle.setText(selected.isEmpty()?"Выбрать все":"Снять");
        for(Map.Entry<String,Button> chip:chips.entrySet()){
            boolean active=filter.equals(chip.getKey());
            style(chip.getValue(),active?GRAY:BLACK,dp(17));
            chip.getValue().setTextColor(active?WHITE:MUTED);
        }
        tiles.notifyDataSetChanged();
    }
    void apply(){
        int pos=grid.getFirstVisiblePosition(),top=grid.getChildCount()==0?0:grid.getChildAt(0).getTop();
        shown.clear();
        for(Favourites f:all){
            boolean known=history!=null && history.known(f.id);
            if(filter.equals("Все") || (filter.equals("Новые")&&(history==null||history.automatic(f.id))) ||
                (filter.equals("В наборе")&&known&&!history.removed(f.id)) ||
                filter.equals(formats.get(f.id)))shown.add(f);
        }
        if(filter.equals("В наборе"))selected.retainAll(shown);
        mark();
        if(pos>0&&pos<shown.size())grid.setSelectionFromTop(pos,top);
    }
    void selectFilter(String title){
        if(!title.equals(filter)&&(filter.equals("В наборе")||title.equals("В наборе")))selected.clear();
        if(title.equals("В наборе")||title.equals("Новые")){
            if(name.isEmpty()){packs();return;}
            if(!verified||System.currentTimeMillis()-history.data.optLong("synced")>60000){filter=title;apply();sync(false);return;}
        }
        filter=title;apply();
        int scan=++scanId;
        if((title.equals("Статика")||title.equals("Анимация"))&&formats.size()<all.size()){
            Report current=report;
            List<Favourites> list=new ArrayList<>(all);
            status.setText("Определяю форматы…");
            classifier.execute(()->{
                Map<String,String> results=new HashMap<>();
                for(Favourites f:list){
                    if(current!=report||closed||scan!=scanId||!title.equals(filter))break;
                    try{
                        String kind=gallery.library.kinds.get(f.key);
                        if(kind==null)kind=Media.moving(gallery.library.original(f,current))?"Анимация":"Статика";
                        results.put(f.id,kind);
                    }catch(Exception e){if(current.resumeAt>System.currentTimeMillis())break;continue;}
                    if(results.size()%8==0){
                        Map<String,String> batch=new HashMap<>(results);
                        ui(()->{if(report==current&&scan==scanId&&title.equals(filter)){formats.putAll(batch);apply();}});
                    }
                }
                ui(()->{if(report==current&&scan==scanId){formats.putAll(results);if(title.equals(filter))apply();}});
            });
        }
    }
    final class Tiles extends BaseAdapter {
        public int getCount(){return shown.size();}
        public Object getItem(int i){return shown.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View recycled,ViewGroup parent){
            FrameLayout box=(FrameLayout)recycled;
            if(box==null){
                box=new FrameLayout(a);
                box.setLayoutParams(new AbsListView.LayoutParams(-1,Math.max(dp(56),parent.getWidth()/4-dp(2))));
                ImageView img=new ImageView(a);img.setPadding(dp(5),dp(5),dp(5),dp(5));box.addView(img,-1,-1);
                TextView badge=new TextView(a);badge.setTextColor(WHITE);badge.setGravity(Gravity.CENTER);
                badge.setTextSize(11);badge.setTypeface(Typeface.DEFAULT_BOLD);badge.setBackground(shape(PINK,dp(13)));
                box.addView(badge,new FrameLayout.LayoutParams(dp(26),dp(26),Gravity.END|Gravity.TOP));
                View loading=new View(a);loading.setBackground(shape(GRAY,dp(10)));
                box.addView(loading,new FrameLayout.LayoutParams(dp(32),dp(32),Gravity.CENTER));
                box.addView(new Dark.Icon(a,ERROR,"Не удалось загрузить"),new FrameLayout.LayoutParams(dp(34),dp(34),Gravity.CENTER));
            }
            Favourites f=shown.get(i);
            ImageView image=(ImageView)box.getChildAt(0);
            TextView badge=(TextView)box.getChildAt(1);
            Integer n=numbers.get(f.id);
            badge.setVisibility(n==null?View.GONE:View.VISIBLE);badge.setText(String.valueOf(n));
            image.setContentDescription("Стикер "+(i+1));
            gallery.bind(box,f);
            return box;
        }
    }
    void session(){
        int position=grid.getFirstVisiblePosition();
        int top=grid.getChildCount()==0?0:grid.getChildAt(0).getTop();
        owner=prefs.getLong("owner",0);
        scope="sets."+prefs.getLong("bot",0)+"."+owner;
        savedSets=prefs.getString(scope,"{}");
        try{sets=new JSONObject(savedSets);}catch(Exception e){sets=new JSONObject();}
        name=prefs.getString(scope+".last","");
        if(!sets.has(name)) name="";
        choose(name);
        if(position>=0&&position<shown.size())grid.setSelectionFromTop(position,top);
    }
    void choose(String set){
        if(filter.equals("В наборе"))selected.clear();
        name=set;verified=false;history=name.isEmpty()?null:new History(sets.optJSONObject(name));
        prefs.edit().putString(scope+".last",name).apply();

        if(set.isEmpty()&&(filter.equals("Новые")||filter.equals("В наборе")))filter="Все";
        apply();
    }
    void activate(String key,History h){
        if(filter.equals("В наборе")&&!key.equals(name))selected.clear();
        name=key;history=h;verified=h.data.has("synced");
        prefs.edit().putString(scope+".last",key).apply();apply();
    }
    void save()throws Exception{save(sets);}
    void save(JSONObject updated)throws Exception{
        synchronized(plugin){
            if(closed||!savedSets.equals(prefs.getString(scope,"{}")))
                throw new Bot.Problem(0,"История изменилась. Откройте плагин заново");
            String next=updated.toString();
            if(!prefs.edit().putString(scope,next).commit())throw new Bot.Problem(0,"Не удалось сохранить историю. Проверьте память");
            savedSets=next;sets=updated;
        }
    }
    synchronized Bot bot()throws Exception {
        if(plugin.bot==null){
            try{plugin.bot=new Bot(Vault.open(prefs.getString("sealed","")),plugin.telegram);}
            catch(Exception e){throw new Bot.Problem(0,"Подключите бота в настройках");}
        }
        return plugin.bot;
    }
    void open(String url){
        try{a.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}
        catch(Exception e){status.setText("Нет приложения для открытия ссылки");}
    }
    void clipMenu(Button button){
        Dark.menu(a).setTitle("Анимации длиннее 3 секунд")
            .setSingleChoiceItems(ClipPolicy.OPTIONS,ClipPolicy.read(prefs),(d,i)->{
                ClipPolicy.select(prefs,i);
                if(button!=null)button.setText(clipLabel());
                else status.setText(clipLabel());
                d.dismiss();
            }).show();
    }
    String clipLabel(){return "Дольше 3 с · "+ClipPolicy.OPTIONS[ClipPolicy.read(prefs)];}
    void settings(){
        String[] items={"Подключить или сменить бота","Эмодзи · "+prefs.getString("emoji","🙂"),
            "Наборы","Диагностика","Кэш и очистка","Сбросить историю","Отключить и удалить данные",
            "Проверить подключение","Автопроигрывание · "+(gallery.autoplay?"вкл":"выкл"),clipLabel()};
        Dark.menu(a).setTitle(owner==0?"TT2TG · 0.5.0":prefs.getString("profile","")+
            "\n"+owner+(plugin.bot==null&&!prefs.contains("sealed")?" · нужен токен":""))
            .setItems(items,(d,i)->guard(()->{
                switch(i){
                    case 0:connect();break;
                    case 1:
                        LinearLayout p=column();EditText e=input(p,prefs.getString("emoji","🙂"),"Эмодзи");
                        ask("Эмодзи по умолчанию",null,p,"Сохранить",()->{
                            if(e.length()>0)prefs.edit().putString("emoji",e.getText().toString()).apply();});break;
                    case 2:packs();break;
                    case 3:diagnose();break;
                    case 4:
                        task("Размер кэша…",()->{
                            long kb=gallery.library.files.used()/1024;
                            return ()->ask("Кэш TT2TG",kb+" КиБ на диске · "+gallery.library.thumbs.size()/1024+" КиБ в памяти. Очистить кэш всех аккаунтов?",null,"Очистить",()->
                                task("Очистка…",()->{gallery.library.clear();return ()->status.setText("Кэш очищен");}));
                        });break;
                    case 7:
                        if(plugin.bot==null&&!prefs.contains("sealed"))connect(true);
                        else task("Проверяю Telegram…",()->{
                            JSONObject me=bot().check(true);
                            return ()->status.setText("Соединение установлено · @"+me.optString("username"));
                        });
                        break;
                    case 9:clipMenu(null);break;
                    case 8:
                        gallery.autoplay=!gallery.autoplay;
                        prefs.edit().putBoolean("autoplay",gallery.autoplay).apply();
                        gallery.pause();gallery.noMotion.clear();gallery.schedule();
                        status.setText(gallery.autoplay?"Автопроигрывание включено":"Автопроигрывание выключено");break;
                    default:
                        ask(items[i],"Наборы в Telegram сохранятся. Локальные соответствия будут потеряны.",null,"Удалить",()->{
                            if(i==5){prefs.edit().remove(scope).apply();session();}
                            else {
                                plugin.bot=null;plugin.telegram.clear();plugin.lastExport="";prefs.edit().clear().apply();session();
                                task("Удаляю ключ…",()->{Vault.clear();return ()->status.setText("Telegram отключён");});
                            }
                        });
                }
            })).show();
    }
    void diagnose(){
        task("Проверяю кодеки…",()->{
            int enc=0;
            try{
                for(android.media.MediaCodecInfo info:new android.media.MediaCodecList(0).getCodecInfos())
                    if(info.isEncoder())for(String t:info.getSupportedTypes())if("video/x-vnd.on2.vp9".equals(t))enc++;
            }catch(RuntimeException e){enc=-1;}
            String text=plugin.lastExport+"\n"+plugin.telegram.summary()+"\n\n"+report.summary(all.size())+report.stats(gallery.library.files.used())+"\nAndroid API "+android.os.Build.VERSION.SDK_INT+" · VP9 "+enc;
            return ()->{
                LinearLayout p=column();
                label(p,text,14).setTextIsSelectable(true);
                ask("Диагностика",null,p,"Скопировать",()->{
                    ((ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE))
                        .setPrimaryClip(ClipData.newPlainText("TT2TG",text));
                    status.setText("Отчёт скопирован");
                });
            };
        });
    }
    void connect(){connect(false);}
    void connect(boolean probe){
        LinearLayout p=column();
        label(p,"Откройте @BotFather → /newbot. Выберите доступный адрес в BotFather. Используйте отдельного бота. Процесс мода имеет доступ к токену.",15);
        button(p,"Открыть BotFather",()->open("https://t.me/BotFather"));
        EditText token=input(p,"","Токен бота");
        token.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        token.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        token.setSaveEnabled(false);
        CheckBox remember=new CheckBox(a);remember.setTextColor(WHITE);remember.setButtonTintList(android.content.res.ColorStateList.valueOf(PINK));remember.setText("Сохранить через Android Keystore");add(p,remember);
        ask(probe?"Проверить подключение":"Подключить Telegram",null,p,"Проверить",()->{
            String key=Bot.clean(token.getText().toString());token.setText("");
            boolean persist=remember.isChecked();
            task("Проверяю бота…",()->{
                Bot client=new Bot(key,plugin.telegram);
                JSONObject me=client.check(probe);
                String username=me.getString("username");
                String code=Bot.randomCode();
                long expires=android.os.SystemClock.elapsedRealtime()+300000;
                return ()->ask(me.optString("first_name")+" · @"+username,
                    "Проверка пройдена. Нажмите Start в Telegram и вернитесь сюда в течение пяти минут.",null,"Открыть",()->{
                        open(Bot.start(username,code));
                        ask("Подтверждение","После запуска бота проверьте код.",null,"Проверить",()->
                            task("Ищу код…",()->{
                                JSONArray updates=(JSONArray)client.request("getUpdates",Bot.args("timeout",4,"limit",100),null);
                                JSONObject user=Bot.owner(updates,code,android.os.SystemClock.elapsedRealtime(),expires);
                                if(user==null){
                                    plugin.telegram.add("Привязка · нет действующего кода в личном чате");
                                    throw new Bot.Problem(0,"Код отсутствует или истёк. Подключите бота заново");
                                }
                                long id=user.getLong("id");
                                String profile="@"+username+" · "+user.optString("first_name")+" "+user.optString("last_name");
                                return ()->ask("Ваш аккаунт?",profile+"\nTelegram ID "+id,null,"Подключить",()->
                                    task("Сохраняю…",()->{
                                        SharedPreferences.Editor edit=prefs.edit().putLong("owner",id).putLong("bot",me.getLong("id"))
                                            .putString("username",username).putString("profile",profile).remove("sealed");
                                        if(persist)edit.putString("sealed",Vault.seal(key));
                                        if(!edit.commit())throw new java.io.IOException();
                                        plugin.telegram.add("Привязка · подтверждена");
                                        return ()->{plugin.bot=client;session();status.setText("Подключён "+profile);recover();};
                                    }));
                            }));
                    });
            });
        });
    }
    String existing(String key){
        for(Iterator<String> it=sets.keys();it.hasNext();){
            String candidate=it.next();
            if(candidate.equalsIgnoreCase(key))return candidate;
        }
        return key;
    }
    String details(JSONObject data,String key){
        long time=data.optLong("synced");
        String when=time==0?"ещё не обновлялся":java.text.DateFormat.getDateTimeInstance(
            java.text.DateFormat.SHORT,java.text.DateFormat.MEDIUM).format(new Date(time));
        return data.optString("title",key)+"\n"+key+"\n"+data.optString("count","—")+" / "+History.LIMIT+
            "\nОбновление · "+when+(data.has("pending")?"\nЕсть неподтверждённое добавление":"");
    }
    void forget(String key,String reason,Runnable next){
        JSONObject data=sets.optJSONObject(key);
        if(data==null)return;
        ask("Убрать только из TT2TG?",reason+details(data,key)+
            "\nЛокальная история этого набора будет удалена. Состав в Telegram и адрес не изменятся."+
            (data.has("pending")?" Сначала проверьте незавершённое добавление в Telegram.":""),
            null,"Убрать запись",()->task("Удаляю запись…",()->{
                save(Packs.without(sets,key));
                return ()->{
                    if(name.equals(key))choose("");
                    status.setText("Запись убрана из TT2TG");
                    if(next!=null)next.run();
                };
            }));
    }
    void missing(String key){
        if(key.equals(name)){verified=false;apply();}
        forget(key,"Telegram не нашёл этот набор. Возможно, он уже удалён.\n",null);
    }
    void deletePack(String key){
        task("Проверяю набор…",()->{
            Packs.Deletion target;
            try{target=new Packs.Deletion(bot(),key,prefs.getString("username",""));}
            catch(Bot.Problem e){
                if(e.issue==Bot.Issue.MISSING)return ()->missing(key);
                throw e;
            }
            if(stop)return ()->{};
            return ()->ask("Удалить набор из Telegram?",target.title+"\n"+target.key+"\nСтикеров · "+target.count+
                "\n\nНабор будет удалён для всех. Отменить удаление нельзя. Telegram может не освободить адрес.",
                null,"Удалить для всех",()->task("Удаляю набор…",()->{
                    JSONObject remaining=Packs.without(sets,key);
                    if(stop||closed)return ()->{};
                    try{target.confirm(bot(),name);}
                    catch(Bot.Problem e){
                        if(e.issue==Bot.Issue.MISSING)return ()->missing(key);
                        return ()->ask("Удаление не подтверждено",e.getMessage()+
                            "\nЗапись сохранена. Проверьте состав перед повтором.",null,"Обновить",()->sync(false,true));
                    }
                    try{save(remaining);}
                    catch(Exception e){
                        return ()->ask("Набор удалён в Telegram","Не удалось сохранить список. Уберите запись из TT2TG после перезапуска.",null,null,null);
                    }
                    return ()->{choose("");status.setText("Набор удалён из Telegram и TT2TG");};
                }));
        });
    }
    void packMenu(){
        LinearLayout p=column();
        label(p,details(history.data,name),16);
        ScrollView scroll=new ScrollView(a);scroll.addView(p);
        AlertDialog d=Dark.menu(a).setView(scroll).setNegativeButton("Закрыть",null).create();
        button(p,"Стикеры",()->{d.dismiss();new ServerView(this).show();}).setTextColor(PINK);
        button(p,"Создать копию",()->{d.dismiss();new PacksView(this).create(name);});
        button(p,"Обновить",()->{d.dismiss();sync(false,true);});
        button(p,"Открыть в Telegram",()->{d.dismiss();link(name,false);});
        if(history.needsReview()){
            int n=history.reviews().size()+(history.data.has("pending")?1:0);
            button(p,"Сверить вручную · "+n,()->{d.dismiss();new ServerView(this).review();});
        }
        button(p,"Выбрать новые",()->{d.dismiss();sync(true);});
        button(p,"Скопировать ссылку",()->link(name,true));
        for(Favourites f:all)if(history.legacy(f.id)){
            button(p,"Сверить историю 0.3.0",()->{
                d.dismiss();
                List<Favourites> old=new ArrayList<>();
                for(Favourites item:all)if(history.legacy(item.id))old.add(item);
                ask("Сверить историю",name+"\nФайлов из старой истории · "+old.size()+
                    ". TT2TG загрузит их в Telegram для сравнения без добавления в набор. Текущее выделение заменится. "+clipLabel(),
                    null,"Сверить",()->{
                        selected.clear();selected.addAll(old);filter="Все";apply();
                        int mode=ClipPolicy.read(prefs);
                        task("Сверяю историю…",()->{
                            return audit(old,mode);
                        });
                    });
            });
            break;
        }
        String key=name;
        button(p,"Убрать из TT2TG",()->{d.dismiss();forget(key,"",null);});
        button(p,"Удалить из Telegram",()->{d.dismiss();deletePack(key);}).setTextColor(PINK);
        d.show();
    }
    void packs(){
        if(!connected()){connect();return;}
        new PacksView(this).show();
    }
    void attachPack(String key){
        task("Проверяю набор…",()->{
            JSONObject data=sets.optJSONObject(key);
            History h=new History(data==null?new JSONObject():data);
            transfer(h,key).recover();
            return ()->{activate(key,h);};
        });
    }
    void link(String set,boolean copy){
        String url="https://t.me/addstickers/"+set;
        if(copy)((ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("TT2TG",url));
        else {
            if(editor==null)linkedPack=set;
            open(url);
            grid.postDelayed(()->{if(set.equals(linkedPack))linkedPack=null;},3000);
        }
    }
    void sync(boolean select){sync(select,false);}
    void sync(boolean select,boolean showPack){
        if(name.isEmpty()){status.setText("Выберите существующий набор");return;}
        if(!connected()){connect();return;}
        if("draft".equals(history.data.optString("creation"))){status.setText("Продолжите создание набора");return;}
        task("Обновляю набор…",()->{
            Transfer run=transfer(history,name);
            try{run.recover();}
            catch(Bot.Problem e){
                if(e.issue==Bot.Issue.MISSING&&!history.data.has("creation"))return ()->missing(name);
                throw e;
            }
            return ()->{
                verified=true;
                selected.removeIf(f->run.finished.contains(f.id));
                if(select){
                    selected.clear();filter="Все";
                    for(Favourites f:all)if(history.automatic(f.id))selected.add(f);
                }
                apply();
                if(showPack)packMenu();
            };
        });
    }
    void convert(Favourites f){convert(f,0);}
    void convert(Favourites f,int mode){
        task("Тест WebM…",()->{
            byte[] raw=gallery.library.original(f,report);
            if(!Media.moving(raw))return ()->status.setText("Выберите анимацию");
            try{
                byte[] webm=Motion.convert(raw,report,mode);
                return ()->ask("Тест WebM",report.conversion,null,"Сохранить",()->
                    task("Сохраняю WebM…",()->{
                        Uri uri=Media.save(a,f.id,webm);
                        return ()->ask("WebM сохранён","Загрузки → TT2TG",null,"Открыть",()->
                            a.startActivity(new Intent(Intent.ACTION_VIEW,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)));
                    }));
            }catch(Motion.LongClip e){
                return ()->Dark.menu(a).setTitle("Анимация длиннее 3 секунд")
                    .setItems(new String[]{"Первые 3 секунды","Ускорить до 3 секунд"},(d,i)->convert(f,i+1)).show();
            }catch(Exception e){return ()->ask("Тест WebM",report.conversion,null,null,null);}
        });
    }
    void removeSelected(){
        if(history==null||selected.isEmpty()||!shown.containsAll(selected)){
            status.setText("Выберите стикеры в наборе");return;
        }
        String key=name;
        History target=history;
        Set<String> ids=new LinkedHashSet<>();
        for(Favourites f:selected){
            String uid=target.data.optString("verifiedId:"+f.id);
            if(!target.present(uid)){sync(false);return;}
            ids.add(uid);
        }
        String title=target.data.optString("title",key);
        List<String> before=target.order();
        if(ids.size()>=before.size()){status.setText("Оставьте хотя бы один стикер в наборе");return;}
        Editor.ask(this,title,ids.size(),()->{
            if(history!=target||!key.equals(name)||!filter.equals("В наборе")||!shown.containsAll(selected))return;
            task("Удаляю…",()->{
                PackEdit edit=new PackEdit(transfer(target,key));
                String result;
                try{result=edit.delete(title,before,ids);}
                catch(Exception e){result=Transfer.message(Transfer.reason(e));}
                String text=result;
                return ()->{apply();status.setText(text);};
            });
        });
    }
    void runSelection(boolean telegram){
        if(telegram&&filter.equals("В наборе")){removeSelected();return;}
        if(telegram&&history!=null&&Transfer.unfinished(history.data)){resume();return;}
        if(selected.isEmpty()){status.setText("Сначала выберите стикеры");return;}
        List<Favourites> batch=new ArrayList<>(selected);
        if(!telegram){
            ask("Скачать оригиналы",batch.size()+" шт. · Download/TT2TG",null,"Скачать",()->
                task("Скачиваю…",()->download(batch)));
        }else if(!connected())connect();
        else if(name.isEmpty())new PacksView(this).create("");
        else if(history.data.has("creation"))sync(false);
        else task("Добавляю стикеры…",()->{
            Transfer run=transfer(history,name);
            run.start(ids(batch),prefs.getString("emoji","🙂"),ClipPolicy.read(prefs),report.scope);
            return execute(run,null);
        });
    }
    boolean connected(){return owner!=0&&(plugin.bot!=null||prefs.contains("sealed"));}
    List<String> ids(List<Favourites> batch){
        List<String> ids=new ArrayList<>();
        for(Favourites f:batch)ids.add(f.id);
        return ids;
    }
    void resume(){
        if(!connected()){connect();return;}
        if(history==null)return;
        task("Продолжаю экспорт…",()->{
            Transfer run=transfer(history,name);
            if(run.draft()&&Packs.lookup(bot(),name)!=null){
                run.rejected=new Bot.Problem(400,"Адрес занят",Bot.Issue.OCCUPIED);
                return conflict(run,null);
            }
            return execute(run,null);
        });
    }
    Transfer transfer(History h,String key)throws Exception{
        Map<String,Favourites> lookup=new HashMap<>();
        for(Favourites f:all)lookup.put(f.id,f);
        return new Transfer(bot(),h,owner,key,new Transfer.Hooks(){
            public void save()throws Exception{sets.put(key,h.data);Panel.this.save();}
            public boolean stop(){return stop||closed||Thread.currentThread().isInterrupted();}
            public void progress(String phase,int i,int total){
                ui(()->{
                    String progress=phase+(total==0?"…":" · "+i+" / "+total);
                    status.setText(progress);if(editor!=null)editor.note.setText(progress);
                });
            }
            public byte[] original(String id)throws Exception{
                Favourites item=lookup.get(id);
                if(item==null||!report.scope.equals(h.data.optString("account",report.scope)))
                    throw new Bot.Problem(0,"Откройте избранное в исходном аккаунте TikTok и обновите список");
                return gallery.library.original(item,report);
            }
            public byte[] convert(String id,byte[] raw,int mode)throws Exception{
                boolean video=Media.moving(raw);
                ui(()->formats.put(id,video?"Анимация":"Статика"));
                return video?Motion.convert(raw,report,mode):Media.sticker(raw);
            }
        });
    }
    Runnable conflict(Transfer run,PacksView form)throws Exception{
        PacksView draft=form==null?new PacksView(this):form;
        draft.restore(run);
        if(sets.has(run.name))save(Packs.without(sets,run.name));
        return ()->{
            if(name.equals(run.name))choose("");
            draft.form(Transfer.message(run.rejected.getMessage()),run.rejected.issue==Bot.Issue.OCCUPIED);
        };
    }
    Runnable execute(Transfer run,PacksView form)throws Exception{
        try{run.run();}
        catch(Exception e){
            if(run.rejected!=null)return conflict(run,form);
            if(e instanceof Bot.Problem&&((Bot.Problem)e).issue==Bot.Issue.MISSING&&!run.data.has("creation"))
                return ()->missing(run.name);
            String message=Transfer.message(Transfer.reason(e));
            return ()->{
                if(sets.has(run.name))choose(run.name);
                status.setText(message+(Transfer.unfinished(run.data)?" · Можно продолжить":""));
            };
        }finally{plugin.lastExport=run.diagnostics();}
        if(run.draft()&&!Transfer.unfinished(run.data)){
            run.rejected=new Bot.Problem(400,run.issue.isEmpty()?"Нет подходящих файлов":run.issue);
            return conflict(run,form);
        }
        return ()->{
            activate(run.name,run.h);
            selected.removeIf(f->run.finished.contains(f.id));
            apply();
            if(stop){status.setText("Остановлено · прогресс сохранён");return;}
            if(run.data.has("creation")){status.setText("Проверим создание при следующем обновлении");return;}
            new PacksView(this).result(run);
        };
    }
    Runnable audit(List<Favourites> old,int mode)throws Exception{
        Transfer run=transfer(history,name);
        run.recover();
        int n=0;
        for(Favourites item:old){
            if(stop)break;
            progress(++n,old.size());
            if(!history.legacy(item.id)||history.review(item.id)!=null)continue;
            try{
                byte[] raw=gallery.library.original(item,report);
                String hash=Media.hash(raw);
                JSONObject upload=bot().upload(owner,run.hooks.convert(item.id,raw,mode));
                String uid=History.identifier(upload,"file_unique_id");
                if(history.contains(uid,History.identifier(upload,"file_id")))history.record(item.id,hash,uid);
            }catch(Bot.Problem e){if(e.code!=400)throw e;}
            catch(Exception e){report.count(Report.reason(e));}
        }
        save();
        return ()->{selected.removeIf(f->history.known(f.id)&&!history.removed(f.id));apply();status.setText("Проверка истории завершена");};
    }
    android.net.ConnectivityManager network;
    android.net.ConnectivityManager.NetworkCallback listener;
    long lastRecovery;
    void watchNetwork(){
        try{
            network=a.getSystemService(android.net.ConnectivityManager.class);
            listener=new android.net.ConnectivityManager.NetworkCallback(){
                public void onAvailable(android.net.Network n){
                    ui(()->grid.postDelayed(()->{if(!closed&&!busy&&dialog.getWindow().getDecorView().hasWindowFocus()&&System.currentTimeMillis()-lastRecovery>15000)recover();},1500));
                }
            };
            network.registerDefaultNetworkCallback(listener);
        }catch(RuntimeException ignored){listener=null;}
    }
    void recover(){
        if(closed||busy||!connected())return;
        lastRecovery=System.currentTimeMillis();
        List<String> pending=new ArrayList<>();
        for(Iterator<String> it=sets.keys();it.hasNext();){
            String key=it.next();
            JSONObject data=sets.optJSONObject(key);
            if(data!=null&&(key.equals(name)||data.has("editing")||new History(data).needsReview()||data.has("queue")||data.has("creation"))&&
                !"draft".equals(data.optString("creation")))pending.add(key);
        }
        if(pending.isEmpty())return;
        task("Обновляю наборы…",()->{
            Set<String> done=new HashSet<>();
            for(String key:pending){
                if(stop)break;
                try{
                    History h=key.equals(name)?history:new History(sets.getJSONObject(key));
                    Transfer run=transfer(h,key);
                    run.recover();
                    if(h==history){done.addAll(run.finished);verified=h.data.has("synced");}
                }catch(Exception e){
                    if(key.equals(name)&&history.data.has("missing"))verified=false;
                    plugin.telegram.add("Обновление · "+Transfer.reason(e));
                }
            }
            return ()->{selected.removeIf(f->done.contains(f.id));apply();if(history!=null&&history.data.has("missing"))status.setText("Telegram не нашёл набор");};
        });
    }
    void progress(int index,int total){ui(()->status.setText("Обработка "+index+" / "+total));}
    Runnable download(List<Favourites> batch){
        List<Favourites> saved=new ArrayList<>();Uri lastFile=null;
        int index=0;String last="";
        for(Favourites f:batch){
            if(stop)break;
            progress(++index,batch.size());
            try{
                byte[] raw=gallery.library.original(f,report);
                if(stop)break;
                lastFile=Media.save(a,f.id,raw);saved.add(f);
                String type=Media.moving(raw)?"Анимация":"Статика";
                ui(()->formats.put(f.id,type));
            }catch(Exception ex){last=Report.reason(ex);report.count("Сохранение · "+last);}
        }
        String report="Сохранено "+saved.size()+" из "+batch.size()+" · Download/TT2TG"+(last.isEmpty()?"":" · "+last);
        Uri file=lastFile;
        return ()->{selected.removeAll(saved);mark();status.setText(report);if(file!=null)ask("Оригиналы",report,null,"Открыть последний",()->
            a.startActivity(new Intent(Intent.ACTION_VIEW,file).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)));};
    }
}
