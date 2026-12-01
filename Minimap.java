package com.fracker.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The minimap. Sharper than before (up to 88x88 cells), with slope shading and water depth.
 *
 * Speed notes: world sampling is cell-budgeted per tick into a back buffer, stationary maps
 * refresh slowly, and drawing groups horizontal runs of equal color to reduce draw calls.
 */
final class Minimap {
    private static final int[] SIZES = {44, 66, 88};
    private static final int MAX = 88;
    private static final int VIEW = 88; // on-screen size in GUI units

    // finished map (what gets drawn)
    private static int[] colors = new int[MAX * MAX];
    private static int n = 66, drawCx, drawCz, drawBpc = 2;
    private static boolean ready;

    // map being built
    private static int[] backColors = new int[MAX * MAX];
    private static short[] backH = new short[MAX * MAX];
    private static int bn = 66, bCx, bCz, bBpc = 2, row = -1, col, ticksSince;
    private static String bDim = "";
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();

    private Minimap() {}

    static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            ready = false;
            row = -1;
            return;
        }
        ticksSince++;
        int detail = Math.max(1, Math.min(3, Settings.d.minimapDetail));
        String dim = Waypoints.dimKey(mc);
        boolean nether = dim.contains("nether");
        int want = nether ? Math.min(44, SIZES[detail - 1]) : SIZES[detail - 1];
        int bpc = Math.max(1, Settings.d.minimapBpc);

        if (row < 0) {
            // start a new refresh only when it is worth it
            int px = (int) Math.floor(mc.player.getX());
            int pz = (int) Math.floor(mc.player.getZ());
            boolean moved = Math.abs(px - drawCx) >= 2 * bpc || Math.abs(pz - drawCz) >= 2 * bpc;
            boolean changed = !ready || want != n || bpc != drawBpc || !dim.equals(bDim);
            // A stationary map does not need to be rebuilt every two seconds. A slower
            // refresh still picks up nearby terrain changes without keeping the client
            // thread busy while the player is standing still.
            if (!(changed || moved || ticksSince >= 200)) return;
            bn = want;
            bBpc = bpc;
            bCx = px;
            bCz = pz;
            bDim = dim;
            row = 0;
            col = 0;
            ticksSince = 0;
        }

        // Bound client-thread work by cells rather than rows. Nether cells are much
        // more expensive because they search vertically for the floor.
        int budget = nether ? 128 : 512;
        while (budget-- > 0 && row < bn) {
            sampleCell(mc, row, col, nether);
            if (++col >= bn) {
                col = 0;
                row++;
            }
        }
        if (row >= bn) {
            int[] t = colors;
            colors = backColors;
            backColors = t;
            n = bn;
            drawCx = bCx;
            drawCz = bCz;
            drawBpc = bBpc;
            ready = true;
            row = -1;
        }
    }

    private static void sampleCell(Minecraft mc, int j, int i, boolean nether) {
        int py = (int) Math.floor(mc.player.getY());
        boolean shade = Settings.d.minimapShading;
        int x = bCx + (i - bn / 2) * bBpc;
        int z = bCz + (j - bn / 2) * bBpc;
        int idx = j * bn + i;
        int color = 0;
        int h = 0;
        try {
            if (mc.level.hasChunk(x >> 4, z >> 4)) {
                int y = nether ? netherFloor(mc, x, z, py)
                        : mc.level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                POS.set(x, y, z);
                BlockState st = mc.level.getBlockState(POS);
                int rgb = st.getMapColor(mc.level, POS).col;
                if (rgb == 0) rgb = 0x101010;
                h = y;
                if (shade) {
                    if (st.is(Blocks.WATER)) {
                        int floor = mc.level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                        int depth = Math.max(1, y + 1 - floor);
                        int level = Math.min(3, (depth - 1) / 3);
                        rgb = Ui.lerp(rgb, 0x081A44, 0.18f + level * 0.2f);
                    } else if (i > 0 && j > 0) {
                        int nb = backH[(j - 1) * bn + (i - 1)];
                        int d = h - nb;
                        if (d > 0) rgb = brighten(rgb, 1.10f);
                        else if (d < 0) rgb = brighten(rgb, 0.82f);
                    }
                }
                color = 0xFF000000 | rgb;
            }
        } catch (RuntimeException e) {
            color = 0;
        }
        backColors[idx] = color;
        backH[idx] = (short) h;
    }

    private static int netherFloor(Minecraft mc, int x, int z, int py) {
        int top = Math.min(120, py + 6);
        int bottom = Math.max(1, py - 24);
        for (int y = top; y >= bottom; y--) {
            POS.set(x, y, z);
            if (!mc.level.getBlockState(POS).isAir()) {
                POS.set(x, y + 1, z);
                if (mc.level.getBlockState(POS).isAir()) return y;
            }
        }
        return bottom;
    }

    private static int brighten(int rgb, float f) {
        int r = Math.min(255, (int) (((rgb >> 16) & 255) * f));
        int g = Math.min(255, (int) (((rgb >> 8) & 255) * f));
        int b = Math.min(255, (int) ((rgb & 255) * f));
        return (r << 16) | (g << 8) | b;
    }

    /** Draws the minimap at (0,0) in the current pose. Returns {width, height} in GUI units. */
    static int[] draw(GuiGraphicsExtractor g, Minecraft mc, Font font, Hud.El el, boolean live) {
        boolean showCoords = Settings.d.minimapCoords;
        int pad = 2;
        int total = VIEW + pad * 2;
        int height = total + (showCoords ? 12 : 0);
        Ui.panel(g, 0, 0, total, height, 6, Ui.argb(0x15161B, el.opacity * 0.78f), Ui.argb(0xFFFFFF, el.opacity * 0.10f), 0.5f);

        int ox = pad, oy = pad;
        float alpha = Math.max(0.45f, el.opacity);
        if (live && ready) {
            float k = Ui.pixelScale(g);
            float cell = VIEW * k / n;
            // map frame in screen pixels: everything is clamped to it (no scissor needed)
            int minX = Math.round(ox * k), maxX = Math.round((ox + VIEW) * k);
            int minY = Math.round(oy * k), maxY = Math.round((oy + VIEW) * k);
            // terrain shifts smoothly as you walk between refreshes
            double px = mc.player.getX(), pz = mc.player.getZ();
            float shiftX = (float) ((drawCx - px) / drawBpc * cell);
            float shiftZ = (float) ((drawCz - pz) / drawBpc * cell);
            int baseX = Math.round(ox * k + shiftX);
            int baseY = Math.round(oy * k + shiftZ);
            Ui.beginPixels(g, k);
            for (int j = 0; j < n; j++) {
                int y0 = Math.max(minY, baseY + Math.round(j * cell));
                int y1 = Math.min(maxY, baseY + Math.round((j + 1) * cell));
                if (y1 <= y0) continue;
                int i = 0;
                while (i < n) {
                    int c = colors[j * n + i];
                    int i2 = i + 1;
                    while (i2 < n && colors[j * n + i2] == c) i2++;
                    if (c != 0) {
                        int x0 = Math.max(minX, baseX + Math.round(i * cell));
                        int x1 = Math.min(maxX, baseX + Math.round(i2 * cell));
                        if (x1 > x0) g.fill(x0, y0, x1, y1, Ui.argb(c, alpha));
                    }
                    i = i2;
                }
            }
            Ui.endPixels(g);
        }

        if (live) {
            double px = mc.player.getX(), pz = mc.player.getZ();
            float cellGui = (float) VIEW / n;
            float half = VIEW / 2f;
            String dim = Waypoints.dimKey(mc);
            for (Waypoints.WP w : Waypoints.list) {
                if (!w.enabled || !dim.equals(w.dim)) continue;
                double rx = (w.x - px) / drawBpc * cellGui;
                double rz = (w.z - pz) / drawBpc * cellGui;
                double len = Math.sqrt(rx * rx + rz * rz);
                double lim = half - 4;
                if (len > lim && len > 0) {
                    rx = rx / len * lim;
                    rz = rz / len * lim;
                }
                Ui.circle(g, (float) (ox + half + rx), (float) (oy + half + rz), 2.8f, Ui.argb(0x000000, 0.55f));
                Ui.circle(g, (float) (ox + half + rx), (float) (oy + half + rz), 2.2f, Ui.argb(w.color, 1f));
            }
            // you: white dot with a purple facing marker
            float cx = ox + half, cy = oy + half;
            double yaw = Math.toRadians(mc.player.getYRot());
            float fx = cx + (float) (-Math.sin(yaw) * 6.5);
            float fz = cy + (float) (Math.cos(yaw) * 6.5);
            Ui.line(g, cx, cy, fx, fz, 1.1f, Ui.argb(Ui.PURPLE, 0.9f));
            Ui.circle(g, fx, fz, 1.7f, Ui.argb(Ui.PURPLE, 1f));
            Ui.circle(g, cx, cy, 2.9f, Ui.argb(0x000000, 0.6f));
            Ui.circle(g, cx, cy, 2.3f, Ui.argb(0xFFFFFF, 1f));
        }
        // compass letters on the frame
        int tc = Ui.argb(0xFFFFFF, 0.55f * el.opacity);
        g.text(font, "N", ox + VIEW / 2 - 2, oy + 1, tc, false);
        g.text(font, "S", ox + VIEW / 2 - 2, oy + VIEW - 9, tc, false);
        g.text(font, "W", ox + 2, oy + VIEW / 2 - 4, tc, false);
        g.text(font, "E", ox + VIEW - 7, oy + VIEW / 2 - 4, tc, false);

        if (showCoords) {
            String coords = "-";
            if (live) {
                coords = (int) Math.floor(mc.player.getX()) + " " + (int) Math.floor(mc.player.getY()) + " "
                        + (int) Math.floor(mc.player.getZ());
            }
            g.text(font, coords, 3, total + 2, Ui.argb(el.color, Math.max(0.3f, el.opacity)), false);
        }
        return new int[]{total, height};
    }
}
