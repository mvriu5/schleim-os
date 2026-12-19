package de.schleimos.tv;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import java.io.InputStream;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.json.JSONArray;

/** Below the transparent areas of the browser. Text, controls and badges stay in HTML. */
final class ArtworkLayer extends View {
    private final MediaCache media;
    private final Consumer<String> callback;
    private final ThreadPoolExecutor work=new ThreadPoolExecutor(2,2,4,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(10),new ThreadPoolExecutor.DiscardOldestPolicy());
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Paint scene=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF rect=new RectF();
    private final Path clip=new Path();
    private final Bitmap[] covers=new Bitmap[5];
    private final String[] urls=new String[5];
    private volatile int row,shot;
    private Bitmap previous,current;
    private String address;
    private long start;
    private boolean paused;

    ArtworkLayer(Context context,MediaCache media,Consumer<String> callback){
        super(context);
        this.media=media;
        this.callback=callback;
        work.allowCoreThreadTimeOut(true);
        ColorMatrix color=new ColorMatrix();
        color.setSaturation(.55f);
        scene.setColorFilter(new ColorMatrixColorFilter(color));
    }
    synchronized Bitmap source(String url){
        for(int i=0;i<5;i++)if(url.equals(urls[i]))return covers[i];
        return null;
    }
    private Bitmap read(String url,int width){
        try(InputStream input=media.image(Uri.parse(url)).getData()){
            BitmapFactory.Options o=new BitmapFactory.Options();
            o.inSampleSize=url.contains("/s1440/")&&width<=720?2:1;
            Bitmap b=BitmapFactory.decodeStream(input,null,o);
            if(b!=null&&url.contains("/backdrop/")&&width>0){
                // Crop, scale and desaturate once. Later frames only change opacity.
                int target=Math.min(b.getWidth(),width);
                int height=Math.round(target*34f/63f);
                Bitmap fitted=Bitmap.createBitmap(target,height,Bitmap.Config.ARGB_8888);
                float scale=Math.max((float)target/b.getWidth(),(float)height/b.getHeight());
                float x=(target-b.getWidth()*scale)/2,y=(height-b.getHeight()*scale)*.3f;
                new Canvas(fitted).drawBitmap(b,null,new RectF(x,y,x+b.getWidth()*scale,y+b.getHeight()*scale),scene);
                b.recycle();
                b=fitted;
            }
            if(b!=null)b.prepareToDraw();
            return b;
        }catch(Exception|OutOfMemoryError unavailable){return null;}
    }
    synchronized void home(int token,JSONArray list){
        row=token;
        for(int i=0;i<5;i++){
            final int slot=i;
            String url=list.optString(i,"");
            if(url.equals(urls[i])&&covers[i]!=null){loaded(token,i,true);continue;}
            covers[i]=null;urls[i]=url;
            if(url.isEmpty())continue;
            work.execute(()->{
                if(token!=row)return;
                Bitmap result=read(url,332);
                post(()->{
                    if(token!=row)return;
                    synchronized(this){covers[slot]=result;}
                    loaded(token,slot,result!=null);
                });
            });
        }
        invalidate();
    }
    private void loaded(int token,int slot,boolean ok){
        if(ok)invalidate();
        callback.accept("Spotlight.imageReady("+token+","+slot+","+ok+")");
    }
    void backdrop(int token,String url,boolean motion){
        shot=token;
        if(url.isEmpty()){
            previous=null;start=0;
            if(token==0){current=null;address=null;}
            invalidate();return;
        }
        if(url.equals(address)&&current!=null){invalidate();ready(token,true);return;}
        int width=Math.round(getWidth()*.63f);
        work.execute(()->{
            if(shot!=token)return;
            Bitmap next=read(url,width);
            post(()->{
                if(shot!=token)return;
                if(next!=null){
                    previous=motion&&!paused?current:null;
                    current=next;address=url;
                    start=previous!=null?SystemClock.uptimeMillis():0;
                    invalidate();
                }
                ready(token,next!=null);
            });
        });
    }
    private void ready(int token,boolean ok){
        callback.accept("Shelf.sceneReady("+token+","+ok+")");
    }
    void pause(boolean value){
        paused=value;
        if(value){previous=null;start=0;}
        else invalidate();
    }
    void trim(){
        previous=null;start=0;
        if(shot==0){current=null;address=null;}
        invalidate();
    }
    void destroy(){row=shot=-1;work.shutdownNow();}
    private void drawScene(Canvas c,Bitmap b,float w,int alpha){
        rect.set(w*.37f,0,w,w*.34f);
        paint.setAlpha(alpha);
        c.drawBitmap(b,null,rect,paint);
    }
    @Override protected void onDraw(Canvas c){
        float w=getWidth();
        c.drawColor(0xff090a0f);
        if(current!=null&&shot!=0){
            c.save();
            c.clipRect(.37f*w,0,w,.34f*w);
            float t=start==0?1:Math.min(1,(SystemClock.uptimeMillis()-start)/260f);
            if(t<1&&previous!=null){
                drawScene(c,previous,w,255);
                postInvalidateOnAnimation();
            }else previous=null;
            drawScene(c,current,w,Math.round(255*t*t*(3-2*t)));
            c.restore();
            return;
        }
        paint.setAlpha(255);
        for(int i=0;i<5;i++){
            Bitmap b=covers[i];
            if(b==null)continue;
            float x=(.055f+.1808f*i)*w,y=.3808f*w;
            rect.set(x,y,x+.1668f*w,y+.2502f*w);
            clip.rewind();
            clip.addRoundRect(rect,.0125f*w,.0125f*w,Path.Direction.CW);
            c.save();c.clipPath(clip);
            c.drawBitmap(b,null,rect,paint);
            c.restore();
        }
    }
}
