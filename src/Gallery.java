package dev.tt2tg;

import android.app.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

final class Gallery implements AbsListView.OnScrollListener {
    final Panel p;
    final Library library;
    final GridView grid;
    final ThreadPoolExecutor queue;
    final ExecutorService focus=Executors.newSingleThreadExecutor();
    final Set<String> pending=new HashSet<>(),failed=new HashSet<>(),noMotion=new HashSet<>();
    final Map<String,Integer> desired=new HashMap<>();
    final AtomicLong order=new AtomicLong();
    final Set<String> initial=new HashSet<>();
    boolean scheduled;
    volatile boolean scrolling,covered;
    long lastScroll;
    final Set<String> visibleKeys=ConcurrentHashMap.newKeySet();
    volatile boolean autoplay;
    AlertDialog viewer;
    Future<?> preview;
    volatile int previewId;
    final int maxAnimations;
    final Map<String,Integer> sizes=new HashMap<>();
    static final int MEMORY=10<<20;
    Gallery(Panel panel){
        p=panel;library=p.plugin.library;grid=p.grid;
        ActivityManager manager=(ActivityManager)p.a.getSystemService("activity");
        boolean low=manager!=null&&manager.isLowRamDevice();
        int n=low?2:4;
        maxAnimations=low?3:12;
        autoplay=p.prefs.getBoolean("autoplay",!low);
        queue=new ThreadPoolExecutor(n,n,5,TimeUnit.SECONDS,new PriorityBlockingQueue<>());
        queue.allowCoreThreadTimeOut(true);
        grid.setOnScrollListener(this);
        grid.setRecyclerListener(v->stop((FrameLayout)v));
        grid.getViewTreeObserver().addOnWindowFocusChangeListener(focused->{
            covered=!focused;
            if(covered)pause();else schedule();
        });
    }
    void close(){
        if(viewer!=null)viewer.dismiss();
        releaseMotion();queue.shutdownNow();focus.shutdownNow();
    }
    void reset(){releaseMotion();visibleKeys.clear();queue.getQueue().clear();pending.clear();failed.clear();noMotion.clear();initial.clear();schedule();}
    void pause(){
        for(int i=0;i<grid.getChildCount();i++){
            Drawable d=((ImageView)((FrameLayout)grid.getChildAt(i)).getChildAt(0)).getDrawable();
            if(d instanceof Animatable)((Animatable)d).stop();
        }
    }
    void releaseMotion(){
        for(int i=0;i<grid.getChildCount();i++)stop((FrameLayout)grid.getChildAt(i));
        sizes.clear();
    }
    void stop(FrameLayout box){
        ImageView v=(ImageView)box.getChildAt(0);
        if(v.getDrawable() instanceof Animatable){
            ((Animatable)v.getDrawable()).stop();
            Favourites f=(Favourites)box.getTag();
            if(f!=null){sizes.remove(f.key);v.setImageBitmap(library.thumbs.get(f.key));}
        }
    }
    public void onScrollStateChanged(AbsListView v,int state){
        scrolling=state!=SCROLL_STATE_IDLE;lastScroll=0;
        if(scrolling)pause();
        schedule();
    }
    public void onScroll(AbsListView v,int first,int count,int total){
        if(scrolling){
            long now=android.os.SystemClock.uptimeMillis();
            if(lastScroll!=0&&now>lastScroll){p.report.scrolls++;if(now-lastScroll>32)p.report.gaps++;}
            lastScroll=now;
        }
        schedule();
    }
    void schedule(){
        if(scheduled||p.closed)return;
        scheduled=true;
        grid.postOnAnimation(()->{scheduled=false;if(!p.closed)plan();});
    }
    void bind(FrameLayout box,Favourites f){
        if(box.getTag()==f&&((ImageView)box.getChildAt(0)).getDrawable()!=null){schedule();return;}
        if(box.getTag()!=f){
            stop(box);box.setTag(f);((ImageView)box.getChildAt(0)).setImageDrawable(null);
        }
        Bitmap b=library.memory(f,p.report);
        show(box,f,b);
        schedule();
    }
    void show(FrameLayout box,Favourites f,Bitmap bitmap){
        if(box.getTag()!=f)return;
        ImageView image=(ImageView)box.getChildAt(0);
        if(bitmap!=null){
            if(!(image.getDrawable() instanceof Animatable))image.setImageBitmap(bitmap);
            p.report.image(f.id,true);
        }
        box.getChildAt(2).setVisibility(bitmap==null&&!failed.contains(f.key)?View.VISIBLE:View.GONE);
        box.getChildAt(3).setVisibility(failed.contains(f.key)?View.VISIBLE:View.GONE);
    }
    FrameLayout visible(Favourites f){
        for(int i=0;i<grid.getChildCount();i++){
            View v=grid.getChildAt(i);if(v.getTag()==f)return (FrameLayout)v;
        }
        return null;
    }
    void plan(){
        int first=grid.getFirstVisiblePosition(),last=grid.getLastVisiblePosition();
        visibleKeys.clear();
        if(first<0||last<first||grid.getChildCount()==0){
            for(Object job:queue.getQueue().toArray())if(queue.remove((Job)job))pending.remove(((Job)job).id);
            return;
        }
        boolean measuring=p.report.screenMs<0 && initial.isEmpty();
        desired.clear();
        int start=Math.max(0,first-(scrolling?0:4)),end=Math.min(p.shown.size(),last+(scrolling?1:9));
        for(int i=start;i<end;i++){
            Favourites f=p.shown.get(i);
            boolean on=i>=first&&i<=last;
            if(on)visibleKeys.add(f.key);
            if(on&&measuring)initial.add(f.key);
            desired.put(f.key,on?1:3);
        }
        for(Object obj:queue.getQueue().toArray()){
            Job j=(Job)obj;
            int want=desired.getOrDefault(j.f.key,0);
            if((want==0 || (!j.motion && j.priority!=want) ||
                    (j.motion && (want!=1||scrolling||covered||!autoplay))) && queue.remove(j))
                pending.remove(j.id);
        }
        // Reserve slots before dispatch. Include queued and running decoders until the UI takes ownership.
        int slots=maxAnimations-sizes.size();
        for(String id:pending)if(id.endsWith("m"))slots--;
        for(int i=Math.max(first,start);i<end&&i<=last;i++){
            Favourites f=p.shown.get(i);
            Bitmap b=library.thumbs.get(f.key);
            if(b==null&&!failed.contains(f.key))enqueue(f,desired.get(f.key),false);
            String kind=library.kinds.get(f.key);
            if(kind!=null)p.formats.put(f.id,kind);
            FrameLayout box=visible(f);
            if(b!=null && box!=null){
                ImageView img=(ImageView)box.getChildAt(0);
                if(img.getDrawable()==null)show(box,f,b);
                if(p.report.firstMs<0)p.report.firstMs=Report.ms(p.report.start);
                initial.remove(f.key);
                if(autoplay&&!scrolling&&!covered&&img.getDrawable() instanceof Animatable){
                    Animatable anim=(Animatable)img.getDrawable();
                    if(!anim.isRunning())anim.start();
                }
                if(autoplay&&!scrolling&&!covered&&!noMotion.contains(f.key)&&!sizes.containsKey(f.key)
                    &&slots>0&&!pending.contains(f.key+"m")&&(kind==null||"Анимация".equals(kind))){
                    enqueue(f,2,true);slots--;
                }
            }
        }
        for(int i=start;i<end;i++){
            if(i>=first&&i<=last)continue;
            Favourites f=p.shown.get(i);
            if(library.thumbs.get(f.key)==null&&!failed.contains(f.key))enqueue(f,3,false);
        }
        if(p.report.screenMs<0 && initial.isEmpty() && p.report.firstMs>=0)
            p.report.screenMs=Report.ms(p.report.start);
    }
    void enqueue(Favourites f,int priority,boolean motion){
        if(pending.add(f.key+(motion?"m":"t")))queue.execute(new Job(f,priority,motion));
    }
    final class Job implements Runnable,Comparable<Job>{
        final long sequence=order.incrementAndGet();
        final Favourites f;final int priority;final boolean motion;
        final String id;final Report report=p.report;
        Job(Favourites f,int priority,boolean motion){
            this.f=f;this.priority=priority;this.motion=motion;id=f.key+(motion?"m":"t");
        }
        public int compareTo(Job other){
            int d=Integer.compare(priority,other.priority);return d!=0?d:Long.compare(sequence,other.sequence);
        }
        public void run(){
            if(p.closed||p.report!=report)return;
            try{
                if(!motion){
                    Bitmap b=library.tile(f,report);
                    p.ui(()->{
                        if(p.report!=report)return;
                        pending.remove(id);FrameLayout box=visible(f);
                        if(box!=null)show(box,f,b);
                        schedule();
                    });
                }else{
                    byte[] data=library.original(f,report);
                    boolean animated=Media.moving(data);
                    boolean eligible=autoplay&&!scrolling&&!covered&&visibleKeys.contains(f.key)&&p.report==report&&!p.closed;
                    if(eligible&&animated)report.decoded(f.key+"m");
                    Drawable drawable=animated && eligible && data.length<=4<<20 &&
                        ("gif".equals(Media.type(data))||"webp".equals(Media.type(data)))?decode(data,180):null;
                    p.ui(()->{
                        if(p.report!=report)return;
                        pending.remove(id);schedule();if(!eligible)return;
                        p.formats.put(f.id,animated?"Анимация":"Статика");
                        FrameLayout box=visible(f);
                        if(!animated || !(drawable instanceof AnimatedImageDrawable)){
                            if(autoplay)noMotion.add(f.key);
                            return;
                        }
                        if(box==null||scrolling||covered||!autoplay||sizes.size()>=maxAnimations)return;
                        int used=0;for(int n:sizes.values())used+=n;
                        if(used+data.length>MEMORY){noMotion.add(f.key);return;}
                        ImageView img=(ImageView)box.getChildAt(0);
                        sizes.put(f.key,data.length);img.setImageDrawable(drawable);play(drawable);
                    });
                }
            }catch(Exception|OutOfMemoryError ex){
                p.ui(()->{
                    if(report!=p.report)return;
                    pending.remove(id);
                    if(motion){noMotion.add(f.key);schedule();report.count("Анимация · "+Report.reason(ex));return;}
                    report.image(f.id,false);failed.add(f.key);FrameLayout box=visible(f);
                    if(box!=null)show(box,f,null);
                    if(failed.size()==1)p.status.setText(Report.reason(ex)+" · Диагностика");
                });
            }
        }
    }
    static Drawable decode(byte[] bytes,int edge)throws Exception{
        return ImageDecoder.decodeDrawable(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(bytes)),(decoder,info,source)->{
            int max=Math.max(info.getSize().getWidth(),info.getSize().getHeight());
            if(max>edge)decoder.setTargetSampleSize((max+edge-1)/edge);
        });
    }
    static void play(Drawable d){
        if(d instanceof AnimatedImageDrawable){
            AnimatedImageDrawable anim=(AnimatedImageDrawable)d;
            anim.setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);anim.start();
        }
    }
    void preview(Favourites f){
        long start=System.nanoTime();Report report=p.report;
        ImageView image=new ImageView(p.a);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setImageBitmap(library.memory(f,report));
        FrameLayout root=new FrameLayout(p.a);root.addView(image,-1,p.dp(300));
        AlertDialog dialog=Dark.menu(p.a).setView(root).setPositiveButton("Закрыть",null)
            .setNeutralButton("Тест WebM",(d,w)->p.convert(f)).create();
        viewer=dialog;
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(d->{
            if(image.getDrawable() instanceof Animatable)((Animatable)image.getDrawable()).stop();
            image.setImageDrawable(null);
            if(viewer==dialog){viewer=null;previewId++;if(preview!=null)preview.cancel(false);}
        });
        dialog.show();
        image.postOnAnimation(()->report.previewMs=Report.ms(start));
        int token=++previewId;
        preview=focus.submit(()->{
            try{
                byte[] raw=library.original(f,report);
                if(token!=previewId||Thread.currentThread().isInterrupted())return;
                String type=Media.type(raw);
                Drawable d=type.equals("mp4")||type.equals("webm")?
                    new BitmapDrawable(p.a.getResources(),Media.tile(raw)):decode(raw,680);
                p.ui(()->{
                    if(viewer!=dialog||!dialog.isShowing())return;
                    report.fullMs=Report.ms(start);
                    p.formats.put(f.id,library.kinds.get(f.key));
                    image.setImageDrawable(d);play(d);
                });
            }catch(Exception|OutOfMemoryError e){
                p.ui(()->{if(viewer==dialog)dialog.setTitle(Report.reason(e));});
            }
        });
    }
}
