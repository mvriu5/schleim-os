package de.schleimos.tv;

import android.content.Context;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;

/** The one poster that travels between a grid and the title page. Moving it only changes
 * view transforms. The picture itself is recorded once, plus a short caption dissolve. */
final class SharedPoster extends View {
    // Design coordinates on the 1280 wide surface, aligned with the right margin.
    static final float X=988, Y=50, W=222, H=333;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF box=new RectF();
    private final Path clip=new Path();
    private final RectF from=new RectF();
    private Bitmap image,previous;
    private boolean raw,open,flying;
    private long blend;
    private Runnable landed;
    private String url="";

    SharedPoster(Context context){
        super(context);
        setPivotX(0);setPivotY(0);
        setVisibility(INVISIBLE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    @Override public boolean hasOverlappingRendering(){return false;}
    @Override protected void onMeasure(int w,int h){
        float unit=MeasureSpec.getSize(w)/1280f;
        setMeasuredDimension(Math.round(W*unit),Math.round(H*unit));
    }
    private float unit(){return getWidth()/W;}
    private void place(RectF r){
        setTranslationX(r.left);setTranslationY(r.top);
        setScaleX(r.width()/getWidth());setScaleY(r.height()/getHeight());
    }
    boolean flying(){return flying;}
    boolean open(){return open;}
    boolean shows(String address){return open&&address.equals(url)&&image!=null;}

    /** Null source or picture: appear in place once the poster has been decoded. */
    void open(String address,RectF source,Bitmap card,boolean square){
        boolean resume=flying&&address.equals(url);
        settle(false);
        url=address;open=true;
        if(!resume){image=previous=null;blend=0;}
        if(getWidth()==0){place(address);return;}
        int duration=Motion.start(Motion.HERO,SystemClock.uptimeMillis());
        if(resume||source!=null&&card!=null){
            if(!resume){image=card;raw=square;place(source);setAlpha(1);}
            setVisibility(VISIBLE);
            invalidate();
            fly(X*unit(),Y*unit(),1,1,1,duration);
        }else{
            setVisibility(INVISIBLE);
            place(address);
        }
    }
    private void place(String address){
        setTranslationX(X*unit());setTranslationY(Y*unit());setScaleX(1);setScaleY(1);
    }
    /** The clean poster dissolves out of the captioned card. Late pictures are ignored. */
    void picture(String address,Bitmap clean){
        if(!open||!address.equals(url)||clean==null)return;
        if(image==null){
            image=clean;raw=false;
            setVisibility(VISIBLE);
            setAlpha(0);
            animate().alpha(1).setDuration(Motion.ms(Motion.DIALOG)).setInterpolator(Motion.OUT).start();
        }else morph(clean);
        invalidate();
    }
    private void morph(Bitmap next){
        if(next==image)return;
        previous=Motion.on()?image:null;
        blend=previous==null?0:SystemClock.uptimeMillis();
        image=next;
        if(previous==null)raw=false;
        invalidate();
    }
    /** Back to the card it came from. Without a visible card it simply fades. */
    void close(RectF target,Bitmap card,Runnable done){
        if(!open&&!flying){if(done!=null)done.run();return;}
        boolean visible=getVisibility()==VISIBLE&&image!=null;
        settle(true);
        open=false;
        int duration=Motion.start(Motion.HERO,SystemClock.uptimeMillis());
        if(!visible||duration==0){hide();if(done!=null)done.run();return;}
        landed=done;
        if(target==null){
            float s=.96f;
            fly(getTranslationX()+getWidth()*(1-s)/2,getTranslationY()+getHeight()*(1-s)/2,s*getScaleX(),s*getScaleY(),0,duration*2/3);
        }else{
            if(card!=null)morph(card);
            fly(target.left,target.top,target.width()/getWidth(),target.height()/getHeight(),1,duration);
        }
    }
    private void fly(float x,float y,float sx,float sy,float alpha,int duration){
        flying=true;
        if(duration==0){
            setTranslationX(x);setTranslationY(y);setScaleX(sx);setScaleY(sy);setAlpha(alpha);
            arrive();
            return;
        }
        // Always starts from the current transform, so a reversal never jumps.
        animate().translationX(x).translationY(y).scaleX(sx).scaleY(sy).alpha(alpha)
            .setDuration(duration).setInterpolator(Motion.OUT).withEndAction(this::arrive).start();
    }
    private void arrive(){
        flying=false;
        Runnable done=landed;
        landed=null;
        if(!open)hide();
        if(done!=null)done.run();
    }
    // Stop where it is. The pending landing still has to restore the hidden card.
    private void settle(boolean keepPlace){
        animate().cancel();
        Runnable done=landed;
        landed=null;flying=false;
        if(done!=null)done.run();
    }
    /** A new key never waits for the flight. */
    void finish(){
        if(!flying)return;
        animate().cancel();
        if(open)place(url);
        setAlpha(1);
        arrive();
    }
    void hide(){
        settle(false);
        open=false;url="";
        image=previous=null;blend=0;
        setVisibility(INVISIBLE);
        invalidate();
    }
    void trim(){if(!open&&!flying)hide();}
    @Override protected void onDraw(Canvas c){
        if(image==null)return;
        box.set(0,0,getWidth(),getHeight());
        float t=1;
        if(blend!=0){
            t=Motion.ease(Motion.progress(SystemClock.uptimeMillis(),blend,200));
            if(t<1)postInvalidateOnAnimation();
            else{blend=0;previous=null;raw=false;}
        }
        if(previous!=null&&t<1)picture(c,previous,255,raw);
        picture(c,image,Math.round(255*t),raw&&previous==null);
    }
    private void picture(Canvas c,Bitmap b,int alpha,boolean square){
        paint.setAlpha(alpha);
        if(!square){c.drawBitmap(b,null,box,paint);return;}
        float r=getWidth()*26f/320;
        clip.rewind();clip.addRoundRect(box,r,r,Path.Direction.CW);
        c.save();c.clipPath(clip);
        c.drawBitmap(b,null,box,paint);
        c.restore();
    }
}
