package dev.tt2tg;

import android.media.*;
import android.graphics.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;

final class Motion {
    static int le(byte[] b,int at,int len)throws IOException {
        if(at<0 || at>b.length-len)throw new IOException();
        int n=0;
        while(len>0)n=(n<<8)|(b[at+--len]&255);
        if(n<0 || n>16777216)throw new IOException();
        return n;
    }
    static void put(byte[] b,int at,int n,int count){
        for(int i=0;i<count;i++)b[at+i]=(byte)(n>>>(8*i));
    }
    static final class Frames {
        final byte[] b;
        final List<Integer> chunks=new ArrayList<>();
        Movie gif;
        MediaMetadataRetriever video;
        Bitmap frame;
        int width,height,duration,index,end,sourceTime;
        boolean transparent;
        String encoder="—";
        Frames(byte[] b)throws IOException{
            this.b=b;
            if(Media.type(b).equals("gif")){
                check(le(b,6,2),le(b,8,2));
                gif=Movie.decodeByteArray(b,0,b.length);
                if(gif==null)throw new IOException();
                width=gif.width();height=gif.height();duration=gif.duration();
            }else if(Media.type(b).equals("webp") && Media.at(b,12,"VP8X")){
                width=1+le(b,24,3);height=1+le(b,27,3);
                for(int p=12;p<=b.length-8;){
                    int len=le(b,p+4,4);
                    if(len>b.length-p-8)throw new IOException();
                    if(Media.at(b,p,"ANMF")){
                        if(len<24 || chunks.size()>=300)throw new IOException();
                        chunks.add(p+8);duration+=Math.max(1,le(b,p+20,3));if(duration>60000)throw new IOException();
                    }
                    p+=8+len+(len&1);
                }
            }else if(Media.type(b).equals("mp4")){
                video=new MediaMetadataRetriever();
                try {
                    video.setDataSource(new MediaDataSource(){
                        public long getSize(){return b.length;}
                        public void close(){}
                        public int readAt(long pos,byte[] buffer,int offset,int size){
                            if(pos<0 || pos>=b.length)return -1;
                            int len=Math.min(size,b.length-(int)pos);
                            System.arraycopy(b,(int)pos,buffer,offset,len);return len;
                        }
                    });
                    width=Integer.parseInt(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                    height=Integer.parseInt(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                    duration=Integer.parseInt(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
                    int rotation=Integer.parseInt(video.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));
                    if(rotation%180!=0){int tmp=width;width=height;height=tmp;}
                    check(width,height);
                    if(duration<67 || duration>60000)throw new IOException();
                } catch(Exception e){video.release();throw new IOException();}
            }else throw new IOException();
            check(width,height);
            if(duration<67 || duration>60000)throw new IOException();
        }
        static void check(int w,int h)throws IOException{
            if(w<1 || h<1 || w>2048 || h>2048 || w*h>2097152)throw new IOException();
        }
        void reset(){
            index=end=0;
            if(frame==null)frame=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
            frame.eraseColor(0);
        }
        Rect bounds(int p)throws IOException{
            int x=le(b,p,3)*2,y=le(b,p+3,3)*2;
            int w=1+le(b,p+6,3),h=1+le(b,p+9,3);
            if(x+w>width || y+h>height)throw new IOException();
            return new Rect(x,y,x+w,y+h);
        }
        Bitmap at(int time)throws IOException{
            Canvas c=new Canvas(frame);
            if(video!=null){
                Bitmap decoded=video.getScaledFrameAtTime(time*1000L,MediaMetadataRetriever.OPTION_CLOSEST,width,height);
                if(decoded==null)throw new IOException();
                c.drawBitmap(decoded,null,new Rect(0,0,width,height),null);
                decoded.recycle();
            }else if(gif!=null){
                frame.eraseColor(0);gif.setTime(time);gif.draw(c,0,0);
            }else while(time>=end && index<chunks.size()){
                if(index>0){
                    int prev=chunks.get(index-1);
                    if((b[prev+15]&1)!=0){c.save();c.clipRect(bounds(prev));c.drawColor(0,PorterDuff.Mode.CLEAR);c.restore();}
                }
                int p=chunks.get(index++);
                Rect rect=bounds(p);
                int size=le(b,p-4,4)-16;
                boolean alpha=Media.at(b,p+16,"ALPH");
                int header=alpha?30:12;
                byte[] standalone=new byte[header+size];
                System.arraycopy(b,0,standalone,0,header);
                put(standalone,4,standalone.length-8,4);
                if(alpha){
                    standalone[20]=16;put(standalone,24,rect.width()-1,3);put(standalone,27,rect.height()-1,3);
                }
                System.arraycopy(b,p+16,standalone,header,size);
                Bitmap part=Media.bitmap(standalone,2048);
                if(part.getWidth()!=rect.width() || part.getHeight()!=rect.height())throw new IOException();
                if((b[p+15]&2)!=0){c.save();c.clipRect(rect);c.drawColor(0,PorterDuff.Mode.CLEAR);c.restore();}
                c.drawBitmap(part,rect.left,rect.top,null);part.recycle();
                end+=Math.max(1,le(b,p+12,3));
            }
            return frame;
        }
    }

    static final class LongClip extends IOException {}
    static int sampleTime(int source,int mode,int i,int count){
        return (int)((long)(mode==2?source:Math.min(source,3000))*i/count);
    }
    static byte[] convert(byte[] raw,Report report,int mode)throws Exception{
        long started=System.nanoTime();
        String kind=Media.type(raw);
        String input="WebM · "+kind;
        report.conversion=input;
        Frames f=null;
        try{
            if(!kind.equals("gif")&&!kind.equals("webp")&&!kind.equals("mp4"))
                throw new Report.Failure("Формат не поддержан для WebM");
            f=new Frames(raw);
            int frames=kind.equals("gif")?Media.gifFrames(raw):f.chunks.size();
            input+=" · "+f.width+"×"+f.height+" · "+f.duration+" мс"+
                (frames<=0?"":" · кадров "+frames);
            if(f.duration>3000&&mode==0)throw new LongClip();
            f.sourceTime=f.duration;
            f.duration=Math.min(3000,f.duration);
            float ratio=256f/Math.max(f.width,f.height);
            int w=Math.max(2,Math.round(ratio*f.width)*2),h=Math.max(2,Math.round(ratio*f.height)*2);
            List<String> encoders=new ArrayList<>();
            for(MediaCodecInfo info:new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()){
                if(!info.isEncoder())continue;
                for(String type:info.getSupportedTypes())if(type.equals("video/x-vnd.on2.vp9")){
                    MediaCodecInfo.CodecCapabilities caps=info.getCapabilitiesForType(type);
                    if(!caps.getVideoCapabilities().isSizeSupported(w,h))continue;
                    for(int fmt:caps.colorFormats)if(fmt==MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible){
                        encoders.add(info.getName());break;
                    }
                }
            }
            if(encoders.isEmpty())throw new Report.Failure("Нет VP9 с YUV420 для "+w+"×"+h);
            Exception last=null;
            for(String encoder:encoders){
                f.encoder=encoder;
                for(int fps:new int[]{24,15,10}){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    int n=Math.min(f.duration*30/1000,Math.max(2,Math.round(f.duration*fps/1000f)));
                    int rate=(int)Math.min(2500000,1700000000L/f.duration*fps/24);
                    try{
                        List<byte[]> color=encode(f,w,h,n,rate,false,mode);
                        List<byte[]> alpha=encode(f,w,h,n,rate/3,true,mode);
                        byte[] result=Webm.mux(w,h,f.duration,color,alpha);
                        if(result.length<=262144){
                            report.conversion=input+"\nVP9 · "+encoder+" · "+w+"×"+h+" · "+n+" кадров · "+f.duration+
                                " мс · "+result.length+" Б\nПрозрачные пиксели "+(f.transparent?"есть":"не обнаружены")+
                                " · "+Report.ms(started)+" мс";
                            return result;
                        }
                        last=new Report.Failure("WebM больше 256 КиБ");
                    }catch(Exception e){last=e;break;}
                }
            }
            if(last!=null)throw last;
            throw new Report.Failure("Не удалось запустить VP9");
        }catch(Exception e){
            String reason=e instanceof LongClip?"Дольше трёх секунд":e instanceof MediaCodec.CodecException?
                "Ошибка кодека "+((MediaCodec.CodecException)e).getErrorCode():Report.reason(e);
            report.conversion=input+" · "+(f==null?"декодер":f.encoder)+" · "+reason+" · "+Report.ms(started)+" мс";
            throw e;
        }finally{
            if(f!=null&&f.frame!=null)f.frame.recycle();
            if(f!=null&&f.video!=null)f.video.release();
        }
    }

    private static List<byte[]> encode(Frames f,int w,int h,int count,int bitrate,boolean alpha,int mode)throws Exception{
        final String mime="video/x-vnd.on2.vp9";
        MediaFormat format=MediaFormat.createVideoFormat(mime,w,h);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
        format.setInteger(MediaFormat.KEY_BIT_RATE,bitrate);
        format.setInteger(MediaFormat.KEY_FRAME_RATE,Math.max(1,Math.round(1000f*count/f.duration)));
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,3);
        MediaCodec codec=MediaCodec.createByCodecName(f.encoder);
        Bitmap scaled=null;
        try{
            scaled=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            codec.configure(format,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);codec.start();f.reset();
            int[] pixels=new int[w*h];
            Canvas canvas=new Canvas(scaled);Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);
            List<byte[]> result=new ArrayList<>();
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            int sent=0,idle=0;
            while(idle++<300 && !Thread.currentThread().isInterrupted()){
                int slot=sent<=count?codec.dequeueInputBuffer(10000):-1;
                if(slot>=0){
                    idle=0;
                    long pts=sent*1000L*f.duration/count;
                    if(sent==count)codec.queueInputBuffer(slot,0,0,pts,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    else{
                        scaled.eraseColor(0);
                        canvas.drawBitmap(f.at(sampleTime(f.sourceTime,mode,sent,count)),null,new Rect(0,0,w,h),paint);
                        scaled.getPixels(pixels,0,w,0,0,w,h);
                        if(!f.transparent)for(int pixel:pixels)if((pixel>>>24)<255){f.transparent=true;break;}
                        Image image=codec.getInputImage(slot);
                        if(image==null)throw new Report.Failure("Недоступен буфер YUV");
                        fill(image,pixels,w,h,alpha);
                        codec.queueInputBuffer(slot,0,w*h*3/2,pts,0);
                    }
                    sent++;
                }
                int out=codec.dequeueOutputBuffer(info,10000);
                if(out<0)continue;
                idle=0;
                if(info.size>0 && (info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
                    if(Math.abs(info.presentationTimeUs-result.size()*1000L*f.duration/count)>1000)throw new Report.Failure("Сбой временных меток VP9");
                    byte[] data=new byte[info.size];codec.getOutputBuffer(out).get(data);result.add(data);
                }
                codec.releaseOutputBuffer(out,false);
                if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
            }
            if(result.size()!=count)throw new Report.Failure("Неполный поток VP9");
            return result;
        }finally{if(scaled!=null)scaled.recycle();codec.release();}
    }

    static void fill(Image image,int[] argb,int w,int h,boolean alpha){
        Image.Plane[] planes=image.getPlanes();
        for(int i=0;i<3;i++){
            Image.Plane plane=planes[i];
            ByteBuffer dst=plane.getBuffer();
            int step=i==0?1:2;
            for(int y=0;y<h;y+=step){
                int p=dst.position()+y/step*plane.getRowStride();
                for(int x=0;x<w;x+=step){
                    int pixel=argb[y*w+x],r=(pixel>>16)&255,g=(pixel>>8)&255,b=pixel&255;
                    int value;
                    if(alpha)value=i==0?pixel>>>24:128;
                    else if(i==0)value=16+((66*r+129*g+25*b+128)>>8);
                    else if(i==1)value=128+((-38*r-74*g+112*b+128)>>8);
                    else value=128+((112*r-94*g-18*b+128)>>8);
                    dst.put(p,(byte)value);p+=plane.getPixelStride();
                }
            }
        }
    }
}
