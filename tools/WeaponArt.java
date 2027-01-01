import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** Original 16-pixel inventory sprites for Anachronism. Java 17. */
public final class WeaponArt {
    private WeaponArt() {}

    private static final int[] STEEL = {
        0x242437, 0x36394f, 0x515974, 0x74829c, 0x9eafc2,
        0xc9d9e3, 0xf0f7fa, 0x527d9c, 0x79cde2, 0xc5f9ff
    };
    private static final int[] AIR = {
        0x303653, 0x454e79, 0x596c9f, 0x718fc0, 0x91b6df,
        0xb2d8f0, 0xd1effa, 0xf6ffff, 0x82e0e9, 0xbedcff
    };
    private static final int[] GLASS = {
        0x201d32, 0x35304c, 0x49486c, 0x687797, 0x94b1c5,
        0xc5e3e8, 0xf1ffff, 0x654137, 0xa96241, 0xe4a864,
        0x312444, 0x513574, 0x8055a1, 0xb88ad1, 0x72d9c1, 0xc6ffe1
    };
    private static final String[] MATERIALS = {
        "wooden", "stone", "copper", "iron", "golden", "diamond", "netherite"
    };
    // Outline, shadow, body, light, glint, collar accent.
    private static final int[][] METALS = {
        {0x392536,0x68402c,0x9c6038,0xc18a4c,0xe5b879,0xd3a065},
        {0x302c37,0x504c53,0x777579,0xa5a29b,0xd1cfc0,0x96928b},
        {0x492735,0x8e4135,0xc96540,0xec9259,0xffcf8d,0x52b49a},
        {0x303043,0x566078,0x909caf,0xcbd4dc,0xffffff,0x8297a9},
        {0x502e28,0xa85920,0xe79922,0xffcf45,0xffffaa,0xf8a72d},
        {0x173544,0x176973,0x25abae,0x51e2d5,0xc3fff2,0x37c6bc},
        {0x211c2b,0x382d40,0x56465b,0x806982,0xb8a1b4,0xb5776d}
    };

    private static BufferedImage tile() {
        return new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
    }

    private static void pixel(BufferedImage b, int x, int y, int rgb) {
        if (x >= 0 && x < 16 && y >= 0 && y < 16)
            b.setRGB(x, y, 0xff000000 | rgb);
    }

    // A dot leaves the underlying layer untouched. Hex digits index a ramp.
    private static void stamp(BufferedImage b, int ox, int oy, int[] ramp, String... rows) {
        for (int y = 0; y < rows.length; y++) {
            String row = rows[y];
            for (int x = 0; x < row.length(); x++) {
                char c = row.charAt(x);
                if (c != '.') pixel(b, ox + x, oy + y, ramp[Character.digit(c, 16)]);
            }
        }
    }

