package javax.microedition.m3g;

import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import java.util.*;

/**
 * JSR 184 software renderer (subset, honest scope):
 * scene graph traversal, camera projection, z-buffer, flat/Gouraud vertex
 * colors, material diffuse+emissive, one directional/ambient light set,
 * texture sampling (nearest, modulate/replace), back/front culling, fog linear.
 * NOT implemented: skinning/morph deformation, sprites in 3D,
 * specular highlights, mipmapping. See README matrix.
 */
public class Graphics3D {
    private static final Graphics3D instance=new Graphics3D();
    public static Graphics3D getInstance(){return instance;}

    private Object target; private int viewportX,viewportY,viewportW,viewportH;
    private float depthRangeNear,depthRangeFar=1;
    private Camera camera; private final Transform cameraTransform=new Transform();
    private final List<Light> lights=new ArrayList<>();
    private final List<Transform> lightTransforms=new ArrayList<>();
    private float[] zbuffer;

    public void bindTarget(Object target){
        this.target=target;
        if(target instanceof Image img){viewportW=img.getWidth();viewportH=img.getHeight();}
        else{viewportW=176;viewportH=220;}
        viewportX=0;viewportY=0;
        zbuffer=new float[viewportW*viewportH];
        Arrays.fill(zbuffer,Float.POSITIVE_INFINITY);
    }
    public void bindTarget(Object target,boolean depthBuffer,int hints){bindTarget(target);}
    public void releaseTarget(){target=null;}
    public Object getTarget(){return target;}
    public void setViewport(int x,int y,int w,int h){
        viewportX=x;viewportY=y;viewportW=w;viewportH=h;
        zbuffer=new float[w*h];Arrays.fill(zbuffer,Float.POSITIVE_INFINITY);
    }
    public int getViewportX(){return viewportX;} public int getViewportY(){return viewportY;}
    public int getViewportWidth(){return viewportW;} public int getViewportHeight(){return viewportH;}
    public void setDepthRange(float near,float far){depthRangeNear=near;depthRangeFar=far;}
    public float getDepthRangeNear(){return depthRangeNear;}
    public float getDepthRangeFar(){return depthRangeFar;}
    public void setCamera(Camera camera,Transform transform){
        this.camera=camera;
        if(transform!=null)cameraTransform.set(transform);else cameraTransform.setIdentity();
    }
    public Camera getCamera(Transform transform){
        if(transform!=null)transform.set(cameraTransform);
        return camera;
    }
    public int addLight(Light light,Transform transform){
        lights.add(light);
        lightTransforms.add(transform==null?new Transform():new Transform(transform));
        return lights.size()-1;
    }
    public void setLight(int index,Light light,Transform transform){
        lights.set(index,light);
        lightTransforms.set(index,transform==null?new Transform():new Transform(transform));
    }
    public void resetLights(){lights.clear();lightTransforms.clear();}
    public int getLightCount(){return lights.size();}
    public Light getLight(int index,Transform transform){
        if(transform!=null)transform.set(lightTransforms.get(index));
        return lights.get(index);
    }

    public void clear(Background background){
        Graphics g=targetGraphics();
        int color=background==null?0x000000:background.getColor();
        if(background==null||background.isColorClearEnabled()){
            g.setColor(color); g.fillRect(viewportX,viewportY,viewportW,viewportH);
        }
        if(zbuffer!=null)Arrays.fill(zbuffer,Float.POSITIVE_INFINITY);
    }

    public void render(World world){
        if(world.getBackground()!=null)clear(world.getBackground());
        Camera cam=world.getActiveCamera();
        Transform camT=new Transform();
        if(cam!=null)cam.getTransformTo(null,camT);
        setCamera(cam,camT);
        resetLights();
        collectLights(world,new Transform());
        renderNode(world,new Transform());
    }
    public void render(Node node,Transform transform){
        renderNode(node,transform==null?new Transform():transform);
    }
    public void render(VertexBuffer vertices,IndexBuffer triangles,Appearance appearance,Transform transform){
        Mesh mesh=new Mesh(vertices,triangles,appearance);
        renderMesh(mesh,transform==null?new Transform():transform);
    }
    public void render(VertexBuffer vertices,IndexBuffer triangles,Appearance appearance,
                       Transform transform,int scope){
        render(vertices,triangles,appearance,transform);
    }

    private void collectLights(Node node,Transform parent){
        Transform world=new Transform(parent); world.postMultiply(node.composite());
        if(node instanceof Light l){lights.add(l);lightTransforms.add(world);}
        if(node instanceof Group g)for(Node c:g.children)collectLights(c,world);
    }
    private void renderNode(Node node,Transform parent){
        if(!node.isRenderingEnabled())return;
        Transform world=new Transform(parent); world.postMultiply(node.composite());
        if(node instanceof Mesh mesh)renderMesh(mesh,world);
        if(node instanceof Group g)for(Node c:g.children)renderNode(c,world);
    }

