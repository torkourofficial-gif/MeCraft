package mecraft;

import javax.microedition.lcdui.Image;
import javax.microedition.m3g.Background;
import javax.microedition.m3g.Camera;
import javax.microedition.m3g.Graphics3D;
import javax.microedition.m3g.Light;
import javax.microedition.m3g.World;

/** Small M3G player preview rendered into the black portrait area of inventory.png. */
final class InventoryPlayerPreview {
    private final World world = new World();
    private final Camera camera = new Camera();
    private final PlayerModel player;

    InventoryPlayerPreview(Image skin, int width, int height) {
        this(skin, width, height, false, -22.0f);
    }

    /** Menu preview variant: transparent background and a straight-on view. */
    InventoryPlayerPreview(Image skin, int width, int height,
            boolean transparentBackground, float yaw) {
        player = new PlayerModel(skin);
        player.root.setTranslation(0.0f, -1.0f, 0.0f);
        world.addChild(player.root);
        camera.setPerspective(transparentBackground ? 34.0f : 42.0f,
                (float)width / (float)height, 0.1f, 16.0f);
        camera.setTranslation(0.0f, 0.0f, transparentBackground ? 3.2f : 4.2f);
        world.addChild(camera);
        world.setActiveCamera(camera);
        Background background = new Background();
        background.setColor(transparentBackground ? 0x00000000 : 0xFF000000);
        background.setColorClearEnable(!transparentBackground);
        background.setDepthClearEnable(true);
        world.setBackground(background);
        Light light = new Light();
        light.setMode(Light.AMBIENT);
        light.setIntensity(1.0f);
        world.addChild(light);
        player.update(0.0f, -1.0f, 0.0f, yaw, 0.0f, 0.0f,
                0.0f, 1.0f, false, false, true);
    }

    void setArmor(int[] equipped) {
        // Inventory equipment can be loaded/reconciled while this preview stays
        // alive. Re-apply the four authoritative slots every inventory frame so
        // the rendered model can never keep an outdated armor combination.
        player.setArmorItems(equipped);
    }

    /** Debug pose preview: 0 idle, 1 walk, 2 airborne, 3 action swing. */
    void setDebugPose(int pose, int tick) {
        boolean moving = pose == 1 || pose == 2;
        boolean airborne = pose == 3;
        int repeats = pose == 2 ? 3 : 1;
        for (int i = 0; i < repeats; i++) {
            player.update(0.0f, -1.0f, 0.0f, -22.0f, 0.0f,
                    moving ? 1.0f : 0.0f, 0.0f, 1.0f, moving, airborne, true);
        }
        if (pose == 4) {
            player.swingAction();
            for (int i = 0; i < tick % 9; i++) player.tickActionAnimation();
        }
    }

    void resize(int width, int height) {
        if (width > 0 && height > 0)
            camera.setPerspective(42.0f, (float)width / (float)height, 0.1f, 16.0f);
    }

    void lookAt(float yaw, float pitch) {
        player.update(0.0f, -1.0f, 0.0f, yaw, 0.0f, 0.0f,
                pitch, 1.0f, false, false, true);
    }

    void render(Graphics3D graphics) {
        graphics.render(world);
    }
}
