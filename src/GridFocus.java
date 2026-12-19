package de.schleimos.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.text.TextPaint;
import android.text.TextUtils;
import org.json.JSONArray;
import org.json.JSONException;

/** Draw the cursor on the Android UI thread, in the same traversal as the native grid. */
final class GridFocus extends View {
    private final Paint stroke=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds=new RectF();
    private int kind,index,count;
    private float left,top,width,height,dx,dy,radius;
    private boolean highContrast;
    private boolean presented,tabs;
    void tabs(boolean value){if(tabs!=value){tabs=value;invalidate();}}
    private boolean appBackdrop;
    private boolean confirming;
    private final Runnable releasePress=()->{confirming=false;invalidate();};
    void press(){
        if(!active()||!presented)return;
        confirming=true;
        removeCallbacks(releasePress);
        postDelayed(releasePress,115);
        invalidate();
    }

    private long received;
    boolean measure;
    private final NavStrip bar=new NavStrip();
    private final TextPaint label=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private String previous,title,subtitle;
    private int previousWidth;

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
        count=bar.bind(getContext(),data,selected,motion,contrast);
        if(count==0){clear();return;}
        kind=GridNavigation.NAV;
        index=selected;
        reveal();
    }
    private void reveal(){
        presented=true;
        if(hasCards()||appBackdrop)posters.setVisibility(VISIBLE);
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
        posters.setVisibility(INVISIBLE);
        if(kind!=0)invalidate();
        kind=0;
        received=0;
        previous=null;
    }
    boolean active(){return kind!=0;}

    void select(int next){
        if(!active()||next==index||next<0||next>=count)return;
        index=next;
        if(measure)received=System.nanoTime();
        if(hasCards())posters.select(next);
        else if(kind==GridNavigation.NAV)bar.move(next);
        invalidate();
    }

    private void caption(Canvas canvas,int unit){
        String metadata=posters.metadata(index);
        if(metadata==null)metadata=previous;
        if(metadata==null)return;
        if(previous!=metadata||previousWidth!=unit){
            try{
                JSONArray item=new JSONArray(metadata);
                label.setTextSize(.0312f*unit);
                label.setLetterSpacing(-.045f);
                label.setFakeBoldText(true);
                title=TextUtils.ellipsize(item.optString(1),label,.885f*unit,TextUtils.TruncateAt.END).toString();
                label.setTextSize(.0134f*unit);
                label.setLetterSpacing(-.02f);
                label.setFakeBoldText(false);
                subtitle=TextUtils.ellipsize(item.optString(7),label,.885f*unit,TextUtils.TruncateAt.END).toString();
                previous=metadata;previousWidth=unit;
            }catch(JSONException bad){return;}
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
        int slot=kind==GridNavigation.RELATED?index-GridNavigation.first(kind,index,count):index%5;
        float x=(left+slot*dx)*unit;
        float y=(top+(kind==GridNavigation.SETTINGS?index/5*dy-(index>=10?.0165f:0):index>=5?dy:0))*unit;
        bounds.set(x,y,x+width*unit,y+height*unit);
        if(hasCards()&&posters.gridEnabled()&&posters.expanding()){
            posters.ease(bounds);
            postInvalidateOnAnimation();
        }
        float r=radius*unit;
        if(confirming){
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
