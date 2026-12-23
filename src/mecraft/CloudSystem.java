package mecraft;

import java.io.IOException;
import javax.microedition.lcdui.Image;
import javax.microedition.m3g.Appearance;
import javax.microedition.m3g.CompositingMode;
import javax.microedition.m3g.Group;
import javax.microedition.m3g.Material;
import javax.microedition.m3g.Mesh;
import javax.microedition.m3g.PolygonMode;
import javax.microedition.m3g.TriangleStripArray;
import javax.microedition.m3g.VertexArray;
import javax.microedition.m3g.VertexBuffer;

/** World-anchored, low-poly cloud volume built once from the cloud mask. */
final class CloudSystem {
    private static final int SOURCE_GRID = 64;
    private static final int GRID = SOURCE_GRID * 2;
    private static final int QUADS_PER_MESH = 14000;
    private static final float POSITION_SCALE = 1.0f / 256.0f;
    // Kept below the sun's camera-space radius so cloud silhouettes can pass
    // in front of it while remaining above the normal terrain skyline.
    private static final float CLOUD_HEIGHT = VoxelWorld.HEIGHT - 8.0f;
    private static final int CLOUD_THICKNESS = 32; // 4 world blocks at scale 32

    final Group root = new Group();
    private Mesh[] meshes = new Mesh[4];
    private int meshCount;
    private boolean visibilityReady;
    private boolean lastVisible;

    CloudSystem() throws IOException {
        root.setScale(32.0f, 32.0f, 32.0f);
        root.setTranslation(0.0f, CLOUD_HEIGHT, 0.0f);
        buildMeshes();
        setCloudsEnabled(false);
    }

    void update(VoxelWorld world, float daylight) {
        boolean visible = !world.nether &&
                world.dimensionId != VoxelWorld.DIM_END && daylight > 0.15f;
        if (!visibilityReady || visible != lastVisible) {
            setCloudsEnabled(visible);
            lastVisible = visible;
            visibilityReady = true;
        }
    }

    private void setCloudsEnabled(boolean enabled) {
        for (int i = 0; i < meshCount; i++) meshes[i].setRenderingEnable(enabled);
    }

    private void buildMeshes() throws IOException {
        Image image = GameAssets.image("clouds.png");
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = new int[width * height];
        image.getRGB(pixels, 0, width, 0, 0, width, height);

        boolean hasTransparency = false;
        for (int i = 0; i < pixels.length; i++) {
            if ((pixels[i] >>> 24) < 250) {
                hasTransparency = true;
                break;
            }
        }

        boolean[] sourceMask = new boolean[SOURCE_GRID * SOURCE_GRID];
        for (int z = 0; z < SOURCE_GRID; z++) {
            int sy0 = z * height / SOURCE_GRID;
            int sy1 = (z + 1) * height / SOURCE_GRID;
            if (sy1 <= sy0) sy1 = sy0 + 1;
            for (int x = 0; x < SOURCE_GRID; x++) {
                int sx0 = x * width / SOURCE_GRID;
                int sx1 = (x + 1) * width / SOURCE_GRID;
                if (sx1 <= sx0) sx1 = sx0 + 1;
                int total = 0;
                int samples = 0;
                for (int sy = sy0; sy < sy1 && sy < height; sy++) {
                    int row = sy * width;
                    for (int sx = sx0; sx < sx1 && sx < width; sx++) {
                        int pixel = pixels[row + sx];
                        if (hasTransparency) {
                            total += pixel >>> 24;
                        } else {
                            int red = pixel >> 16 & 255;
                            int green = pixel >> 8 & 255;
                            int blue = pixel & 255;
                            total += (red + green + blue) / 3;
                        }
                        samples++;
                    }
                }
                sourceMask[z * SOURCE_GRID + x] = samples > 0 &&
                        total >= samples * (hasTransparency ? 72 : 176);
            }
        }

        // Repeat the source mask in a 2x2 world tile. Cloud silhouettes now
        // continue through the visible area instead of ending at the source
        // image's four borders.
        boolean[] mask = new boolean[GRID * GRID];
        for (int z = 0; z < GRID; z++) {
            int sourceRow = (z % SOURCE_GRID) * SOURCE_GRID;
            int row = z * GRID;
            for (int x = 0; x < GRID; x++)
                mask[row + x] = sourceMask[sourceRow + x % SOURCE_GRID];
        }

        Appearance appearance = makeAppearance();
        QuadBuilder builder = new QuadBuilder(appearance);
        addHorizontalSurfaces(mask, builder);
        addBoundarySides(mask, builder);
        builder.finish();
        if (meshCount == 0)
            throw new IOException("La textura clouds.png no contiene una máscara de nubes");
    }

