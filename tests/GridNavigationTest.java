package de.schleimos.tv;

public final class GridNavigationTest {
    private static void equal(int expected,int actual){
        if(expected!=actual)throw new AssertionError(expected+" != "+actual);
    }

    public static void main(String[] args){
        for(int size=1;size<=503;size++){
            for(int i=0;i<size;i++){
                int row=i/5, last=(size-1)/5;
                equal(row==0?-1:i-5,GridNavigation.next(i,size,19));
                equal(row==last?i:Math.min(size-1,i+5),GridNavigation.next(i,size,20));
                equal(i==0?0:i-1,GridNavigation.next(i,size,21));
                equal(i==size-1?i:i+1,GridNavigation.next(i,size,22));
                equal(-1,GridNavigation.next(i,size,23));
            }
        }
        equal(90,GridNavigation.interval(699));
        equal(65,GridNavigation.interval(700));
        equal(65,GridNavigation.interval(1399));
        equal(48,GridNavigation.interval(1400));
        System.out.println("OK  Android grid boundaries and held-key intervals");
    }
}
