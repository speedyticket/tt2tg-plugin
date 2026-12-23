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
    String nextTitle="";
    volatile boolean closed,stop,busy;
    JSONObject sets=new JSONObject();
    String scope;
    long owner;
    History history;
    boolean verified;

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
        icon(actions,PACK,"Наборы Telegram",this::packs);
        icon(actions,SAVE,"Скачать оригиналы",()->runSelection(false));
        send=button(actions,"В Telegram",()->runSelection(true));
        style(send,PINK,dp(13));send.setTextSize(15);
        send.setLayoutParams(new LinearLayout.LayoutParams(0,dp(48),1));
        cancel=button(actions,"Стоп",()->{});
        cancel.setOnClickListener(v->{stop=true;status.setText("Завершаю текущую операцию…");});
        cancel.setVisibility(View.GONE);
        dialog=new Dialog(a,android.R.style.Theme_Material_NoActionBar);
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
        refresh();
    }
    void close(){
        release();
        if(dialog.isShowing())dialog.dismiss();
    }
    void release(){
        if(closed)return;
        closed=stop=true;worker.shutdownNow();classifier.shutdownNow();gallery.close();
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
    void finish(){busy=false;send.setVisibility(View.VISIBLE);cancel.setVisibility(View.GONE);status.setText("");}
    void refresh(){
        task("Читаю избранное…",()->{
            Report snapshot=new Report();snapshot.resumeAt=report.resumeAt;
            List<Favourites> list;
            try {list=Favourites.read(a.getApplicationContext().getClassLoader(),snapshot);}
            catch(Exception|LinkageError ex){snapshot.count(Report.reason(ex));throw new Bot.Problem(0,"Нет доступа к избранному · проверьте версию 47.9.3 и откройте ⭐");}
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
                all.clear();all.addAll(list);filter="Все";verified=false;
                formats.clear();formats.putAll(ready);apply();
                if(pos>=0&&pos<list.size())grid.setSelectionFromTop(pos,top);
                status.setText(list.isEmpty()?"Откройте ⭐ в TikTok, прокрутите и вернитесь":"");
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
        send.setText(selected.isEmpty()?"В Telegram":"В Telegram · "+selected.size());
        toggle.setText(selected.isEmpty()?"Выбрать все":"Снять");
        for(Map.Entry<String,Button> chip:chips.entrySet()){
            boolean active=filter.equals(chip.getKey());
            style(chip.getValue(),active?GRAY:BLACK,dp(17));
            chip.getValue().setTextColor(active?WHITE:MUTED);
        }
        tiles.notifyDataSetChanged();
    }
    void apply(){
        shown.clear();
        for(Favourites f:all){
            boolean known=history!=null && history.known(f.id);
            if(filter.equals("Все") || (filter.equals("Новые")&&!known) ||
                (filter.equals("В наборе")&&known&&!history.removed(f.id)) ||
                filter.equals(formats.get(f.id)))shown.add(f);
        }
        mark();
    }
    void selectFilter(String title){
        if(title.equals("В наборе")||title.equals("Новые")){
            if(name.isEmpty()){packs();return;}
            if(!verified){filter=title;sync(false);return;}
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
        String oldFilter=filter;
        owner=prefs.getLong("owner",0);
        scope="sets."+prefs.getLong("bot",0)+"."+owner;
        try{sets=new JSONObject(prefs.getString(scope,"{}"));}catch(Exception e){sets=new JSONObject();}
        name=prefs.getString(scope+".last","");
        if(!sets.has(name)) name="";
        choose(name);
        if(oldFilter.equals("Анимация")||oldFilter.equals("Статика")){
            filter=oldFilter;apply();
        }
        if(position>=0&&position<shown.size())grid.setSelectionFromTop(position,top);
    }
    void choose(String set){
        name=set;verified=false;history=name.isEmpty()?null:new History(sets.optJSONObject(name));
        prefs.edit().putString(scope+".last",name).apply();

        filter="Все";apply();
    }
    void save()throws Exception{
        if(!prefs.edit().putString(scope,sets.toString()).commit())throw new Bot.Problem(0,"Не удалось сохранить историю. Проверьте память");
    }
    Bot bot()throws Exception {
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
    void settings(){
        String[] items={"Подключить или сменить бота","Эмодзи · "+prefs.getString("emoji","🙂"),
            "Наборы","Диагностика","Кэш и очистка","Сбросить историю","Отключить и удалить данные",
            "Проверить подключение","Автопроигрывание · "+(gallery.autoplay?"вкл":"выкл")};
        Dark.menu(a).setTitle(owner==0?"TT2TG · 0.3.0":prefs.getString("profile","")+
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
                    case 8:
                        gallery.autoplay=!gallery.autoplay;
                        prefs.edit().putBoolean("autoplay",gallery.autoplay).apply();
                        gallery.pause();gallery.noMotion.clear();gallery.schedule();
                        status.setText(gallery.autoplay?"Автопроигрывание включено":"Автопроигрывание выключено");break;
                    default:
                        ask(items[i],"Наборы в Telegram сохранятся. Локальные соответствия будут потеряны.",null,"Удалить",()->{
                            if(i==5){prefs.edit().remove(scope).apply();session();}
                            else {
                                plugin.bot=null;plugin.telegram.clear();prefs.edit().clear().apply();session();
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
            String text=plugin.telegram.summary()+"\n\n"+report.summary(all.size())+report.stats(gallery.library.files.used())+"\nAndroid API "+android.os.Build.VERSION.SDK_INT+" · VP9 "+enc;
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
                                        return ()->{plugin.bot=client;session();status.setText("Подключён "+profile);};
                                    }));
                            }));
                    });
            });
        });
    }
    void packs(){
        if(owner==0){connect();return;}
        List<String> options=new ArrayList<>(Arrays.asList("Новый набор","Подключить по ссылке"));
        List<String> ids=new ArrayList<>();
        for(Iterator<String> it=sets.keys();it.hasNext();){
            String key=it.next();ids.add(key);options.add(sets.optJSONObject(key).optString("title",key)+"\n"+key);
        }
        Dark.menu(a).setTitle("Мои наборы").setItems(options.toArray(new String[0]),(d,i)->guard(()->{
            if(i==0){nextTitle="";choose("");runSelection(true);}
            else if(i==1){
                LinearLayout p=column();EditText link=input(p,"","https://t.me/addstickers/…");
                ask("Набор этого бота","Соответствия исходникам могут быть потеряны. Проверьте набор вручную.",p,"Проверить",()->{
                    String key=link.getText().toString().trim().replace("https://t.me/addstickers/","");
                    if(!Bot.validName(key,prefs.getString("username",""))){status.setText("Проверьте ссылку и владельца бота");return;}
                    task("Проверяю набор…",()->{
                        JSONObject data=sets.optJSONObject(key);
                        History h=new History(data==null?new JSONObject():data);
                        h.sync(bot().get(key));sets.put(key,h.data);save();
                        return ()->{choose(key);history=h;verified=true;};
                    });
                });
            } else {
                choose(ids.get(i-2));
                Dark.menu(a).setTitle(history.data.optString("title",name)).setItems(
                    new String[]{"Выбрать новые","Обновить состав","Открыть","Скопировать ссылку"},(x,j)->{
                        if(j<2)sync(j==0);else link(name,j==3);
                    }).show();
            }
        })).show();
    }
    void link(String set,boolean copy){
        String url="https://t.me/addstickers/"+set;
        if(copy)((ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("TT2TG",url));
        else open(url);
    }
    void sync(boolean select){
        if(name.isEmpty()){status.setText("Выберите существующий набор");return;}
        task("Сверяю состав…",()->{
            history.sync(bot().get(name));boolean certain=history.reconcile();save();
            return ()->{
                verified=true;
                if(select){selected.clear();for(Favourites f:all)if(!history.known(f.id))selected.add(f);}
                apply();
                status.setText(certain?"В наборе "+history.live.size()+" из 120 · удалённые исключены":"Осталась неподтверждённая операция. Сверьте набор");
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
    void runSelection(boolean telegram){
        if(selected.isEmpty()){status.setText("Сначала выберите стикеры");return;}
        List<Favourites> batch=new ArrayList<>(selected);
        if(!telegram){
            ask("Скачать оригиналы",batch.size()+" шт. · Download/TT2TG",null,"Скачать",()->
                task("Скачиваю…",()->download(batch)));
            return;
        }
        if(owner==0){connect();return;}
        boolean create=name.isEmpty();
        String suffix="_by_"+prefs.getString("username","");
        LinearLayout p=column();
        EditText title=create?input(p,nextTitle,"Название"):null;
        EditText key=create?input(p,"tt"+UUID.randomUUID().toString().substring(0,8)+suffix,"Короткое имя"):null;
        EditText emoticon=input(p,prefs.getString("emoji","🙂"),"Эмодзи");
        int[] mode={0};
        String[] policy={"Дольше 3 с · пропустить","Обрезать до 3 с","Ускорить до 3 с"};
        Button clips=button(p,policy[0],()->{});
        clips.setOnClickListener(v->Dark.menu(a).setTitle("Длинные анимации").setItems(policy,(d,i)->{
            mode[0]=i;clips.setText(policy[i]);
        }).show());
        ask(create?"Создать набор":"Добавить в "+history.data.optString("title"),
            "Выбрано "+batch.size()+" · владелец "+owner+". Неподдерживаемые форматы будут пропущены.",p,"Проверить",()->{
                String set=create?key.getText().toString().trim():name;
                String label=create?title.getText().toString().trim():null;
                String emoji=emoticon.getText().toString().trim();
                if(!Bot.validName(set,prefs.getString("username",""))||emoji.isEmpty()||
                    (create&&(label.isEmpty()||label.length()>64||sets.has(set)))){
                    status.setText("Проверьте название, суффикс, эмодзи и уникальность");return;
                }
                task("Проверяю набор…",()->{
                    Bot client=bot();
                    History h=create?new History(new JSONObject().put("title",label)):history;
                    if(!create){
                        h.sync(client.get(set));
                        if(!h.reconcile()){
                            return ()->ask("Проверьте набор","Telegram не подтвердил прошлое добавление. Сверьте состав вручную перед снятием блокировки.",null,
                                "Я проверил",()->task("Сохраняю…",()->{h.data.remove("pending");save();return ()->status.setText("Повторите выбор");}));
                        }
                        save();
                    }
                    int total=batch.size();
                    batch.removeIf(f->h.known(f.id)&&!h.removed(f.id));
                    int removed=0;
                    for(Favourites f:batch)if(h.removed(f.id))removed++;
                    int free=120-h.live.size();
                    if(batch.isEmpty())return ()->status.setText("Уже в наборе · "+total);
                    if(free<=0)return ()->ask("Набор заполнен","Создать следующий?",null,"Создать",()->nextPack(h,batch));
                    int n=Math.min(free,batch.size());
                    String summary="Опубликовать "+n+" · уже есть "+(total-batch.size())+
                        (removed>0?"\nВнимание! Повторно выбраны удалённые вручную · "+removed:"")+
                        (batch.size()>n?"\nОстаток можно поместить в следующий набор отдельно.":"");
                    return ()->ask(label==null?set:label,summary,null,"Опубликовать",()->{
                        selected.clear();selected.addAll(batch);mark();
                        task("Подготовка…",()->publish(client,h,batch,set,label,emoji,n,mode[0]));
                    });
                });
            });
    }
    void nextPack(History h,List<Favourites> remaining){
        List<Favourites> copy=new ArrayList<>(remaining);
        selected.clear();selected.addAll(copy);
        String old=h.data.optString("title","TT2TG");
        java.util.regex.Matcher m=java.util.regex.Pattern.compile(" · ([0-9]{1,5})$").matcher(old);
        int part=2;
        if(m.find()){part=Integer.parseInt(m.group(1))+1;old=old.substring(0,m.start());}
        nextTitle=old.substring(0,Math.min(54,old.length()))+" · "+part;
        choose("");runSelection(true);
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
    Runnable publish(Bot client,History h,List<Favourites> batch,String set,String title,String emoji,int limit,int mode)throws Exception{
        List<Favourites> done=new ArrayList<>();
        int skipped=0,unsupported=0;
        String error="";
        for(int i=0;i<limit && !stop;i++){
            Favourites f=batch.get(i);progress(i+1,limit);
            try{
                byte[] raw=gallery.library.original(f,report);
                String hash=Media.hash(raw);
                if(h.duplicate(hash)){
                    h.record(f.id,hash,h.data.getString("sha"+hash));save();skipped++;done.add(f);continue;
                }
                boolean video=Media.moving(raw);
                ui(()->formats.put(f.id,video?"Анимация":"Статика"));
                byte[] converted;
                try{converted=video?Motion.convert(raw,report,mode):Media.sticker(raw);}
                catch(Exception unsupportedFormat){
                    report.count("Конвертация · "+Media.type(raw)+" · "+Report.reason(unsupportedFormat));
                    unsupported++;continue;
                }
                if(stop)break;
                JSONObject upload=client.upload(owner,converted);
                String unique=upload.getString("file_unique_id");
                if(h.live.contains(unique)){
                    h.record(f.id,hash,unique);save();skipped++;done.add(f);continue;
                }
                if(stop)break;
                h.data.put("pending",Bot.args("id",f.id,"hash",hash,"unique",unique));
                sets.put(set,h.data);save();
                try{client.publish(owner,set,title,upload.getString("file_id"),emoji,video);}
                catch(Bot.Problem e){
                    if(e.code>=400 && e.code<500){
                        h.data.remove("pending");if(title!=null)sets.remove(set);save();
                    }
                    throw e;
                }
                title=null;
                Set<String> before=new HashSet<>(h.live);
                h.sync(client.get(set));
                if(!h.reconcile()){
                    Set<String> delta=new HashSet<>(h.live);delta.removeAll(before);
                    if(delta.size()!=1)throw new Bot.Problem(0,"Сверьте набор перед повтором");
                    h.record(f.id,hash,delta.iterator().next());
                }
                save();done.add(f);
            }catch(Bot.Problem e){error=e.getMessage();break;}
            catch(Exception e){if(h.data.has("pending")){error="Проверьте результат в Telegram";break;}error=Report.reason(e);}
        }
        String report="Добавлено "+(done.size()-skipped)+" из "+batch.size()+" · дубли "+skipped+
            " · формат недоступен "+unsupported+(error.isEmpty()?"":"\n"+error);
        boolean more=batch.size()>limit && done.size()==limit;
        return ()->{
            selected.removeAll(done);mark();status.setText(report);
            if(sets.has(set)){
                choose(set);
                if(more)ask("Разбить на части?",report,null,"Следующий набор",()->nextPack(h,selected));
                else ask("Telegram",report,null,"Открыть набор",()->link(set,false));
            }
        };
    }
}
