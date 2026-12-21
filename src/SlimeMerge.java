package de.schleimos.tv;

import android.graphics.*;
import android.view.View;
import java.util.ArrayList;
import java.util.Random;
import static de.schleimos.tv.MergeBoard.*;

final class SlimeMerge extends View implements MergeBoard.Effects {
    private static final int MINT=0xff77ffd0, WHITE=0xfff6fbff, MUTED=0xffaec2df, INK=0xff102039;
    private static final int[] COLORS={0xff54f5ac,0xffff9389,0xff69ceff,0xffffd865,0xffbc92ff,
        0xffff83c8,0xff8ef2ed,0xffff994f,0xffbafa60,0xfff6e8ff};
    private static final Typeface BOLD=Typeface.create("sans-serif-black",Typeface.NORMAL);
    private static final Typeface MEDIUM=Typeface.create("sans-serif-medium",Typeface.NORMAL);
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Bitmap[] sprites=new Bitmap[COLORS.length*2];
    private final RectF target=new RectF();
    private final Bitmap background=Bitmap.createBitmap(640,360,Bitmap.Config.ARGB_8888);
    private final Shader sky=new LinearGradient(0,0,1280,720,new int[]{0xff082132,0xff101633,0xff27183e},null,Shader.TileMode.CLAMP);
    private final Shader glow=new RadialGradient(640,350,460,0x552aaba6,0x002aaba6,Shader.TileMode.CLAMP);
    private final Random rng=new Random();
    private final Home host;
    private final ArrayList<Pop> pops=new ArrayList<>();
    private MergeBoard board;
    private boolean paused;
    private int best;
    private String record,score="0";
    private long last;
    private float time,lag,preview=640;

