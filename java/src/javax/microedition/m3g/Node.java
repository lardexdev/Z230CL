package javax.microedition.m3g;
public abstract class Node extends Transformable {
    public static final int NONE=0,ORIGIN=145,Z_AXIS=146,Y_AXIS=147,X_AXIS=148;
    private boolean renderingEnabled=true,pickingEnabled=true;
    private float alphaFactor=1; private int scope=-1;
    Node parent;
    private Node zReference,yReference; private int zTarget=NONE,yTarget=NONE;
    public void setRenderingEnable(boolean e){renderingEnabled=e;}
    public boolean isRenderingEnabled(){return renderingEnabled;}
    public void setPickingEnable(boolean e){pickingEnabled=e;}
    public boolean isPickingEnabled(){return pickingEnabled;}
    public void setAlphaFactor(float f){alphaFactor=f;}
    public float getAlphaFactor(){return alphaFactor;}
    public void setScope(int s){scope=s;}
    public int getScope(){return scope;}
    public Node getParent(){return parent;}
    public void setAlignment(Node zReference,int zTarget,Node yReference,int yTarget){
        this.zReference=zReference;this.zTarget=zTarget;this.yReference=yReference;this.yTarget=yTarget;}
    public Node getZReference(){return zReference;} public Node getYReference(){return yReference;}
    public int getZTarget(){return zTarget;} public int getYTarget(){return yTarget;}
    @Override public int getReferences(Object3D[] r){java.util.List<Object3D> l=new java.util.ArrayList<>();collectReferences(l);return fillReferences(l,r);}
    @Override void collectReferences(java.util.List<Object3D> l){super.collectReferences(l);
        if(zReference!=null)l.add(zReference); if(yReference!=null)l.add(yReference);}
    public boolean getTransformTo(Node target,Transform transform){
        // Walk up to root accumulating; full LCA transform not implemented.
        transform.setIdentity();
        Node n=this;
        java.util.Deque<Transform> stack=new java.util.ArrayDeque<>();
        while(n!=null){stack.push(n.composite());n=n.parent;}
        while(!stack.isEmpty())transform.postMultiply(stack.pop());
        return true;
    }
}
