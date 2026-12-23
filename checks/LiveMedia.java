package dev.tt2tg;

import java.util.*;
import java.nio.file.*;

// Optional smoke test against the project's own published image, without credentials.
public class LiveMedia {
    public static void main(String[] args)throws Exception{
        Bot.Log log=new Bot.Log();
        try{new Bot("",log).probe();}finally{System.out.println(log.summary());}
        String url="https://raw.githubusercontent.com/speedyticket/tt2tg-plugin/v0.2.0/icon.png";
        Report report=new Report();
        Favourites f=new Favourites("test",Collections.singletonList(url),Collections.emptyList());
        byte[] bytes;
        try { bytes=Media.download(f,report); }
        catch(Report.Failure e){System.err.println(report.summary(1));throw e;}
        if(!Arrays.equals(bytes,Files.readAllBytes(Paths.get("icon.png"))))throw new AssertionError("Wrong content");
        java.awt.image.BufferedImage image=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
        if(image==null || image.getWidth()!=256 || image.getHeight()!=256)throw new AssertionError("Invalid image");
        System.out.println("HTTPS OK: matching project PNG, 256x256, "+bytes.length+" bytes");
    }
}
