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
        void drop(){generation++;token=0;pending=url=null;image=null;}
    }
    private final Slot detail=new Slot();
    private final Runnable expire=()->{if(detail.token<=0)detail.drop();};
    private final Slot extra=new Slot();
    private View page;
    void attach(View view){page=view;}
    Bitmap current(String url){return url.equals(detail.url)?detail.image:null;}
    Bitmap extra(String url){return url.equals(extra.url)?extra.image:null;}
    void auxiliary(String url){
        if(url.isEmpty()){extra.drop();return;}
        if(url.equals(extra.pending))return;
        if(url.equals(extra.url)){
            extra.generation++;
            extra.pending=null;
            return;
        }
        int ticket=++extra.generation;
        extra.pending=url;
        int width=page.getWidth();
        workers.execute(()->{
            if(ticket!=extra.generation)return;
            Bitmap image=read(url,width);
            page.post(()->{
                if(ticket!=extra.generation)return;
                extra.pending=null;
                extra.image=image;
                extra.url=url;
                page.invalidate();
            });
        });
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
            detail.generation++;detail.pending=null;
            page.postDelayed(expire,12000);
            return;
        }
        if(url.equals(detail.pending))return;
        int generation=++detail.generation;
        detail.pending=null;
        if(url.isEmpty())return;
        if(detail.image!=null&&url.equals(detail.url)){complete(detail,detail.image,url);return;}
        detail.pending=url;
        int width=page.getWidth();
        workers.execute(()->{
            if(generation!=detail.generation)return;
            Bitmap result=read(url,width);
            page.post(()->{if(generation==detail.generation)complete(detail,result,url);});
        });
    }
    private void complete(Slot slot,Bitmap result,String url){
        slot.pending=null;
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