    private Appearance makeAppearance() {
        Appearance appearance = new Appearance();
        Material material = new Material();
        material.setColor(Material.AMBIENT, 0xFFFFFFFF);
        material.setColor(Material.DIFFUSE, 0xFFFFFFFF);
        material.setColor(Material.EMISSIVE, 0xFFFFFFFF);
        appearance.setMaterial(material);
        PolygonMode polygon = new PolygonMode();
        polygon.setCulling(PolygonMode.CULL_NONE);
        appearance.setPolygonMode(polygon);
        CompositingMode compositing = new CompositingMode();
        compositing.setBlending(CompositingMode.ALPHA);
        compositing.setAlphaThreshold(0.05f);
        compositing.setDepthTestEnable(true);
        compositing.setDepthWriteEnable(false);
        appearance.setCompositingMode(compositing);
        return appearance;
    }

    /** Greedy rectangles keep top and underside geometry small. */
    private void addHorizontalSurfaces(boolean[] mask, QuadBuilder builder) {
        boolean[] used = new boolean[GRID * GRID];
        for (int z = 0; z < GRID; z++) {
            for (int x = 0; x < GRID; x++) {
                int index = z * GRID + x;
                if (!mask[index] || used[index]) continue;
                int runWidth = 1;
                while (x + runWidth < GRID &&
                        mask[index + runWidth] && !used[index + runWidth]) runWidth++;
                int runHeight = 1;
                boolean canGrow = true;
                while (z + runHeight < GRID && canGrow) {
                    int row = (z + runHeight) * GRID + x;
                    for (int dx = 0; dx < runWidth; dx++) {
                        if (!mask[row + dx] || used[row + dx]) {
                            canGrow = false;
                            break;
                        }
                    }
                    if (canGrow) runHeight++;
                }
                for (int dz = 0; dz < runHeight; dz++) {
                    int row = (z + dz) * GRID + x;
                    for (int dx = 0; dx < runWidth; dx++) used[row + dx] = true;
                }
                int x0 = x - GRID / 2;
                int z0 = z - GRID / 2;
                builder.horizontal(x0, z0, x0 + runWidth, z0 + runHeight, true);
                builder.horizontal(x0, z0, x0 + runWidth, z0 + runHeight, false);
            }
        }
    }

    /** Only exposed edges get side faces; neighboring cloud cells hide interiors. */
    private void addBoundarySides(boolean[] mask, QuadBuilder builder) {
        for (int z = 0; z < GRID; z++) {
            for (int x = 0; x < GRID; x++) {
                int index = z * GRID + x;
                if (!mask[index]) continue;
                int x0 = x - GRID / 2;
                int x1 = x0 + 1;
                int z0 = z - GRID / 2;
                int z1 = z0 + 1;
                if (x == 0 || !mask[index - 1]) builder.sideX(x0, z0, z1, 148);
                if (x == GRID - 1 || !mask[index + 1]) builder.sideX(x1, z0, z1, 148);
                if (z == 0 || !mask[index - GRID]) builder.sideZ(z0, x0, x1, 148);
                if (z == GRID - 1 || !mask[index + GRID]) builder.sideZ(z1, x0, x1, 148);
            }
        }
    }

