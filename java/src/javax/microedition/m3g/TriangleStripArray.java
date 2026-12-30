package javax.microedition.m3g;
import java.util.*;
public class TriangleStripArray extends IndexBuffer {
    private final int[] indices;
    public TriangleStripArray(int firstIndex,int[] stripLengths){
        List<Integer> out=new ArrayList<>();
        int base=firstIndex;
        for(int len:stripLengths){
            for(int i=0;i+2<len;i++){
                if(i%2==0){out.add(base+i);out.add(base+i+1);out.add(base+i+2);}
                else{out.add(base+i+1);out.add(base+i);out.add(base+i+2);}
            }
            base+=len;
        }
        indices=out.stream().mapToInt(Integer::intValue).toArray();
    }
    public TriangleStripArray(int[] indices,int[] stripLengths){
        List<Integer> out=new ArrayList<>();
        int base=0;
        for(int len:stripLengths){
            for(int i=0;i+2<len;i++){
                if(i%2==0){out.add(indices[base+i]);out.add(indices[base+i+1]);out.add(indices[base+i+2]);}
                else{out.add(indices[base+i+1]);out.add(indices[base+i]);out.add(indices[base+i+2]);}
            }
            base+=len;
        }
        this.indices=out.stream().mapToInt(Integer::intValue).toArray();
    }
    public int getIndexCount(){return indices.length;}
    int[] indices(){return indices;}
}
