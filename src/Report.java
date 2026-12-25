package dev.tt2tg;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.SSLException;

// Only fixed labels, numeric values and media types enter the report.
final class Report {
    static final class Failure extends IOException {
        final String reason;
        Failure(String reason){this.reason=reason;}
    }
    private final Map<String,Integer> counts=new LinkedHashMap<>();
    private final Set<String> loaded=new HashSet<>(),failed=new HashSet<>();
    private final ArrayDeque<String> samples=new ArrayDeque<>();
    StickerCache cache;
    int api;
    String app="не определена",stage="Определение версии";
    boolean available,profile,scoped;
    int binds,badges,refreshes,scrolls,gaps;
    long openMs=-1;
    boolean repeat;
    final java.util.concurrent.atomic.AtomicInteger decodes=new java.util.concurrent.atomic.AtomicInteger(),
        repeats=new java.util.concurrent.atomic.AtomicInteger();
    final Set<String> decoded=java.util.concurrent.ConcurrentHashMap.newKeySet();
    void decoded(String key){decodes.incrementAndGet();if(!decoded.add(key))repeats.incrementAndGet();}
    String performance(int bytes){
        return "\nОкно "+(repeat?"повторно ":"")+time(openMs)+" · RAM миниатюр "+bytes/1024+" КиБ"+
            "\nСетки · привязок "+binds+" · обновлений "+refreshes+" · номеров "+badges+
            "\nДекодирований превью "+decodes+" · повторных "+repeats+
            "\nПрокрутка · интервалов "+scrolls+" · дольше 32 мс "+gaps;
    }
    String scope="";
    final long start=System.nanoTime();
    volatile long listMs=-1,firstMs=-1,screenMs=-1,previewMs=-1,fullMs=-1;
    volatile String conversion="";
    final AtomicInteger ram=new AtomicInteger(),disk=new AtomicInteger(),nativeHits=new AtomicInteger(),requests=new AtomicInteger();
    final Set<String> memoryKeys=java.util.concurrent.ConcurrentHashMap.newKeySet();
    long networkBytes;
    static long ms(long from){return (System.nanoTime()-from)/1000000;}
    static String time(long v){return v<0?"—":v+" мс";}
    synchronized String stats(long size){
        return "\nСписок "+time(listMs)+" · первая "+time(firstMs)+" · экран "+time(screenMs)
            +"\nПросмотр "+time(previewMs)+" · оригинал "+time(fullMs)
            +"\nRAM "+ram+" · диск "+disk+" · TikTok "+nativeHits
            +"\nHTTPS "+requests+" · "+networkBytes+" Б · кэш "+size/1024+" КиБ"
            +(conversion.isEmpty()?"":"\n"+conversion);
    }
    volatile long resumeAt;
    private long bytes;
    private int min=Integer.MAX_VALUE,max;

    private final Map<String,int[]> ranges=new LinkedHashMap<>();
    synchronized void dimensions(String label,int width,int height){
        if(width<=0 || height<=0){count(label+" · размер не указан");return;}
        int[] range=ranges.get(label);
        if(range==null){range=new int[]{width,height,width,height};ranges.put(label,range);}
        long area=(long)width*height;
        if(area<(long)range[0]*range[1]){range[0]=width;range[1]=height;}
        if(area>(long)range[2]*range[3]){range[2]=width;range[3]=height;}
    }
    synchronized void count(String label){counts.put(label,counts.getOrDefault(label,0)+1);}
    synchronized void image(String id,boolean ok){
        if(ok){loaded.add(id);failed.remove(id);}
        else if(!loaded.contains(id))failed.add(id);
    }
    synchronized void payload(String source,int status,byte[] data){
        int n=data.length;if(status>0)networkBytes+=n;
        bytes+=n;min=Math.min(n,min);max=Math.max(n,max);
        String kind=Media.type(data);
        if(kind.isEmpty())kind=n==0?"пусто":Media.at(data,0,"<")?"HTML/XML":Media.at(data,0,"{")?"JSON":"неизвестный";
        else if(Media.moving(data))kind+=" (видео / анимация)";
        count("Данные · "+kind);
        if(samples.size()==5)samples.removeFirst();
        samples.addLast(source+" · "+(status>0?"HTTP "+status:"кэш")+" · "+kind+" · "+n+" Б");
    }
    static String reason(Throwable t){
        if(t instanceof Failure)return ((Failure)t).reason;
        if(t instanceof UnknownHostException)return "DNS · адрес недоступен";
        if(t instanceof SocketTimeoutException)return "Истекло время ожидания";
        if(t instanceof SSLException)return "Ошибка TLS";
        if(t instanceof ConnectException)return "Нет соединения с сервером";
        if(t instanceof SocketException)return "Соединение прервано";
        if(t instanceof SecurityException)return "Отказано в доступе";
        if(t instanceof InterruptedIOException)return "Остановлено";
        if(t instanceof ReflectiveOperationException)return "Несовместимая модель TikTok";
        if(t instanceof OutOfMemoryError)return "Нехватка памяти";
        if(t instanceof IOException)return "Ошибка чтения данных";
        if(t instanceof IllegalArgumentException)return "Недопустимый формат данных";
        if(t instanceof IllegalStateException)return "Компонент недоступен";
        if(t instanceof LinkageError)return "Несовместимая версия API";
        return "Ошибка обработки";
    }
    synchronized String summary(int found){
        StringBuilder s=new StringBuilder("TT2TG ").append(Release.VERSION)
            .append(" · API ").append(api>0?String.valueOf(api):"не определён")
            .append(" · TikTok ").append(app)
            .append("\nПрофиль · ").append(profile?"найден":"недоступен")
            .append("\nИзбранное · ").append(available?"доступно":"сбой · "+stage)
            .append("\nКэш TikTok · ").append(cache!=null?"подключён":"недоступен")
            .append(" · область · ").append(scoped?"аккаунт":"окно").append('\n');
        s.append("Найдено ").append(found).append(" · превью загружено ").append(loaded.size())
            .append(" · ошибок ").append(failed.size())
            .append(" · без результата ").append(Math.max(0,found-loaded.size()-failed.size()))
            .append("\nПолучено ").append(bytes).append(" Б");
        if(max>0)s.append(" · диапазон ").append(min).append("–").append(max).append(" Б");
        for(Map.Entry<String,int[]> range:ranges.entrySet()){
            int[] d=range.getValue();
            s.append("\n").append(range.getKey()).append(" · ").append(d[0]).append("×").append(d[1])
                .append(" – ").append(d[2]).append("×").append(d[3]);
        }
        for(Map.Entry<String,Integer> entry:counts.entrySet())s.append("\n").append(entry.getKey()).append(" × ").append(entry.getValue());
        if(!samples.isEmpty())s.append("\nПоследние файлы");
        for(String sample:samples)s.append("\n").append(sample);
        return s.toString();
    }
}