    private static void save(Path dir, String id, BufferedImage b) throws IOException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(data)) {
            if (!ImageIO.write(b, "png", out)) throw new IOException("PNG writer unavailable");
            out.flush();
        }
        Files.write(dir.resolve(id + ".png"), data.toByteArray(),
            StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING,
            StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS);
    }

    private static BufferedImage core() {
        BufferedImage b = tile();
        // Bevelled cube, recessed square bearing and two cyan locking pins.
        stamp(b, 1, 1, STEEL,
            "....000000....",
            "..0055554400..",
            ".054433333420.",
            "06555554443210",
            "05444443332110",
            "04311111123120",
            "04315654312120",
            "05314333212120",
            "04314207212110",
            "03813282117110",
            "03211222112110",
            "02333333221110",
            ".011222211110.",
            "..0000000000..");
        return b;
    }

    private static BufferedImage mace() {
        BufferedImage b = tile();
        // Cold-blue haft with a dark wrapped grip and steel butt cap.
        for (int y = 6; y <= 15; y++) {
            for (int x = 0; x <= 9; x++) {
                int s = x + y - 15, t = x - y;
                if (Math.abs(s) > 2 || t < -14) continue;
                int c = Math.abs(s) == 2 ? AIR[0] :
                    s < 0 ? AIR[6] : s == 0 ? AIR[4] : AIR[2];
                if (t <= -6 && t >= -12) {
                    c = Math.abs(s) == 2 ? STEEL[0] :
                        ((t + 12) % 3 == 0 ? STEEL[3] : STEEL[1]);
                }
                pixel(b, x, y, c);
            }
        }
        stamp(b, 0, 12, STEEL, ".00.", "0540", "0320", ".00.");
        stamp(b, 4, 7, AIR, ".10.", "1650", "0541", ".01.");
        // Stepped flanges surround the same bearing motif as the loose core.
        stamp(b, 4, 0, STEEL,
            "....00000...",
            "..005654400.",
            ".0544333320.",
            "065554443210",
            "043111123210",
            "043154113110",
            "032148213110",
            ".02122213210",
            "..033332210.",
            "...0111100..",
            "....0000....");
        return b;
    }

    private static BufferedImage rod() {
        BufferedImage b = tile();
        // Faceted shaft with three turns of a pale wind ribbon.
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int s = x + y - 15, t = x - y;
                if (Math.abs(s) > 2 || Math.abs(t) > 12) continue;
                int k = switch (s) {
                    case -2 -> 2;
                    case -1 -> 6;
                    case 0 -> 4;
                    case 1 -> 3;
                    default -> 1;
                };
                if (Math.abs(t) >= 11) k = s <= 0 ? 5 : 2;
                pixel(b, x, y, AIR[k]);
            }
        }
        stamp(b, 10, 0, AIR, "..111.", ".16751", "126531", ".1231.");
        stamp(b, 0, 11, AIR, "..11.", ".1651", "17531", "1431.", ".11..");
        for (int i = 0; i < 3; i++) {
            stamp(b, 2 + i * 4, 8 - i * 4, AIR,
                "..35..",
                ".57...",
                "375...",
                "267654",
                ".2342.");
        }
        return b;
    }

    private static BufferedImage charge() {
        BufferedImage b = tile();
        // Opposing tapered arcs leave open air between the spiral and rim.
        stamp(b, 0, 0, AIR,
            "......3344......",
            "....34567754....",
            "...3577666774...",
            "..35754...4673..",
            ".3574...34..653.",
            ".474..35665..54.",
            "357..3677753.34.",
            "366..574.465..3.",
            ".65..653.375..43",
            ".44..465675..563",
            "..3...3454..574.",
            "..45.......574..",
            "...5664345674...",
            "....45677654....",
            "......3443......");
        pixel(b, 13, 1, AIR[5]);
        pixel(b, 1, 12, AIR[6]);
        return b;
    }

    private static BufferedImage bottle() {
        BufferedImage b = tile();
        // Amber stopper, narrow glass neck, violet liquid and spectral eyes.
        stamp(b, 1, 0, GLASS,
            "....000000....",
            "....099870....",
            "....088770....",
            "...04555430...",
            "...03433320...",
            "....054320....",
            "...05443220...",
            "..0543221230..",
            ".0652ccbbc230.",
            ".053cbaaaab20.",
            "054baeeaeeab20",
            "043bafdaefab20",
            "032cbaaaaab210",
            ".02bcbaabb210.",
            "..0123322110..",
            "...00000000...");
        return b;
    }

    // Half-width in diagonal pixel coordinates, from point towards socket.
    // Each row has the same parity as its available cross-section.
    private static final int[][] BLADES = {
        {0,1,2,1,2,3,2,1,2,1,2},
        {0,1,2,3,2,3,4,3,2,1,2},
        {0,1,2,3,4,3,4,3,2,1,2},
        {0,1,2,3,4,3,4,3,2,3,2},
        {0,1,2,3,4,5,4,3,2,3,2},
        {0,1,2,3,4,5,4,3,4,3,2},
        {0,1,2,3,4,5,4,5,4,3,2}
    };

    private static BufferedImage spear(int tier) {
        BufferedImage b = tile();
        int[] p = METALS[tier];
        int[] profile = BLADES[tier];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int s = x + y - 15;
                int d = 15 - (x - y);
                int a = Math.abs(s);
                int color;
                if (d < profile.length) {
                    int w = profile[d];
                    if (a > w) continue;
                    if (d == 0) color = p[3];
                    else if (d == 1) color = s < 0 ? p[4] : p[1];
                    else if (a == w) color = p[0];
                    else if (d >= 9) color = s <= 0 ? p[5] : p[1];
                    else if (s < 0) color = p[d == 5 || d == 3 ? 4 : 3];
                    else if (s == 0) color = p[d == 2 ? 4 : 3];
                    else color = p[s == 1 ? 2 : 1];
                    if (tier == 1 && d == 6 && s == -2) color = p[2];
                    if (tier == 6 && d == 7 && s == 1) color = p[5];
                } else {
                    if (s < -2 || s > 1 || d > 29) continue;
                    boolean rim = s == -2 || s == 1;
                    color = rim ? 0x392635 : s < 0 ? 0xc18a50 : 0x865031;
                    if (d <= 13 || d >= 27) {
                        color = rim ? p[0] : s < 0 ? p[3] : p[1];
                        if (d == 12 || d == 28) color = rim ? p[0] : p[5];
                    } else if (d >= 19 && d <= 24) {
                        color = rim ? 0x302333 : d % 3 == 0 ? 0xb47b52 :
                            s < 0 ? 0x875139 : 0x59352e;
                    }
                }
                pixel(b, x, y, color);
            }
        }
        return b;
    }

    public static void generate(Path root) throws IOException {
        Path dir = root.resolve("item");
        if (Files.isSymbolicLink(dir)) throw new IOException("Symbolic item directory");
        Files.createDirectories(dir);
        save(dir, "mace", mace());
        save(dir, "heavy_core", core());
        save(dir, "breeze_rod", rod());
        save(dir, "wind_charge", charge());
        save(dir, "ominous_bottle", bottle());
        for (int i = 0; i < MATERIALS.length; i++) {
            save(dir, MATERIALS[i] + "_spear", spear(i));
        }
    }
}
