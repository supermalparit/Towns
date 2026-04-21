import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.Polygon;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import javax.imageio.ImageIO;

/**
 * Generates a synthetic graphics/font pack so the restored source tree can boot
 * without the original proprietary art assets.
 */
public final class GeneratePlaceholderAssets {

    private static final int ATLAS_WIDTH = 1024;
    private static final int ATLAS_HEIGHT = 1024;
    private static final int TILE_UNIT_X = 64;
    private static final int TILE_UNIT_Y = 32;

    private enum AtlasKind {
        TERRAIN,
        UI,
        ITEM,
        LIVING,
        MILITARY,
        WALL,
        SPECIAL,
        BUILDING,
        UNKNOWN
    }

    private static final class TileSpec {
        String id;
        String textureFile;
        int tileX;
        int tileY;
        int tileWidth = 64;
        int tileHeight = 32;
        Color minimapColor;
    }

    public static void main(String[] args) throws Exception {
        final Path repoRoot = Path.of("").toAbsolutePath();
        final Path srcDir = repoRoot.resolve("src");
        final Path graphicsIni = srcDir.resolve("graphics.ini");
        final Path graphicsDir = srcDir.resolve("data").resolve("graphics");
        final Path fontsDir = srcDir.resolve("data").resolve("fonts");

        Files.createDirectories(graphicsDir);
        Files.createDirectories(fontsDir);

        final List<String> lines = Files.readAllLines(graphicsIni, StandardCharsets.UTF_8);
        final Map<String, TileSpec> tileSpecs = parseGraphicsIni(lines);

        generateAtlases(tileSpecs, graphicsDir);
        generateStandaloneUi(graphicsDir);
        generateBitmapFont(graphicsDir.resolve("cantarell_17.png"), fontsDir.resolve("cantarell_17.fnt"));

        System.out.println("Generated placeholder graphics in " + graphicsDir);
        System.out.println("Generated placeholder font in " + fontsDir);
    }

    private static Map<String, TileSpec> parseGraphicsIni(List<String> lines) {
        final Map<String, TileSpec> specs = new LinkedHashMap<>();

        for (String rawLine : lines) {
            final String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }

            if (!line.startsWith("[")) {
                continue;
            }

            final int close = line.indexOf(']');
            final int equals = line.indexOf('=');
            if (close <= 1 || equals <= close) {
                continue;
            }

            final String id = line.substring(1, close);
            final String property = line.substring(close + 1, equals).trim();
            final String value = line.substring(equals + 1).trim();

            TileSpec spec = specs.computeIfAbsent(id, key -> {
                final TileSpec created = new TileSpec();
                created.id = key;
                return created;
            });

            switch (property) {
                case "TEXTURE_FILE":
                    spec.textureFile = value;
                    break;
                case "TILE_X":
                    spec.tileX = parseInt(value, 0);
                    break;
                case "TILE_Y":
                    spec.tileY = parseInt(value, 0);
                    break;
                case "TILE_WIDTH":
                    spec.tileWidth = parseInt(value, 64);
                    break;
                case "TILE_HEIGHT":
                    spec.tileHeight = parseInt(value, 32);
                    break;
                case "COLOR_MINIMAP":
                    spec.minimapColor = parseColor(value);
                    break;
                default:
                    break;
            }
        }

