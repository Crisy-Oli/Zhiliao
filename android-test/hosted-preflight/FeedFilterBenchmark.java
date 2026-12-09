package com.shatyuka.zhiliao.hooks;
import java.util.*;
import java.util.function.Supplier;

/** HotSpot microbenchmark only. Clone both inputs to make setup identical. */
public class FeedFilterBenchmark {
    private static volatile Object sink;
    private static final class Ad {}
    private static final Object AD=new Ad(), ITEM=new Object();
    private static List<?> before(List<?> list) {
        for (int i=list.size()-1;i>=0;i--)
            if (list.get(i).getClass()==Ad.class) list.remove(i);
        return list;
    }
    private static double time(Supplier<List<Object>> setup,boolean original,int n) {
        long start=System.nanoTime();
        for(int i=0;i<n;i++) {
            List<Object> page=setup.get();
            sink=original?before(page):FeedPage.filter(page,Ad.class);
        }
        return (System.nanoTime()-start)/(double)n;
    }
    public static void main(String[] args) {
        System.out.println("type,n,ad_stride,upstream_median_ns,new_median_ns,upstream_over_new");
        for(boolean linked:new boolean[]{false,true})
            for(int size:new int[]{30,300,3000}) for(int stride:new int[]{0,4}) {
                List<Object> template=new ArrayList<>();
                for(int i=0;i<size;i++) template.add(stride>0 && i%stride==0?AD:ITEM);
                Supplier<List<Object>> setup=()->linked?new LinkedList<>(template):new ArrayList<>(template);
                if (!before(setup.get()).equals(FeedPage.filter(setup.get(),Ad.class))) throw new AssertionError();
                int n=Math.max(100,120000/size);
                double[] a=new double[9],b=new double[9];
                for(int i=-4;i<9;i++) {
                    boolean order=(i&1)==0;
                    double x=time(setup,order,n),y=time(setup,!order,n);
                    if(i>=0) {a[i]=order?x:y;b[i]=order?y:x;}
                }
                Arrays.sort(a); Arrays.sort(b);
                System.out.printf(Locale.ROOT,"%s,%d,%d,%.0f,%.0f,%.2f%n",linked?"LinkedList":"ArrayList",size,stride,a[4],b[4],a[4]/b[4]);
            }
    }
}
