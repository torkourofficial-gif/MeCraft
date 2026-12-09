package mecraft;

import java.io.IOException;
import javax.microedition.lcdui.Image;
import javax.microedition.m3g.Appearance;
import javax.microedition.m3g.CompositingMode;
import javax.microedition.m3g.Group;
import javax.microedition.m3g.Material;
import javax.microedition.m3g.Mesh;
import javax.microedition.m3g.PolygonMode;
import javax.microedition.m3g.Texture2D;
import javax.microedition.m3g.TriangleStripArray;
import javax.microedition.m3g.VertexArray;
import javax.microedition.m3g.VertexBuffer;

/**
 * Animated in-game player using the exact ModelBiped box dimensions and UV
 * mapping from SkinGallery, so gameplay and the skin preview share one layout.
 */
final class PlayerModel {
    // A bounded shared texture cache: one M3G texture per decoded player skin.
    // The five numbered skins plus char.png are the only supported entries.
    private static final Image[] sharedSkinImages = new Image[6];
    private static final Texture2D[] sharedSkinTextures = new Texture2D[6];
    private static int sharedSkinCount;

    static synchronized Texture2D sharedSkinTexture(Image skin) {
        for (int i = 0; i < sharedSkinCount; i++)
            if (sharedSkinImages[i] == skin) return sharedSkinTextures[i];
        Texture2D texture = new Texture2D(new javax.microedition.m3g.Image2D(
                javax.microedition.m3g.Image2D.RGBA, skin));
        texture.setFiltering(Texture2D.FILTER_NEAREST, Texture2D.FILTER_NEAREST);
        texture.setWrapping(Texture2D.WRAP_CLAMP, Texture2D.WRAP_CLAMP);
        if (sharedSkinCount < sharedSkinImages.length) {
            sharedSkinImages[sharedSkinCount] = skin;
            sharedSkinTextures[sharedSkinCount] = texture;
            sharedSkinCount++;
        }
        return texture;
    }
    final Group root = new Group();
    private final Group leftArm = new Group();
    private final Group rightArm = new Group();
    private final Group leftLeg = new Group();
    private final Group rightLeg = new Group();
    private final Appearance[] armorAppearances = new Appearance[4];
    private final Appearance[] armorTrimAppearances = new Appearance[4];
    private final Group[][] armorGroups = new Group[4][3];
    private final int[] armorGroupCounts = new int[4];
    private final Group headYawPivot = new Group();
    private final Group headPitchPivot = new Group();
    private float bodyYaw;
    private boolean bodyYawInitialized;
    private float headYawCurrent;
    private float headPitchCurrent;
    private boolean headRotationInitialized;
    private float walkPhase;
    private int actionSwingTicks = 8;
    private boolean actionLooping;

