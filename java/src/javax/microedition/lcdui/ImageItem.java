package javax.microedition.lcdui;
public class ImageItem extends Item {
    private Image image; private String alt;
    public ImageItem(String label,Image img,int layout,String alt){super(label);image=img;this.alt=alt;}
    public Image getImage(){return image;} public void setImage(Image i){image=i;}
    public String getAltText(){return alt;} public void setAltText(String a){alt=a;}
    @Override int render(Graphics g,int y){
        if(image!=null){g.drawImage(image,2,y,Graphics.LEFT|Graphics.TOP);return image.getHeight()+2;}
        g.setColor(0x000000);g.drawString(alt==null?"":alt,2,y,Graphics.LEFT|Graphics.TOP);return 12;
    }
}
