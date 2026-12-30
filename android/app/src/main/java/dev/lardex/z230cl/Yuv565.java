package dev.lardex.z230cl;

import android.graphics.ImageFormat;
import android.graphics.Rect;
import android.media.Image;

import java.nio.ByteBuffer;

/**
 * YUV_420_888 (Camera2 preview / MediaCodec output) -> RGB565 framebuffer
 * pixels, centre-cropped to the destination aspect and rotated clockwise
 * by 0/90/180/270 degrees. Destination is the Z230 main LCD (176x220)
 * unless stated otherwise. BT.601 limited-range conversion, matching
 * zsh_yuv420_to_rgb565 in the C shim.
 */
final class Yuv565 {
    private Yuv565() {}

    static short[] convert(Image image, int rotationDegrees, int dstW, int dstH) {
        short[] out = new short[dstW * dstH];
        if (image == null || image.getFormat() != ImageFormat.YUV_420_888)
            return out;
        Rect crop = image.getCropRect();
        int srcW = crop.width(), srcH = crop.height();
        if (srcW <= 0 || srcH <= 0) return out;
        Image.Plane[] planes = image.getPlanes();
        ByteBuffer yBuf = planes[0].getBuffer();
        ByteBuffer uBuf = planes[1].getBuffer();
        ByteBuffer vBuf = planes[2].getBuffer();
        int yRow = planes[0].getRowStride(), yPix = planes[0].getPixelStride();
        int uRow = planes[1].getRowStride(), uPix = planes[1].getPixelStride();
        int vRow = planes[2].getRowStride(), vPix = planes[2].getPixelStride();

        int rot = ((rotationDegrees % 360) + 360) % 360;
        int rotW = (rot == 90 || rot == 270) ? srcH : srcW;
        int rotH = (rot == 90 || rot == 270) ? srcW : srcH;
        // Centre-crop rectangle in rotated space with dst aspect.
        int cropW = rotW, cropH = rotW * dstH / dstW;
        if (cropH > rotH) { cropH = rotH; cropW = rotH * dstW / dstH; }
        int cropX = (rotW - cropW) / 2, cropY = (rotH - cropH) / 2;

        for (int dy = 0; dy < dstH; dy++) {
            int ry = cropY + dy * cropH / dstH;
            for (int dx = 0; dx < dstW; dx++) {
                int rx = cropX + dx * cropW / dstW;
                int sx, sy;
                switch (rot) {
                    case 90:  sx = ry;            sy = srcH - 1 - rx; break;
                    case 180: sx = srcW - 1 - rx; sy = srcH - 1 - ry; break;
                    case 270: sx = srcW - 1 - ry; sy = rx;            break;
                    default:  sx = rx;            sy = ry;            break;
                }
                sx += crop.left;
                sy += crop.top;
                int yy = yBuf.get(sy * yRow + sx * yPix) & 0xff;
                int uu = (uBuf.get((sy / 2) * uRow + (sx / 2) * uPix) & 0xff) - 128;
                int vv = (vBuf.get((sy / 2) * vRow + (sx / 2) * vPix) & 0xff) - 128;
                int r = clamp(yy + (359 * vv >> 8));
                int g = clamp(yy - (88 * uu >> 8) - (183 * vv >> 8));
                int b = clamp(yy + (454 * uu >> 8));
                out[dy * dstW + dx] =
                        (short) (((r & 0xf8) << 8) | ((g & 0xfc) << 3) | (b >> 3));
            }
        }
        return out;
    }

    private static int clamp(int v) { return v < 0 ? 0 : Math.min(v, 255); }
}
