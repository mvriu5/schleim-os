package de.schleimos.tv;

/** Decides how far to look ahead. Written on the UI thread, read by the image workers. */
final class Prefetch {
    static final String[] MODES={"auto","saver","extended"};
    static final int FAST_MS=150;
    private volatile String mode="auto";
    private volatile int quality;
    private volatile boolean tight;
    private int direction,streak;
    private volatile long last=-10000;
    private volatile int pace=1000;

    void configure(String name,int level,boolean lowMemory){
        mode=name;quality=level;tight=lowMemory;
    }
    /** A few quick presses count as travelling. One slow press ends it at once. */
    void move(int key,long now){
        int interval=(int)Math.min(1000,Math.max(0,now-last));
        pace=interval>=2*FAST_MS?1000:pace>=1000?interval+FAST_MS/2:(pace+interval)/2;
        streak=key==direction?streak+1:0;
        direction=key;
        last=now;
    }
    void rest(){pace=1000;streak=0;}
    boolean fast(long now){return pace<FAST_MS&&now-last<FAST_MS;}
    /** Rows of finished images beyond the two visible ones in the direction of travel. */
    int ahead(){
        if("saver".equals(mode)||tight||quality>=2)return 1;
        return 3;
    }
    int behind(){return tight||quality>=2||"saver".equals(mode)?1:"extended".equals(mode)?3:2;}
    boolean speculate(){return quality<3&&!tight;}
    /** The backdrop waits for the last press of a run, never for a single one. */
    long backdropDelay(int key,long now){
        return fast(now)?120:key==19||key==20?60:0;
    }
    long warmDelay(long now){return fast(now)?260:180;}
}
