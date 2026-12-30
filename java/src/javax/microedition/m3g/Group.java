package javax.microedition.m3g;
import java.util.*;
public class Group extends Node {
    final List<Node> children=new ArrayList<>();
    public Group(){}
    public void addChild(Node child){
        if(child.parent!=null)throw new IllegalStateException("already has parent");
        child.parent=this; children.add(child);
    }
    public void removeChild(Node child){ if(children.remove(child))child.parent=null; }
    public int getChildCount(){return children.size();}
    public Node getChild(int i){return children.get(i);}
    @Override void collectReferences(java.util.List<Object3D> l){super.collectReferences(l);l.addAll(children);}
    @Override public Object3D find(int userId){
        if(getUserID()==userId)return this;
        for(Node c:children){Object3D f=c.find(userId);if(f!=null)return f;}
        return null;
    }
}
