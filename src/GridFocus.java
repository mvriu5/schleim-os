package de.schleimos.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;
import android.text.TextPaint;
import android.text.TextUtils;
import org.json.JSONArray;

/** Draw the cursor on the Android UI thread, in the same traversal as the native grid. */
final class GridFocus extends View {
    private final Paint stroke=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds=new RectF();
    private int kind,index,count;
    private float left,top,width,height,dx,dy,radius;
    private boolean highContrast;
    private boolean presented,tabs;
    void tabs(boolean value){if(tabs!=value){tabs=value;glide=0;invalidate();}}
    private boolean appBackdrop;
    private boolean confirming;
    private boolean animate;
    private long glide,lastMove,pressedAt;
    private float fromX,fromY;
    private final Runnable releasePress=()->{confirming=false;invalidate();};
    void press(){
        if(!active()||!presented)return;
        confirming=true;
        glide=0;
        pressedAt=SystemClock.uptimeMillis();
        removeCallbacks(releasePress);
        postDelayed(releasePress,115);
        invalidate();
    }

    // While the cards slide in, the cursor belongs to them.
    private float shiftX,shiftY,drawnX,drawnY;
    private int glideMs;
    void follow(float x,float y){
        if(shiftX==x&&shiftY==y)return;
        shiftX=x;shiftY=y;
        if(hasCards())invalidate();
    }
    private long received;
    boolean measure;
    private final NavStrip bar=new NavStrip();
    void navigationIcons(android.graphics.Bitmap bitmap){bar.sprite(bitmap);invalidate();}
    private final TextPaint label=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private JSONArray previous;
    private String title,subtitle;
    private int previousWidth;
    // Identity is stable across overlapping windows. Cache text shaping
    // for the last few cards so a reversal only redraws the labels.
    private final JSONArray[] captions=new JSONArray[8];
    private final String[] titles=new String[8],subtitles=new String[8];
    private int captionSlot;