    PlayerModel(Image skin) {
        int textureWidth = skin.getWidth();
        int textureHeight = skin.getHeight();
        Texture2D texture = sharedSkinTexture(skin);
        Appearance appearance = makeAppearance(texture);

        // Head is mounted on its own yaw/pitch pivots, like a normal biped rig.
        headYawPivot.setTranslation(0.0f, 28.0f / 16.0f, 0.0f);
        headPitchPivot.setTranslation(0.0f, 0.0f, 0.0f);
        addBox(headPitchPivot, appearance, -4, -4, -4, 8, 8, 8, 0, 0, false,
                textureWidth, textureHeight);
        headYawPivot.addChild(headPitchPivot);
        root.addChild(headYawPivot);

        // Torso and limbs retain the shared SkinGallery dimensions and UVs.
        addBox(root, appearance, -4, 12, -2, 8, 12, 4, 16, 16, false,
                textureWidth, textureHeight);

        // Pivot the limbs at their shoulders/hips; box geometry is local to each pivot.
        addLimb(leftArm, -6, 24, 0, -2, -12, -2, 4, 12, 4,
                40, 16, false, appearance, textureWidth, textureHeight);
        addLimb(rightArm, 6, 24, 0, -2, -12, -2, 4, 12, 4,
                40, 16, true, appearance, textureWidth, textureHeight);
        addLimb(leftLeg, -2, 12, 0, -2, -12, -2, 4, 12, 4,
                0, 16, false, appearance, textureWidth, textureHeight);
        addLimb(rightLeg, 2, 12, 0, -2, -12, -2, 4, 12, 4,
                0, 16, true, appearance, textureWidth, textureHeight);

        root.addChild(leftArm);
        root.addChild(rightArm);
        root.addChild(leftLeg);
        root.addChild(rightLeg);

        // Procedural armor shells share the player's pivots and dimensions.
        for (int slot = 0; slot < armorAppearances.length; slot++) {
            armorAppearances[slot] = makeArmorAppearance(0, false);
            armorTrimAppearances[slot] = makeArmorAppearance(0, true);
        }
        // Helmet covers only the upper half of the head; the face stays exposed.
        addArmorBox(0, headPitchPivot, -4, -4, -4, 8, 4, 8, textureWidth, textureHeight);

        // Chestplate covers the torso and only the upper part of each arm.
        addArmorBox(1, root, -4, 12, -2, 8, 12, 4, textureWidth, textureHeight);
        addArmorBox(1, leftArm, -2, -5, -2, 4, 5, 4, textureWidth, textureHeight);
        addArmorBox(1, rightArm, -2, -5, -2, 4, 5, 4, textureWidth, textureHeight);

        // Leggings cover the upper half; boots cover the lower half of each leg.
        addArmorBox(2, leftLeg, -2, -6, -2, 4, 6, 4, textureWidth, textureHeight);
        addArmorBox(2, rightLeg, -2, -6, -2, 4, 6, 4, textureWidth, textureHeight);
        addArmorBox(3, leftLeg, -2, -12, -2, 4, 6, 4, textureWidth, textureHeight);
        addArmorBox(3, rightLeg, -2, -12, -2, 4, 6, 4, textureWidth, textureHeight);
        for (int slot = 0; slot < armorGroupCounts.length; slot++)
            setArmorVisible(slot, false);
    }

    /**
     * Builds an outer copy of one player body part. Geometry is centered on
     * that part's pivot, while addBox receives the same integer dimensions
     * and UV origin used by the actual player skin.
     */
    private void addArmorBox(int slot, Group parent, int x, int y, int z,
            int width, int height, int depth, int textureWidth, int textureHeight) {
        Group part = new Group();
        armorGroups[slot][armorGroupCounts[slot]++] = part;
        part.setTranslation((x + width / 2.0f) / 16.0f,
                (y + height / 2.0f) / 16.0f,
                (z + depth / 2.0f) / 16.0f);
        float shellScale = slot == 3 ? 1.075f : 1.055f;
        part.setScale(shellScale, shellScale, shellScale);
        parent.addChild(part);
        addBox(part, armorAppearances[slot], -width / 2, -height / 2, -depth / 2,
                width, height, depth, 0, 0, false, 64, 32);

        // Raised front plates, generated as additional low-poly boxes.
        if (slot == 0) {
            addBox(part, armorTrimAppearances[slot], -3, -2, depth / 2, 6, 1, 1, 0, 0, false, 64, 32);
            addBox(part, armorTrimAppearances[slot], -3, -4, depth / 2, 1, 2, 1, 0, 0, false, 64, 32);
            addBox(part, armorTrimAppearances[slot], 2, -4, depth / 2, 1, 2, 1, 0, 0, false, 64, 32);
        } else if (slot == 1 && width > 4) {
            addBox(part, armorTrimAppearances[slot], -2, -2, depth / 2, 4, 6, 1, 0, 0, false, 64, 32);
            addBox(part, armorTrimAppearances[slot], -4, -5, depth / 2, 8, 1, 1, 0, 0, false, 64, 32);
        } else if (slot == 2) {
            addBox(part, armorTrimAppearances[slot], -1, -1, depth / 2, 2, 2, 1, 0, 0, false, 64, 32);
        } else {
            addBox(part, armorTrimAppearances[slot], -2, -height / 2 + 1, depth / 2, 4, 2, 1, 0, 0, false, 64, 32);
        }
    }

    private Appearance makeArmorAppearance(int material, boolean trim) {
        Appearance appearance = new Appearance();
        Material surface = new Material();
        int color = armorColor(material, trim);
        surface.setColor(Material.AMBIENT, shadeColor(color, 0.78f));
        surface.setColor(Material.DIFFUSE, color);
        surface.setColor(Material.SPECULAR, material == 0 ? 0x403020 : 0xD0D0D0);
        surface.setShininess(trim ? 36.0f : (material == 0 ? 12.0f : 28.0f));
        appearance.setMaterial(surface);
        PolygonMode polygon = new PolygonMode();
        polygon.setCulling(PolygonMode.CULL_NONE);
        polygon.setShading(PolygonMode.SHADE_FLAT);
        appearance.setPolygonMode(polygon);
        CompositingMode compositing = new CompositingMode();
        compositing.setDepthTestEnable(true);
        compositing.setDepthWriteEnable(true);
        appearance.setCompositingMode(compositing);
        return appearance;
    }

