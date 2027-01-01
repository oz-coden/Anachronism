import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/** Original, deterministic 16-pixel masonry textures. */
public final class StoneArt {
    private StoneArt() {}

    // Recess, mortar, shadow, half-shadow, body, light, bevel, glint, frost.
    private static final int[] TUFF = {
        0x36423f, 0x45514d, 0x53605b, 0x606d66, 0x6c7971,
        0x78847a, 0x879284, 0x98a18e, 0xaab09a
    };
    private static final int[] CALCITE = {
        0x948f91, 0xaaa5a5, 0xbdb8b7, 0xcec9c6, 0xdcd7d1,
        0xe6e1da, 0xeeeae3, 0xf7f4eb, 0xfffdf6
    };
    private static final int[] ICE = {
        0x385f9d, 0x477bb8, 0x5a91ce, 0x6fa4df, 0x83b7eb,
        0x98caf4, 0xb0dcfa, 0xd0efff, 0xecfbff
    };
    private static final int[] SNOW = {
        0x91afc7, 0xaac5d9, 0xbdd5e6, 0xcde2ef, 0xdceef7,
        0xe7f5fb, 0xf0faff, 0xf8fdff, 0xffffff
    };

    // Ten-pixel carving masks, surrounded by a three-pixel frame.
    private static final String[] VOLUTE = {
        "..######..",
        ".##....##.",
        ".#......#.",
        ".#.####.#.",
        ".#.#..#.#.",
        ".#.#..#.#.",
        ".#.####.#.",
        ".#......#.",
        ".########.",
        ".........."
    };
    private static final String[] KEYSTONE = {
        "####..####",
        "#........#",
        "#.##..##.#",
        "#..#..#..#",
        "...####...",
        "...####...",
        "#..#..#..#",
        "#.##..##.#",
        "#........#",
        "####..####"
    };
    private static final String[] CRYSTAL = {
        "....##....",
        ".#..##..#.",
        "..#.##.#..",
        "...####...",
        "####..####",
        "####..####",
        "...####...",
        "..#.##.#..",
        ".#..##..#.",
        "....##...."
    };

    public static void generate(Path root) throws IOException {
        Path dir = root.resolve("block");
        Files.createDirectories(dir);
        write(dir, "snow_bricks", bricks(SNOW, 31));
        write(dir, "packed_ice_bricks", bricks(ICE, 53));
        write(dir, "tuff_bricks", bricks(TUFF, 79));
        write(dir, "polished_tuff", polished(TUFF, 101));
        write(dir, "polished_calcite", polished(CALCITE, 127));
        write(dir, "chiseled_tuff", carved(TUFF, VOLUTE, 149));
        write(dir, "chiseled_tuff_bricks", carved(TUFF, KEYSTONE, 173));
        write(dir, "chiseled_packed_ice", carved(ICE, CRYSTAL, 197));
    }

    private static BufferedImage tile() {
        return new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
    }

    private static void write(Path dir, String name, BufferedImage image) throws IOException {
        Path file = dir.resolve(name + ".png");
        try (OutputStream out = Files.newOutputStream(file);
             MemoryCacheImageOutputStream png = new MemoryCacheImageOutputStream(out)) {
            if (!ImageIO.write(image, "png", png)) {
                throw new IOException("PNG writer unavailable: " + name);
            }
        }
    }

    private static void pixel(BufferedImage image, int x, int y, int[] palette, int tone) {
        int index = Math.max(0, Math.min(palette.length - 1, tone));
        image.setRGB(x, y, 0xff000000 | palette[index]);
    }

    // Coordinate hashing keeps each material independent of generation order.
    private static int hash(int x, int y, int seed) {
        int h = (x & 15) * 0x1f123bb5 ^ (y & 15) * 0x5f356495 ^ seed * 0x6c8e9cf5;
        h ^= h >>> 16;
        h *= 0x7feb352d;
        h ^= h >>> 15;
        return h & 255;
    }

    private static int grain(int x, int y, int seed) {
        int h = hash(x, y, seed);
        return h < 24 ? -1 : h > 235 ? 1 : 0;
    }

    private static int edge(int x, int y) {
        return Math.min(Math.min(x, 15 - x), Math.min(y, 15 - y));
    }

    // Four courses. The staggered blocks crossing x=15 retain their own tone.
    private static BufferedImage bricks(int[] p, int seed) {
        BufferedImage image = tile();
        for (int y = 0; y < 16; y++) {
            int row = y >> 2;
            int v = y & 3;
            for (int x = 0; x < 16; x++) {
                int local = (x + 4 * (row & 1)) & 15;
                int u = local & 7;
                int id = hash(local >> 3, row, seed);
                int h = hash(x, y, seed + 1);
                int variation = id < 55 ? -1 : id > 205 ? 1 : 0;
                int tone;
                if (v == 3 || u == 7) {
                    // One-pixel joints, with a deeper pocket at each T junction.
                    boolean joint = v == 3 && (u == 7 || u == 3);
                    tone = joint ? 0 : 1;
                    if (!joint && h > 218) tone++;
                    if (p == SNOW) tone++;
                } else {
                    tone = 4 + variation;
                    if (v == 0) tone += 2;
                    else if (v == 2) tone--;
                    if (u == 0 && v != 2) tone++;
                    if (u == 6 && v != 0) tone--;
                    if (p == ICE) {
                        // Short internal cleavage bands, clipped to each brick.
                        int band = (u + v + (id >> 4)) & 7;
                        if (band == 2 && v != 2) tone += 2;
                        else if (band == 3) tone++;
                        else if (band == 6 && v == 1) tone--;
                        if (u == 1 && v == 0 && (id & 1) == 0) tone = 8;
                    } else if (p == SNOW) {
                        if (v == 0 && u > 0 && u < 6) tone++;
                        if (v == 1 && h > 204) tone++;
                        if (v == 2 && u == 0) tone++;
                        if (v == 0 && u == 6 && (id & 2) != 0) tone -= 2;
                    } else {
                        // Pairs of inclusions give the tuff a broken mineral grain.
                        int chip = 1 + ((id >> 3) % 5);
                        if (v == 1 && u == chip) tone--;
                        if (v == 2 && u == chip + 1 && (id & 1) != 0) tone++;
                        if (h < 18) tone--;
                        if (h > 238) tone++;
                    }
                }
                pixel(image, x, y, p, tone);
            }
        }
        return image;
    }

