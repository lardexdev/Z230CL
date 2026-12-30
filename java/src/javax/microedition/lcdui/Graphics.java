package javax.microedition.lcdui;

/** Software LCDUI Graphics over an ARGB framebuffer (176x220 on Z230).
 *  Real rasterizer: lines, rects, arcs, triangles, RGB, images, 7-row bitmap text (ASCII+Latin-1+symbols). */
public class Graphics {
    public static final int HCENTER=1, VCENTER=2, LEFT=4, RIGHT=8, TOP=16, BOTTOM=32, BASELINE=64;
    public static final int SOLID=0, DOTTED=1;

    public final int[] px; public final int W, H;
    private int tx, ty;                       // translation
    private int cx, cy, cw, ch;               // clip (absolute)
    private int color = 0xFF000000;
    private Font font = Font.getDefaultFont();
    private int stroke = SOLID;

    public Graphics(int[] px, int w, int h) {
        this.px=px; W=w; H=h; cx=0; cy=0; cw=w; ch=h;
    }
    public void translate(int x,int y){tx+=x;ty+=y;}
    public int getTranslateX(){return tx;} public int getTranslateY(){return ty;}
    public void setClip(int x,int y,int w,int h){cx=x+tx;cy=y+ty;cw=w;ch=h;}
    public void clipRect(int x,int y,int w,int h){
        int x2=Math.min(cx+cw,x+tx+w), y2=Math.min(cy+ch,y+ty+h);
        cx=Math.max(cx,x+tx); cy=Math.max(cy,y+ty); cw=Math.max(0,x2-cx); ch=Math.max(0,y2-cy);
    }
    public int getClipX(){return cx-tx;} public int getClipY(){return cy-ty;}
    public int getClipWidth(){return cw;} public int getClipHeight(){return ch;}
    public void setColor(int rgb){color=0xFF000000|(rgb&0xFFFFFF);}
    public void setColor(int r,int g,int b){setColor((r<<16)|(g<<8)|b);}
    public void setGrayScale(int v){setColor(v,v,v);}
    public int getColor(){return color&0xFFFFFF;}
    public int getRedComponent(){return (color>>16)&255;}
    public int getGreenComponent(){return (color>>8)&255;}
    public int getBlueComponent(){return color&255;}
    public int getGrayScale(){return getRedComponent();}
    public void setFont(Font f){font=f==null?Font.getDefaultFont():f;}
    public Font getFont(){return font;}
    public void setStrokeStyle(int s){stroke=s;}
    public int getStrokeStyle(){return stroke;}
    public int getDisplayColor(int c){return c;}

    private void plot(int x,int y){
        x+=tx; y+=ty;
        if(x>=cx&&y>=cy&&x<cx+cw&&y<cy+ch&&x>=0&&y>=0&&x<W&&y<H) px[y*W+x]=color;
    }
    private void plotArgb(int x,int y,int argb){
        if((argb>>>24)==0) return;
        x+=tx; y+=ty;
        if(x>=cx&&y>=cy&&x<cx+cw&&y<cy+ch&&x>=0&&y>=0&&x<W&&y<H){
            if((argb>>>24)==255) px[y*W+x]=argb;
            else { int a=argb>>>24, d=px[y*W+x];
                int r=(((argb>>16)&255)*a+((d>>16)&255)*(255-a))/255;
                int g=(((argb>>8)&255)*a+((d>>8)&255)*(255-a))/255;
                int b=((argb&255)*a+(d&255)*(255-a))/255;
                px[y*W+x]=0xFF000000|(r<<16)|(g<<8)|b; }
        }
    }

