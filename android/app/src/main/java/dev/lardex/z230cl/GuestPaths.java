package dev.lardex.z230cl;

import java.io.File;
import java.io.IOException;

/**
 * Canonical guest paths ("efs:/camera/IMG0001.jpg") <-> files under
 * files/z230/{factoryfs,rsrc,efs,sdcard}. Mirrors zsh_validate_guest_path
 * in shim/z230_shim.c; the Java side re-validates because bridges are also
 * callable directly from the shell.
 */
final class GuestPaths {
    static final String[] VOLUMES = {"factoryfs", "rsrc", "efs", "sdcard"};

    private GuestPaths() {}

    static boolean isWritableVolume(String volume) {
        return "efs".equals(volume) || "sdcard".equals(volume);
    }

    /** Volume part of a guest path, or null if malformed. */
    static String volumeOf(String guestPath) {
        if (guestPath == null) return null;
        int colon = guestPath.indexOf(':');
        if (colon <= 0) return null;
        String vol = guestPath.substring(0, colon);
        for (String v : VOLUMES) if (v.equals(vol)) return vol;
        return null;
    }

    /**
     * Resolve to a File under z230Root, or null if the path is malformed,
     * escapes its volume, or (when writableOnly) targets a read-only volume.
     */
    static File resolve(File z230Root, String guestPath, boolean writableOnly) {
        String vol = volumeOf(guestPath);
        if (vol == null) return null;
        if (writableOnly && !isWritableVolume(vol)) return null;
        String rest = guestPath.substring(vol.length() + 1);
        if (!rest.startsWith("/") || rest.contains("\\") || rest.contains("//"))
            return null;
        for (String part : rest.split("/"))
            if (part.equals("..")) return null;
        try {
            File volumeRoot = new File(z230Root, vol).getCanonicalFile();
            File out = new File(volumeRoot, "." + rest).getCanonicalFile();
            String rootPath = volumeRoot.getPath();
            if (!out.getPath().equals(rootPath)
                    && !out.getPath().startsWith(rootPath + File.separator))
                return null;
            return out;
        } catch (IOException e) {
            return null;
        }
    }
}
