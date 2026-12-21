package de.schleimos.tv;

import android.graphics.*;
import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONException;

/** Shared navigation icons, labels and moving selection. */
final class NavStrip {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final ColorFilter dark=new LightingColorFilter(0xff707070,0);
    private final RectF[] cells=new RectF[5];
    private final Path logo=new Path();
    private long hop;
    private final Rect[] icons=new Rect[cells.length];
    private final String[] labels=new String[cells.length];
    private final float[] textX=new float[cells.length];
    private float measuredWidth,baseline;
    private final RectF box=new RectF(),icon=new RectF(),origin=new RectF();
    private final Path clip=new Path();
    private Bitmap sprite;
    private int size,index;
    private long began,lastMove;
    private boolean motion,contrast;
    private String previous;

    NavStrip(){
        logo.moveTo(6,65);logo.quadTo(14,15,50,15);logo.quadTo(86,15,94,65);
        logo.quadTo(99,93,76,86);logo.quadTo(65,78,55,86);logo.quadTo(50,91,45,86);
        logo.quadTo(35,78,24,86);logo.quadTo(1,93,6,65);
        ink.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        for(int i=0;i<cells.length;i++){cells[i]=new RectF();icons[i]=new Rect();}
    }

    void sprite(Bitmap bitmap){sprite=bitmap;}
    int bind(String data,int selected,boolean glide,boolean highContrast){
        if(data==null||data.length()>2048)return 0;
        if(!data.equals(previous)){
            previous=null;
            measuredWidth=0;
            try{
                JSONArray items=new JSONArray(data);
                size=items.length();
                if(size<4||size>cells.length)return 0;
                for(int i=0;i<size;i++){
                    JSONArray item=items.getJSONArray(i);
                    float x=(float)item.getDouble(0),y=(float)item.getDouble(1);
                    float w=(float)item.getDouble(2),h=(float)item.getDouble(3);
                    int slot=item.getInt(5);
                    if(w<=0||h<=0||slot<0||slot>7)return 0;
                    cells[i].set(x,y,x+w,y+h);
                    labels[i]=item.getString(4);
                    int l=slot%4*64,t=slot/4*64;
                    icons[i].set(l,t,l+64,t+64);
                }
                previous=data;
            }catch(JSONException bad){return 0;}
        }
        motion=glide;contrast=highContrast;index=selected;began=lastMove=0;
        hop=0;
        return selected>=0&&selected<=size?size+1:0;
    }

    void motion(boolean enabled){
        motion=enabled;
        if(!enabled)began=lastMove=0;
    }
    void move(int next){
        long now=SystemClock.uptimeMillis();
        if(index==size||next==size){
            began=0;
            hop=next==size&&motion?now:0;
        }else{
            update(now);
            origin.set(box);
            began=motion&&Math.abs(next-index)==1&&now-lastMove>=88?now:0;
        }
        lastMove=now;
        index=next;
    }
    private void update(long now){
        RectF target=cells[index];
        if(began==0||now-began>=75){box.set(target);began=0;return;}
        float p=(now-began+5)/80f;
        float q=(1-p)*(1-p)*(1-p);
        box.set(target.left+(origin.left-target.left)*q,target.top,
            target.right+(origin.right-target.right)*q,target.bottom);
    }
    void idle(Canvas canvas,float width){
        mark(canvas,width,false,false);
        ink.setTextSize(.0132f*width);
        content(canvas,width,false);
    }
    private boolean mark(Canvas c,float width,boolean selected,boolean pressed){
        c.save();c.scale(width/1280,width/1280);
        c.translate(96.55f,60.55f);
        float t=selected&&motion&&hop!=0?Math.min(1,(SystemClock.uptimeMillis()-hop)/720f):1;
        if(selected){
            ink.setColor(0xe7092431);
            c.drawRoundRect(-38,-31,176,31,31,31,ink);
            ink.setTextSize(18);ink.setColor(0xff99ffdf);
            c.drawText("Slime Merge",43,6,ink);
            float jump=t<.55f?(float)Math.sin(t/.55f*Math.PI):0;
            float squash=.23f*(float)Math.cos(t*11.42f)*(1-t);
            float zoom=pressed&&motion?1.02f:1.22f;
            c.translate(0,-16*jump+14*squash);
            c.rotate(-12*jump);
            c.scale(zoom*(1+squash),zoom/(1+squash));
        }
        c.scale(.531f,.531f);c.translate(-50,-50);
        ink.setColor(0xff79ffcf);c.drawPath(logo,ink);
        ink.setStrokeCap(Paint.Cap.ROUND);ink.setStrokeWidth(9);ink.setColor(0xff082435);
        c.drawLine(36,47,36,57,ink);c.drawLine(64,47,64,57,ink);
        ink.setStrokeWidth(5);ink.setColor(Color.WHITE);c.drawLine(24,39,33,30,ink);
        c.restore();
        return t<1;
    }
    boolean draw(Canvas canvas,float width,boolean pressed){
        boolean jumping=mark(canvas,width,index==size,pressed);
        if(index==size){
            ink.setTextSize(.0132f*width);
            content(canvas,width,false);
            return jumping;
        }
        update(SystemClock.uptimeMillis());
        box.set(box.left*width,box.top*width,box.right*width,box.bottom*width);
        box.inset(-box.width()*.0125f,-box.height()*.0125f);
        ink.setColor(pressed||contrast?Color.WHITE:0xd9ffffff);
        if(pressed&&motion)box.inset(box.width()*.025f,box.height()*.04f);
        canvas.drawRoundRect(box,box.height()/2,box.height()/2,ink);
        ink.setTextSize(.0132f*width);
        content(canvas,width,false);
        clip.rewind();
        clip.addRoundRect(box,box.height()/2,box.height()/2,Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clip);
        content(canvas,width,true);
        canvas.restore();
        return began!=0;
    }
    private void content(Canvas canvas,float width,boolean focused){
        if(width!=measuredWidth){
            measuredWidth=width;
            baseline=-(ink.ascent()+ink.descent())/2;
            for(int i=0;i<size;i++)
                textX[i]=cells[i].centerX()*width-(ink.measureText(labels[i])+.0268f*width)/2;
        }
        for(int i=0;i<size;i++){
            RectF cell=cells[i];
            if(focused&&(box.left>cell.right*width||box.right<cell.left*width))continue;
            float cy=cell.centerY()*width;
            float x=textX[i];
            if(sprite!=null){
                icon.set(x,cy-.0106f*width,x+.0212f*width,cy+.0106f*width);
                ink.setColor(Color.WHITE);
                if(focused)ink.setColorFilter(dark);
                canvas.drawBitmap(sprite,icons[i],icon,ink);
                if(focused)ink.setColorFilter(null);
            }
            ink.setColor(focused?0xff101116:Color.WHITE);
            canvas.drawText(labels[i],x+.0268f*width,cy+baseline,ink);
        }
    }
}