    private static int mineral(int[] p, int x, int y, int seed) {
        int tone = 4;
        if (p == CALCITE) {
            // Two stepped veins wrap on the same 16-pixel lattice.
            int bend = switch (y & 7) {
                case 2, 3, 4 -> 1;
                case 6 -> -1;
                default -> 0;
            };
            int vein = (x + y + bend) & 15;
            if (vein == 3 || vein == 4) tone++;
            if (vein == 5 && (y & 3) != 0) tone += 2;
            if (vein == 6 || vein == 12) tone--;
            if (vein == 11 && (y & 7) < 4) tone++;
            if (hash(x, y, seed) > 244) tone++;
        } else if (p == ICE) {
            int facet = (x + y + ((y & 7) >> 2)) & 15;
            if (facet == 4 || facet == 12) tone++;
            if (facet == 5) tone += 2;
            if (facet == 9) tone--;
        } else {
            int patch = hash((x + (y >> 2)) >> 1, y >> 1, seed);
            if (patch < 42) tone--;
            else if (patch > 216) tone++;
            tone += grain(x, y, seed + 3);
        }
        return tone;
    }

    private static BufferedImage polished(int[] p, int seed) {
        BufferedImage image = tile();
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int d = edge(x, y);
                int tone = mineral(p, x, y, seed);
                int h = hash(x, y, seed + 7);
                if (d == 0) {
                    // A single dark seam mates with the adjacent tile's lit lip.
                    if (x == 15 || y == 15) tone = h < 45 ? 1 : 2;
                    else tone = h > 210 ? 7 : 6;
                } else if (d == 1) {
                    if (x == 14 || y == 14) tone = 3 + (h > 215 ? 1 : 0);
                    else if (x == 1 || y == 1) tone = 5 + (h > 180 ? 1 : 0);
                }
                if (x == 0 && y == 0) tone = 7;
                if (x == 15 && y == 15) tone = 1;
                pixel(image, x, y, p, tone);
            }
        }
        return image;
    }

    private static boolean cut(String[] mask, int u, int v) {
        return u >= 0 && u < 10 && v >= 0 && v < 10 && mask[v].charAt(u) == '#';
    }

    private static BufferedImage carved(int[] p, String[] mask, int seed) {
        BufferedImage image = tile();
        boolean brick = mask == KEYSTONE;
        boolean ice = mask == CRYSTAL;
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int d = edge(x, y);
                int u = x - 3;
                int v = y - 3;
                int h = hash(x, y, seed);
                boolean lit = x + y < 15;
                int tone;
                if (d == 0) {
                    tone = x == 15 || y == 15 ? 1 : 4;
                    if (h > 224) tone++;
                } else if (d == 1) {
                    tone = lit ? 7 : 3;
                    if (h < 32) tone--;
                    if (x == 1 && y == 1) tone = 8;
                } else if (d == 2) {
                    tone = lit ? 2 : 5;
                    if ((x == 2 || x == 13) && (y == 2 || y == 13)) tone = 1;
                } else {
                    int surface = mineral(p, x, y, seed + 1);
                    tone = 4 + Integer.signum(surface - 4);
                    if (brick) tone--;
                    if (ice) tone++;
                    if (cut(mask, u, v)) {
                        // Dark upper walls and reflected light inside the recess.
                        boolean upper = !cut(mask, u, v - 1);
                        boolean left = !cut(mask, u - 1, v);
                        tone = upper || left ? 0 : 1;
                        if (ice) tone++;
                        if (brick && (u == 4 || u == 5) && (v == 4 || v == 5)) tone = 2;
                    } else {
                        boolean below = cut(mask, u, v - 1);
                        boolean right = cut(mask, u - 1, v);
                        if (below || right) tone = ice ? 8 : brick ? 6 : 7;
                        else if (cut(mask, u, v + 1) || cut(mask, u + 1, v)) tone = brick ? 3 : 4;
                    }
                    if (ice && (u == 4 || u == 5) && (v == 4 || v == 5)) {
                        tone = u + v <= 9 ? 8 : 6;
                    }
                }
                if (brick && d < 3) {
                    // Split the surrounding masonry into four interlocked rails.
                    if ((x == 7 && y < 3) || (x == 8 && y > 12)
                            || (y == 8 && x < 3) || (y == 7 && x > 12)) tone = 0;
                    else if (d == 0 && tone > 1) tone--;
                }
                if (ice && d == 1 && (x == 4 || y == 4) && lit) tone = 8;
                pixel(image, x, y, p, tone);
            }
        }
        return image;
    }
}
