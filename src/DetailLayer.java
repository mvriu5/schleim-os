package de.schleimos.tv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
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
    void attach(View view){page=view;}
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
            Bitmap image=read(url,width);
            if(ticket!=extra.generation)return;
            page.post(()->{
                if(ticket!=extra.generation)return;
                extra.pending=null;extra.task=null;
                if(image==null)return;
                extra.token=owner;
                extra.image=image;
                extra.url=url;
                page.invalidate();
            });
        };
        workers.execute(extra.task);
    }
    DetailLayer(MediaCache media){
        this.media=media;
        workers.allowCoreThreadTimeOut(true);
    }
    private Bitmap read(String url,int width){
        try(InputStream input=media.image(Uri.parse(url))){
            BitmapFactory.Options opts=new BitmapFactory.Options();
            if(width<=720&&url.contains("/s1440/"))opts.inSampleSize=2;
            Bitmap bitmap=BitmapFactory.decodeStream(input,null,opts);
            if(bitmap!=null)bitmap.prepareToDraw();
            return bitmap;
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
            Bitmap result=read(url,width);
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
        page.invalidate();
    }
    boolean failed(String url){return url.equals(detail.url)&&detail.image==null;}
    void trim(){if(detail.token<=0)detail.drop();}
    void destroy(){
        page.removeCallbacks(expire);
        detail.drop();extra.drop();
        workers.shutdownNow();
    }
}
