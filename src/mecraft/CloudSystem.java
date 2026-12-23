package mecraft;

import java.io.IOException;
import javax.microedition.lcdui.Image;
import javax.microedition.m3g.Appearance;
import javax.microedition.m3g.CompositingMode;
import javax.microedition.m3g.Group;
import javax.microedition.m3g.Image2D;
import javax.microedition.m3g.Material;
import javax.microedition.m3g.Mesh;
import javax.microedition.m3g.PolygonMode;
import javax.microedition.m3g.Texture2D;
import javax.microedition.m3g.TriangleStripArray;
import javax.microedition.m3g.VertexArray;
import javax.microedition.m3g.VertexBuffer;

/** World-anchored cloud layer. The camera moves through it, so it has parallax. */
final class CloudSystem {
    private static final float POSITION_SCALE = 1.0f / 256.0f;
    private static final float UV_SCALE = 1.0f / 256.0f;
    private static final float CLOUD_HEIGHT = VoxelWorld.HEIGHT + 8.0f;

    final Group root = new Group();
    private final Mesh mesh;
    private boolean visibilityReady;
    private boolean lastVisible;
    private int lastDriftStep = -1;
    private float drift;

    CloudSystem() throws IOException {
        mesh = makeMesh();
        mesh.setRenderingEnable(false);
        root.addChild(mesh);
        // 112 local blocks become a 4,480-block sheet. The texture maps at
        // 1/2,048 world units per repeat, as in classic Minecraft.
        root.setScale(40.0f, 1.0f, 40.0f);
        root.setTranslation(0.0f, CLOUD_HEIGHT, 0.0f);
    }

    void update(VoxelWorld world, float daylight) {
        boolean visible = !world.nether &&
                world.dimensionId != VoxelWorld.DIM_END && daylight > 0.15f;
        if (!visibilityReady || visible != lastVisible) {
            mesh.setRenderingEnable(visible);
            lastVisible = visible;
            visibilityReady = true;
        }
        int driftStep = (int)((world.dayTime % 24000L) / 40L);
        if (lastDriftStep < 0) {
            lastDriftStep = driftStep;
        } else if (driftStep != lastDriftStep) {
            int elapsedSteps = driftStep - lastDriftStep;
            if (elapsedSteps < 0) elapsedSteps += 600;
            drift += elapsedSteps * (14.0f / 600.0f);
            if (drift >= 2048.0f) drift -= 2048.0f;
            root.setTranslation(drift, CLOUD_HEIGHT, 0.0f);
            lastDriftStep = driftStep;
        }
    }

    private Mesh makeMesh() throws IOException {
        Image image = GameAssets.image("clouds.png");
        Texture2D texture = new Texture2D(new Image2D(Image2D.RGBA, image));
        texture.setFiltering(Texture2D.FILTER_NEAREST, Texture2D.FILTER_NEAREST);
        texture.setWrapping(Texture2D.WRAP_REPEAT, Texture2D.WRAP_REPEAT);

        Appearance appearance = new Appearance();
        appearance.setTexture(0, texture);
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

        int extent = 56 * 256;
        short[] positionsData = new short[] {
            (short)-extent, 0, (short)-extent,
            (short)extent, 0, (short)-extent,
            (short)extent, 0, (short)extent,
            (short)-extent, 0, (short)-extent,
            (short)extent, 0, (short)extent,
            (short)-extent, 0, (short)extent
        };
        short[] uvData = new short[] {
            -280,-280, 280,-280, 280,280,
            -280,-280, 280,280, -280,280
        };
        VertexArray positions = new VertexArray(6, 3, 2);
        positions.set(0, 6, positionsData);
        VertexArray texCoords = new VertexArray(6, 2, 2);
        texCoords.set(0, 6, uvData);
        VertexBuffer vertices = new VertexBuffer();
        vertices.setPositions(positions, POSITION_SCALE, null);
        vertices.setTexCoords(0, texCoords, UV_SCALE, null);
        return new Mesh(vertices, new TriangleStripArray(0, new int[] { 3, 3 }), appearance);
    }
}
