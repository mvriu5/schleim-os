package de.schleimos.tv;

public final class GridNavigationTest {
    private static void equal(int expected,int actual){
        if(expected!=actual)throw new AssertionError(expected+" != "+actual);
    }

    public static void main(String[] args){
        for(int column=0;column<5;column++){
            equal(-1,GridNavigation.relativeRow(5+column,10));
            equal(0,GridNavigation.relativeRow(10+column,10));
            equal(1,GridNavigation.relativeRow(15+column,10));
        }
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
        equal(5,GridNavigation.first(GridNavigation.APPS,13,31));
        equal(10,GridNavigation.first(GridNavigation.SEARCH,13,31));
        equal(3,GridNavigation.first(GridNavigation.RELATED,7,8));
        equal(-1,GridNavigation.next(GridNavigation.RELATED,7,8,19));
        equal(1,GridNavigation.next(GridNavigation.RELATED,1,8,20));
        for(boolean reverse:new boolean[]{true,false}){
            int[] order=GridNavigation.order(5,30,15,18,10,reverse);
            equal(18,order[0]);
            equal(reverse?14:25,order[10]);
            for(int i=0;i<10;i++)if(order[i]<15||order[i]>=25)throw new AssertionError();
            java.util.Arrays.sort(order);
            for(int i=0;i<30;i++)equal(i+5,order[i]);
        }
        equal(31,GridNavigation.order(25,7,30,31,10,false)[0]);
        for(int count=4;count<=5;count++){
            equal(0,GridNavigation.next(GridNavigation.NAV,count-1,count,22));
            equal(count-1,GridNavigation.next(GridNavigation.NAV,0,count,21));
            equal(1,GridNavigation.next(GridNavigation.NAV,1,count,19));
            equal(1,GridNavigation.next(GridNavigation.NAV,1,count,20));
        }
        equal(80,GridNavigation.interval(699));
        equal(60,GridNavigation.interval(700));
        equal(60,GridNavigation.interval(1399));
        equal(44,GridNavigation.interval(1400));
        System.out.println("OK  Android grid boundaries and held-key intervals");
    }
}