    public void drawLine(int x1,int y1,int x2,int y2){
        int dx=Math.abs(x2-x1), dy=-Math.abs(y2-y1), sx=x1<x2?1:-1, sy=y1<y2?1:-1, err=dx+dy, n=0;
        while(true){
            if(stroke==SOLID||(n++&1)==0) plot(x1,y1);
            if(x1==x2&&y1==y2) break;
            int e2=2*err;
            if(e2>=dy){err+=dy;x1+=sx;}
            if(e2<=dx){err+=dx;y1+=sy;}
        }
    }
    public void drawRect(int x,int y,int w,int h){
        drawLine(x,y,x+w,y); drawLine(x+w,y,x+w,y+h);
        drawLine(x+w,y+h,x,y+h); drawLine(x,y+h,x,y);
    }
    public void fillRect(int x,int y,int w,int h){
        for(int yy=y;yy<y+h;yy++)for(int xx=x;xx<x+w;xx++)plot(xx,yy);
    }
    public void drawRoundRect(int x,int y,int w,int h,int aw,int ah){ drawRect(x,y,w,h); }
    public void fillRoundRect(int x,int y,int w,int h,int aw,int ah){ fillRect(x,y,w,h); }
    public void drawArc(int x,int y,int w,int h,int start,int arc){
        int steps=Math.max(8,Math.abs(arc));
        for(int i=0;i<=steps;i++){
            double a=Math.toRadians(start+arc*(double)i/steps);
            plot(x+w/2+(int)Math.round(Math.cos(a)*w/2), y+h/2-(int)Math.round(Math.sin(a)*h/2));
        }
    }
    public void fillArc(int x,int y,int w,int h,int start,int arc){
        for(int yy=y;yy<=y+h;yy++)for(int xx=x;xx<=x+w;xx++){
            double nx=(xx-(x+w/2.0))/(w/2.0), ny=((y+h/2.0)-yy)/(h/2.0);
            if(nx*nx+ny*ny>1) continue;
            double ang=Math.toDegrees(Math.atan2(ny,nx)); if(ang<0)ang+=360;
            double rel=(ang-start)%360; if(rel<0)rel+=360;
            if(arc>=360||rel<=arc) plot(xx,yy);
        }
    }
    public void fillTriangle(int x1,int y1,int x2,int y2,int x3,int y3){
        int minx=Math.min(x1,Math.min(x2,x3)), maxx=Math.max(x1,Math.max(x2,x3));
        int miny=Math.min(y1,Math.min(y2,y3)), maxy=Math.max(y1,Math.max(y2,y3));
        long d=(long)(y2-y3)*(x1-x3)+(long)(x3-x2)*(y1-y3);
        if(d==0)return;
        for(int y=miny;y<=maxy;y++)for(int x=minx;x<=maxx;x++){
            long a=(long)(y2-y3)*(x-x3)+(long)(x3-x2)*(y-y3);
            long b=(long)(y3-y1)*(x-x3)+(long)(x1-x3)*(y-y3);
            long c=d-a-b;
            if((d>0&&a>=0&&b>=0&&c>=0)||(d<0&&a<=0&&b<=0&&c<=0)) plot(x,y);
        }
    }
    public void drawString(String s,int x,int y,int anchor){
        if(s==null)return;
        int w=font.stringWidth(s), h=font.getHeight();
        if((anchor&HCENTER)!=0)x-=w/2; else if((anchor&RIGHT)!=0)x-=w;
        if((anchor&VCENTER)!=0)y-=h/2; else if((anchor&BOTTOM)!=0)y-=h;
        else if((anchor&BASELINE)!=0)y-=font.getBaselinePosition();
        int sc=font.scale(), cx=x;
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            int[] glyph=BitmapFont.glyph(c);   // '?' only if truly uncovered
            for(int gx=0;gx<glyph.length;gx++)for(int gy=0;gy<7;gy++)
                if((glyph[gx]>>gy&1)!=0)
                    for(int a=0;a<sc;a++)for(int b=0;b<sc;b++)
                        plot(cx+gx*sc+a, y+gy*sc+b);
            if(font.isBold()) drawLine(cx,y+7*sc,cx+glyph.length*sc,y+7*sc);
            cx+=BitmapFont.advance(c)*sc;
        }
        if(font.isUnderlined()) drawLine(x,y+h-1,x+w,y+h-1);
    }
    public void drawSubstring(String s,int o,int l,int x,int y,int anchor){
        drawString(s.substring(o,o+l),x,y,anchor);
    }
    public void drawChar(char c,int x,int y,int anchor){ drawString(String.valueOf(c),x,y,anchor); }
    public void drawChars(char[] ch,int o,int l,int x,int y,int anchor){
        drawString(new String(ch,o,l),x,y,anchor);
    }
    public void drawImage(Image img,int x,int y,int anchor){
        if((anchor&HCENTER)!=0)x-=img.w/2; else if((anchor&RIGHT)!=0)x-=img.w;
        if((anchor&VCENTER)!=0)y-=img.h/2; else if((anchor&BOTTOM)!=0)y-=img.h;
        for(int yy=0;yy<img.h;yy++)for(int xx=0;xx<img.w;xx++)
            plotArgb(x+xx,y+yy,img.px[yy*img.w+xx]);
    }
    public void drawRegion(Image src,int sx,int sy,int w,int h,int transform,int dx,int dy,int anchor){
        Image sub=Image.createImage(src,sx,sy,w,h,transform);
        drawImage(sub,dx,dy,anchor);
    }
    public void drawRGB(int[] rgb,int off,int scan,int x,int y,int w,int h,boolean alpha){
        for(int yy=0;yy<h;yy++)for(int xx=0;xx<w;xx++){
            int v=rgb[off+yy*scan+xx];
            plotArgb(x+xx,y+yy,alpha?v:(v|0xFF000000));
        }
    }
    public void copyArea(int sx,int sy,int w,int h,int dx,int dy,int anchor){
        int[] tmp=new int[w*h];
        for(int yy=0;yy<h;yy++)for(int xx=0;xx<w;xx++){
            int X=sx+xx+tx,Y=sy+yy+ty;
            tmp[yy*w+xx]=(X>=0&&Y>=0&&X<W&&Y<H)?px[Y*W+X]:0;
        }
        if((anchor&HCENTER)!=0)dx-=w/2; else if((anchor&RIGHT)!=0)dx-=w;
        if((anchor&VCENTER)!=0)dy-=h/2; else if((anchor&BOTTOM)!=0)dy-=h;
        for(int yy=0;yy<h;yy++)for(int xx=0;xx<w;xx++)plotArgb(dx+xx,dy+yy,tmp[yy*w+xx]);
    }
}
