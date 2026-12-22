package de.schleimos.tv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.os.Build;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicLong;

/** Recycles private work buffers only. A published picture is an immutable GPU copy, so no
 * view, renderer or running animation can ever see a buffer that is being drawn into again. */
final class Pixels {
    private static final int LIMIT=12<<20;
    private static final ArrayList<Bitmap> free=new ArrayList<>();
    private static int bytes;
    static final AtomicLong decodes=new AtomicLong(), reused=new AtomicLong();

    private static synchronized Bitmap take(int size){
        int best=-1;
        for(int i=0;i<free.size();i++){
            int have=free.get(i).getAllocationByteCount();
            // Do not spend a full scene buffer on a small poster.
            if(have>=size&&have<=size*3&&(best<0||have<free.get(best).getAllocationByteCount()))best=i;
        }
        if(best<0)return null;
        Bitmap found=free.remove(best);
        bytes-=found.getAllocationByteCount();
        return found;
    }
    static void recycle(Bitmap buffer){
        if(buffer==null||!buffer.isMutable()||buffer.isRecycled())return;
        synchronized(Pixels.class){
            int size=buffer.getAllocationByteCount();
            if(free.size()<6&&bytes+size<=LIMIT){free.add(buffer);bytes+=size;return;}
        }
        buffer.recycle();
    }
    /** Nothing outside this list refers to these buffers. */
    static synchronized void trim(){
        for(Bitmap b:free)b.recycle();
        free.clear();bytes=0;
    }
    /** An empty drawing surface owned by the caller until publish() or recycle(). */
    static Bitmap canvas(int width,int height){
        Bitmap b=take(4*width*height);
        if(b!=null){
            b.reconfigure(width,height,Bitmap.Config.ARGB_8888);
            b.setHasAlpha(true);b.eraseColor(0);
            reused.incrementAndGet();
            return b;
        }
        return Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);
    }
    /** Uploads off the render thread and keeps one copy instead of a heap and a texture copy. */
    static Bitmap publish(Bitmap work){
        if(work==null)return null;
        if(Build.VERSION.SDK_INT>=26)try{
            Bitmap gpu=work.copy(Bitmap.Config.HARDWARE,false);
            if(gpu!=null){recycle(work);return gpu;}
        }catch(RuntimeException unavailable){/* Keep the software copy on an unusual driver. */}
        work.prepareToDraw();
        return work;
    }
    private static boolean warmed;
    /** Android starts its graphics thread and text shaping with the first use, which takes longer
     * than the whole launcher setup. Start both beside it. One pixel, nothing is kept. */
    static void warm(){
        synchronized(Pixels.class){if(warmed)return;warmed=true;}
        Thread first=new Thread(()->{
            try{
                publish(Bitmap.createBitmap(1,1,Bitmap.Config.ARGB_8888));
            }catch(RuntimeException|OutOfMemoryError unavailable){/* The first frame does it instead. */}
        },"Graphics warm-up");
        first.start();
        Thread text=new Thread(()->{
            try{
                android.text.TextPaint p=new android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                String sample="Entdecken, Merkliste · IMDb 8,1 für dich";
                p.setTextSize(30);p.setLetterSpacing(-.025f);
                android.text.StaticLayout.Builder.obtain(sample,0,sample.length(),p,300).setMaxLines(3)
                    .setEllipsize(android.text.TextUtils.TruncateAt.END).build();
                for(String face:new String[]{"sans-serif-medium","sans-serif-light"}){
                    p.setTypeface(android.graphics.Typeface.create(face,0));p.measureText(sample);
                }
            }catch(RuntimeException unavailable){/* Only a head start. */}
        },"Text warm-up");
        text.start();
    }
    /** Mutable and private. The size comes from the caller's knowledge of the source. */
    static Bitmap decode(InputStream input,int sample,int expected)throws IOException{
        BitmapFactory.Options o=new BitmapFactory.Options();
        o.inSampleSize=sample;
        o.inMutable=true;
        o.inBitmap=input.markSupported()?take(expected):null;
        if(o.inBitmap!=null)input.mark(2<<20);
        decodes.incrementAndGet();
        Bitmap buffer=o.inBitmap;
        try{
            Bitmap result=BitmapFactory.decodeStream(input,null,o);
            if(buffer!=null){
                if(result==buffer)reused.incrementAndGet();
                else recycle(buffer);
            }
            return result;
        }catch(IllegalArgumentException tooSmall){
            if(buffer==null)throw tooSmall;
            recycle(buffer);
            o.inBitmap=null;
            input.reset();
            return BitmapFactory.decodeStream(input,null,o);
        }
    }
    /** Rounded poster without the caption of the grid card. */
    static Bitmap poster(Bitmap source,int width){
        Bitmap out=canvas(width,width*3/2);
        Canvas c=new Canvas(out);
        float w=out.getWidth(),h=out.getHeight(),r=w*26/320;
        float scale=Math.max(w/source.getWidth(),h/source.getHeight());
        android.graphics.Matrix fit=new android.graphics.Matrix();
        fit.setScale(scale,scale);
        fit.postTranslate((w-source.getWidth()*scale)/2,(h-source.getHeight()*scale)/2);
        android.graphics.BitmapShader fill=new android.graphics.BitmapShader(source,
            android.graphics.Shader.TileMode.CLAMP,android.graphics.Shader.TileMode.CLAMP);
        fill.setLocalMatrix(fit);
        android.graphics.Paint p=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG|android.graphics.Paint.FILTER_BITMAP_FLAG);
        p.setShader(fill);
        c.drawRoundRect(0,0,w,h,r,r,p);
        return publish(out);
    }
}
