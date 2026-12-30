package javax.microedition.m3g;
public class World extends Group {
    private Camera activeCamera; private Background background;
    public World(){}
    public void setActiveCamera(Camera c){activeCamera=c;}
    public Camera getActiveCamera(){return activeCamera;}
    public void setBackground(Background b){background=b;}
    public Background getBackground(){return background;}
    @Override void collectReferences(java.util.List<Object3D> l){super.collectReferences(l);
        if(activeCamera!=null)l.add(activeCamera); if(background!=null)l.add(background);}
}
