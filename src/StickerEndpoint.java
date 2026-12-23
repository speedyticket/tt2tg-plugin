package dev.tt2tg;

import java.io.IOException;
import java.net.*;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

/** Initial addresses come only from the loaded StickerImage. A redirect is a new trust decision. */
final class StickerEndpoint {
    private static final Pattern NAME=Pattern.compile(
        "(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}");
    private static final String[] REDIRECT_CDNS={
        "tiktokcdn.com","tiktokcdn-us.com","tiktokcdn-eu.com","tiktokcdn-in.com",
        "tiktokv.com","tiktokv.eu","tiktokv.us","byteintl.com","tiktok.com",
        "byteoversea.com","ibytedtos.com","muscdn.com","giphy.com","tenor.com","byteimg.com"
    };

    static URL parse(String value)throws Report.Failure {
        if(value==null || value.length()>32768 || value.indexOf('\\')>=0)
            throw new Report.Failure("Некорректная ссылка");
        for(int i=0;i<value.length();i++)
            if(value.charAt(i)<=32 || value.charAt(i)==127)throw new Report.Failure("Пробел или управляющий символ");
        URL url;
        try{url=new URL(value);}catch(MalformedURLException e){throw new Report.Failure("Неполная ссылка");}
        if(!"https".equals(url.getProtocol()))throw new Report.Failure("Требуется HTTPS");
        if(url.getUserInfo()!=null)throw new Report.Failure("Параметры входа в адресе");
        if(url.getPort()!=-1 && url.getPort()!=443)throw new Report.Failure("Нестандартный порт");
        String host=url.getHost().toLowerCase(Locale.ROOT);
        if(host.length()>253 || !NAME.matcher(host).matches() ||
            !url.getAuthority().equalsIgnoreCase(host+(url.getPort()==-1?"":":443")))
            throw new Report.Failure("Некорректное имя сервера");
        for(String suffix:new String[]{".local",".localhost",".internal",".invalid",".lan",".home.arpa",".onion"})
            if(host.endsWith(suffix))throw new Report.Failure("Непубличный домен");
        return url;
    }

    static boolean redirectAllowed(URL source,URL next){
        if(source.getHost().equalsIgnoreCase(next.getHost()))return true;
        String host=next.getHost().toLowerCase(Locale.ROOT);
        for(String cdn:REDIRECT_CDNS)if(host.equals(cdn)||host.endsWith("."+cdn))return true;
        return false;
    }

    static boolean isPublic(InetAddress address){
        if(address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
            || address.isSiteLocalAddress() || address.isMulticastAddress())return false;
        byte[] raw=address.getAddress();
        int a=raw[0]&255,b=raw[1]&255,c=raw[2]&255;
        if(raw.length==4){
            return a!=0 && a<224 && !(a==100 && b>=64 && b<=127)
                && !(a==192 && b==0 && (c==0 || c==2))
                && !(a==198 && (b==18 || b==19 || b==51 && c==100))
                && !(a==203 && b==0 && c==113);
        }
        // Global unicast, excluding documentation and transition ranges.
        return (a&0xe0)==0x20 && !(a==0x20 && (b==2 ||
            b==1 && ((c==13 && (raw[3]&255)==184) || c==0 && raw[3]==0)));
    }

    static HttpsURLConnection open(URL url)throws IOException{
        InetAddress[] answers=InetAddress.getAllByName(url.getHost());
        if(answers.length==0)throw new UnknownHostException();
        for(InetAddress address:answers)if(!isPublic(address))
            throw new Report.Failure("DNS · локальный или служебный адрес");
        return (HttpsURLConnection)url.openConnection();
    }
}
