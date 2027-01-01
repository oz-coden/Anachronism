import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** Original, deterministic 16-pixel leather bundle sprites. */
public final class BundleArt {
    private BundleArt() {}

    private static final String[] NAMES = {
        "bundle", "white_bundle", "orange_bundle", "magenta_bundle",
        "light_blue_bundle", "yellow_bundle", "lime_bundle", "pink_bundle",
        "gray_bundle", "light_gray_bundle", "cyan_bundle", "purple_bundle",
        "blue_bundle", "brown_bundle", "green_bundle", "red_bundle", "black_bundle"
    };

    private static final int[] LEATHER = {
        0xb56d43, 0xe1ded3, 0xe67b29, 0xc451ad,
        0x58afe0, 0xe5bc35, 0x88ba39, 0xe78ba6,
        0x666b77, 0xabaeaa, 0x299497, 0x864db4,
        0x435fb2, 0x805039, 0x628137, 0xc3443c, 0x383844
    };

    // Each row starts at LEFT[y]. The unpainted part of the tile stays transparent.
    private static final int[] LEFT = {
        4, 3, 3, 4, 3, 3, 3, 2, 2, 1, 1, 1, 1, 2, 3, 5
    };

    private static final String[] SHAPE = {
        "###..###",
        "#HL##HLBS#",
        "#LBSHLBDS#",
        "#LSBLSD#",
        "#ttttttrr#",
        "#rr#FG#rr#",
        "#LS#Ga#SD#",
        "#HLtD##DrBS#",
        "#LLtSBBBSrD#",
        "#LHLSBBBBSrSD#",
        "#LHLBBBBBBBSD#",
        "#LLBBBBBBBBSD#",
        "#LBBBBBBBBSSD#",
        "#SBBBBBBSSD#",
        "#DSSSSSDD#",
        "######"
    };

    // A dark punched hole and a short waxed-thread dash at each seam position.
    private static final int[][] STITCHES = {
        {3, 10}, {3, 12}, {5, 13}, {7, 13}, {9, 13}, {11, 12}, {12, 10}
    };

    private static int mix(int a, int b, int weight) {
        int rgb = 0;
        for (int shift = 0; shift <= 16; shift += 8) {
            int x = (a >>> shift) & 255;
            int y = (b >>> shift) & 255;
            rgb |= ((x * (100 - weight) + y * weight + 50) / 100) << shift;
        }
        return rgb;
    }

    private static int[] palette(int base) {
        int[] p = new int[128];
        int luminance = (54 * (base >> 16) + 183 * ((base >> 8) & 255)
                + 19 * (base & 255)) >> 8;
        boolean dark = luminance < 85;
        boolean pale = luminance > 175;

        // Keep the darkest leather above its outline; cool the recessed folds.
        p['#'] = mix(base, 0x170f20, dark ? 83 : 77);
        p['D'] = mix(base, 0x21182a, dark ? 60 : 63);
        p['S'] = mix(base, 0x302035, dark ? 32 : 35);
        p['B'] = base;
        p['L'] = mix(base, 0xffe9c7, dark ? 20 : 23);
        p['H'] = mix(base, 0xfff5da, dark ? 36 : 46);

        // Undyed cord, antique brass, and waxed linen are shared by all dyes.
        p['t'] = 0xf1ce91;
        p['r'] = 0xaf7447;
        p['F'] = 0xffed9b;
        p['G'] = 0xe4a33d;
        p['a'] = 0x965126;
        p['s'] = pale ? 0x996541 : 0xe4b77e;
        p['h'] = mix(base, 0x332033, 65);
        return p;
    }

    private static void pixel(BufferedImage image, int x, int y, int rgb) {
        image.setRGB(x, y, 0xff000000 | rgb);
    }

    private static BufferedImage draw(int base) {
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int[] p = palette(base);
        for (int y = 0; y < SHAPE.length; y++) {
            String row = SHAPE[y];
            for (int i = 0; i < row.length(); i++) {
                char mark = row.charAt(i);
                if (mark != '.') pixel(image, LEFT[y] + i, y, p[mark]);
            }
        }

        // The two loose ends sit on top of the gathered leather.
        pixel(image, 5, 9, p['r']);
        pixel(image, 10, 7, p['t']);
        pixel(image, 11, 8, p['t']);
        pixel(image, 11, 9, p['r']);

        // Follow the curved lower seam without touching the silhouette.
        for (int[] stitch : STITCHES) {
            int x = stitch[0];
            int y = stitch[1];
            pixel(image, x, y + 1, p['h']);
            pixel(image, x, y, p['s']);
        }
        return image;
    }

    public static void generate(Path root) throws IOException {
        Path item = root.resolve("item");
        Files.createDirectories(item);
        for (int i = 0; i < NAMES.length; i++) {
            BufferedImage image = draw(LEATHER[i]);
            Path file = item.resolve(NAMES[i] + ".png");
            try (OutputStream out = Files.newOutputStream(file);
                 MemoryCacheImageOutputStream png = new MemoryCacheImageOutputStream(out)) {
                if (!ImageIO.write(image, "png", png)) {
                    throw new IOException("PNG writer unavailable: " + file);
                }
            }
        }
    }
}
