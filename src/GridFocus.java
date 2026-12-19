package de.schleimos.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/** Draw the cursor on the Android UI thread, independently of WebView rasterization. */
final class GridFocus extends View {
    private final Paint stroke=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds=new RectF();
    private int kind,index,count;
    private float left,top,width,height,dx,dy,radius;
    private boolean animate;
    private long pulse,received,lastMove;
    private boolean rapid;
    private final Runnable settle=()->{rapid=false;invalidate();};
    boolean measure;

    private final PosterRow posters;
    GridFocus(Context context,PosterRow posters) {
        super(context);
        this.posters=posters;
        stroke.setStyle(Paint.Style.STROKE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void bind(int grid,int selected,int size,boolean motion,float x,float y,float w,float h,
              float stepX,float stepY,float corner) {
        if(grid!=GridNavigation.POSTERS||kind!=grid)clear();
        if((grid!=GridNavigation.APPS&&grid!=GridNavigation.POSTERS)||
           selected<0||selected>=size||!(w>0&&h>0))return;
        kind=grid;index=selected;count=size;animate=motion;
        left=x;top=y;width=w;height=h;dx=stepX;dy=stepY;radius=corner;
        if(grid==GridNavigation.POSTERS&&posters.enabled())posters.bind(index,x,y,w,h,dx);
        invalidate();
    }

    void clear(){
        if(kind==GridNavigation.POSTERS)posters.reset();
        if(kind!=0)invalidate();
        kind=0;
        removeCallbacks(settle);
        rapid=false;
        lastMove=pulse=received=0;
    }
    boolean active(){return kind!=0;}

    String move(int code) {
        if(!active()||code<19||code>22)return null;
        int from=index, next=GridNavigation.next(from,count,code);
        if(next<0){clear();return null;}
        if(next!=from){
            index=next;
            if(measure)received=System.nanoTime();
            if(kind==GridNavigation.POSTERS&&posters.enabled())posters.select(next);
            long now=SystemClock.uptimeMillis();
            rapid=animate&&now-lastMove<190;
            lastMove=now;
            pulse=animate?now:0;
            removeCallbacks(settle);
            if(rapid)postDelayed(settle,150);
            invalidate();
        }
        // The WebView checks the source position before accepting an absolute move.
        return "key("+code+",true,"+kind+","+from+","+next+","+count+")";
    }

    @Override protected void onDraw(Canvas canvas) {
        if(!active())return;
        float unit=getWidth();
        float x=(left+index%GridNavigation.COLUMNS*dx)*unit;
        float y=(top+(index>=GridNavigation.COLUMNS?dy:0))*unit;
        bounds.set(x,y,x+width*unit,y+height*unit);
        // A held arrow gets a steady accent instead of another animation per step.
        float t=rapid?.7f:Math.max(0f,1f-(SystemClock.uptimeMillis()-pulse)/90f);
        float weight=unit*(.0021f+.0013f*t);
        bounds.inset(-weight/2,-weight/2);
        float r=radius*unit+weight/2;
        stroke.setColor(0x99061120);
        stroke.setStrokeWidth(weight+unit*.002f);
        canvas.drawRoundRect(bounds,r,r,stroke);
        stroke.setColor(animate&&t>.25f?0xff96ffda:0xfff0fffa);
        stroke.setStrokeWidth(weight);
        canvas.drawRoundRect(bounds,r,r,stroke);
        if(!rapid&&t>0)postInvalidateOnAnimation();
        if(received!=0){
            android.util.Log.i("SchleimFocus","input_ns="+received+" draw_ns="+System.nanoTime());
            received=0;
        }
    }
}
