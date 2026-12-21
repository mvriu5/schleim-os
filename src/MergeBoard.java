package de.schleimos.tv;

import java.util.ArrayList;
import java.util.Random;

/** Fixed 120 Hz simulation in 1280 x 720 design units. */
final class MergeBoard {
    static final int LEFT=400, RIGHT=880, FLOOR=650, LINE=158, START=92;
    static final int[] R={21,27,34,43,54,67,82,100,121,146};
    static final float DT=1f/120;
    static final class Blob {
        final int level,r;
        float x,y,vx,vy,wave,bend,grow=1;
        boolean landed;
        Blob(int level,float x,float y){
            this.level=level;r=R[level];this.x=x;this.y=y;
        }
        void impact(float speed){
            if(speed>55)bend=Math.min(6,bend+speed*.009f);
        }
    }
    interface Effects {
        void pop(float x,float y,int level,int points);
        default void land(int level,float speed){}
    }
    final ArrayList<Blob> blobs=new ArrayList<>();
    final Random random;
    final Effects effect;
    int current,next,score,combo;
    float aim=640,cooldown,danger,chain;
    boolean over;
    MergeBoard(Random random,Effects effect){
        this.random=random;this.effect=effect;
        current=next=random.nextInt(3);
    }
    void move(int direction){
        aim=Math.max(LEFT+R[current],Math.min(RIGHT-R[current],aim+direction*22));
    }
    void drop(){
        if(over||cooldown>0)return;
        Blob b=new Blob(current,aim,START);
        b.vy=80;
        // A tiny sideways impulse lets a perfectly centred stack tip naturally.
        b.vx=random.nextFloat()*10-5;
        blobs.add(b);
        current=next;next=random.nextInt(4);move(0);
        cooldown=.51f;
    }
    void step(){
        if(over)return;
        cooldown=Math.max(0,cooldown-DT);chain-=DT;
        for(int i=0;i<blobs.size();i++){
            Blob b=blobs.get(i);
            b.vy+=1470*DT;
            b.x+=b.vx*DT;b.y+=b.vy*DT;
            b.vx*=.996f;
            b.bend-=(340*b.wave+9*b.bend)*DT;
            b.wave+=b.bend*DT;
            b.grow=Math.min(1,b.grow+DT*4);
        }
        // Pair impulses plus iterative position correction for resting piles.
        for(int pass=0;pass<5;pass++){
            for(int i=0;i<blobs.size();i++){
                Blob a=blobs.get(i);
                for(int j=i+1;j<blobs.size();j++){
                    Blob b=blobs.get(j);
                    float dx=b.x-a.x,dy=b.y-a.y,r=a.r+b.r;
                    if(Math.abs(dx)>=r||Math.abs(dy)>=r)continue;
                    float d2=dx*dx+dy*dy;
                    if(d2>=r*r)continue;
                    if(a.level==b.level){
                        merge(a,b,i,j);
                        i--;break;
                    }
                    if(a.landed!=b.landed)land(a.landed?b:a);
                    float d=(float)Math.sqrt(d2);
                    float nx=d==0?1:dx/d,ny=d==0?0:dy/d;
                    float w=(float)(b.r*b.r)/(a.r*a.r+b.r*b.r);
                    float push=(r-d)*.85f;
                    a.x-=nx*push*w;a.y-=ny*push*w;
                    b.x+=nx*push*(1-w);b.y+=ny*push*(1-w);
                    float v=(a.vx-b.vx)*nx+(a.vy-b.vy)*ny;
                    if(v<=0)continue;
                    a.impact(v*w);b.impact(v*(1-w));
                    float impulse=v*(v>80?1.26f:1);
                    a.vx-=nx*impulse*w;a.vy-=ny*impulse*w;
                    b.vx+=nx*impulse*(1-w);b.vy+=ny*impulse*(1-w);
                }
            }
            for(int i=0;i<blobs.size();i++){
                Blob b=blobs.get(i);
                if(b.x<LEFT+b.r||b.x>RIGHT-b.r){
                    b.x=Math.max(LEFT+b.r,Math.min(RIGHT-b.r,b.x));
                    b.impact(Math.abs(b.vx));b.vx*=-.38f;
                }
                if(b.y>=FLOOR-b.r){
                    b.y=FLOOR-b.r;land(b);
                    b.impact(b.vy);b.vy=b.vy>75?-.32f*b.vy:0;b.vx*=.95f;
                }
            }
        }
        boolean high=false;
        for(int i=0;i<blobs.size();i++){
            Blob b=blobs.get(i);
            if(b.landed&&b.y-b.r<LINE)high=true;
        }
        danger=high?danger+DT:0;
        over=danger>=2;
    }
    private void land(Blob b){
        if(b.landed)return;
        b.landed=true;
        effect.land(b.level,Math.max(0,b.vy));
    }
    private void merge(Blob a,Blob b,int i,int j){
        float x=(a.x+b.x)/2,y=(a.y+b.y)/2;
        blobs.remove(j);blobs.remove(i);
        int level=a.level+1;
        if(level<R.length){
            Blob c=new Blob(level,x,y);
            c.vx=(a.vx+b.vx)*.48f;c.vy=Math.min(0,(a.vy+b.vy)*.4f)-105;
            c.grow=0;c.bend=5;c.landed=true;
            blobs.add(c);
        }
        combo=chain>0?combo+1:1;chain=.85f;
        int points=(5<<level)*combo;
        score+=points;
        effect.pop(x,y,a.level,points);
    }
}
