package de.schleimos.tv;

/** Milliseconds on a monotonic clock. No per-frame allocations or timers here. */
final class FramePolicy {
    static final int WINDOW=16;
    static final long QUIET_MS=8000;
    private int frames,slow,stalls,clean,level;
    private long changed,lastStress,recoveredAt=-1;
    private boolean relapse;
    void dropped(int count,long now){
        // A busy metrics thread may miss the frames that cost the most.
        if(count<WINDOW/2)return;
        stress(now);
        clean=0;
        if(level==0){level=1;changed=now;}
    }

    int level(){return level;}
    static int thermalFloor(int status){return status>=4?3:status>=3?2:status>=2?1:0;}
    void frame(long durationNs,long now){
        if(durationNs<=0)return;
        if(durationNs>50000000L)slow++;
        if(durationNs>=110000000L)stalls++;
        if(++frames<WINDOW)return;
        if(slow>=6||stalls>=2){
            stress(now);
            clean=0;
            if(level<2&&(level==0||now-changed>=1000)){
                level++;
                changed=now;
            }
        }else if(slow<=2&&stalls==0){
            if(++clean>=2&&level>0&&now-lastStress>=(relapse?8000:2000))recover(now);
        }else clean=0;
        frames=slow=stalls=0;
    }
    void memory(long now){
        level=2;
        stress(now);
        changed=now;
        clean=frames=slow=stalls=0;
    }
    long remaining(long now){
        return Math.max(0,(relapse?2*QUIET_MS:QUIET_MS)-(now-lastStress));
    }
    void quiet(long now){
        if(level>0&&remaining(now)==0)recover(now);
    }
    private void stress(long now){
        // Avoid restarting expensive previews repeatedly on a struggling device.
        if(recoveredAt>=0&&now-recoveredAt<5000)relapse=true;
        lastStress=now;
    }
    private void recover(long now){
        level--;
        relapse=false;
        recoveredAt=changed=lastStress=now;
        clean=frames=slow=stalls=0;
    }
}