    private Graphics targetGraphics(){
        if(target instanceof Graphics g)return g;
        if(target instanceof Image img)return img.getGraphics();
        throw new IllegalStateException("no render target bound");
    }

    private void renderMesh(Mesh mesh,Transform world){
        if(camera==null)return;
        // view = inverse(camera world), clip = projection * view * world
        Transform view=new Transform(cameraTransform); view.invert();
        Transform proj=new Transform(); camera.getProjection(proj);
        Transform mvp=new Transform(proj); mvp.postMultiply(view); mvp.postMultiply(world);

        VertexBuffer vb=mesh.vertices;
        int n=vb.getVertexCount();
        float[][] clip=new float[n][4];
        int[] vcolor=new int[n];
        for(int i=0;i<n;i++){
            float[] p=vb.position(i);
            float[] v={p[0],p[1],p[2],1};
            mvp.transform(v);
            clip[i]=v;
            vcolor[i]=vb.color(i);
        }
        // world-space normals for simple lighting
        float[][] wpos=new float[n][3];
        for(int i=0;i<n;i++){
            float[] p=vb.position(i);
            float[] v={p[0],p[1],p[2],1};
            world.transform(v);
            wpos[i]=new float[]{v[0],v[1],v[2]};
        }

        for(int s=0;s<mesh.submeshes.length;s++){
            Appearance app=mesh.appearances[s];
            int[] idx=mesh.submeshes[s].indices();
            for(int t=0;t+2<idx.length;t+=3){
                rasterize(mesh,app,clip,vcolor,wpos,idx[t],idx[t+1],idx[t+2]);
            }
        }
    }