    private final PosterRow posters;
    GridFocus(Context context,PosterRow posters) {
        super(context);
        this.posters=posters;
        stroke.setStyle(Paint.Style.STROKE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void bind(int grid,int selected,int size,boolean motion,boolean contrast,float x,float y,float w,float h,
              float stepX,float stepY,float corner) {
        boolean entering=kind!=grid;
        if(entering&&appBackdrop&&grid==GridNavigation.APPS){
            appBackdrop=false;
            posters.highlight(true);

        }else if(entering)clear();
        if(grid<GridNavigation.APPS||grid>GridNavigation.SETTINGS||
           selected<0||selected>=size||!(w>0&&h>0)){clear();return;}
        kind=grid;index=selected;count=size;highContrast=contrast;
        animate=motion;glide=lastMove=0;
        left=x;top=y;width=w;height=h;dx=stepX;dy=stepY;radius=corner;
        if(hasCards())posters.bind(kind,index,size,x,y,w,h,dx,dy,motion);
        reveal();
    }
    void topNav(int selected,String data,boolean motion,boolean contrast,boolean keep){
        boolean entering=kind!=GridNavigation.NAV;
        if(keep&&kind==GridNavigation.APPS&&posters.gridEnabled()){
            appBackdrop=true;
            posters.highlight(false);

            presented=false;
        }else if(entering||appBackdrop&&!keep){clear();entering=true;}
        count=bar.bind(data,selected,motion,contrast);
        if(count==0){clear();return;}
        kind=GridNavigation.NAV;
        animate=motion;glide=lastMove=0;
        index=selected;
        reveal();
    }
    private void reveal(){
        presented=true;
        if(hasCards()||appBackdrop)posters.show(true);
        invalidate();
    }
    boolean hasCards(){return kind>0&&kind<=GridNavigation.RELATED&&
        (posters.gridEnabled()||kind==GridNavigation.POSTERS&&posters.enabled());}

    void clear(){
        tabs=false;
        confirming=false;
        removeCallbacks(releasePress);
        presented=false;
        if(hasCards()||appBackdrop)posters.reset();
        appBackdrop=false;
        posters.highlight(true);
        posters.show(false);
        shiftX=shiftY=drawnX=drawnY=0;
        if(kind!=0)invalidate();
        kind=0;
        received=0;
        previous=null;
        java.util.Arrays.fill(captions,null);
        java.util.Arrays.fill(titles,null);
        java.util.Arrays.fill(subtitles,null);
    }
    boolean active(){return kind!=0;}
    boolean keepsApps(){return kind==GridNavigation.NAV&&appBackdrop;}
    boolean moveNav(int next,int size){
        if(kind!=GridNavigation.NAV||count!=size||!presented)return false;
        select(next);
        return true;
    }
    void motion(boolean enabled){
        if(animate==enabled)return;
        animate=enabled;
        bar.motion(enabled);
        posters.motion(enabled);
        glide=lastMove=0;
        if(presented)invalidate();
    }
    private int slot(int at){
        return kind==GridNavigation.RELATED?at-GridNavigation.first(kind,at,count):at%GridNavigation.COLUMNS;
    }
    private float rowOffset(int at){
        return kind==GridNavigation.SETTINGS?at/5*dy-(at>=10?.0165f:0):at>=5?dy:0;
    }

    void select(int next){
        if(!active()||next==index||next<0||next>=count)return;
        if(confirming){confirming=false;removeCallbacks(releasePress);}
        glide=0;
        if(animate&&!tabs&&hasCards()&&posters.showing()){
            // Scroll is handled by the poster layer. Glide only across a shared viewport.
            // A new key continues from the position on screen. Quick runs shorten the way
            // so that the cursor has arrived before the next key.
            long now=SystemClock.uptimeMillis(),interval=now-lastMove;
            int longest=Motion.ms(Motion.FOCUS);
            if(longest>0&&interval>=70&&drawnX+drawnY!=0&&
               GridNavigation.first(kind,index,count)==GridNavigation.first(kind,next,count)){
                fromX=drawnX-(left+slot(next)*dx);
                fromY=drawnY-(top+rowOffset(next));
                if(Math.abs(fromX)<1.6f*dx&&(fromY==0||Math.abs(fromY)<1.6f*dy)){
                    glideMs=(int)Math.min(longest,Math.max(40,interval-16));
                    glide=now;
                    Motion.start(Motion.FOCUS,now);
                }
            }
            lastMove=now;
        }
        index=next;
        if(measure)received=System.nanoTime();
        if(hasCards())posters.select(next);
        else if(kind==GridNavigation.NAV)bar.move(next);
        invalidate();
    }

    private void caption(Canvas canvas,int unit){
        JSONArray metadata=posters.metadata(index);
        if(metadata==null)metadata=previous;
        if(metadata==null)return;
        if(previous!=metadata||previousWidth!=unit){
            if(previousWidth!=unit)java.util.Arrays.fill(captions,null);
            int slot=0;
            while(slot<captions.length&&captions[slot]!=metadata)slot++;
            if(slot<captions.length){
                title=titles[slot];subtitle=subtitles[slot];
            }else{
                JSONArray item=metadata;
                label.setTextSize(.0312f*unit);
                label.setLetterSpacing(-.045f);
                label.setFakeBoldText(true);
                title=TextUtils.ellipsize(item.optString(1),label,.885f*unit,TextUtils.TruncateAt.END).toString();
                label.setTextSize(.0134f*unit);
                label.setLetterSpacing(-.02f);
                label.setFakeBoldText(false);
                subtitle=TextUtils.ellipsize(item.optString(7),label,.885f*unit,TextUtils.TruncateAt.END).toString();
                captions[captionSlot]=metadata;
                titles[captionSlot]=title;subtitles[captionSlot]=subtitle;
                captionSlot=(captionSlot+1)%captions.length;
            }
            previous=metadata;previousWidth=unit;
        }
        label.setTextSize(.0312f*unit);
        label.setLetterSpacing(-.045f);
        label.setFakeBoldText(true);
        label.setColor(0xffffffff);
        canvas.drawText(title,.0575f*unit,.115f*unit,label);
        label.setTextSize(.0134f*unit);
        label.setLetterSpacing(-.02f);
        label.setFakeBoldText(false);
        label.setColor(0xffebebef);
        canvas.drawText(subtitle,.0575f*unit,.141f*unit,label);
    }
    @Override protected void onDraw(Canvas canvas) {
        if(kind==0||!presented||kind==GridNavigation.APPS&&posters.gridEnabled()&&!posters.showing())return;
        if(kind==GridNavigation.NAV){
            if(bar.draw(canvas,getWidth(),confirming))postInvalidateOnAnimation();
        }else{
            if(kind==GridNavigation.POSTERS&&posters.gridEnabled())caption(canvas,getWidth());
            if(!tabs)drawCursor(canvas);
        }
        if(received!=0){
            android.util.Log.i("SchleimFocus","input_ns="+received+" draw_ns="+System.nanoTime());
            received=0;
        }
    }
    private void drawCursor(Canvas canvas){
        float unit=getWidth();
        float x=(left+slot(index)*dx)*unit;
        float y=(top+rowOffset(index))*unit;
        if(glide!=0){
            // The first frame already moves, so a press is visible at once.
            float rest=1-Motion.ease(Motion.progress(SystemClock.uptimeMillis()+5,glide,glideMs));
            x+=fromX*rest*unit;y+=fromY*rest*unit;
            if(rest>0)postInvalidateOnAnimation();else glide=0;
        }
        drawnX=x/unit;drawnY=y/unit;
        x+=shiftX;y+=shiftY;
        bounds.set(x,y,x+width*unit,y+height*unit);
        if(hasCards()&&posters.gridEnabled()&&posters.expanding()){
            posters.ease(bounds);
            postInvalidateOnAnimation();
        }
        float r=radius*unit;
        if(confirming){
            if(animate&&kind<=GridNavigation.RELATED){
                float t=Math.min(1,(SystemClock.uptimeMillis()-pressedAt)/115f);
                float shrink=.04f*t*(1-t);
                bounds.inset(bounds.width()*shrink,bounds.height()*shrink);
                if(t<1)postInvalidateOnAnimation();
            }
            stroke.setStyle(Paint.Style.FILL);
            stroke.setColor(0x35ffffff);
            canvas.drawRoundRect(bounds,r,r,stroke);
        }
        boolean outlined=kind>=GridNavigation.APPS&&kind<=GridNavigation.RELATED;
        if(highContrast||outlined){
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setColor(0xffffffff);
            stroke.setStrokeWidth(Math.max(2f,unit*(highContrast?.003f:.0018f)));
            canvas.drawRoundRect(bounds,r,r,stroke);
        }else{
            // A static highlight requires no pulse timer or extra render frames.
            stroke.setStyle(Paint.Style.FILL);
            stroke.setColor(0x0dffffff);
            canvas.drawRoundRect(bounds,r,r,stroke);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeWidth(Math.max(1f,unit*.001f));
            stroke.setColor(0xafffffff);
            float right=bounds.right,bottom=bounds.bottom,d=2*r;
            canvas.drawArc(x,y,x+d,y+d,180,90,false,stroke);
            canvas.drawArc(right-d,y,right,y+d,270,90,false,stroke);
            stroke.setColor(0x88ffffff);
            canvas.drawArc(x,bottom-d,x+d,bottom,90,90,false,stroke);
            canvas.drawArc(right-d,bottom-d,right,bottom,0,90,false,stroke);
        }
    }
}
