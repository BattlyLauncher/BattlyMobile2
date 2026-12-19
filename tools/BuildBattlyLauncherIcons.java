import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import javax.imageio.ImageIO;

/** Run from the repository root with: java tools/BuildBattlyLauncherIcons.java */
public final class BuildBattlyLauncherIcons {
    private static final File RES = new File("app_pojavlauncher/src/main/res");
    private static final int[][] TINTS = {
            {0xff954f, 0xff244c}, {0xaaff82, 0x00bd83}, {0xffdb51, 0xff6500},
            {0xf8a1ff, 0x7343ff}, {0xffffff, 0xb9cddd}, {0x69e1ff, 0x2147f4}
    };
    private static final int[] CAMO = {
            0x135c36, 0x208740, 0x45af38, 0x63ce3f, 0x85e452, 0xc3f88d
    };
    private static final int[] DIAMOND = {
            0x03787d, 0x06bdbf, 0x34eee5, 0x7afff9, 0xd4fffc, 0xffffff,
            0x7afff9, 0x34eee5, 0x06bdbf, 0x009baf, 0x07d8d1, 0x63f9f2
    };
    private static final int[] LAVA = {
            0x471525, 0x771b20, 0xbf3012, 0xff5911, 0xff9e14, 0xffde41
    };
    private static final int[] CRYSTAL = {
            0x511fad, 0x783ed4, 0xab54ff, 0xd790ff, 0xe9bfff, 0xfff0ff
    };
    private static final int[] BLOSSOM = {
            0xc63571, 0xf35592, 0xff89b6, 0xffadc8, 0xffd0db, 0xfff1ee
    };

    private static int pixel(int x, int y, int count) {
        int h = x * 73856093 ^ y * 19349663;
        h = (h ^ h >>> 16) * 0x45d9f3b;
        return Math.floorMod(h ^ h >>> 16, count);
    }

    private static int paint(int id, int x, int y) {
        if (id <= TINTS.length) {
            int[] tint = TINTS[id - 1];
            double t = Math.min(1, Math.max(0, (x + 2 * y - 310) / 870.0));
            int rgb = 0;
            for (int shift = 0; shift <= 16; shift += 8) {
                int a = tint[0] >> shift & 255, b = tint[1] >> shift & 255;
                rgb |= Math.round(a + (b - a) * t) << shift;
            }
            return rgb;
        }
        int col = (x - 96) / 15, row = (y - 83) / 15;
        int block = pixel(col, row, 6);
        return switch (id) {
            case 7 -> CAMO[block == 0 ? pixel(col / 2, row / 2, 2) : block];
            case 8 -> DIAMOND[(col + row + block / 5) % DIAMOND.length];
            case 9 -> LAVA[(pixel(col / 2, row / 2, 3) * 2 + block / 3)];
            case 10 -> CRYSTAL[(col + 2 * row + pixel(col / 3, row / 3, 5)) % 6];
            case 11 -> BLOSSOM[(block + pixel(col / 2, row / 2, 6) + 1) / 2];
            default -> throw new IllegalArgumentException("Unknown launcher icon: " + id);
        };
    }

    public static void main(String[] args) throws IOException {
        BufferedImage logo = ImageIO.read(new File(RES, "drawable-nodpi/logo.png"));
        if (logo.getWidth() != 512 || logo.getHeight() != 512 || !logo.getColorModel().hasAlpha()) {
            throw new IOException("Expected the original transparent 512px Battly mark");
        }
        // Launcher aliases need standalone resources. All variants share the original alpha mask.
        for (int id = 1; id <= 11; id++) {
            BufferedImage tile = new BufferedImage(416, 416, BufferedImage.TYPE_INT_ARGB);
            for (int y = 0; y < 416; y++) {
                for (int x = 0; x < 416; x++) {
                    int alpha = logo.getRGB(x + 40, y + 48) & 0xff000000;
                    if (alpha != 0) tile.setRGB(x, y, alpha | paint(id, x + 40, y + 48));
                }
            }
            BufferedImage icon = new BufferedImage(208, 208, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = icon.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(tile, 0, 0, 208, 208, null);
            g.dispose();
            ImageIO.write(icon, "png", new File(RES, "drawable/ic_launcher_battly_custom_" + id + ".png"));
        }
    }
}