    SlimeMerge(Home host){
        super(host);
        this.host=host;
        best=host.getPreferences(0).getInt("mergeBest",0);
        record="Rekord   "+best;
        Canvas backdrop=new Canvas(background);
        backdrop.scale(.5f,.5f);
        p.setShader(sky);backdrop.drawRect(0,0,1280,720,p);
        p.setShader(glow);backdrop.drawRect(0,0,1280,720,p);p.setShader(null);
        board=new MergeBoard(rng,this);
        setContentDescription("Slime Merge");
        setKeepScreenOn(true);
    }
    private static int mix(int a,int b,float f){
        return Color.rgb((int)(Color.red(a)*(1-f)+Color.red(b)*f),
            (int)(Color.green(a)*(1-f)+Color.green(b)*f),(int)(Color.blue(a)*(1-f)+Color.blue(b)*f));
    }
    void pause(){
        paused=true;setKeepScreenOn(false);invalidate();
    }
    boolean input(int key){
        if(board.over||paused){
            if(key==4)return true;
            if(key==23||key==85||key==126){
                if(board.over){
                    board=new MergeBoard(rng,this);
                    preview=640;pops.clear();score="0";
                }
                paused=false;last=0;setKeepScreenOn(true);invalidate();
            }
        }else if(key==4||key==85)pause();
        else if(key==21||key==22){
            float previous=board.aim;
            board.move(key==21?-1:1);
            if(previous!=board.aim)host.aimSound();
        }
        else if(key==23||key==104){preview=board.aim;board.drop();}
        return false;
    }
    private static final class Pop {
        float x,y,start;
        int color;
        String label;
    }
    @Override public void land(int level,float speed){host.landSound(level,speed);}
    @Override public void pop(float x,float y,int level,int points){
        host.mergeSound(level,board.combo);
        Pop pop=new Pop();
        pop.x=x;pop.y=y;pop.start=time;pop.color=COLORS[level];
        pop.label=(board.combo>1?board.combo+"×  ":"")+"+"+points;
        pops.add(pop);
        score=Integer.toString(board.score);
        if(board.score>best){
            best=board.score;record="Rekord   "+best;
            host.getPreferences(0).edit().putInt("mergeBest",best).apply();
        }
    }
    private void rect(Canvas c,float x,float y,float w,float h,float r,int color){
        p.setColor(color);c.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    private void label(Canvas c,String s,float x,float y,int size,int color){
        p.setColor(color);p.setTextSize(size);p.setTypeface(size>=26?BOLD:MEDIUM);
        c.drawText(s,x,y,p);
    }
    private void dot(Canvas c,float x,float y,float r,int color){
        p.setColor(color);c.drawCircle(x,y,r,p);
    }
    private void slime(Canvas c,int level,float x,float y,float radius,float wave,float tilt){
        if(radius<1)return;
        c.save();c.translate(x,y);c.rotate(tilt);
        float stretch=1+Math.max(-.25f,Math.min(.32f,wave));
        boolean blink=(time+level*.41f+x*.0005f)%4<.12f;
        int index=2*level+(blink?1:0);
        if(sprites[index]==null)sprites[index]=sprite(level,blink);
        c.scale(stretch,1/stretch);
        target.set(-radius,-radius,radius,radius);
        p.setColor(WHITE);
        c.drawBitmap(sprites[index],null,target,p);
        c.restore();
    }
    // Cache the detailed skin. Only the deformation changes on every frame.
    private Bitmap sprite(int level,boolean closed){
        int size=Math.max(112,R[level]*2);
        Bitmap skin=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(skin);
        c.translate(size/2f,size/2f);c.scale(size/100f,size/100f);
        int color=COLORS[level];
        p.setColor(WHITE);
        p.setShader(new RadialGradient(-13,-21,77,new int[]{mix(color,WHITE,.46f),color,
            mix(color,0xff431581,.43f),mix(color,WHITE,.32f)},new float[]{0,.53f,.89f,1},Shader.TileMode.CLAMP));
        Path body=new Path();
        body.moveTo(0,-50);
        body.cubicTo(32,-50,50,-19,50,11);
        body.cubicTo(50,42,29,50,0,50);
        body.cubicTo(-29,50,-50,42,-50,11);
        body.cubicTo(-50,-19,-32,-50,0,-50);
        c.drawPath(body,p);p.setShader(null);
        p.setColor(0xaaffffff);
        c.save();c.rotate(-32);c.drawOval(-13,-43,12,-35,p);c.restore();
        dot(c,1,-41,3,0xbbffffff);
        float blink=closed?1.6f:7;
        for(int side=-1;side<=1;side+=2){
            float ex=side*17;
            rect(c,ex-5,-3-blink,10,2*blink,5,INK);
            if(blink>2)dot(c,ex-1,-6,1.9f,WHITE);
            rect(c,side*27-7,6,14,7,4,0x67ed4e72);
        }
        p.setColor(INK);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3.7f);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawArc(-7,1,7,13,10,160,false,p);
        p.setStyle(Paint.Style.FILL);
        if(level==9){
            dot(c,0,-34,6,0xffffbc25);dot(c,-12,-29,4,0xffffbc25);dot(c,12,-29,4,0xffffbc25);
        }
        return skin;
    }
    private void panels(Canvas c){
        p.setTextAlign(Paint.Align.LEFT);
        label(c,"Slime",76,125,70,MINT);
        label(c,"Merge",76,188,70,WHITE);
        label(c,"PUNKTE",80,275,18,MUTED);
        label(c,score,77,340,score.length()>6?44:62,WHITE);
        label(c,record,80,381,23,MINT);
        for(int i=0;i<3;i++){
            float y=475+i*56;
            rect(c,78,y,88,40,15,0x18ffffff);
            p.setTextAlign(Paint.Align.CENTER);
            label(c,i==0?"←  →":i==1?"OK":"Zurück",122,y+27,20,WHITE);
            p.setTextAlign(Paint.Align.LEFT);
            label(c,i==0?"Zielen":i==1?"Fallen lassen":"Pause",180,y+27,20,MUTED);
        }
        p.setTextAlign(Paint.Align.CENTER);
        label(c,"ALS NÄCHSTES",1080,99,18,MUTED);
        dot(c,1080,191,68,0x10ffffff);
        slime(c,board.next,1080,191+4*(float)Math.sin(time*2),R[board.next],0,0);
        label(c,"Evolution",1080,337,30,WHITE);
        label(c,"Zwei gleiche verbinden",1080,369,19,MUTED);
        for(int i=0;i<10;i++){
            int col=i<5?i:9-i;
            float x=968+56*col,y=i<5?430:506;
            if(i!=4&&i!=9)label(c,i<5?"›":"‹",x+(i<5?28:-28),y+6,20,MUTED);
            slime(c,i,x,y,15+i*.95f,0,0);
        }
        label(c,"↓",1192,474,18,MUTED);
        label(c,"Unter der Linie bleiben!",1080,611,20,board.danger>0?0xffff839d:WHITE);
    }

