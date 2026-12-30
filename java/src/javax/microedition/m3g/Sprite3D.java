package javax.microedition.m3g;

/**
 * JSR 184 sprite node: a screen-aligned 2D image with a 3D position.
 * Data model + crop/scaled state; the software renderer does not draw
 * sprites yet (see README).
 */
public class Sprite3D extends Node {
    private final boolean scaled;
    private Image2D image;
    private Appearance appearance;
    private int cropX, cropY, cropWidth, cropHeight;

    public Sprite3D(boolean scaled, Image2D image, Appearance appearance) {
        this.scaled = scaled;
        this.image = image;
        this.appearance = appearance;
        if (image != null) {
            cropWidth = image.getWidth();
            cropHeight = image.getHeight();
        }
    }

    public boolean isScaled() { return scaled; }

    public void setImage(Image2D image) { this.image = image; }
    public Image2D getImage() { return image; }

    public void setAppearance(Appearance appearance) { this.appearance = appearance; }
    public Appearance getAppearance() { return appearance; }

    public void setCrop(int x, int y, int width, int height) {
        cropX = x; cropY = y; cropWidth = width; cropHeight = height;
    }
    public int getCropX() { return cropX; }
    public int getCropY() { return cropY; }
    public int getCropWidth() { return cropWidth; }
    public int getCropHeight() { return cropHeight; }

    @Override
    public int getReferences(Object3D[] references) {
        java.util.List<Object3D> refs = new java.util.ArrayList<>();
        collectReferences(refs);
        return fillReferences(refs, references);
    }

    @Override
    void collectReferences(java.util.List<Object3D> refs) {
        super.collectReferences(refs);
        if (image != null) refs.add(image);
        if (appearance != null) refs.add(appearance);
    }
}
