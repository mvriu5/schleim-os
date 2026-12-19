package de.schleimos.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;
import android.webkit.WebView;

/** Draw the cursor on the Android UI thread, independently of WebView rasterization. */
final class GridFocus extends View {
    private final Paint stroke=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds=new RectF();
    private int kind,index,count;
    private float left,top,width,height,dx,dy,radius;
    private boolean highContrast;
    private boolean presented;
    private long epoch;
    private long received;
    boolean measure;

    private final PosterRow posters;
    GridFocus(Context context,PosterRow posters) {
        super(context);
        this.posters=posters;
        stroke.setStyle(Paint.Style.STROKE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void bind(WebView screen,int grid,int selected,int size,boolean motion,boolean contrast,float x,float y,float w,float h,
              float stepX,float stepY,float corner) {
        boolean entering=kind!=grid;
        if(entering)clear();
        if(grid<GridNavigation.APPS||grid>GridNavigation.SETTINGS||
           selected<0||selected>=size||!(w>0&&h>0)){clear();return;}
        kind=grid;index=selected;count=size;highContrast=contrast;
        left=x;top=y;width=w;height=h;dx=stepX;dy=stepY;radius=corner;
        if(hasCards())posters.bind(kind,index,size,x,y,w,h,dx,dy,motion);
        // A JS bridge call can arrive before Chromium has committed the new
        // screen. Accept keys immediately but reveal overlays with that frame.
        if(entering){
            screen.postVisualStateCallback(epoch,new WebView.VisualStateCallback(){
                @Override public void onComplete(long request){
                    if(request!=epoch||kind!=grid)return;
                    presented=true;
                    if(hasCards())posters.setVisibility(VISIBLE);
                    invalidate();
                }
            });
        }
        invalidate();
    }
    boolean hasCards(){return kind>0&&kind!=GridNavigation.SETTINGS&&
        (posters.gridEnabled()||kind==GridNavigation.POSTERS&&posters.enabled());}

    void clear(){
        epoch++;presented=false;
        if(hasCards())posters.reset();
        posters.setVisibility(INVISIBLE);
        if(kind!=0)invalidate();
        kind=0;
        received=0;
    }
    boolean active(){return kind!=0;}

    String move(int code) {
        if(!active()||code<19||code>22)return null;
        int from=index, next=GridNavigation.next(kind,from,count,code);
        if(next<0){clear();return null;}
        if(next!=from){
            index=next;
            if(measure)received=System.nanoTime();
            if(hasCards())posters.select(next);
            invalidate();
        }
        // The WebView checks the source position before accepting an absolute move.
        return "key("+code+",true,"+kind+","+from+","+next+","+count+")";
    }

    @Override protected void onDraw(Canvas canvas) {
        if(!active()||!presented||kind==GridNavigation.APPS&&posters.gridEnabled()&&!posters.showing())return;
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
        if(received!=0){
            android.util.Log.i("SchleimFocus","input_ns="+received+" draw_ns="+System.nanoTime());
            received=0;
        }
    }
}