    private void tank(Canvas c){
        rect(c,392,134,496,524,24,0x353dcbdf);
        rect(c,400,134,480,516,17,0xdd0a1932);
        for(int i=0;i<2;i++){
            int x=i==0?395:883;
            rect(c,x-2,136,4,498,2,0x8894f5ff);
            rect(c,x-9,131,22,10,5,0xffa5edf6);
        }
        rect(c,421,652,438,3,2,0x7794f5ff);
        for(int x=406;x<RIGHT;x+=20)rect(c,x,LINE,10,3,2,board.danger>0?0xffff647d:0x99a8cddd);
        if(board.danger>0)rect(c,400,LINE-2,240*board.danger,6,3,0xffff536c);
        int radius=R[board.current];
        float end=FLOOR-radius;
        for(int i=0;i<board.blobs.size();i++){
            Blob b=board.blobs.get(i);
            float dx=preview-b.x,r=radius+b.r;
            if(Math.abs(dx)<r)end=Math.min(end,b.y-(float)Math.sqrt(r*r-dx*dx));
        }
        if(board.cooldown<=0){
            for(float y=START+radius+12+time*36%17;y<end;y+=17)dot(c,preview,y,2,0x70ffffff);
            if(end>LINE)dot(c,preview,end,radius,0x25ffffff);
        }
        slime(c,board.current,preview,START+3*(float)Math.sin(time*3),radius*Math.min(1,1.3f-2.5f*board.cooldown),0,0);
        for(int i=0;i<board.blobs.size();i++){
            Blob b=board.blobs.get(i);
            float f=1-b.grow;
            float wave=b.wave-Math.min(.12f,Math.abs(b.vy)*.00016f);
            if(b.landed)wave+=.022f*(float)Math.sin(time*3+b.x*.07f);
            float size=b.r*(1+f*f*(1-1.42f*f));
            float y=b.y;
            if(b.y+b.r>=FLOOR-1){
                wave+=.055f;
                y=FLOOR-size/(1+Math.max(-.25f,Math.min(.32f,wave)));
            }
            slime(c,b.level,b.x,y,size,wave,Math.max(-20,Math.min(20,b.vx*.12f)));
        }
        for(int i=pops.size()-1;i>=0;i--){
            Pop pop=pops.get(i);
            float t=(time-pop.start)*1.4f;
            if(t>=1){pops.remove(i);continue;}
            for(int j=0;j<14;j++){
                double angle=j*Math.PI/7;
                float r=(20+140*t)*(1-.18f*(j%3));
                dot(c,pop.x+r*(float)Math.cos(angle),pop.y+r*(float)Math.sin(angle)+65*t*t,
                    (1-t)*(j%3+4),j%3==0?WHITE:pop.color);
            }
            float y=pop.y-42-78*t;
            label(c,pop.label,pop.x,y+2,29,INK);
            label(c,pop.label,pop.x,y,29,WHITE);
        }
    }
    @Override protected void onDraw(Canvas c){
        long now=System.nanoTime();
        if(!paused&&!board.over){
            float dt=last==0?0:Math.min(.066f,(now-last)*1e-9f);
            last=now;time+=dt;lag+=dt;
            while(lag>=DT){board.step();lag-=DT;}
            preview+=(board.aim-preview)*Math.min(1,dt*24);
        }
        float scale=Math.min(getWidth()/1280f,getHeight()/720f);
        if(getWidth()*9!=getHeight()*16)c.drawColor(INK);
        c.translate((getWidth()-1280*scale)/2,(getHeight()-720*scale)/2);
        c.scale(scale,scale);
        target.set(0,0,1280,720);p.setColor(WHITE);c.drawBitmap(background,null,target,p);
        for(int i=0;i<56;i++)dot(c,i*139%1280,750-(i*79+time*(4+i%7))%790,1+i%4,0x28b2fffa);
        panels(c);tank(c);
        if(paused||board.over){
            setKeepScreenOn(false);
            c.drawColor(0xa5070e21);
            rect(c,420,235,440,250,32,0xff192841);
            label(c,board.over?"Runde vorbei":"Pause",640,307,42,WHITE);
            label(c,score+" Punkte",640,348,24,MINT);
            label(c,board.over?"OK   Neue Runde":"OK   Weiter",640,404,24,WHITE);
            label(c,"Zurück   Spiel verlassen",640,446,19,MUTED);
        }else postInvalidateOnAnimation();
    }
}