    private int armorColor(int material, boolean trim) {
        int base;
        int accent;
        switch (material) {
            case 0: base = 0xFF8B542F; accent = 0xFFC58A52; break;
            case 1: base = 0xFF929292; accent = 0xFFD5D5D5; break;
            case 2: base = 0xFFB8C2C8; accent = 0xFFEAF0F2; break;
            case 3: base = 0xFF35C9C5; accent = 0xFFB2FFFF; break;
            default: base = 0xFFFFD34E; accent = 0xFFFFF0A0; break;
        }
        return trim ? accent : base;
    }

    private int shadeColor(int color, float amount) {
        int a = color & 0xFF000000;
        int r = (int)(((color >> 16) & 255) * amount);
        int g = (int)(((color >> 8) & 255) * amount);
        int b = (int)((color & 255) * amount);
        return a | (r << 16) | (g << 8) | b;
    }

    private void setArmorVisible(int slot, boolean visible) {
        if (slot < 0 || slot >= armorAppearances.length) return;
        for (int i = 0; i < armorGroupCounts[slot]; i++)
            armorGroups[slot][i].setRenderingEnable(visible);
    }

    private void setArmorMaterial(int slot, int material) {
        if (slot < 0 || slot >= armorAppearances.length) return;
        if (material < 0) {
            setArmorVisible(slot, false);
            return;
        }
        setArmorColors(armorAppearances[slot], material, false);
        setArmorColors(armorTrimAppearances[slot], material, true);
        setArmorVisible(slot, true);
    }

    private void setArmorColors(Appearance appearance, int material, boolean trim) {
        Material surface = appearance.getMaterial();
        if (surface == null) return;
        int color = armorColor(material, trim);
        surface.setColor(Material.AMBIENT, shadeColor(color, 0.78f));
        surface.setColor(Material.DIFFUSE, color);
        surface.setColor(Material.SPECULAR, material == 0 ? 0x403020 : 0xD0D0D0);
        surface.setShininess(trim ? 36.0f : (material == 0 ? 12.0f : 28.0f));
    }

    void setArmorItems(int[] equipped) {
        for (int slot = 0; slot < 4; slot++) {
            int itemId = equipped != null && slot < equipped.length ? equipped[slot] : 0;
            int material = -1;
            if (itemId >= ItemCatalog.LEATHER_HELMET && itemId <= ItemCatalog.LEATHER_BOOTS) material = 0;
            else if (itemId >= ItemCatalog.CHAIN_HELMET && itemId <= ItemCatalog.CHAIN_BOOTS) material = 1;
            else if (itemId >= ItemCatalog.IRON_HELMET && itemId <= ItemCatalog.IRON_BOOTS) material = 2;
            else if (itemId >= ItemCatalog.DIAMOND_HELMET && itemId <= ItemCatalog.DIAMOND_BOOTS) material = 3;
            else if (itemId >= ItemCatalog.GOLD_HELMET && itemId <= ItemCatalog.GOLD_BOOTS) material = 4;
            setArmorMaterial(slot, material);
        }
    }

    void attachCamera(Group camera) {
        headPitchPivot.addChild(camera);
    }

    void detachCamera(Group camera) {
        headPitchPivot.removeChild(camera);
    }

