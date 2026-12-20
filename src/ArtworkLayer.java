package de.schleimos.tv;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.os.SystemClock;
import android.view.View;
import java.io.InputStream;
import java.util.concurrent.*;
import org.json.JSONArray;

/** Cached artwork underneath the native launcher. */
final class ArtworkLayer extends View {
    private static final int FADE_MS=260;
    private final MediaCache media;
    private final ThreadPoolExecutor work=new ThreadPoolExecutor(2,2,4,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(10),new ThreadPoolExecutor.DiscardOldestPolicy());
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Paint scene=new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RectF rect=new RectF();
    private final RectF[] bounds=new RectF[5];
    private final Path[] clips=new Path[5];
    private final Bitmap[] covers=new Bitmap[5];
    private final String[] urls=new String[5];
    private volatile int row,shot;
    private Bitmap previous,current;
    private String address,previousAddress;
    private Runnable pendingScene;
    private long start;
    private boolean paused,hero;
    void hero(boolean value){if(hero!=value){hero=value;invalidate();}}

    ArtworkLayer(Context context,MediaCache media){
        super(context);
        this.media=media;
        for(int i=0;i<5;i++){bounds[i]=new RectF();clips[i]=new Path();}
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
        try(InputStream input=media.image(Uri.parse(url))){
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
        boolean changed=false;
        for(int i=0;i<5;i++){
            final int slot=i;
            String url=list.optString(i,"");
            if(url.equals(urls[i])&&covers[i]!=null)continue;
            changed|=covers[i]!=null;
            covers[i]=null;urls[i]=url;
            if(url.isEmpty())continue;
            work.execute(()->{
                if(token!=row)return;
                Bitmap result=read(url,332);
                post(()->{
                    if(token!=row)return;
                    synchronized(this){covers[slot]=result;}
                    if(result!=null)invalidate();
                });
            });
        }
        if(changed)invalidate();
    }
    private void present(String url,Bitmap next,boolean motion){
        previous=motion&&!paused?current:null;
        previousAddress=previous!=null?address:null;
        current=next;address=url;
        start=previous!=null?SystemClock.uptimeMillis():0;
        invalidate();
    }
    void backdrop(int token,String url,boolean motion){
        boolean hidden=shot==0;
        shot=token;
        if(pendingScene!=null){work.remove(pendingScene);pendingScene=null;}
        if(url.isEmpty()){
            boolean changed=previous!=null||(hidden!=(token==0)&&current!=null);
            previous=null;start=0;
            if(token==0){current=null;address=null;}
            if(changed)invalidate();
            return;
        }
        if(url.equals(address)&&current!=null){if(hidden)invalidate();return;}
        if(previous!=null&&url.equals(previousAddress)){
            // Reverse the smoothstep at the current opacity instead of restarting it.
            long elapsed=Math.min(FADE_MS,SystemClock.uptimeMillis()-start);
            present(url,previous,motion);
            if(previous!=null)start-=FADE_MS-elapsed;
            return;
        }
        int width=Math.round(getWidth()*.63f);
        pendingScene=()->{
            if(shot!=token)return;
            Bitmap next=read(url,width);
            if(shot!=token)return;
            post(()->{
                if(shot!=token)return;
                pendingScene=null;
                if(next!=null)present(url,next,motion);
            });
        };
        work.execute(pendingScene);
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
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        super.onSizeChanged(w,h,oldW,oldH);
        for(int i=0;i<5;i++){
            float x=(.055f+.1808f*i)*w,y=.3808f*w;
            bounds[i].set(x,y,x+.1668f*w,y+.2502f*w);
            clips[i].rewind();
            clips[i].addRoundRect(bounds[i],.0125f*w,.0125f*w,Path.Direction.CW);
        }
    }
    private void drawScene(Canvas c,Bitmap b,float w,int alpha){
        rect.set(w*(hero?.26f:.37f),0,w,w*(hero?.41625f:.34f));
        paint.setAlpha(alpha);
        c.drawBitmap(b,null,rect,paint);
    }
    @Override protected void onDraw(Canvas c){
        float w=getWidth();
        c.drawColor(0xff090a0f);
        if(current!=null&&shot!=0){
            c.save();
            c.clipRect((hero?.26f:.37f)*w,0,w,(hero?.3808f:.34f)*w);
            float t=start==0?1:Math.min(1,(SystemClock.uptimeMillis()-start)/(float)FADE_MS);
            if(t<1&&previous!=null){
                drawScene(c,previous,w,255);
                postInvalidateOnAnimation();
            }else {previous=null;start=0;}
            drawScene(c,current,w,Math.round(255*t*t*(3-2*t)));
            c.restore();
            if(!hero)return;
        }
        paint.setAlpha(255);
        for(int i=0;i<5;i++){
            Bitmap b=covers[i];
            if(b==null)continue;
            c.save();c.clipPath(clips[i]);
            c.drawBitmap(b,null,bounds[i],paint);
            c.restore();
        }
    }
}