        specs.values().removeIf(spec -> spec.textureFile == null || spec.textureFile.isBlank());
        return specs;
    }

    private static void generateAtlases(Map<String, TileSpec> tileSpecs, Path graphicsDir) throws IOException {
        final Map<String, List<TileSpec>> byTexture = new TreeMap<>();
        for (TileSpec spec : tileSpecs.values()) {
            byTexture.computeIfAbsent(spec.textureFile, ignored -> new ArrayList<>()).add(spec);
        }

        for (Map.Entry<String, List<TileSpec>> entry : byTexture.entrySet()) {
            final String textureName = entry.getKey();
            final BufferedImage image = new BufferedImage(ATLAS_WIDTH, ATLAS_HEIGHT, BufferedImage.TYPE_INT_ARGB);
            final Graphics2D g = image.createGraphics();
            configureQuality(g);
            paintAtlasBackground(g, textureName);

            entry.getValue().sort(Comparator.comparingInt((TileSpec spec) -> spec.tileY)
                .thenComparingInt(spec -> spec.tileX)
                .thenComparing(spec -> spec.id));

            for (TileSpec spec : entry.getValue()) {
                paintTile(g, spec);
            }

            g.dispose();
            ImageIO.write(image, "png", graphicsDir.resolve(textureName).toFile());
        }
    }

    private static void paintAtlasBackground(Graphics2D g, String textureName) {
        final AtlasKind kind = atlasKind(textureName);
        final Color base;
        final Color accent;
        switch (kind) {
            case TERRAIN:
                base = new Color(55, 63, 52);
                accent = new Color(103, 92, 65);
                break;
            case UI:
                base = new Color(40, 38, 34);
                accent = new Color(98, 82, 51);
                break;
            case ITEM:
                base = new Color(59, 48, 35);
                accent = new Color(112, 85, 52);
                break;
            case LIVING:
                base = new Color(34, 51, 58);
                accent = new Color(86, 111, 102);
                break;
            case MILITARY:
                base = new Color(46, 45, 52);
                accent = new Color(124, 95, 63);
                break;
            case WALL:
                base = new Color(56, 55, 58);
                accent = new Color(116, 112, 105);
                break;
            case SPECIAL:
                base = new Color(39, 32, 48);
                accent = new Color(103, 80, 123);
                break;
            case BUILDING:
                base = new Color(63, 49, 33);
                accent = new Color(129, 101, 61);
                break;
            default:
                base = new Color(48, 50, 56);
                accent = new Color(103, 112, 126);
                break;
        }

        g.setPaint(new GradientPaint(0, 0, base.darker(), ATLAS_WIDTH, ATLAS_HEIGHT, accent));
        g.fillRect(0, 0, ATLAS_WIDTH, ATLAS_HEIGHT);

        g.setComposite(AlphaComposite.SrcOver.derive(0.12f));
        g.setColor(Color.WHITE);
        for (int x = 0; x <= ATLAS_WIDTH; x += TILE_UNIT_X) {
            g.drawLine(x, 0, x, ATLAS_HEIGHT);
        }
        for (int y = 0; y <= ATLAS_HEIGHT; y += TILE_UNIT_Y) {
            g.drawLine(0, y, ATLAS_WIDTH, y);
        }

        g.setComposite(AlphaComposite.SrcOver.derive(0.06f));
        g.setColor(new Color(255, 255, 255, 255));
        for (int i = -ATLAS_HEIGHT; i < ATLAS_WIDTH; i += 96) {
            g.fillRect(i, 0, 18, ATLAS_HEIGHT);
        }
        g.setComposite(AlphaComposite.SrcOver);
    }

    private static void paintTile(Graphics2D g, TileSpec spec) {
        final int px = spec.tileX * TILE_UNIT_X;
        final int py = spec.tileY * TILE_UNIT_Y;
        final int w = Math.max(8, spec.tileWidth);
        final int h = Math.max(8, spec.tileHeight);
        final AtlasKind kind = atlasKind(spec.textureFile);

        switch (kind) {
            case TERRAIN:
                paintTerrainTile(g, spec, px, py, w, h);
                break;
            case UI:
                paintUiTile(g, spec, px, py, w, h);
                break;
            case ITEM:
                paintItemTile(g, spec, px, py, w, h);
                break;
            case LIVING:
                paintLivingTile(g, spec, px, py, w, h);
                break;
            case MILITARY:
                paintMilitaryTile(g, spec, px, py, w, h);
                break;
            case WALL:
                paintWallTile(g, spec, px, py, w, h);
                break;
            case SPECIAL:
                paintSpecialTile(g, spec, px, py, w, h);
                break;
            case BUILDING:
                paintBuildingTile(g, spec, px, py, w, h);
                break;
            default:
                paintFallbackTile(g, spec, px, py, w, h);
                break;
        }

        if (shouldDrawBadge(kind, spec, w, h)) {
            drawBadge(g, spec.id, px, py, w, h);
        }
    }

    private static void paintTerrainTile(Graphics2D g, TileSpec spec, int px, int py, int w, int h) {
        final String lower = spec.id.toLowerCase(Locale.ROOT);
        if (lower.contains("grid")) {
            paintGridOverlay(g, spec, px, py, w, h);
            return;
        }
        if (lower.contains("mousecursor") || lower.contains("mousearrow") || lower.contains("orders")
            || lower.contains("stockpile") || lower.startsWith("z")) {
            paintTerrainOverlayIcon(g, spec, px, py, w, h);
            return;
        }

        final String terrainKey = baseTerrainName(spec.id);
        final Color top = terrainColor(spec, terrainKey);
        final Color left = darken(top, 0.17f);
        final Color right = darken(top, 0.28f);
        final int inset = Math.max(3, w / 16);
        final int diamondHeight = Math.max(12, Math.min(24, h / 2));
        final int topY = py + 3;
        final int midY = topY + diamondHeight / 2;
        final int bottomTopY = topY + diamondHeight;
        final int depth = Math.max(0, h - diamondHeight - 6);
        final int cx = px + w / 2;
        final int leftX = px + inset;
        final int rightX = px + w - inset;
        final int bottomY = Math.min(py + h - 2, bottomTopY + depth);

        Polygon topFace = new Polygon(
            new int[] {cx, rightX, cx, leftX},
            new int[] {topY, midY, bottomTopY, midY},
            4
        );

        g.setColor(left);
        g.fillPolygon(new Polygon(
            new int[] {leftX, cx, cx, leftX},
            new int[] {midY, bottomTopY, bottomY, midY + depth},
            4
        ));

        g.setColor(right);
        g.fillPolygon(new Polygon(
            new int[] {cx, rightX, rightX, cx},
            new int[] {bottomTopY, midY, midY + depth, bottomY},
            4
        ));

        g.setColor(top);
        g.fillPolygon(topFace);
        paintTerrainTexture(g, terrainKey, topFace, leftX, rightX, topY, midY, bottomTopY, cx);
        paintTerrainVariantMarker(g, spec.id, px, py, w, h, topFace);

        g.setColor(new Color(255, 255, 255, 48));
        g.setStroke(new BasicStroke(1.2f));
        g.drawLine(leftX + 3, midY - 2, cx, topY + 2);
        g.drawLine(cx, topY + 2, rightX - 3, midY - 2);

        g.setColor(new Color(28, 24, 21, 200));
        g.drawPolygon(topFace);
        g.drawLine(leftX, midY, leftX, midY + depth);
        g.drawLine(rightX, midY, rightX, midY + depth);
        g.drawLine(cx, bottomTopY, cx, bottomY);
    }

    private static void paintTerrainTexture(
        Graphics2D g,
        String terrainKey,
        Polygon topFace,
        int leftX,
        int rightX,
        int topY,
        int midY,
        int bottomTopY,
        int cx
    ) {
        Graphics2D clipped = (Graphics2D) g.create();
        clipped.setClip(topFace);

        if (terrainKey.contains("water")) {
            clipped.setColor(new Color(255, 255, 255, 42));
            for (int y = topY + 2; y < bottomTopY; y += 5) {
                clipped.drawArc(leftX + 5, y, Math.max(12, rightX - leftX - 10), 8, 0, 180);
            }
        } else if (terrainKey.contains("lava")) {
            clipped.setColor(new Color(255, 245, 180, 38));
            for (int x = leftX; x < rightX; x += 8) {
                clipped.fillOval(x, midY - 6 + ((x / 8) % 3), 6, 6);
            }
        } else if (terrainKey.contains("snow")) {
            clipped.setColor(new Color(255, 255, 255, 80));
            for (int x = leftX + 6; x < rightX - 4; x += 9) {
                clipped.drawLine(x, midY - 4, x + 3, midY - 1);
                clipped.drawLine(x + 2, midY + 2, x + 5, midY + 5);
            }
        } else if (terrainKey.contains("sand")) {
            clipped.setColor(new Color(140, 108, 53, 52));
            for (int x = leftX + 4; x < rightX; x += 7) {
                clipped.drawLine(x, midY - 4, x + 4, midY + 3);
            }
        } else if (terrainKey.contains("stone") || terrainKey.contains("iron") || terrainKey.contains("coal")
            || terrainKey.contains("copper") || terrainKey.contains("silver") || terrainKey.contains("gold")) {
            clipped.setColor(new Color(255, 255, 255, 28));
            for (int x = leftX + 5; x < rightX - 2; x += 10) {
                clipped.fillRect(x, midY - 6 + ((x / 10) % 3) * 3, 5, 4);
            }
        } else {
            clipped.setColor(new Color(255, 255, 255, 26));
            for (int x = leftX + 3; x < rightX - 3; x += 8) {
                clipped.fillOval(x, midY - 6 + ((x / 8) % 2) * 4, 4, 4);
            }
        }

        clipped.dispose();

        if (terrainKey.contains("gold") || terrainKey.contains("silver") || terrainKey.contains("copper")
            || terrainKey.contains("iron") || terrainKey.contains("coal")) {
            final Color ore = oreColor(terrainKey);
            g.setColor(ore);
            g.fillOval(cx - 8, midY - 3, 8, 8);
            g.fillOval(cx + 4, midY - 1, 7, 7);
        }
    }

    private static void paintTerrainVariantMarker(Graphics2D g, String id, int px, int py, int w, int h, Polygon topFace) {
        final String suffix = variantSuffix(id);
        if (suffix.isEmpty()) {
            return;
        }

        Graphics2D overlay = (Graphics2D) g.create();
        overlay.setClip(topFace);
        overlay.setComposite(AlphaComposite.SrcOver.derive(0.23f));
        overlay.setColor(Color.WHITE);

        int left = px + 5;
        int right = px + w - 5;
        int top = py + 6;
        int bottom = py + Math.min(h - 8, top + 20);
        int cx = px + w / 2;
        int cy = py + Math.min(h / 2, 18);

        if (suffix.contains("N")) {
            overlay.fillPolygon(new int[] {cx, right - 10, left + 10}, new int[] {top, cy - 2, cy - 2}, 3);
        }
        if (suffix.contains("S")) {
            overlay.fillPolygon(new int[] {left + 10, right - 10, cx}, new int[] {cy + 2, cy + 2, bottom}, 3);
        }
        if (suffix.contains("W")) {
            overlay.fillPolygon(new int[] {left, cx - 3, cx - 3}, new int[] {cy, top + 5, bottom - 2}, 3);
        }
        if (suffix.contains("E")) {
            overlay.fillPolygon(new int[] {right, cx + 3, cx + 3}, new int[] {cy, top + 5, bottom - 2}, 3);
        }
        if (suffix.contains("BLOCK")) {
            overlay.fillRect(px + 10, py + h / 2, w - 20, Math.max(6, h / 4));
        }

        overlay.dispose();
    }

    private static void paintGridOverlay(Graphics2D g, TileSpec spec, int px, int py, int w, int h) {
        final boolean blocked = spec.id.toLowerCase(Locale.ROOT).contains("na");
        g.setComposite(AlphaComposite.SrcOver.derive(0.55f));
        g.setColor(blocked ? new Color(175, 50, 50) : new Color(240, 232, 185));
        for (int x = px + 4; x < px + w; x += 10) {
            g.drawLine(x, py + 3, x, py + h - 3);
        }
        for (int y = py + 3; y < py + h; y += 8) {
            g.drawLine(px + 3, y, px + w - 3, y);
        }
        if (blocked) {
            g.setStroke(new BasicStroke(3f));
            g.drawLine(px + 6, py + 6, px + w - 6, py + h - 6);
            g.drawLine(px + w - 6, py + 6, px + 6, py + h - 6);
        }
        g.setComposite(AlphaComposite.SrcOver);
    }

    private static void paintTerrainOverlayIcon(Graphics2D g, TileSpec spec, int px, int py, int w, int h) {
        final String lower = spec.id.toLowerCase(Locale.ROOT);
        final Color frame = lower.contains("bad") ? new Color(178, 60, 60) : new Color(94, 186, 205);
        final Color fill = withAlpha(frame, 64);
        g.setColor(fill);
        g.fillRoundRect(px + 6, py + 4, w - 12, h - 8, 12, 12);
        g.setColor(frame);
        g.setStroke(new BasicStroke(2f));
        g.drawRoundRect(px + 6, py + 4, w - 12, h - 8, 12, 12);

        if (lower.contains("mousearrow")) {
            drawArrow(g, px + w / 2, py + h / 2, lower.contains("west") ? "W" : lower.contains("east") ? "E"
                : lower.contains("south") ? "S" : "N", frame);
            return;
        }
        if (lower.contains("mousecursor")) {
            Polygon diamond = new Polygon(
                new int[] {px + w / 2, px + w - 10, px + w / 2, px + 10},
                new int[] {py + 6, py + h / 2, py + h - 6, py + h / 2},
                4
            );
            g.setColor(withAlpha(frame, 90));
            g.fillPolygon(diamond);
            g.setColor(frame);
            g.drawPolygon(diamond);
            return;
        }
        if (lower.contains("stockpile")) {
            g.setColor(new Color(156, 113, 62));
            g.fillRect(px + 16, py + h / 2 - 6, w - 32, 12);
            g.setColor(new Color(72, 45, 20));
            g.drawRect(px + 16, py + h / 2 - 6, w - 32, 12);
            g.drawLine(px + 24, py + h / 2 - 6, px + 24, py + h / 2 + 6);
            g.drawLine(px + w - 24, py + h / 2 - 6, px + w - 24, py + h / 2 + 6);
            return;
        }
        if (lower.contains("orders")) {
            g.setColor(new Color(234, 222, 185));
            g.fillRoundRect(px + 18, py + 8, w - 36, h - 16, 8, 8);
            g.setColor(new Color(106, 78, 45));
            g.drawRoundRect(px + 18, py + 8, w - 36, h - 16, 8, 8);
            g.drawLine(px + 23, py + 15, px + w - 22, py + 15);
            g.drawLine(px + 23, py + 21, px + w - 26, py + 21);
            return;
        }

        drawSimpleSymbol(g, px, py, w, h, lower.startsWith("z") ? lower.substring(1) : lower, frame);
    }

    private static void paintUiTile(Graphics2D g, TileSpec spec, int px, int py, int w, int h) {
        final String lower = spec.id.toLowerCase(Locale.ROOT);
        if (lower.contains("panel") || lower.contains("subpanel")) {
            paintPanelSlice(g, spec, px, py, w, h);
            return;
        }
        if (lower.contains("scr_left") || lower.contains("scr_right")) {
            paintButton(g, px, py, w, h, lower.endsWith("on"), lower.contains("left") ? "W" : "E");
            return;
        }

        paintButton(g, px, py, w, h, lower.endsWith("on"), null);
        if (lower.contains("cross")) {
            g.setColor(new Color(190, 51, 51));
            g.setStroke(new BasicStroke(3f));
            g.drawLine(px + 13, py + 10, px + w - 13, py + h - 10);
            g.drawLine(px + w - 13, py + 10, px + 13, py + h - 10);
            return;
        }
        if (lower.contains("enableall")) {
            g.setColor(new Color(98, 186, 94));
            g.setStroke(new BasicStroke(3f));
            g.drawLine(px + 14, py + h / 2, px + 24, py + h - 12);
            g.drawLine(px + 24, py + h - 12, px + w - 12, py + 10);
            return;
        }
        if (lower.contains("disableall")) {
            g.setColor(new Color(190, 90, 65));
            g.fillOval(px + 12, py + 8, w - 24, h - 16);
            g.setColor(Color.WHITE);
            g.fillRect(px + 17, py + h / 2 - 3, w - 34, 6);
            return;
        }
        if (lower.contains("messages")) {
            g.setColor(new Color(228, 220, 196));
            g.fillRoundRect(px + 12, py + 9, w - 24, h - 18, 10, 10);
            g.fillPolygon(new int[] {px + 20, px + 28, px + 26}, new int[] {py + h - 10, py + h - 10, py + h - 4}, 3);
            g.setColor(new Color(92, 71, 49));
            g.drawRoundRect(px + 12, py + 9, w - 24, h - 18, 10, 10);
            return;
        }
        if (lower.contains("trade")) {
            g.setColor(new Color(212, 183, 83));
            g.fillOval(px + 12, py + 10, 13, 13);
            g.fillOval(px + w - 25, py + h - 23, 13, 13);
            g.setColor(new Color(83, 63, 26));
            g.setStroke(new BasicStroke(2f));
            g.drawArc(px + 16, py + 10, w - 32, h - 20, 210, 120);
            g.drawArc(px + 16, py + 10, w - 32, h - 20, 30, 120);
            return;
        }

        drawSimpleSymbol(g, px, py, w, h, lower, new Color(241, 231, 204));
    }

    private static void paintPanelSlice(Graphics2D g, TileSpec spec, int px, int py, int w, int h) {
        final boolean highlighted = spec.id.toLowerCase(Locale.ROOT).endsWith("on");
        final Color bg = highlighted ? new Color(96, 80, 48) : new Color(66, 58, 45);
        final Color inner = highlighted ? new Color(171, 146, 89) : new Color(125, 104, 72);
        g.setColor(bg);
        g.fillRect(px, py, w, h);
        g.setColor(inner);
        g.fillRect(px + 3, py + 3, Math.max(1, w - 6), Math.max(1, h - 6));

        g.setColor(new Color(255, 235, 192, highlighted ? 140 : 70));
        if (hasPart(spec.id, "N")) {
            g.fillRect(px + 2, py + 2, w - 4, 4);
        }
        if (hasPart(spec.id, "S")) {
            g.fillRect(px + 2, py + h - 6, w - 4, 4);
        }
        if (hasPart(spec.id, "W")) {
            g.fillRect(px + 2, py + 2, 4, h - 4);
        }
        if (hasPart(spec.id, "E")) {
            g.fillRect(px + w - 6, py + 2, 4, h - 4);
        }
        if (hasPart(spec.id, "NE")) {
            g.fillOval(px + w - 10, py + 2, 8, 8);
        }
        if (hasPart(spec.id, "NW")) {
            g.fillOval(px + 2, py + 2, 8, 8);
        }
        if (hasPart(spec.id, "SE")) {
            g.fillOval(px + w - 10, py + h - 10, 8, 8);
        }
        if (hasPart(spec.id, "SW")) {
            g.fillOval(px + 2, py + h - 10, 8, 8);
        }

        g.setColor(new Color(42, 30, 18, 160));
        g.drawRect(px + 1, py + 1, w - 3, h - 3);
    }

    private static void paintButton(Graphics2D g, int px, int py, int w, int h, boolean on, String arrowDirection) {
        final Color base = on ? new Color(135, 108, 57) : new Color(84, 72, 54);
        final Color hi = on ? new Color(229, 205, 136) : new Color(194, 177, 135);
        final Color shadow = new Color(43, 31, 20);
        g.setPaint(new GradientPaint(px, py, hi, px, py + h, base));
        g.fillRoundRect(px + 4, py + 4, w - 8, h - 8, 10, 10);
        g.setColor(shadow);
        g.drawRoundRect(px + 4, py + 4, w - 8, h - 8, 10, 10);
        g.setColor(new Color(255, 255, 255, on ? 90 : 42));
        g.fillRoundRect(px + 7, py + 6, w - 14, Math.max(6, h / 3), 8, 8);
        if (arrowDirection != null) {
            drawArrow(g, px + w / 2, py + h / 2, arrowDirection, new Color(55, 42, 20));
        }
    }

    private static void paintItemTile(Graphics2D g, TileSpec spec, int px, int py, int w, int h) {
        final String lower = spec.id.toLowerCase(Locale.ROOT);
        paintItemFrame(g, px, py, w, h, materialColor(lower));

        if (lower.contains("seed")) {
            drawSeeds(g, px, py, w, h, materialColor(lower));
        } else if (lower.contains("tree") || lower.contains("bush") || lower.contains("flower")
            || lower.contains("plant") || lower.contains("garden")) {
            drawPlant(g, lower, px, py, w, h);
        } else if (lower.contains("egg")) {
            drawEgg(g, px, py, w, h, new Color(240, 232, 206));
        } else if (lower.contains("house") || lower.contains("den")) {
            drawHut(g, px, py, w, h, lower.contains("brownie") ? new Color(168, 96, 65) : new Color(128, 90, 53));
        } else if (lower.contains("trap")) {
            drawTrap(g, px, py, w, h);
        } else if (lower.contains("meat") || lower.contains("fish") || lower.contains("apple") || lower.contains("pear")
            || lower.contains("banana") || lower.contains("berry") || lower.contains("fruit")) {
            drawFood(g, lower, px, py, w, h);
        } else if (lower.contains("wood") || lower.contains("log") || lower.contains("tree_block")) {
            drawLog(g, px, py, w, h);
        } else if (lower.contains("ore") || lower.contains("stone") || lower.contains("clay")
            || lower.contains("sand") || lower.contains("coal") || lower.contains("iron")) {
            drawOrePile(g, px, py, w, h, materialColor(lower));
        } else {
            drawBundle(g, px, py, w, h, materialColor(lower));
        }

        if (lower.contains("planted")) {
            drawStageRibbon(g, px, py, w, h, new Color(88, 162, 92), "PL");
        } else if (lower.contains("harvesting")) {
            drawStageRibbon(g, px, py, w, h, new Color(209, 151, 54), "HV");
        } else if (lower.contains("harvested")) {
            drawStageRibbon(g, px, py, w, h, new Color(159, 86, 62), "HD");
        }
    }

    private static void paintLivingTile(Graphics2D g, TileSpec spec, int px, int py, int w, int h) {
        final String lower = spec.id.toLowerCase(Locale.ROOT);
        paintItemFrame(g, px, py, w, h, creatureColor(lower));

        if (lower.contains("egg")) {
            drawEgg(g, px, py, w, h, new Color(245, 238, 220));
        } else if (lower.contains("slime") || lower.contains("ghost")) {
            drawBlob(g, px, py, w, h, creatureColor(lower));
        } else if (lower.contains("spider") || lower.contains("crab")) {
            drawSpider(g, px, py, w, h, creatureColor(lower));
        } else if (lower.contains("boat") || lower.contains("caravan") || lower.contains("merchant")) {
            drawVehicle(g, px, py, w, h, creatureColor(lower));
        } else if (lower.contains("chicken") || lower.contains("rooster") || lower.contains("skooten")) {
            drawBird(g, px, py, w, h, creatureColor(lower));
        } else if (lower.contains("sheep") || lower.contains("cow") || lower.contains("bull")
            || lower.contains("pig") || lower.contains("boar") || lower.contains("camel")
            || lower.contains("doe") || lower.contains("reindeer") || lower.contains("wolf")
            || lower.contains("badger") || lower.contains("snoat") || lower.contains("fallow")) {
            drawAnimal(g, px, py, w, h, creatureColor(lower));
        } else {
            drawHumanoid(g, px, py, w, h, creatureColor(lower));
        }
    }

    private static void paintMilitaryTile(Graphics2D g, TileSpec spec, int px, int py, int w, int h) {
        final String lower = spec.id.toLowerCase(Locale.ROOT);
        final Color metal = materialColor(lower);
        paintItemFrame(g, px, py, w, h, metal);

        if (lower.contains("bow")) {
            drawBow(g, px, py, w, h, metal);
        } else if (lower.contains("wand")) {
            drawWand(g, px, py, w, h, metal);
        } else if (lower.contains("sword") || lower.contains("blade")) {
            drawSword(g, px, py, w, h, metal);
        } else if (lower.contains("axe")) {
            drawAxe(g, px, py, w, h, metal);
        } else if (lower.contains("spear")) {
            drawSpear(g, px, py, w, h, metal);
        } else if (lower.contains("mace") || lower.contains("club") || lower.contains("hammer")
            || lower.contains("crusher")) {
            drawHammer(g, px, py, w, h, metal);
        } else if (lower.contains("helmet") || lower.contains("hat") || lower.contains("mask")
            || lower.contains("headkerchief") || lower.endsWith("head")) {
            drawHelmet(g, px, py, w, h, metal);
        } else if (lower.contains("armor")) {
            drawArmor(g, px, py, w, h, metal);
        } else if (lower.contains("pants")) {
            drawPants(g, px, py, w, h, metal);
        } else if (lower.contains("boots")) {
            drawBoots(g, px, py, w, h, metal);
        } else {
            drawShield(g, px, py, w, h, metal);
        }
    }

    private static void paintWallTile(Graphics2D g, TileSpec spec, int px, int py, int w, int h) {
        final String lower = spec.id.toLowerCase(Locale.ROOT);
        if (lower.contains("roof")) {
            drawRoof(g, px, py, w, h, materialColor(lower));
            return;
        }
        if (lower.contains("fence") || lower.contains("spikes") || lower.contains("bars") || lower.contains("scaffold")) {
            drawFence(g, lower, px, py, w, h, materialColor(lower));
            return;
        }
        if (lower.contains("window")) {
            drawWindow(g, px, py, w, h, materialColor(lower));
            return;
        }
        if (lower.contains("door")) {
            drawDoor(g, px, py, w, h, materialColor(lower));
            return;
        }
        drawBlockWall(g, lower, px, py, w, h, materialColor(lower));
    }

    private static void paintSpecialTile(Graphics2D g, TileSpec spec, int px, int py, int w, int h) {
        final String lower = spec.id.toLowerCase(Locale.ROOT);
        if ("_air".equals(lower)) {
            g.setComposite(AlphaComposite.SrcOver.derive(0.15f));
            g.setColor(new Color(220, 230, 255));
            g.drawRoundRect(px + 6, py + 4, w - 12, h - 8, 10, 10);
            g.setComposite(AlphaComposite.SrcOver);
            return;
        }
        if (lower.contains("roof")) {
            drawRoof(g, px, py, w, h, materialColor(lower));
            return;
        }
        if (lower.startsWith("ef_")) {
            drawEffect(g, lower, px, py, w, h);
            return;
        }
        paintItemFrame(g, px, py, w, h, materialColor(lower));
        if (lower.contains("redcross")) {
            g.setColor(new Color(196, 63, 63));
            g.fillRect(px + w / 2 - 5, py + 10, 10, h - 20);
            g.fillRect(px + 12, py + h / 2 - 5, w - 24, 10);
        } else if (lower.contains("patrolmark")) {
            drawShield(g, px, py, w, h, new Color(96, 148, 213));
        } else if (lower.contains("stairup")) {
            drawArrow(g, px + w / 2, py + h / 2, "N", new Color(225, 224, 206));
        } else if (lower.contains("stairdown")) {
            drawArrow(g, px + w / 2, py + h / 2, "S", new Color(225, 224, 206));
        } else if (lower.contains("sleep")) {
            drawLetter(g, px, py, w, h, "Z", new Color(220, 230, 245));
        } else if (lower.contains("eating")) {
            drawLetter(g, px, py, w, h, "F", new Color(228, 196, 142));
        } else if (lower.contains("exclamation")) {
            drawLetter(g, px, py, w, h, "!", new Color(244, 204, 88));
        } else if (lower.contains("lockedconnector")) {
            drawLock(g, px, py, w, h, new Color(214, 174, 77));
        } else {
            drawSimpleSymbol(g, px, py, w, h, lower, new Color(233, 225, 196));
        }
    }

    private static void paintBuildingTile(Graphics2D g, TileSpec spec, int px, int py, int w, int h) {
        final String lower = spec.id.toLowerCase(Locale.ROOT);
        paintItemFrame(g, px, py, w, h, materialColor(lower));

        if (lower.contains("mine")) {
            g.setColor(new Color(97, 74, 52));
            Path2D path = new Path2D.Float();
            path.moveTo(px + 14, py + h - 8);
            path.lineTo(px + w / 2, py + 10);
            path.lineTo(px + w - 14, py + h - 8);
            path.closePath();
            g.fill(path);
            g.setColor(new Color(40, 28, 18));
            g.fillRoundRect(px + w / 2 - 11, py + h / 2, 22, h / 3, 10, 10);
        } else {
            drawHut(g, px, py, w, h, new Color(164, 111, 61));
            g.setColor(new Color(97, 176, 92));
            g.fillRect(px + 10, py + h - 10, w - 20, 4);
        }
    }

    private static void paintFallbackTile(Graphics2D g, TileSpec spec, int px, int py, int w, int h) {
        final Color fill = materialColor(spec.id.toLowerCase(Locale.ROOT));
        g.setColor(withAlpha(fill, 180));
        g.fill(new RoundRectangle2D.Float(px + 3, py + 3, w - 6, h - 6, 10, 10));
        g.setColor(darken(fill, 0.35f));
        g.draw(new RoundRectangle2D.Float(px + 3, py + 3, w - 6, h - 6, 10, 10));
    }

    private static void paintItemFrame(Graphics2D g, int px, int py, int w, int h, Color accent) {
        g.setColor(new Color(37, 31, 27, 125));
        g.fillRoundRect(px + 6, py + 5, w - 12, h - 10, 10, 10);
        g.setColor(withAlpha(lighten(accent, 0.18f), 88));
        g.fillRoundRect(px + 8, py + 7, w - 16, Math.max(6, h / 3), 9, 9);
        g.setColor(withAlpha(accent, 160));
        g.drawRoundRect(px + 6, py + 5, w - 12, h - 10, 10, 10);
    }

    private static void drawSeeds(Graphics2D g, int px, int py, int w, int h, Color seedColor) {
        g.setColor(lighten(seedColor, 0.15f));
        g.fillOval(px + 17, py + h / 2 - 2, 8, 12);
        g.fillOval(px + w / 2 - 4, py + h / 2 - 8, 8, 12);
        g.fillOval(px + w - 25, py + h / 2 - 1, 8, 12);
    }

    private static void drawPlant(Graphics2D g, String lower, int px, int py, int w, int h) {
        g.setColor(new Color(95, 74, 46));
        g.fillRoundRect(px + w / 2 - 4, py + h / 2, 8, h / 3, 5, 5);

        Color leaf = lower.contains("flower") ? new Color(88, 156, 78)
            : lower.contains("jungle") ? new Color(54, 126, 74)
            : new Color(98, 162, 91);
        g.setColor(leaf);
        if (lower.contains("tree")) {
            g.fillOval(px + 13, py + 10, w - 26, Math.max(16, h / 2));
            g.fillOval(px + 8, py + 17, w / 3, h / 3);
            g.fillOval(px + w - 28, py + 18, w / 3, h / 3);
        } else if (lower.contains("flower")) {
            g.fillOval(px + w / 2 - 12, py + 14, 10, 10);
            g.fillOval(px + w / 2 + 2, py + 14, 10, 10);
            g.fillOval(px + w / 2 - 5, py + 8, 10, 10);
            g.fillOval(px + w / 2 - 5, py + 20, 10, 10);
            g.setColor(lower.contains("blue") ? new Color(86, 150, 224) : new Color(218, 86, 86));
            g.fillOval(px + w / 2 - 5, py + 15, 10, 10);
        } else {
            g.fillOval(px + 12, py + 14, w - 24, h / 3);
            g.fillOval(px + 18, py + 10, w - 36, h / 3);
        }
    }

    private static void drawFood(Graphics2D g, String lower, int px, int py, int w, int h) {
        Color food = lower.contains("apple") ? new Color(209, 75, 68)
            : lower.contains("pear") ? new Color(186, 197, 86)
            : lower.contains("banana") ? new Color(229, 206, 95)
            : new Color(196, 118, 81);
        g.setColor(food);
        g.fillOval(px + 16, py + 12, 14, 14);
        g.fillOval(px + w / 2 - 7, py + 18, 14, 14);
        g.fillOval(px + w - 30, py + 12, 14, 14);
        g.setColor(new Color(86, 55, 27));
        g.drawLine(px + w / 2, py + 11, px + w / 2 + 3, py + 5);
    }

    private static void drawLog(Graphics2D g, int px, int py, int w, int h) {
        g.setColor(new Color(134, 88, 48));
        g.fillRoundRect(px + 12, py + h / 2 - 7, w - 24, 14, 12, 12);
        g.setColor(new Color(87, 57, 29));
        g.drawRoundRect(px + 12, py + h / 2 - 7, w - 24, 14, 12, 12);
        g.drawOval(px + 12, py + h / 2 - 7, 12, 14);
        g.drawOval(px + w - 24, py + h / 2 - 7, 12, 14);
    }

    private static void drawOrePile(Graphics2D g, int px, int py, int w, int h, Color color) {
        g.setColor(lighten(color, 0.08f));
        g.fillOval(px + 14, py + h / 2 - 6, 16, 14);
        g.fillOval(px + w / 2 - 8, py + h / 2 - 11, 16, 16);
        g.fillOval(px + w - 30, py + h / 2 - 5, 16, 13);
        g.setColor(darken(color, 0.35f));
        g.drawOval(px + 14, py + h / 2 - 6, 16, 14);
        g.drawOval(px + w / 2 - 8, py + h / 2 - 11, 16, 16);
        g.drawOval(px + w - 30, py + h / 2 - 5, 16, 13);
    }

    private static void drawBundle(Graphics2D g, int px, int py, int w, int h, Color color) {
        g.setColor(withAlpha(color, 210));
        g.fillRoundRect(px + 17, py + 11, w - 34, h - 22, 10, 10);
        g.setColor(new Color(82, 59, 33));
        g.drawRoundRect(px + 17, py + 11, w - 34, h - 22, 10, 10);
        g.drawLine(px + w / 2, py + 11, px + w / 2, py + h - 11);
    }

    private static void drawEgg(Graphics2D g, int px, int py, int w, int h, Color egg) {
        g.setColor(egg);
        g.fill(new Ellipse2D.Float(px + w / 2f - 8, py + h / 2f - 11, 16, 22));
        g.setColor(new Color(130, 119, 98));
        g.draw(new Ellipse2D.Float(px + w / 2f - 8, py + h / 2f - 11, 16, 22));
    }

    private static void drawTrap(Graphics2D g, int px, int py, int w, int h) {
        g.setColor(new Color(128, 92, 58));
        g.fillRect(px + 13, py + h - 14, w - 26, 6);
        g.setColor(new Color(215, 205, 181));
        for (int x = px + 16; x < px + w - 16; x += 8) {
            g.fillPolygon(new int[] {x, x + 3, x + 6}, new int[] {py + h - 14, py + h - 24, py + h - 14}, 3);
        }
    }

    private static void drawStageRibbon(Graphics2D g, int px, int py, int w, int h, Color color, String text) {
        g.setColor(color);
        g.fillRoundRect(px + 7, py + 6, 18, 10, 6, 6);
        g.setColor(Color.BLACK);
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 8));
        g.drawString(text, px + 10, py + 14);
    }

    private static void drawHumanoid(Graphics2D g, int px, int py, int w, int h, Color color) {
        g.setColor(lighten(color, 0.18f));
        g.fillOval(px + w / 2 - 8, py + 8, 16, 16);
        g.fillRoundRect(px + w / 2 - 10, py + 24, 20, 18, 10, 10);
        g.setColor(darken(color, 0.2f));
        g.fillRect(px + w / 2 - 9, py + h - 14, 6, 10);
        g.fillRect(px + w / 2 + 3, py + h - 14, 6, 10);
        g.drawLine(px + w / 2 - 12, py + 29, px + w / 2 - 18, py + 38);
        g.drawLine(px + w / 2 + 12, py + 29, px + w / 2 + 18, py + 38);
    }

    private static void drawAnimal(Graphics2D g, int px, int py, int w, int h, Color color) {
        g.setColor(lighten(color, 0.12f));
        g.fillRoundRect(px + 13, py + h / 2 - 6, w - 28, 16, 14, 14);
        g.fillOval(px + w - 24, py + h / 2 - 10, 14, 14);
        g.setColor(darken(color, 0.2f));
        g.fillRect(px + 19, py + h / 2 + 8, 4, 10);
        g.fillRect(px + 29, py + h / 2 + 8, 4, 10);
        g.fillRect(px + w - 28, py + h / 2 + 8, 4, 10);
        g.fillRect(px + w - 18, py + h / 2 + 8, 4, 10);
    }

    private static void drawBird(Graphics2D g, int px, int py, int w, int h, Color color) {
        g.setColor(lighten(color, 0.16f));
        g.fillOval(px + w / 2 - 10, py + h / 2 - 3, 20, 14);
        g.fillOval(px + w / 2 + 2, py + h / 2 - 11, 10, 10);
        g.setColor(new Color(229, 173, 65));
        g.fillPolygon(new int[] {px + w / 2 + 12, px + w / 2 + 20, px + w / 2 + 12},
            new int[] {py + h / 2 - 5, py + h / 2 - 1, py + h / 2 + 2}, 3);
        g.setColor(darken(color, 0.28f));
        g.drawLine(px + w / 2 - 2, py + h / 2 + 10, px + w / 2 - 4, py + h / 2 + 18);
        g.drawLine(px + w / 2 + 3, py + h / 2 + 10, px + w / 2 + 5, py + h / 2 + 18);
    }

    private static void drawSpider(Graphics2D g, int px, int py, int w, int h, Color color) {
        g.setColor(lighten(color, 0.12f));
        g.fillOval(px + w / 2 - 9, py + h / 2 - 7, 18, 14);
        g.fillOval(px + w / 2 - 5, py + h / 2 - 13, 10, 10);
        g.setColor(darken(color, 0.25f));
        for (int i = -1; i <= 1; i += 2) {
            g.drawLine(px + w / 2 + 4 * i, py + h / 2 - 2, px + w / 2 + 16 * i, py + h / 2 - 10);
            g.drawLine(px + w / 2 + 4 * i, py + h / 2 + 2, px + w / 2 + 18 * i, py + h / 2 + 2);
            g.drawLine(px + w / 2 + 4 * i, py + h / 2 + 6, px + w / 2 + 16 * i, py + h / 2 + 14);
        }
    }

    private static void drawBlob(Graphics2D g, int px, int py, int w, int h, Color color) {
        Path2D blob = new Path2D.Float();
        blob.moveTo(px + 14, py + h - 12);
        blob.curveTo(px + 10, py + h / 2, px + 22, py + 10, px + w / 2, py + 12);
        blob.curveTo(px + w - 20, py + 10, px + w - 10, py + h / 2, px + w - 14, py + h - 12);
        blob.closePath();
        g.setColor(withAlpha(lighten(color, 0.2f), 225));
        g.fill(blob);
        g.setColor(new Color(255, 255, 255, 170));
        g.fillOval(px + w / 2 - 10, py + 18, 6, 6);
        g.fillOval(px + w / 2 + 4, py + 18, 6, 6);
    }

    private static void drawVehicle(Graphics2D g, int px, int py, int w, int h, Color color) {
        g.setColor(new Color(145, 102, 55));
        g.fillRoundRect(px + 12, py + h / 2 - 5, w - 24, 14, 8, 8);
        g.setColor(color);
        g.fillRoundRect(px + 20, py + h / 2 - 14, w - 40, 10, 8, 8);
        g.setColor(new Color(49, 39, 30));
        g.fillOval(px + 15, py + h / 2 + 6, 10, 10);
        g.fillOval(px + w - 25, py + h / 2 + 6, 10, 10);
    }

    private static void drawSword(Graphics2D g, int px, int py, int w, int h, Color metal) {
        g.setColor(lighten(metal, 0.22f));
        g.fillRect(px + w / 2 - 2, py + 8, 4, h - 18);
        g.fillPolygon(new int[] {px + w / 2 - 6, px + w / 2, px + w / 2 + 6},
            new int[] {py + 12, py + 4, py + 12}, 3);
        g.setColor(new Color(110, 72, 36));
        g.fillRect(px + w / 2 - 10, py + h - 13, 20, 4);
        g.fillOval(px + w / 2 - 4, py + h - 9, 8, 8);
    }

    private static void drawAxe(Graphics2D g, int px, int py, int w, int h, Color metal) {
        g.setColor(new Color(123, 85, 44));
        g.fillRect(px + w / 2 - 2, py + 8, 4, h - 14);
        g.setColor(lighten(metal, 0.2f));
        g.fillArc(px + w / 2 - 12, py + 10, 24, 16, 60, 240);
    }

    private static void drawBow(Graphics2D g, int px, int py, int w, int h, Color metal) {
        g.setColor(new Color(132, 92, 49));
        g.setStroke(new BasicStroke(3f));
        g.drawArc(px + w / 2 - 12, py + 9, 24, h - 18, 80, 200);
        g.setColor(lighten(metal, 0.18f));
        g.setStroke(new BasicStroke(1.5f));
        g.drawLine(px + w / 2 - 10, py + 12, px + w / 2 + 10, py + h - 12);
    }

    private static void drawSpear(Graphics2D g, int px, int py, int w, int h, Color metal) {
        g.setColor(new Color(122, 84, 46));
        g.fillRect(px + w / 2 - 2, py + 10, 4, h - 15);
        g.setColor(lighten(metal, 0.18f));
        g.fillPolygon(new int[] {px + w / 2, px + w / 2 - 6, px + w / 2, px + w / 2 + 6},
            new int[] {py + 4, py + 14, py + 18, py + 14}, 4);
    }

    private static void drawWand(Graphics2D g, int px, int py, int w, int h, Color metal) {
        g.setColor(new Color(127, 91, 60));
        g.setStroke(new BasicStroke(3f));
        g.drawLine(px + 18, py + h - 12, px + w - 18, py + 12);
        g.setColor(lighten(metal, 0.22f));
        g.fillOval(px + w - 22, py + 8, 10, 10);
    }

    private static void drawHammer(Graphics2D g, int px, int py, int w, int h, Color metal) {
        g.setColor(new Color(127, 91, 47));
        g.fillRect(px + w / 2 - 2, py + 12, 4, h - 18);
        g.setColor(lighten(metal, 0.15f));
        g.fillRoundRect(px + w / 2 - 12, py + 10, 24, 10, 5, 5);
    }

    private static void drawHelmet(Graphics2D g, int px, int py, int w, int h, Color metal) {
        g.setColor(lighten(metal, 0.16f));
        g.fillArc(px + 14, py + 9, w - 28, h - 18, 0, 180);
        g.fillRect(px + 16, py + h / 2, w - 32, 8);
        g.setColor(darken(metal, 0.26f));
        g.drawArc(px + 14, py + 9, w - 28, h - 18, 0, 180);
        g.drawLine(px + 16, py + h / 2 + 8, px + w - 16, py + h / 2 + 8);
    }

    private static void drawArmor(Graphics2D g, int px, int py, int w, int h, Color metal) {
        Path2D armor = new Path2D.Float();
        armor.moveTo(px + w / 2 - 10, py + 10);
        armor.lineTo(px + w / 2 - 17, py + 17);
        armor.lineTo(px + w / 2 - 13, py + h - 10);
        armor.lineTo(px + w / 2 + 13, py + h - 10);
        armor.lineTo(px + w / 2 + 17, py + 17);
        armor.lineTo(px + w / 2 + 10, py + 10);
        armor.closePath();
        g.setColor(lighten(metal, 0.16f));
        g.fill(armor);
        g.setColor(darken(metal, 0.24f));
        g.draw(armor);
    }

    private static void drawPants(Graphics2D g, int px, int py, int w, int h, Color metal) {
        g.setColor(lighten(metal, 0.12f));
        Path2D pants = new Path2D.Float();
        pants.moveTo(px + w / 2 - 12, py + 10);
        pants.lineTo(px + w / 2 + 12, py + 10);
        pants.lineTo(px + w / 2 + 8, py + h - 10);
        pants.lineTo(px + w / 2 + 2, py + h - 10);
        pants.lineTo(px + w / 2, py + h / 2 + 4);
        pants.lineTo(px + w / 2 - 2, py + h - 10);
        pants.lineTo(px + w / 2 - 8, py + h - 10);
        pants.closePath();
        g.fill(pants);
    }

    private static void drawBoots(Graphics2D g, int px, int py, int w, int h, Color metal) {
        g.setColor(lighten(metal, 0.08f));
        g.fillRoundRect(px + 16, py + h / 2 - 3, 10, 18, 6, 6);
        g.fillRoundRect(px + w - 26, py + h / 2 - 3, 10, 18, 6, 6);
        g.fillRect(px + 14, py + h / 2 + 11, 15, 6);
        g.fillRect(px + w - 29, py + h / 2 + 11, 15, 6);
    }

    private static void drawShield(Graphics2D g, int px, int py, int w, int h, Color metal) {
        Path2D shield = new Path2D.Float();
        shield.moveTo(px + w / 2, py + 8);
        shield.lineTo(px + w - 18, py + 14);
        shield.lineTo(px + w - 20, py + h - 14);
        shield.lineTo(px + w / 2, py + h - 7);
        shield.lineTo(px + 20, py + h - 14);
        shield.lineTo(px + 18, py + 14);
        shield.closePath();
        g.setColor(lighten(metal, 0.12f));
        g.fill(shield);
        g.setColor(new Color(255, 255, 255, 70));
        g.drawLine(px + w / 2, py + 11, px + w / 2, py + h - 11);
        g.setColor(darken(metal, 0.3f));
        g.draw(shield);
    }

    private static void drawBlockWall(Graphics2D g, String lower, int px, int py, int w, int h, Color color) {
        Color face = lower.contains("wood") || lower.contains("log") ? new Color(130, 92, 57) : lighten(color, 0.05f);
        g.setColor(face);
        g.fillRoundRect(px + 6, py + 7, w - 12, h - 14, 8, 8);
        g.setColor(darken(face, 0.26f));
        g.drawRoundRect(px + 6, py + 7, w - 12, h - 14, 8, 8);

        g.setColor(withAlpha(darken(face, 0.2f), 180));
        if (lower.contains("wood") || lower.contains("log")) {
            for (int y = py + 11; y < py + h - 7; y += 6) {
                g.drawLine(px + 10, y, px + w - 10, y);
            }
        } else {
            for (int y = py + 12; y < py + h - 10; y += 8) {
                g.drawLine(px + 10, y, px + w - 10, y);
            }
            for (int x = px + 14; x < px + w - 10; x += 12) {
                g.drawLine(x, py + 10, x, py + h - 10);
            }
        }
    }

    private static void drawFence(Graphics2D g, String lower, int px, int py, int w, int h, Color color) {
        g.setColor(lower.contains("bars") ? new Color(180, 189, 204) : new Color(132, 95, 58));
        for (int x = px + 14; x < px + w - 10; x += 10) {
            g.fillRect(x, py + 8, 4, h - 16);
        }
        g.fillRect(px + 11, py + h / 2 - 7, w - 22, 4);
        g.fillRect(px + 11, py + h / 2 + 5, w - 22, 4);
        if (lower.contains("spikes")) {
            g.setColor(new Color(227, 216, 189));
            for (int x = px + 14; x < px + w - 10; x += 10) {
                g.fillPolygon(new int[] {x - 1, x + 2, x + 5}, new int[] {py + 12, py + 5, py + 12}, 3);
            }
        }
        if (lower.contains("scaffold")) {
            g.setColor(withAlpha(color, 175));
            g.drawLine(px + 14, py + h - 10, px + w - 14, py + 10);
            g.drawLine(px + w - 14, py + h - 10, px + 14, py + 10);
        }
    }

    private static void drawWindow(Graphics2D g, int px, int py, int w, int h, Color color) {
        drawBlockWall(g, "window", px, py, w, h, color);
        g.setColor(new Color(186, 214, 225));
        g.fillRect(px + 18, py + 14, w - 36, h - 28);
        g.setColor(new Color(90, 67, 41));
        g.drawRect(px + 18, py + 14, w - 36, h - 28);
        g.drawLine(px + w / 2, py + 14, px + w / 2, py + h - 14);
        g.drawLine(px + 18, py + h / 2, px + w - 18, py + h / 2);
    }

    private static void drawDoor(Graphics2D g, int px, int py, int w, int h, Color color) {
        drawBlockWall(g, "door", px, py, w, h, color);
        g.setColor(new Color(95, 65, 40));
        g.fillRoundRect(px + 20, py + 10, w - 40, h - 18, 10, 10);
        g.setColor(new Color(44, 30, 17));
        g.drawRoundRect(px + 20, py + 10, w - 40, h - 18, 10, 10);
        g.fillOval(px + w - 25, py + h / 2, 4, 4);
    }

    private static void drawRoof(Graphics2D g, int px, int py, int w, int h, Color color) {
        g.setColor(darken(color, 0.16f));
        g.fillPolygon(new int[] {px + 10, px + w / 2, px + w - 10, px + w - 18, px + 18},
            new int[] {py + h / 2, py + 8, py + h / 2, py + h - 9, py + h - 9}, 5);
        g.setColor(lighten(color, 0.14f));
        for (int y = py + h / 2; y < py + h - 8; y += 6) {
            g.drawLine(px + 16, y, px + w - 16, y);
        }
    }

    private static void drawEffect(Graphics2D g, String lower, int px, int py, int w, int h) {
        final Color glow;
        if (lower.contains("poison")) {
            glow = new Color(97, 201, 97);
        } else if (lower.contains("bleed")) {
            glow = new Color(197, 61, 61);
        } else if (lower.contains("freeze")) {
            glow = new Color(111, 192, 237);
        } else if (lower.contains("heal")) {
            glow = new Color(139, 223, 146);
        } else if (lower.contains("stun") || lower.contains("slow")) {
            glow = new Color(210, 184, 92);
        } else {
            glow = new Color(185, 114, 228);
        }

        g.setColor(withAlpha(glow, 60));
        g.fillOval(px + 8, py + 6, w - 16, h - 12);
        g.setColor(withAlpha(glow, 190));
        g.fillOval(px + 18, py + 14, w - 36, h - 28);
        g.setColor(Color.WHITE);
        g.drawOval(px + 18, py + 14, w - 36, h - 28);
    }

    private static void drawHut(Graphics2D g, int px, int py, int w, int h, Color wall) {
        g.setColor(new Color(102, 67, 38));
        g.fillRect(px + 17, py + h / 2 - 2, w - 34, h / 3);
        g.setColor(wall);
        g.fillPolygon(new int[] {px + 14, px + w / 2, px + w - 14},
            new int[] {py + h / 2 - 2, py + 10, py + h / 2 - 2}, 3);
        g.setColor(new Color(50, 30, 16));
        g.fillRect(px + w / 2 - 5, py + h / 2 + 8, 10, h / 4);
    }

    private static void drawArrow(Graphics2D g, int cx, int cy, String direction, Color color) {
        g.setColor(color);
        Polygon arrow;
        switch (direction) {
            case "W":
                arrow = new Polygon(new int[] {cx - 10, cx + 6, cx + 6}, new int[] {cy, cy - 8, cy + 8}, 3);
                break;
            case "E":
                arrow = new Polygon(new int[] {cx + 10, cx - 6, cx - 6}, new int[] {cy, cy - 8, cy + 8}, 3);
                break;
            case "S":
                arrow = new Polygon(new int[] {cx, cx - 8, cx + 8}, new int[] {cy + 10, cy - 6, cy - 6}, 3);
                break;
            default:
                arrow = new Polygon(new int[] {cx, cx - 8, cx + 8}, new int[] {cy - 10, cy + 6, cy + 6}, 3);
                break;
        }
        g.fillPolygon(arrow);
    }

    private static void drawSimpleSymbol(Graphics2D g, int px, int py, int w, int h, String lower, Color color) {
        final String text;
        if (lower.contains("mason")) {
            text = "M";
        } else if (lower.contains("carpent")) {
            text = "C";
        } else if (lower.contains("dining")) {
            text = "D";
        } else if (lower.contains("typing")) {
            text = "T";
        } else if (lower.contains("image")) {
            text = "I";
        } else if (lower.contains("production")) {
            text = "P";
        } else {
            text = abbreviate(lower);
        }
        drawLetter(g, px, py, w, h, text, color);
    }

    private static void drawLetter(Graphics2D g, int px, int py, int w, int h, String text, Color color) {
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, chooseFontSize(w, h) + 2));
        FontMetrics metrics = g.getFontMetrics();
        int tx = px + (w - metrics.stringWidth(text)) / 2;
        int ty = py + (h - metrics.getHeight()) / 2 + metrics.getAscent();
        g.setColor(new Color(0, 0, 0, 160));
        g.drawString(text, tx + 1, ty + 1);
        g.setColor(color);
        g.drawString(text, tx, ty);
    }

    private static void drawBadge(Graphics2D g, String id, int px, int py, int w, int h) {
        final String label = abbreviate(id);
        final int badgeW = Math.min(24, Math.max(14, label.length() * 6 + 6));
        final int badgeH = 10;
        final int bx = px + w - badgeW - 6;
        final int by = py + h - badgeH - 5;
        g.setColor(new Color(0, 0, 0, 145));
        g.fillRoundRect(bx, by, badgeW, badgeH, 6, 6);
        g.setColor(new Color(255, 245, 205));
        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 8));
        g.drawString(label, bx + 4, by + 8);
    }

    private static void drawLock(Graphics2D g, int px, int py, int w, int h, Color color) {
        g.setColor(color);
        g.fillRoundRect(px + 18, py + h / 2 - 2, w - 36, h / 3, 8, 8);
        g.drawArc(px + w / 2 - 10, py + 10, 20, 18, 0, 180);
    }

    private static boolean shouldDrawBadge(AtlasKind kind, TileSpec spec, int w, int h) {
        if (w < 24 || h < 20) {
            return false;
        }
        switch (kind) {
            case UI:
                return !spec.id.toLowerCase(Locale.ROOT).contains("panel");
            case TERRAIN:
                return false;
            default:
                return true;
        }
    }

    private static String variantSuffix(String id) {
        String upper = id.toUpperCase(Locale.ROOT);
        if (upper.endsWith("_BLOCK")) {
            return "BLOCK";
        }
        String[] parts = upper.split("_");
        if (parts.length < 2) {
            return "";
        }
        String last = parts[parts.length - 1];
        if (last.matches("[NSEW]+")) {
            return last;
        }
        return "";
    }

    private static String baseTerrainName(String id) {
        String lower = id.toLowerCase(Locale.ROOT);
        if (lower.endsWith("_block")) {
            lower = lower.substring(0, lower.length() - 6);
        }
        int idx = lower.lastIndexOf('_');
        if (idx > 0) {
            String suffix = lower.substring(idx + 1);
            if (suffix.matches("[nsew]+")) {
                return lower.substring(0, idx);
            }
        }
        return lower;
    }

    private static boolean hasPart(String id, String token) {
        return id.toUpperCase(Locale.ROOT).endsWith("_" + token) || id.toUpperCase(Locale.ROOT).contains("_" + token + "_");
    }

    private static int chooseFontSize(int width, int height) {
        if (height >= 96 || width >= 192) {
            return 20;
        }
        if (height >= 64 || width >= 96) {
            return 14;
        }
        return 10;
    }

    private static String abbreviate(String id) {
        final String cleaned = id.replace('_', ' ').replace('-', ' ').trim();
        if (cleaned.isEmpty()) {
            return "?";
        }
        if (cleaned.length() <= 3) {
            return cleaned.toUpperCase(Locale.ROOT);
        }

        final String[] parts = cleaned.split("\\s+");
        final StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (!part.isEmpty() && Character.isLetterOrDigit(part.charAt(0))) {
                sb.append(Character.toUpperCase(part.charAt(0)));
            }
            if (sb.length() == 3) {
                break;
            }
        }

        if (sb.length() >= 2) {
            return sb.toString();
        }
        return cleaned.substring(0, Math.min(3, cleaned.length())).toUpperCase(Locale.ROOT);
    }

    private static void generateStandaloneUi(Path graphicsDir) throws IOException {
        writeIcon(graphicsDir.resolve("icon.png"), 64, 64, "MT");
        writeCursor(graphicsDir.resolve("cursor.png"));
        writeBanner(graphicsDir.resolve("mainmenubg.png"), 1024, 1024, new Color(36, 60, 78), new Color(137, 98, 55),
            "MERCENARIES IN TOWN", "Placeholder art pack");
        writeBanner(graphicsDir.resolve("loading.png"), 640, 320, new Color(44, 50, 57), new Color(157, 112, 57),
            "LOADING", "Synthetic assets");
        writeBanner(graphicsDir.resolve("smplogo.png"), 512, 256, new Color(38, 78, 63), new Color(82, 154, 128),
            "SMP", "Sandbox");
        writeBanner(graphicsDir.resolve("townslogo.png"), 640, 256, new Color(62, 52, 31), new Color(193, 165, 91),
            "TOWNS", "Restoration build");
    }

    private static void writeIcon(Path path, int width, int height, String text) throws IOException {
        final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = image.createGraphics();
        configureQuality(g);
        g.setPaint(new GradientPaint(0, 0, new Color(38, 67, 103), width, height, new Color(173, 120, 57)));
        g.fillRoundRect(0, 0, width, height, 16, 16);
        g.setColor(new Color(255, 255, 255, 70));
        g.fillRoundRect(5, 5, width - 10, height / 2, 12, 12);
        g.setColor(new Color(84, 55, 25));
        g.fillPolygon(new int[] {10, width / 2, width - 10}, new int[] {width / 2 + 2, 8, width / 2 + 2}, 3);
        g.setColor(Color.WHITE);
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, width / 3));
        FontMetrics metrics = g.getFontMetrics();
        int tx = (width - metrics.stringWidth(text)) / 2;
        int ty = height - 12;
        g.drawString(text, tx, ty);
        g.dispose();
        ImageIO.write(image, "png", path.toFile());
    }

    private static void writeCursor(Path path) throws IOException {
        final int size = 32;
        final BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = image.createGraphics();
        configureQuality(g);
        g.setColor(new Color(250, 244, 220, 255));
        int[] xs = {3, 22, 14, 19, 12, 9};
        int[] ys = {3, 16, 17, 29, 21, 27};
        g.fillPolygon(xs, ys, xs.length);
        g.setColor(new Color(39, 30, 25, 255));
        g.setStroke(new BasicStroke(2f));
        g.drawPolygon(xs, ys, xs.length);
        g.dispose();
        ImageIO.write(image, "png", path.toFile());
    }

    private static void writeBanner(Path path, int width, int height, Color a, Color b, String text, String subtitle)
        throws IOException {
        final BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = image.createGraphics();
        configureQuality(g);
        g.setPaint(new GradientPaint(0, 0, a, width, height, b));
        g.fillRect(0, 0, width, height);

        g.setColor(new Color(0, 0, 0, 55));
        g.fillRect(0, height * 2 / 3, width, height / 3);
        g.setColor(new Color(61, 43, 25, 140));
        for (int x = 0; x < width; x += width / 8) {
            int houseW = Math.max(40, width / 16);
            int baseY = height * 2 / 3 + (x / Math.max(1, width / 8) % 2) * 10;
            g.fillRect(x + 8, baseY, houseW, height / 6);
            g.fillPolygon(new int[] {x + 4, x + 8 + houseW / 2, x + 12 + houseW},
                new int[] {baseY, baseY - houseW / 3, baseY}, 3);
        }

        g.setColor(new Color(255, 246, 214, 66));
        for (int i = -height; i < width; i += 88) {
            g.fillRect(i, 0, 20, height);
        }

        final int fontSize = Math.max(24, Math.min(width / 11, height / 4));
        g.setFont(new Font(Font.SERIF, Font.BOLD, fontSize));
        FontMetrics metrics = g.getFontMetrics();
        int tx = (width - metrics.stringWidth(text)) / 2;
        int ty = height / 2;
        g.setColor(new Color(0, 0, 0, 160));
        g.drawString(text, tx + 2, ty + 2);
        g.setColor(new Color(255, 244, 216));
        g.drawString(text, tx, ty);

        g.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(16, fontSize / 4)));
        metrics = g.getFontMetrics();
        tx = (width - metrics.stringWidth(subtitle)) / 2;
        g.setColor(new Color(255, 235, 195, 180));
        g.drawString(subtitle, tx, ty + metrics.getHeight() + 12);

        g.dispose();
        ImageIO.write(image, "png", path.toFile());
    }

    private static void generateBitmapFont(Path pngPath, Path fntPath) throws IOException {
        final int imageSize = 256;
        final int cellSize = 16;
        final BufferedImage image = new BufferedImage(imageSize, imageSize, BufferedImage.TYPE_INT_ARGB);
        final Graphics2D g = image.createGraphics();
        configureQuality(g);
        g.setColor(new Color(0, 0, 0, 0));
        g.fillRect(0, 0, imageSize, imageSize);

        g.setFont(new Font(Font.MONOSPACED, Font.BOLD, 14));
        final FontMetrics metrics = g.getFontMetrics();

        final StringBuilder fnt = new StringBuilder();
        fnt.append("info face=\"Placeholder Mono\" size=14 bold=1 italic=0 charset=\"\" unicode=0 stretchH=100 smooth=1 aa=1 padding=0,0,0,0 spacing=1,1\n");
        fnt.append("common lineHeight=16 base=13 scaleW=256 scaleH=256 pages=1 packed=0\n");
        fnt.append("page id=0 file=\"cantarell_17.png\"\n");
        fnt.append("chars count=95\n");

        for (int code = 32; code <= 126; code++) {
            final int index = code - 32;
            final int col = index % 16;
            final int row = index / 16;
            final int x = col * cellSize;
            final int y = row * cellSize;
            final String ch = Character.toString((char) code);

            int glyphWidth = Math.min(cellSize - 2, Math.max(4, metrics.charWidth((char) code)));
            int textX = x + Math.max(1, (cellSize - glyphWidth) / 2);
            int textY = y + 12;

            g.setColor(new Color(0, 0, 0, 140));
            g.drawString(ch, textX + 1, textY + 1);
            g.setColor(new Color(245, 245, 245, 255));
            g.drawString(ch, textX, textY);
            fnt.append(String.format(Locale.ROOT,
                "char id=%d x=%d y=%d width=%d height=%d xoffset=0 yoffset=0 xadvance=%d page=0 chnl=0%n",
                code, x, y, cellSize, cellSize, cellSize - 1));
        }

        g.dispose();
        ImageIO.write(image, "png", pngPath.toFile());
        Files.writeString(fntPath, fnt.toString(), StandardCharsets.UTF_8);
    }

    private static AtlasKind atlasKind(String textureName) {
        String lower = textureName.toLowerCase(Locale.ROOT);
        if (lower.startsWith("terrain")) {
            return AtlasKind.TERRAIN;
        }
        if (lower.startsWith("ui")) {
            return AtlasKind.UI;
        }
        if (lower.startsWith("item") || lower.startsWith("bury")) {
            return AtlasKind.ITEM;
        }
        if (lower.startsWith("living") || lower.startsWith("citizen") || lower.startsWith("heroes")) {
            return AtlasKind.LIVING;
        }
        if (lower.startsWith("military")) {
            return AtlasKind.MILITARY;
        }
        if (lower.startsWith("wall")) {
            return AtlasKind.WALL;
        }
        if (lower.startsWith("special")) {
            return AtlasKind.SPECIAL;
        }
        if (lower.startsWith("building")) {
            return AtlasKind.BUILDING;
        }
        return AtlasKind.UNKNOWN;
    }

    private static Color terrainColor(TileSpec spec, String lower) {
        if (spec.minimapColor != null) {
            return spec.minimapColor;
        }
        if (lower.contains("water")) {
            return new Color(67, 132, 196);
        }
        if (lower.contains("lava")) {
            return new Color(208, 88, 39);
        }
        if (lower.contains("snow")) {
            return new Color(224, 230, 237);
        }
        if (lower.contains("sand")) {
            return new Color(202, 176, 98);
        }
        if (lower.contains("jungle")) {
            return new Color(66, 128, 76);
        }
        if (lower.contains("grass")) {
            return new Color(109, 161, 79);
        }
        if (lower.contains("stone") || lower.contains("dungeon")) {
            return new Color(128, 132, 140);
        }
        if (lower.contains("dirt") || lower.contains("humus")) {
            return new Color(132, 96, 63);
        }
        if (lower.contains("gravel")) {
            return new Color(148, 144, 135);
        }
        if (lower.contains("gold")) {
            return new Color(210, 174, 71);
        }
        if (lower.contains("silver")) {
            return new Color(178, 187, 197);
        }
        if (lower.contains("copper")) {
            return new Color(178, 106, 62);
        }
        if (lower.contains("iron")) {
            return new Color(130, 140, 154);
        }
        if (lower.contains("coal")) {
            return new Color(74, 75, 84);
        }
        return new Color(136, 124, 98);
    }

    private static Color oreColor(String lower) {
        if (lower.contains("gold")) {
            return new Color(246, 218, 93);
        }
        if (lower.contains("silver")) {
            return new Color(214, 226, 232);
        }
        if (lower.contains("copper")) {
            return new Color(213, 132, 77);
        }
        if (lower.contains("iron")) {
            return new Color(162, 174, 192);
        }
        if (lower.contains("coal")) {
            return new Color(86, 94, 107);
        }
        return new Color(220, 220, 220);
    }

    private static Color materialColor(String lower) {
        if (lower.contains("gold")) {
            return new Color(213, 174, 72);
        }
        if (lower.contains("silver")) {
            return new Color(186, 194, 204);
        }
        if (lower.contains("copper")) {
            return new Color(179, 105, 62);
        }
        if (lower.contains("iron") || lower.contains("steel")) {
            return new Color(131, 145, 163);
        }
        if (lower.contains("bone")) {
            return new Color(221, 213, 188);
        }
        if (lower.contains("wood") || lower.contains("log")) {
            return new Color(140, 96, 55);
        }
        if (lower.contains("cloth") || lower.contains("kerchief")) {
            return new Color(169, 144, 116);
        }
        if (lower.contains("leather")) {
            return new Color(137, 95, 57);
        }
        if (lower.contains("fire")) {
            return new Color(206, 104, 54);
        }
        if (lower.contains("divine") || lower.contains("blessed")) {
            return new Color(214, 202, 158);
        }
        if (lower.contains("ghoulite")) {
            return new Color(120, 151, 122);
        }
        if (lower.contains("ogreite")) {
            return new Color(118, 143, 99);
        }
        if (lower.contains("snickerite") || lower.contains("goblinite")) {
            return new Color(106, 156, 88);
        }
        if (lower.contains("spiderite")) {
            return new Color(116, 94, 142);
        }
        if (lower.contains("zombite")) {
            return new Color(101, 123, 96);
        }
        if (lower.contains("blue")) {
            return new Color(86, 147, 215);
        }
        if (lower.contains("red")) {
            return new Color(205, 91, 80);
        }
        if (lower.contains("green")) {
            return new Color(99, 165, 96);
        }
        if (lower.contains("yellow")) {
            return new Color(214, 191, 83);
        }
        if (lower.contains("orange")) {
            return new Color(218, 139, 69);
        }
        return new Color(158, 131, 96);
    }

    private static Color creatureColor(String lower) {
        if (lower.contains("zombie") || lower.contains("ghoul")) {
            return new Color(116, 144, 100);
        }
        if (lower.contains("wolf") || lower.contains("badger")) {
            return new Color(129, 129, 136);
        }
        if (lower.contains("slime")) {
            return lower.contains("red") ? new Color(207, 94, 94)
                : lower.contains("blue") ? new Color(89, 149, 221)
                : new Color(104, 192, 110);
        }
        if (lower.contains("ghost")) {
            return new Color(191, 210, 232);
        }
        if (lower.contains("vampire")) {
            return new Color(159, 89, 110);
        }
        if (lower.contains("golem") || lower.contains("troll")) {
            return new Color(140, 138, 132);
        }
        if (lower.contains("brownie") || lower.contains("merchant") || lower.contains("hero")) {
            return new Color(168, 126, 92);
        }
        if (lower.contains("camel")) {
            return new Color(176, 144, 92);
        }
        if (lower.contains("cow") || lower.contains("bull")) {
            return new Color(186, 160, 132);
        }
        if (lower.contains("pig") || lower.contains("boar")) {
            return new Color(187, 130, 114);
        }
        if (lower.contains("chicken") || lower.contains("rooster")) {
            return new Color(228, 214, 162);
        }
        return new Color(148, 134, 122);
    }

    private static Color darken(Color color, float amount) {
        float factor = Math.max(0f, 1f - amount);
        return new Color(
            Math.max(0, Math.min(255, Math.round(color.getRed() * factor))),
            Math.max(0, Math.min(255, Math.round(color.getGreen() * factor))),
            Math.max(0, Math.min(255, Math.round(color.getBlue() * factor))),
            color.getAlpha()
        );
    }

    private static Color lighten(Color color, float amount) {
        return new Color(
            Math.min(255, Math.round(color.getRed() + (255 - color.getRed()) * amount)),
            Math.min(255, Math.round(color.getGreen() + (255 - color.getGreen()) * amount)),
            Math.min(255, Math.round(color.getBlue() + (255 - color.getBlue()) * amount)),
            color.getAlpha()
        );
    }

    private static Color withAlpha(Color color, int alpha) {
        return new Color(color.getRed(), color.getGreen(), color.getBlue(), Math.max(0, Math.min(255, alpha)));
    }

    private static Color parseColor(String value) {
        try {
            String[] parts = value.split(",");
            if (parts.length != 3) {
                return null;
            }
            return new Color(
                Integer.parseInt(parts[0].trim()),
                Integer.parseInt(parts[1].trim()),
                Integer.parseInt(parts[2].trim())
            );
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void configureQuality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION, RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    private static int parseInt(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (Exception ignored) {
            return fallback;
        }
    }
}