    void update(float x, float y, float z, float yaw, float moveX, float moveZ,
            float pitch, float turnSpeed, boolean moving, boolean airborne,
            boolean independentHead) {
        root.setTranslation(x, y, z);
        if (!bodyYawInitialized) {
            bodyYaw = yaw;
            bodyYawInitialized = true;
        }
        // While walking, face the actual direction of travel rather than the
        // camera. When stationary, keep the last body direction and let the
        // head follow the view within its natural 90-degree limit.
        if (moving && moveX * moveX + moveZ * moveZ > 0.000001f) {
            bodyYaw = directionYaw(moveX, moveZ);
        }
        float headYaw = wrapAngle(yaw - bodyYaw);
        // External views keep the head facing the camera's world direction.
        // First person retains the original local head-follow behavior.
        if (independentHead) {
            if (headYaw > 90.0f) {
                bodyYaw = yaw - 90.0f;
                headYaw = 90.0f;
            } else if (headYaw < -90.0f) {
                bodyYaw = yaw + 90.0f;
                headYaw = -90.0f;
            }
        }
        if (!headRotationInitialized) {
            headYawCurrent = independentHead ? yaw : headYaw;
            headPitchCurrent = pitch;
            headRotationInitialized = true;
        }
        float follow = 0.16f * turnSpeed;
        if (follow > 0.45f) follow = 0.45f;
        if (independentHead) {
            headYawCurrent += wrapAngle(yaw - headYawCurrent) * follow;
        } else {
            headYawCurrent += wrapAngle(headYaw - headYawCurrent) * follow;
        }
        headPitchCurrent += (pitch - headPitchCurrent) * follow;
        root.setOrientation(bodyYaw, 0.0f, 1.0f, 0.0f);
        float appliedHeadYaw = independentHead
                ? wrapAngle(headYawCurrent - bodyYaw) : headYawCurrent;
        headYawPivot.setOrientation(appliedHeadYaw, 0.0f, 1.0f, 0.0f);
        headPitchPivot.setOrientation(headPitchCurrent, 1.0f, 0.0f, 0.0f);
        if (moving) walkPhase += 0.42f;
        float swing = moving ? (float)Math.sin(walkPhase) * 38.0f : 0.0f;
        if (airborne) swing = -28.0f;
        leftLeg.setOrientation(swing, 1.0f, 0.0f, 0.0f);
        rightLeg.setOrientation(-swing, 1.0f, 0.0f, 0.0f);
        float actionSwing = 0.0f;
        if (actionSwingTicks < 8) {
            float progress = actionSwingTicks / 8.0f;
            actionSwing = (float)Math.sin(progress * Math.PI) * 82.0f;
        }
        leftArm.setOrientation(-swing * 0.72f + actionSwing * 0.18f,
                1.0f, 0.0f, 0.0f);
        rightArm.setOrientation(swing * 0.72f - actionSwing,
                1.0f, 0.0f, 0.0f);
    }

    // atan2(dx, dz), expressed without Math.atan/atan2 (not present on all CLDC VMs).
    private float directionYaw(float dx, float dz) {
        float ax = dx < 0.0f ? -dx : dx;
        float az = dz < 0.0f ? -dz : dz;
        float angle;
        if (az >= ax) {
            float r = ax / (az + 0.000001f);
            angle = r * (60.0f - 15.0f * r);
        } else {
            float r = az / (ax + 0.000001f);
            angle = 90.0f - r * (60.0f - 15.0f * r);
        }
        if (dz < 0.0f) angle = 180.0f - angle;
        if (dx < 0.0f) angle = -angle;
        return wrapAngle(angle);
    }

    private float wrapAngle(float angle) {
        while (angle > 180.0f) angle -= 360.0f;
        while (angle < -180.0f) angle += 360.0f;
        return angle;
    }

    void swingAction() {
        actionSwingTicks = 0;
    }

    void setActionLooping(boolean looping) {
        actionLooping = looping;
        if (looping && actionSwingTicks >= 8) actionSwingTicks = 0;
    }

    void tickActionAnimation() {
        if (actionSwingTicks < 8) {
            actionSwingTicks++;
            if (actionSwingTicks >= 8 && actionLooping) actionSwingTicks = 0;
        }
    }

    private void addLimb(Group limb, int pivotX, int pivotY, int pivotZ,
            int x, int y, int z, int width, int height, int depth,
            int texU, int texV, boolean mirror, Appearance appearance,
            int textureWidth, int textureHeight) {
        limb.setTranslation(pivotX / 16.0f, pivotY / 16.0f, pivotZ / 16.0f);
        addBox(limb, appearance, x, y, z, width, height, depth,
                texU, texV, mirror, textureWidth, textureHeight);
    }

