package de.schleimos.tv;
public class PairCodeTest {
    public static void main(String[] args){
        for(String url:args){
            boolean[][] bits=new PairCode().encode(url);
            for(boolean[] row:bits)for(boolean bit:row)System.out.print(bit?'1':'0');
            System.out.println();
        }
    }
}
