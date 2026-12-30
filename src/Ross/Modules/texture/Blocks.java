package Ross.Modules.texture;

/**
 * Stone that has broken along its joints into whole blocks, each shifted a little against the next: large flat faces,
 * raised and tilted each its own way, a sharp lip where one stands over its neighbour, and along the foot of some lips
 * the rubble that has come away.
 */
public final class Blocks {

    private Blocks() { }

    /**
     * @param across blocks across the tile, and {@code up} up it
     * @param raise  how far blocks stand out from each other, metres
     * @param lean   height a block gains over its own width, metres
     * @param width  of the open joint, metres; 0 leaves the joints closed
     * @param rubble width of the widest drift of rubble, metres
     * @param stone  size of the pieces of rubble, metres
     */
    public static void shift(Canvas canvas, int across, int up, float raise, float lean, float width, float rubble,
            float stone) {
        float   block = canvas.metres / Math.max(across, up);
        Cells   cells = new Cells(across, up, canvas.next());
        Cells   pieces = new Cells(canvas.cells(Math.max(stone, .01f)), canvas.cells(Math.max(stone, .01f)),
                canvas.next());
        Fractal wx = canvas.fractal(block * .5f, .56), wy = canvas.fractal(block * .5f, .56);
        Fractal gaps = canvas.fractal(block, .55), drifts = canvas.fractal(block * .8f, .6);
        float   texel = canvas.metres / canvas.texels;
        float   edge = 2.6f * texel / block;
        float   stray = .09f * block / canvas.metres;
        for (int ty = 0, i = 0; ty < canvas.texels; ty++) {
            for (int tx = 0; tx < canvas.texels; tx++, i++) {
                float u = (tx + .5f) / canvas.texels, v = (ty + .5f) / canvas.texels;
                cells.at(u + stray * wx.fbm(u, v), v + stray * wy.fbm(u, v));
                float mine = face(cells.id, cells.fromX, cells.fromY, raise, lean);
                float other = face(cells.nextId, cells.nextX, cells.nextY, raise, lean);
                float away = cells.border * block;
                float z = (mine + other) / 2 + (mine - other) / 2 * Noise.smooth(0, edge, cells.border);

                float open = Noise.smooth(-.16f, .1f, gaps.fbm(u, v));
                float w = Math.max(width, 2 * texel) * (.6f + open);
                if (width > 0 && away < w && open > .35f) {
                    // never a shallow thread, which would break into dots
                    float deep = (.5f + .5f * open) * (1 - away / w);
                    z -= 1.8f * width * deep;
                    canvas.tone[i] -= .06f * deep;
                }
                float drift = rubble * Math.max(0, 3.5f * drifts.fbm(u, v));
                if (mine < other && away < drift) {
                    pieces.at(u, v);
                    if ((pieces.id & 7) < 5) {
                        float lie = ((pieces.id >>> 8 & 255) / 255f - .5f) * pieces.fromX
                                + ((pieces.id >>> 16 & 255) / 255f - .5f) * pieces.fromY;
                        float own = (pieces.id >>> 3 & 31) / 31f;
                        float size = stone * (.12f + .8f * own * own);
                        // apart from each other, each a lump of its own
                        z += size * Noise.smooth(.06f, .24f, pieces.border) * Math.max(0, 1.25f + 1.5f * lie - pieces.f1)
                                * (1 - .5f * away / drift);
                    }
                }
                canvas.height[i] += z;
            }
        }
    }

    private static float face(int id, float fromX, float fromY, float raise, float lean) {
        return raise * ((id & 255) / 255f - .5f)
                + lean * (((id >>> 8 & 255) / 255f - .5f) * 2 * fromX + ((id >>> 16 & 255) / 255f - .5f) * 2 * fromY);
    }
}