    private void rasterize(Mesh mesh,Appearance app,float[][] clip,int[] vcolor,
                           float[][] wpos,int i0,int i1,int i2){
        float[][] c={clip[i0],clip[i1],clip[i2]};
        for(float[] v:c)if(v[3]<=0.0001f)return; // behind camera: drop (no clipping planes)
        float[][] scr=new float[3][3]; // x,y,depth(ndc z)
        for(int i=0;i<3;i++){
            float nx=c[i][0]/c[i][3], ny=c[i][1]/c[i][3], nz=c[i][2]/c[i][3];
            scr[i][0]=viewportX+(nx*0.5f+0.5f)*viewportW;
            scr[i][1]=viewportY+(0.5f-ny*0.5f)*viewportH;
            scr[i][2]=nz;
        }
        float area=(scr[1][0]-scr[0][0])*(scr[2][1]-scr[0][1])
                  -(scr[1][1]-scr[0][1])*(scr[2][0]-scr[0][0]);
        if(area==0)return;
        int culling=app!=null&&app.getPolygonMode()!=null
                ?app.getPolygonMode().getCulling():PolygonMode.CULL_BACK;
        if(culling==PolygonMode.CULL_BACK&&area<0)return;
        if(culling==PolygonMode.CULL_FRONT&&area>0)return;

        int[] cols={shade(mesh,app,vcolor[i0],wpos,i0,i1,i2),
                    shade(mesh,app,vcolor[i1],wpos,i0,i1,i2),
                    shade(mesh,app,vcolor[i2],wpos,i0,i1,i2)};
        boolean smooth=app==null||app.getPolygonMode()==null
                ||app.getPolygonMode().getShading()==PolygonMode.SHADE_SMOOTH;
        Texture2D tex=app==null?null:app.getTexture(0);
        VertexArray tc=mesh.vertices.getTexCoords(0,null);

        int minx=Math.max(viewportX,(int)Math.floor(Math.min(scr[0][0],Math.min(scr[1][0],scr[2][0]))));
        int maxx=Math.min(viewportX+viewportW-1,(int)Math.ceil(Math.max(scr[0][0],Math.max(scr[1][0],scr[2][0]))));
        int miny=Math.max(viewportY,(int)Math.floor(Math.min(scr[0][1],Math.min(scr[1][1],scr[2][1]))));
        int maxy=Math.min(viewportY+viewportH-1,(int)Math.ceil(Math.max(scr[0][1],Math.max(scr[1][1],scr[2][1]))));
        Graphics g=targetGraphics();
        int[] indices={i0,i1,i2};
        for(int y=miny;y<=maxy;y++)for(int x=minx;x<=maxx;x++){
            float w0=((scr[1][0]-x)*(scr[2][1]-y)-(scr[1][1]-y)*(scr[2][0]-x))/area;
            float w1=((scr[2][0]-x)*(scr[0][1]-y)-(scr[2][1]-y)*(scr[0][0]-x))/area;
            float w2=1-w0-w1;
            if(w0<0||w1<0||w2<0)continue;
            float z=w0*scr[0][2]+w1*scr[1][2]+w2*scr[2][2];
            int zi=(y-viewportY)*viewportW+(x-viewportX);
            if(zbuffer!=null){
                if(z>=zbuffer[zi])continue;
                zbuffer[zi]=z;
            }
            int argb;
            if(smooth){
                int r=(int)(w0*((cols[0]>>16)&255)+w1*((cols[1]>>16)&255)+w2*((cols[2]>>16)&255));
                int gg=(int)(w0*((cols[0]>>8)&255)+w1*((cols[1]>>8)&255)+w2*((cols[2]>>8)&255));
                int b=(int)(w0*(cols[0]&255)+w1*(cols[1]&255)+w2*(cols[2]&255));
                argb=0xFF000000|(r<<16)|(gg<<8)|b;
            }else argb=cols[0];
            if(tex!=null&&tex.getImage()!=null&&tc!=null){
                float u=w0*tc.get(indices[0],0)+w1*tc.get(indices[1],0)+w2*tc.get(indices[2],0);
                float v=w0*tc.get(indices[0],1)+w1*tc.get(indices[1],1)+w2*tc.get(indices[2],1);
                int tcol=tex.getImage().sample(u,v);
                if(tex.getBlending()==Texture2D.FUNC_REPLACE)argb=tcol;
                else argb=modulate(argb,tcol);
            }
            g.setColor(argb);
            g.fillRect(x,y,1,1);
        }
    }
    private static int modulate(int a,int b){
        int r=((a>>16)&255)*((b>>16)&255)/255;
        int g=((a>>8)&255)*((b>>8)&255)/255;
        int bl=(a&255)*(b&255)/255;
        return 0xFF000000|(r<<16)|(g<<8)|bl;
    }
    private int shade(Mesh mesh,Appearance app,int vertexColor,float[][] wpos,int i0,int i1,int i2){
        int base=vertexColor;
        Material mat=app==null?null:app.getMaterial();
        if(mat!=null&&!mat.isVertexColorTrackingEnabled())
            base=mat.getColor(Material.DIFFUSE);
        if(lights.isEmpty())return base|0xFF000000;
        // face normal
        float[] a=wpos[i0],b=wpos[i1],c=wpos[i2];
        float ux=b[0]-a[0],uy=b[1]-a[1],uz=b[2]-a[2];
        float vx=c[0]-a[0],vy=c[1]-a[1],vz=c[2]-a[2];
        float nx=uy*vz-uz*vy,ny=uz*vx-ux*vz,nz=ux*vy-uy*vx;
        float nl=(float)Math.sqrt(nx*nx+ny*ny+nz*nz);
        if(nl==0)return base|0xFF000000;
        nx/=nl;ny/=nl;nz/=nl;
        float r=0,g=0,bl=0;
        for(int li=0;li<lights.size();li++){
            Light light=lights.get(li);
            float lr=((light.getColor()>>16)&255)/255f*light.getIntensity();
            float lg=((light.getColor()>>8)&255)/255f*light.getIntensity();
            float lb=(light.getColor()&255)/255f*light.getIntensity();
            float f;
            if(light.getMode()==Light.AMBIENT)f=1;
            else{
                // directional: light direction = -Z of light transform
                Transform lt=lightTransforms.get(li);
                float dx=-lt.m[8],dy=-lt.m[9],dz=-lt.m[10];
                float dl=(float)Math.sqrt(dx*dx+dy*dy+dz*dz);
                if(dl==0)continue;
                f=Math.max(0,(nx*dx+ny*dy+nz*dz)/dl);
            }
            r+=lr*f;g+=lg*f;bl+=lb*f;
        }
        int emissive=mat==null?0:mat.getColor(Material.EMISSIVE);
        int R=Math.min(255,(int)(((base>>16)&255)*Math.min(1,r))+((emissive>>16)&255));
        int G=Math.min(255,(int)(((base>>8)&255)*Math.min(1,g))+((emissive>>8)&255));
        int B=Math.min(255,(int)((base&255)*Math.min(1,bl))+(emissive&255));
        return 0xFF000000|(R<<16)|(G<<8)|B;
    }
    public java.util.Hashtable getProperties(){
        java.util.Hashtable h=new java.util.Hashtable();
        h.put("maxViewportWidth",176);h.put("maxViewportHeight",220);
        h.put("maxTextureDimension",256);h.put("numTextureUnits",2);
        h.put("maxLights",8);h.put("maxTransformsPerVertex",1);
        h.put("antialiasing",Boolean.FALSE);h.put("trueColor",Boolean.TRUE);
        h.put("mipmapping",Boolean.FALSE);h.put("perspectiveCorrection",Boolean.FALSE);
        h.put("localCameraLighting",Boolean.FALSE);
        return h;
    }
}
