package de.schleimos.tv;

public class FramePolicyTest {
    static void check(int actual,int expected){
        if(actual!=expected)throw new AssertionError(actual+" != "+expected);
    }
    static void window(FramePolicy p,long now,int count,int ms,int expected){
        for(int i=0;i<16;i++)p.frame(i<count?ms*1000000L:16000000L,now);
        check(p.level(),expected);
    }
    public static void main(String[] args){
        FramePolicy p=new FramePolicy();
        p.dropped(1,1);check(p.level(),0);
        p.dropped(9,2);check(p.level(),1);
        p.quiet(8002);check(p.level(),0);
        p=new FramePolicy();
        window(p,100,16,50,0);
        window(p,200,5,51,0);
        window(p,300,6,51,1);
        window(p,800,2,110,1);
        window(p,1300,2,110,2);
        window(p,2000,0,0,2);
        window(p,3200,0,0,2);
        window(p,3300,0,0,1);
        window(p,5400,0,0,1);
        window(p,5700,0,0,0);
        p.memory(6000);
        p.quiet(14000);check(p.level(),2);
        p.quiet(22000);check(p.level(),1);
        p=new FramePolicy();
        p.memory(6000);
        p.memory(8000);
        p.quiet(14000);check(p.level(),2);
        p.quiet(16000);check(p.level(),1);
        p.quiet(24000);check(p.level(),0);
        int[] floors={0,0,1,2,3,3,3};
        for(int i=0;i<floors.length;i++)check(FramePolicy.thermalFloor(i),floors[i]);
        p=new FramePolicy();
        p.cpu(0,0);
        if(p.sampleDue(999)||!p.sampleDue(1000))throw new AssertionError();
        p.cpu(1000,950);
        window(p,1000,3,51,0);
        p.cpu(2000,1950);
        window(p,2000,0,0,0);
        window(p,2100,3,51,1);
        p.cpu(6000,5600);
        window(p,6000,3,51,1);
        System.out.println("FramePolicy OK");
    }
}