    private void addMesh(Mesh mesh) {
        if (meshCount >= meshes.length) {
            Mesh[] expanded = new Mesh[meshes.length * 2];
            System.arraycopy(meshes, 0, expanded, 0, meshes.length);
            meshes = expanded;
        }
        meshes[meshCount++] = mesh;
        root.addChild(mesh);
    }

    private final class QuadBuilder {
        private final Appearance appearance;
        private short[] positions = new short[1024 * 12];
        private byte[] colors = new byte[1024 * 16];
        private int quadCount;
        private int vertexCount;

        QuadBuilder(Appearance appearance) {
            this.appearance = appearance;
        }

        void horizontal(int x0, int z0, int x1, int z1, boolean top) {
            int y = top ? CLOUD_THICKNESS : 0;
            int shade = top ? 255 : 176;
            quad(x0,y,z0, x1,y,z0, x0,y,z1, x1,y,z1,
                    shade, top ? 148 : 124);
        }

        void sideX(int x, int z0, int z1, int shade) {
            quad(x,0,z0, x,CLOUD_THICKNESS,z0,
                    x,0,z1, x,CLOUD_THICKNESS,z1, shade, 132);
        }

        void sideZ(int z, int x0, int x1, int shade) {
            quad(x0,0,z, x0,CLOUD_THICKNESS,z,
                    x1,0,z, x1,CLOUD_THICKNESS,z, shade, 132);
        }

        private void quad(int x0,int y0,int z0, int x1,int y1,int z1,
                int x2,int y2,int z2, int x3,int y3,int z3, int shade,int alpha) {
            if (quadCount >= QUADS_PER_MESH) finishBatch();
            ensure(vertexCount + 4);
            vertex(x0,y0,z0,shade,alpha);
            vertex(x1,y1,z1,shade,alpha);
            vertex(x2,y2,z2,shade,alpha);
            vertex(x3,y3,z3,shade,alpha);
            quadCount++;
        }

        private void vertex(int x, int y, int z, int shade, int alpha) {
            int p = vertexCount * 3;
            positions[p] = (short)(x * 256);
            positions[p + 1] = (short)y;
            positions[p + 2] = (short)(z * 256);
            int c = vertexCount * 4;
            colors[c] = (byte)shade;
            colors[c + 1] = (byte)shade;
            colors[c + 2] = (byte)shade;
            colors[c + 3] = (byte)alpha;
            vertexCount++;
        }

        private void ensure(int needed) {
            if (needed <= positions.length / 3) return;
            int size = positions.length / 3;
            while (size < needed) size <<= 1;
            if (size > QUADS_PER_MESH * 4) size = QUADS_PER_MESH * 4;
            short[] nextPositions = new short[size * 3];
            byte[] nextColors = new byte[size * 4];
            System.arraycopy(positions, 0, nextPositions, 0, vertexCount * 3);
            System.arraycopy(colors, 0, nextColors, 0, vertexCount * 4);
            positions = nextPositions;
            colors = nextColors;
        }

        private void finishBatch() {
            if (quadCount == 0) return;
            short[] positionData = new short[vertexCount * 3];
            byte[] colorData = new byte[vertexCount * 4];
            System.arraycopy(positions, 0, positionData, 0, positionData.length);
            System.arraycopy(colors, 0, colorData, 0, colorData.length);
            int[] stripLengths = new int[quadCount];
            for (int i = 0; i < stripLengths.length; i++) stripLengths[i] = 4;

            VertexArray positionArray = new VertexArray(vertexCount, 3, 2);
            positionArray.set(0, vertexCount, positionData);
            VertexArray colorArray = new VertexArray(vertexCount, 4, 1);
            colorArray.set(0, vertexCount, colorData);
            VertexBuffer vertices = new VertexBuffer();
            vertices.setPositions(positionArray, POSITION_SCALE, null);
            vertices.setColors(colorArray);
            addMesh(new Mesh(vertices,
                    new TriangleStripArray(0, stripLengths), appearance));

            positions = new short[1024 * 12];
            colors = new byte[1024 * 16];
            quadCount = 0;
            vertexCount = 0;
        }

        void finish() {
            finishBatch();
        }
    }
}
