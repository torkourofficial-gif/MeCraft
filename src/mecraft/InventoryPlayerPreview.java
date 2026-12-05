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
    private final int[] armorIds = new int[] { -1, -1, -1, -1 };

    InventoryPlayerPreview(Image skin, int width, int height) {
        player = new PlayerModel(skin);
        player.root.setTranslation(0.0f, -1.0f, 0.0f);
        world.addChild(player.root);
        camera.setPerspective(42.0f, (float)width / (float)height, 0.1f, 16.0f);
        camera.setTranslation(0.0f, 0.0f, 4.2f);
        world.addChild(camera);
        world.setActiveCamera(camera);
        Background background = new Background();
        background.setColor(0xFF000000);
        background.setDepthClearEnable(true);
        world.setBackground(background);
        Light light = new Light();
        light.setMode(Light.AMBIENT);
        light.setIntensity(1.0f);
        world.addChild(light);
        player.update(0.0f, -1.0f, 0.0f, -22.0f, 0.0f, 0.0f,
                0.0f, 1.0f, false, false, true);
    }

    void setArmor(int[] equipped) {
        if (equipped == null) return;
        boolean changed = false;
        for (int slot = 0; slot < 4; slot++) {
            int itemId = slot < equipped.length ? equipped[slot] : 0;
            if (armorIds[slot] != itemId) changed = true;
            armorIds[slot] = itemId;
        }
        if (changed) player.setArmorItems(equipped);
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
