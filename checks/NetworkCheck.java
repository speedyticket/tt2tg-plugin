package dev.tt2tg;

import java.io.*;
import java.net.*;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import java.security.cert.Certificate;

final class NetworkCheck {
    static final class Reply extends HttpsURLConnection {
        final int code;
        final String redirect;
        final byte[] body;
        Reply(URL url,int code,String redirect,String body)throws Exception {
            super(url);this.code=code;this.redirect=redirect;this.body=body.getBytes("UTF-8");
        }
        public void disconnect(){}
        public void connect(){}
        public boolean usingProxy(){return false;}
        public String getCipherSuite(){return "";}
        public Certificate[] getLocalCertificates(){return null;}
        public Certificate[] getServerCertificates(){return null;}
        public int getResponseCode(){return code;}
        public String getHeaderField(String key){return "Location".equals(key)?redirect:null;}
        public InputStream getInputStream(){return new ByteArrayInputStream(body);}
    }
    // Snapshot with one signed URL per model, outside every historical CDN suffix.
    static final class RegionalItem {
        public Check.Base stickerBase=new Check.Base();
        RegionalItem(long id){stickerBase.id=id;}
        public Check.Image currentImage(){return image("original");}
        public Check.Image currentThumbnail(){return image("thumb");}
        private Check.Image image(String role){
            Check.Image image=new Check.Image(role);
            image.urlList=Collections.singletonList("https://images.region.example/"+role+"/"+stickerBase.id+"?sig=private%2Bvalue");
            return image;
        }
    }

    static void regionalSnapshot()throws Exception{
        List<RegionalItem> items=new ArrayList<>();
        for(int i=1;i<=49;i++)items.add(new RegionalItem(i));
        Report report=new Report();
        List<Favourites> rows=StickerModels.parse(items,report);
        assert rows.size()==49;
        List<String> hits=new ArrayList<>();
        Media.Connect fake=u->{
            hits.add(u.toExternalForm());
            try{return new Reply(u,200,null,"GIF89a");}
            catch(Exception e){throw new IOException();}
        };
        for(Favourites row:rows){
            for(List<String> media:Arrays.asList(row.previews,row.urls)){
                assert media.size()==1;
                String kind=Media.load(media,report,"Региональный CDN",Media::type,fake);
                assert kind.equals("gif") && hits.get(hits.size()-1).equals(media.get(0));
            }
        }
        assert hits.size()==98;
        assert hits.get(0).endsWith("/thumb/1?sig=private%2Bvalue");
        assert hits.get(97).endsWith("/original/49?sig=private%2Bvalue");
        String text=report.summary(49);
        assert text.contains("HTTP 200 × 98") && !text.contains("private") && !text.contains("region.example");
        System.out.println("OK: 49 model pairs, 98 signed requests to simulated regional CDN");
    }

    static void run()throws Exception{
        regionalSnapshot();
        for(String invalid:new String[]{"https://localhost/","https://127.0.0.1/","https://[::1]/",
            "https://foo.local/","https://127.1/","https://example.com:8443/","https://user@site.org/",
            "https://site.org/\\bad","https://example.com/\r\nX","file:///tmp/no","http://example.org/a"})
            assert !Favourites.safe(invalid);
        for(String ip:new String[]{"127.0.0.1","0.0.0.0","10.0.0.1","172.16.0.1","192.168.3.4",
                "169.254.169.254","100.64.1.1","::1","fc00::1","fe80::1","::ffff:127.0.0.1"})
            assert !StickerEndpoint.isPublic(InetAddress.getByName(ip));
        assert StickerEndpoint.isPublic(InetAddress.getByName("1.1.1.1"));
        assert StickerEndpoint.isPublic(InetAddress.getByName("2606:4700:4700::1111"));
        String base="https://p16.tiktokcdn.com:443/";
        String url=base+"hidden?signature=private_value";
        assert Favourites.normalize("//p16.tiktokcdn.com:443/").equals(base);
        assert Favourites.normalize("http://p16.tiktokcdn.com:443/").equals(base);
        assert Favourites.safe(url);
        assert !Favourites.safe("https://bad.example\\@p16.tiktokcdn.com/");
        Report report=new Report();
        Queue<Reply> responses=new ArrayDeque<>();
        URL origin=new URL(url);
        responses.add(new Reply(origin,403,null,""));
        responses.add(new Reply(origin,302,"/image",""));
        responses.add(new Reply(origin,200,null,"<html>private_value"));
        responses.add(new Reply(origin,200,null,"GIF89a1"));
        responses.add(new Reply(origin,200,null,"GIF89a2"));
        List<String> addresses=new ArrayList<>();
        Media.Connect fake=u->{addresses.add(u.toString());return responses.remove();};
        String result=Media.load(Arrays.asList(url,base+"2",base+"3",base+"4"),report,"Превью",data->{
            if(data[6]=='1')throw new IOException(url);
            return Media.type(data);
        },fake);
        assert result.equals("gif") && addresses.get(2).equals(base+"image");
        String text=report.summary(49);
        assert text.contains("HTTP 403") && text.contains("HTTP 302") && text.contains("HTTP 200");
        assert text.contains("HTML/XML") && text.contains("Декодер") && text.contains("7 Б");
        assert !text.contains("private_value") && !text.contains("hidden") && !text.contains("p16");
        responses.add(new Reply(origin,307,"https://unknown.example/",""));
        try{Media.load(Arrays.asList(url),report,"Превью",b->b,fake);throw new AssertionError();}
        catch(Report.Failure e){assert e.reason.contains("перенаправления");}
        responses.add(new Reply(origin,429,null,""));
        try{Media.load(Arrays.asList(url,base+"2"),report,"Превью",b->b,fake);throw new AssertionError();}
        catch(Report.Failure e){assert e.reason.equals("HTTP 429");}
        assert responses.isEmpty() && addresses.size()==7;
        report.image("test",false);report.image("test",true);report.image("test",true);
        assert report.summary(49).contains("превью загружено 1 · ошибок 0");
        System.out.println("OK: CDN policy, redirects, decode fallback, HTTP errors, private report");
    }
}