    private Appearance makeAppearance(Texture2D texture) {
        Appearance appearance = new Appearance();
        appearance.setTexture(0, texture);
        Material material = new Material();
        material.setColor(Material.AMBIENT, 0xFFFFFFFF);
        material.setColor(Material.DIFFUSE, 0xFFFFFFFF);
        appearance.setMaterial(material);
        PolygonMode polygon = new PolygonMode();
        polygon.setCulling(PolygonMode.CULL_NONE);
        polygon.setShading(PolygonMode.SHADE_FLAT);
        appearance.setPolygonMode(polygon);
        CompositingMode compositing = new CompositingMode();
        compositing.setDepthTestEnable(true);
        compositing.setDepthWriteEnable(true);
        compositing.setAlphaThreshold(0.5f);
        compositing.setBlending(CompositingMode.ALPHA);
        appearance.setCompositingMode(compositing);
        return appearance;
    }

    /** Same six-face ModelBox mesh and mirrored UV handling as SkinGallery. */
    private void addBox(Group parent, Appearance appearance,
            int x, int y, int z, int width, int height, int depth,
            int texU, int texV, boolean mirror, int textureWidth, int textureHeight) {
        addBox(parent, appearance, x, y, z, width, height, depth,
                texU, texV, mirror, textureWidth, textureHeight, width, height, depth);
    }

    /** Armor geometry uses fractional model coordinates scaled by 100, but its
     * UV rectangles must stay in the original ModelBiped pixel dimensions. */
    private void addBox(Group parent, Appearance appearance,
            int x, int y, int z, int width, int height, int depth,
            int texU, int texV, boolean mirror, int textureWidth, int textureHeight,
            int uvWidth, int uvHeight, int uvDepth) {
        short[] positions = new short[72];
        short[] uv = new short[48];
        int[][] vertices = new int[][] {
            {x,y,z+depth, x,y+height,z+depth, x+width,y,z+depth, x+width,y+height,z+depth},
            {x+width,y,z, x+width,y+height,z, x,y,z, x,y+height,z},
            {x,y,z, x,y+height,z, x,y,z+depth, x,y+height,z+depth},
            {x+width,y,z+depth, x+width,y+height,z+depth, x+width,y,z, x+width,y+height,z},
            {x,y+height,z+depth, x,y+height,z, x+width,y+height,z+depth, x+width,y+height,z},
            {x,y,z, x,y,z+depth, x+width,y,z, x+width,y,z+depth}
        };
        int[][] rects = new int[][] {
            {texU + uvDepth, texV + uvDepth, uvWidth, uvHeight},
            {texU + uvDepth + uvWidth + uvDepth, texV + uvDepth, uvWidth, uvHeight},
            {texU, texV + uvDepth, uvDepth, uvHeight},
            {texU + uvDepth + uvWidth, texV + uvDepth, uvDepth, uvHeight},
            {texU + uvDepth, texV, uvWidth, uvDepth},
            {texU + uvDepth + uvWidth, texV, uvWidth, uvDepth}
        };
        for (int face = 0; face < 6; face++) {
            int[] rect = rects[face];
            int u0 = rect[0], v0 = rect[1], u1 = u0 + rect[2], v1 = v0 + rect[3];
            if (mirror) { int swap = u0; u0 = u1; u1 = swap; }
            int base = face * 4;
            int[] faceUV = new int[] { u0,v1, u0,v0, u1,v1, u1,v0 };
            int vScale = textureWidth / textureHeight;
            for (int vertex = 0; vertex < 4; vertex++) {
                int pi = (base + vertex) * 3;
                positions[pi] = (short)vertices[face][vertex * 3];
                positions[pi + 1] = (short)vertices[face][vertex * 3 + 1];
                positions[pi + 2] = (short)vertices[face][vertex * 3 + 2];
                int ti = (base + vertex) * 2;
                uv[ti] = (short)faceUV[vertex * 2];
                uv[ti + 1] = (short)(faceUV[vertex * 2 + 1] * vScale);
            }
        }
        VertexArray positionArray = new VertexArray(24, 3, 2);
        positionArray.set(0, 24, positions);
        VertexArray uvArray = new VertexArray(24, 2, 2);
        uvArray.set(0, 24, uv);
        VertexBuffer buffer = new VertexBuffer();
        buffer.setPositions(positionArray, 1.0f / 16.0f, null);
        buffer.setTexCoords(0, uvArray, 1.0f / textureWidth, null);
        int[] strips = new int[] { 4,4,4,4,4,4 };
        parent.addChild(new Mesh(buffer, new TriangleStripArray(0, strips), appearance));
    }
}
