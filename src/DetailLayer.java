package de.schleimos.tv;

import android.graphics.Bitmap;
import android.net.Uri;
import android.view.View;
import java.io.InputStream;
import java.util.concurrent.*;

/** Two generation-checked decodes for the current title and the next scene. */
final class DetailLayer {
    private final MediaCache media;
    private final ThreadPoolExecutor workers=new ThreadPoolExecutor(2,2,4,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(4),new ThreadPoolExecutor.DiscardOldestPolicy());
    private final class Slot {
        volatile int generation;
        int token;
        String pending,url;
        Bitmap image;
        Runnable task;
        void cancel(){
            generation++;
            if(task!=null)workers.remove(task);
            task=null;pending=null;
        }
        void drop(){cancel();token=0;url=null;image=null;}
    }
    private final Slot detail=new Slot();
    private final Runnable expire=()->{if(detail.token<=0)detail.drop();};
    private final Slot extra=new Slot();
    private View page;
    private Runnable changed=()->{};
    void attach(View view,Runnable pictureReady){page=view;changed=pictureReady;}
    /** The plain poster, decoded beside the scene. The caller checks that it is still wanted. */
    void poster(String url,java.util.function.Consumer<Bitmap> ready){
        if(!url.startsWith("https://"))return;
        int generation=detail.generation,width=Math.min(360,Math.max(240,Math.round(page.getWidth()*SharedPoster.W/1280)));
        posterTask=()->{
            Bitmap result=null;
            try(InputStream input=media.image(Uri.parse(url),()->generation==detail.generation)){
                Bitmap source=generation==detail.generation?Pixels.decode(input,1,332*498*4):null;
                if(source!=null){result=Pixels.poster(source,width);Pixels.recycle(source);}
            }catch(Exception|OutOfMemoryError unavailable){/* The title page works without it. */}
            final Bitmap clean=result;
            if(clean!=null)page.post(()->{if(generation==detail.generation)ready.accept(clean);});
        };
        workers.execute(posterTask);
    }
    private Runnable posterTask;
    Bitmap current(String url){return url.equals(detail.url)?detail.image:null;}
    Bitmap extra(String url){return extra(url,false);}
    Bitmap extra(String url,boolean slide){
        if(url.equals(extra.url))return extra.image;
        // A slideshow may keep its last frame. Related titles require an exact match.
        return slide&&detail.token>0&&extra.token==detail.token?extra.image:null;
    }
    void auxiliary(String url){
        if(url.isEmpty()){extra.drop();return;}
        if(url.equals(extra.pending))return;
        extra.cancel();
        if(url.equals(extra.url))return;
        if(url.equals(detail.url)&&detail.image!=null){
            extra.image=detail.image;
            extra.url=url;
            extra.token=detail.token;
            return;
        }
        int ticket=extra.generation,owner=detail.token;
        extra.pending=url;
        int width=page.getWidth();
        extra.task=()->{
            if(ticket!=extra.generation)return;
            Bitmap image=read(url,width,()->ticket==extra.generation);
            if(ticket!=extra.generation)return;
            page.post(()->{
                if(ticket!=extra.generation)return;
                extra.pending=null;extra.task=null;
                if(image==null)return;
                extra.token=owner;
                extra.image=image;
                extra.url=url;
                changed.run();
            });
        };
        workers.execute(extra.task);
    }
    DetailLayer(MediaCache media){
        this.media=media;
        workers.allowCoreThreadTimeOut(true);
    }
    private Bitmap read(String url,int width,java.util.function.BooleanSupplier wanted){
        try(InputStream input=media.image(Uri.parse(url),wanted)){
            if(!wanted.getAsBoolean())return null;
            boolean large=url.contains("/s1440/");
            int sample=width<=720&&large?2:1;
            int pixels=large?1440*810/(sample*sample):url.contains("/s640/")?640*360:332*498;
            return Pixels.publish(Pixels.decode(input,sample,4*pixels));
        }catch(Exception|OutOfMemoryError unavailable){return null;}
    }
    // Negative detail tokens prepare just one decoded image, never changing the visible view.
    void show(int token,String url){
        if(token<0&&detail.token>0)return;
        page.removeCallbacks(expire);
        detail.token=token;
        if(token==0){
            detail.cancel();
            page.postDelayed(expire,12000);
            return;
        }
        if(url.equals(detail.pending))return;
        detail.cancel();
        int generation=detail.generation;
        if(url.isEmpty())return;
        if(detail.image!=null&&url.equals(detail.url)){complete(detail,detail.image,url);return;}
        if(extra.image!=null&&url.equals(extra.url)){complete(detail,extra.image,url);return;}
        detail.pending=url;
        int width=page.getWidth();
        detail.task=()->{
            if(generation!=detail.generation)return;
            Bitmap result=read(url,width,()->generation==detail.generation);
            if(generation!=detail.generation)return;
            page.post(()->{if(generation==detail.generation)complete(detail,result,url);});
        };
        workers.execute(detail.task);
    }
    private void complete(Slot slot,Bitmap result,String url){
        slot.pending=null;slot.task=null;
        slot.image=result;
        slot.url=url;
        if(slot.token<0){page.postDelayed(expire,12000);return;}
        changed.run();
    }
    boolean failed(String url){return url.equals(detail.url)&&detail.image==null;}
    void trim(){if(detail.token<=0)detail.drop();}
    void destroy(){
        page.removeCallbacks(expire);
        detail.drop();extra.drop();
        workers.shutdownNow();
    }
}
