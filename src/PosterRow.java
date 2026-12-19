package de.schleimos.tv;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.View;
import android.widget.FrameLayout;
import org.json.JSONArray;
import java.io.InputStream;
import java.util.concurrent.*;
import java.util.function.IntConsumer;

/** One interactive five-card row. All decoding, text layout and compositing is off the UI thread. */
final class PosterRow extends FrameLayout {
    private final MediaCache media;
    private final IntConsumer ready;
    private final ThreadPoolExecutor decoder=new ThreadPoolExecutor(1,1,5,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(1),new ThreadPoolExecutor.DiscardOldestPolicy());
    private final LruCache<String,Bitmap> cache=new LruCache<>(12);
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF rect=new RectF();
    private volatile int generation;
    private int first,selected,token;
    private float x,y,w,h,dx;
    private Bitmap[] cards;
    private String mode="web";
    private PosterGL gl;
    private boolean announced;

    PosterRow(Context context,MediaCache media,IntConsumer ready){
        super(context);
        this.media=media;
        this.ready=ready;
        decoder.allowCoreThreadTimeOut(true);
        setWillNotDraw(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }

    boolean enabled(){return !"web".equals(mode);}
    void mode(String next){
        reset();
        mode="gl".equals(next)?"gl":"view".equals(next)?"view":"web";
    }
    void reset(){
        generation++;
        decoder.getQueue().clear();
        cards=null;
        if(gl!=null){removeView(gl);gl=null;}
        invalidate();
    }
    void trim(){cache.evictAll();}
    void destroy(){reset();decoder.shutdownNow();trim();}

    void bind(int index,float x,float y,float w,float h,float dx){
        this.x=x;this.y=y;this.w=w;this.h=h;this.dx=dx;
        selected=index;
        redraw();
    }
    void select(int index){
        selected=index;
        if(cards!=null&&index>=first&&index<first+cards.length)redraw();
    }
    void load(int id,int start,String data,boolean lite){
        if(!enabled())return;
        final int request=++generation;
        cards=null;
        invalidate();
        if(gl!=null)gl.setAlpha(0);
        if(data==null||data.length()>32768)return;
        decoder.execute(()->{
            try{
                JSONArray items=new JSONArray(data);
                if(items.length()<1||items.length()>5)return;
                Bitmap[] result=new Bitmap[items.length()];
                for(int i=0;i<result.length;i++){
                    if(request!=generation)return;
                    JSONArray item=items.getJSONArray(i);
                    String key=lite+item.toString();
                    Bitmap card=cache.get(key);
                    if(card==null){
                        card=compose(item);
                        if(request!=generation||card==null)return;
                        cache.put(key,card);
                    }
                    result[i]=card;
                }
                post(()->{
                    if(request!=generation)return;
                    first=start;cards=result;token=id;announced=false;
                    redraw();
                });
            }catch(Exception|OutOfMemoryError unavailable){
                // Keep the original web cards visible on missing/invalid artwork or memory pressure.
                trim();
            }
        });
    }

    private Bitmap compose(JSONArray item)throws Exception{
        String url=item.getString(0);
        if(!url.startsWith("https://images.justwatch.com/poster/"))return null;
        Bitmap source;
        try(InputStream input=media.image(Uri.parse(url)).getData()){
            source=BitmapFactory.decodeStream(input);
        }
        if(source==null)return null;
        Bitmap out=Bitmap.createBitmap(320,480,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(out);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        float s=Math.max(320f/source.getWidth(),480f/source.getHeight());
        float ox=(320-source.getWidth()*s)/2,oy=(480-source.getHeight()*s)/2;
        c.drawBitmap(source,null,new RectF(ox,oy,320-ox,480-oy),p);
        source.recycle();
        p.setShader(new LinearGradient(0,200,0,480,0x0002050c,0xf802050c,Shader.TileMode.CLAMP));
        c.drawRect(0,200,320,480,p);
        p.setShader(null);
        p.setColor(0x78101823);
        c.drawRoundRect(9,337,311,470,19,19,p);
        TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG);
        for(int i=0;i<3;i++){
            text.setColor(i==2?0xff94ffde:Color.WHITE);
            text.setTextSize(i==0?29:23);
            text.setFakeBoldText(i==0);
            String label=TextUtils.ellipsize(item.getString(i+1),text,279,TextUtils.TruncateAt.END).toString();
            c.drawText(label,20,379+i*36,text);
        }
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(32);
        for(int i=0;i<2;i++)if(item.getBoolean(4+i)){
            int cx=i==0?279:41;
            p.setColor(0xe0081122);
            c.drawCircle(cx,40,25,p);
            c.drawText(i==0?"★":"✓",cx,51,text);
        }
        // Bake one rounded alpha mask into each reusable card for both backends.
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        Path mask=new Path();
        mask.addRoundRect(0,0,320,480,26,26,Path.Direction.CW);
        mask.toggleInverseFillType();
        c.drawPath(mask,p);
        out.prepareToDraw();
        return out;
    }

    private void bounds(RectF box,int i){
        float u=getWidth(),left=(x+i*dx)*u,top=y*u;
        box.set(left,top,left+w*u,top+h*u);
        if(first+i!=selected){
            box.inset(w*u*.02061f,h*u*.02061f);
            box.offset(0,u*.001f);
        }
    }
    private void announce(){
        if(!announced&&cards!=null){
            announced=true;
            ready.accept(token);
        }
    }
    private void redraw(){
        if(cards==null)return;
        if(!"gl".equals(mode)){invalidate();return;}
        int top=Math.round(y*getWidth());
        int height=(int)Math.ceil(h*getWidth());
        if(gl==null){
            gl=new PosterGL(getContext(),this::present,this::fallback);
            LayoutParams params=new LayoutParams(LayoutParams.MATCH_PARENT,height);
            params.topMargin=top;
            addView(gl,params);
        }
        RectF[] boxes=new RectF[cards.length];
        for(int i=0;i<boxes.length;i++){
            bounds(boxes[i]=new RectF(),i);
            boxes[i].offset(0,-top);
        }
        gl.render(cards,boxes,token);
    }
    private void present(int id){
        if(gl!=null&&cards!=null&&token==id){gl.setAlpha(1);announce();}
    }
    private void fallback(PosterGL failed){
        if(gl!=failed)return;
        removeView(gl);gl=null;mode="view";invalidate();
    }
    @Override protected void onDraw(Canvas c){
        if(cards==null||gl!=null)return;
        for(int i=0;i<cards.length;i++){
            bounds(rect,i);
            c.drawBitmap(cards[i],null,rect,paint);
        }
        announce();
    }
}
