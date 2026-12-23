package dev.tt2tg;

import java.io.*;
import java.net.*;
import java.util.*;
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
    volatile long resumeAt;
    private long bytes;
    private int min=Integer.MAX_VALUE,max;

    synchronized void count(String label){counts.put(label,counts.getOrDefault(label,0)+1);}
    synchronized void image(String id,boolean ok){
        if(ok){loaded.add(id);failed.remove(id);}
        else if(!loaded.contains(id))failed.add(id);
    }
    synchronized void payload(String source,int status,byte[] data){
        int n=data.length;
        bytes+=n;min=Math.min(n,min);max=Math.max(n,max);
        String kind=Media.type(data);
        if(kind.isEmpty())kind=n==0?"пусто":Media.at(data,0,"<")?"HTML/XML":Media.at(data,0,"{")?"JSON":"неизвестный";
        else if(Media.moving(data))kind+=" (видео / анимация)";
        count("Данные · "+kind);
        if(samples.size()==12)samples.removeFirst();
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
        StringBuilder s=new StringBuilder("TT2TG 0.2.0 · API 3 · 47.9.3\nИсточник · getFavouriteStickersFlow\n");
        s.append("Найдено ").append(found).append(" · превью загружено ").append(loaded.size())
            .append(" · ошибок ").append(failed.size())
            .append(" · без результата ").append(Math.max(0,found-loaded.size()-failed.size()))
            .append("\nПолучено ").append(bytes).append(" Б");
        if(max>0)s.append(" · диапазон ").append(min).append("–").append(max).append(" Б");
        for(Map.Entry<String,Integer> entry:counts.entrySet())s.append("\n").append(entry.getKey()).append(" × ").append(entry.getValue());
        if(!samples.isEmpty())s.append("\nПоследние файлы");
        for(String sample:samples)s.append("\n").append(sample);
        return s.toString();
    }
}
