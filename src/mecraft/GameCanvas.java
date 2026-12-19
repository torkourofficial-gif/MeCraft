package mecraft;

import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import javax.microedition.rms.RecordStore;
import javax.microedition.rms.RecordStoreException;
import javax.microedition.lcdui.Canvas;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Font;
import javax.microedition.lcdui.Graphics;
import javax.microedition.lcdui.Image;
import javax.microedition.lcdui.TextBox;
import javax.microedition.lcdui.TextField;
import javax.microedition.lcdui.game.Sprite;
import javax.microedition.m3g.Graphics3D;

/** Game loop, phone controls, M3G view and compact HUD. */
final class GameCanvas extends Canvas implements Runnable, CommandListener, LanTransport.Listener {
    private static final int MENU = 0;
    private static final int PLAYING = 1;
    private static final int PAUSED = 2;
    private static final int ERROR = 3;
    private static final int INVENTORY = 4;
    private static final int WORKBENCH = 5;
    private static final int CREATIVE_INVENTORY = 6;
    private static final int WORLD_SELECT = 7;
    private static final int WORLD_CREATE = 8;
    private static final int SETTINGS = 9;
    private static final int WORLD_DELETE = 10;
    private static final int GAME_OVER = 11;
    private static final int WORLD_NAME = 12;
    private static final int SKIN_SELECT = 13;
    private static final int CONTROLS = 14;
    private static final int CHEST_INVENTORY = 15;
    private static final int LOADING = 16;
    private static final int TOUCH_SETUP = 17;
    private static final int LAN_MENU = 18;
    private static final int LAN_HOSTING = 19;
    private static final int LAN_CONNECTING = 20;
    private static final int LAN_CODE_INPUT = 21;
    private static final int LAN_CONNECTED = 22;
    private static final int DEBUG_ITEMS = 23;
    private static final int FURNACE_INVENTORY = 24;
    private static final int SURVIVAL_INVENTORY = 25;
    private static final int WORLD_OPTIONS = 26;
    private static final int PLAYER_DEBUG = 27;
    private static final int PLAYER_INVENTORY_SLOTS = 36;
    private static final int PLAYER_MAIN_SLOTS = 27;
    private static final int CONTROL_LOOK_UP = 0, CONTROL_LOOK_DOWN = 1;
    private static final int CONTROL_LOOK_LEFT = 2, CONTROL_LOOK_RIGHT = 3;
    private static final int CONTROL_FORWARD = 4, CONTROL_BACK = 5;
    private static final int CONTROL_STRAFE_LEFT = 6, CONTROL_STRAFE_RIGHT = 7;
    private static final int CONTROL_JUMP = 8, CONTROL_MINE = 9, CONTROL_USE = 10;
    private static final int CONTROL_INVENTORY = 11, CONTROL_SLOT_PREVIOUS = 12;
    private static final int CONTROL_SLOT_NEXT = 13, CONTROL_PAUSE = 14;
    private static final int CONTROL_DESCEND = 15, CONTROL_COUNT = 16;
    private static final String[] CONTROL_NAMES = new String[] {
        "Mirar arriba", "Mirar abajo", "Mirar izquierda", "Mirar derecha",
        "Avanzar", "Retroceder", "Desplazarse izquierda", "Desplazarse derecha",
        "Saltar / volar", "Romper / atacar", "Usar / colocar / comer", "Inventario",
        "Casilla anterior", "Casilla siguiente", "Pausa", "Descender (creativo)"
    };
    private static final int MENU_SINGLEPLAYER = 0;
    private static final int MENU_LAN = 1;
    private static final int MENU_SETTINGS = 2;
    private static final int MENU_EXIT = 3;
    private static final float PLAYER_WIDTH = 0.6f;
    private static final float PLAYER_HEIGHT = 1.8f;
    private static final float PLAYER_RADIUS = PLAYER_WIDTH * 0.5f;
    private static final float PLAYER_EYE_HEIGHT = 1.62f;
    private static final long GAME_TICK_MILLIS = 50L;
    private static final int MAX_UPDATES_PER_FRAME = 5;
    private static final int MIN_FRAME_RATE = 20;
    private static final int MAX_FRAME_RATE = 60;
    private static final int[] CRACK_LINES = new int[] {
        50,0,42,17, 42,17,51,29, 51,29,37,43, 37,43,48,55,
        48,55,32,70, 32,70,43,86, 43,17,26,23, 51,29,69,22,
        37,43,20,49, 48,55,70,47, 32,70,18,77, 43,86,61,94,
        26,23,24,8, 69,22,78,8, 20,49,7,38, 70,47,91,42,
        18,77,6,66, 61,94,77,87, 26,23,13,18, 69,22,82,29,
        20,49,8,57, 70,47,84,60, 32,70,23,86, 61,94,55,100
    };
    private static final int[] DEFAULT_HOTBAR = new int[] {
        Block.DIRT, Block.STONE, Block.LOG, Block.SAND, Block.PLANKS,
        Block.LEAVES, Block.COAL, Block.IRON, Block.TORCH
    };
    private static final String[] PAUSE_ROWS = new String[] {
        "Volver", "Ajustes", "Guardar y menú", "Guardar y salir"
    };
    private static final String SELECT_MARKER = ">  ";
    private static final String EMPTY_MARKER = "   ";
    private static int selectedPlayerSkin;

    private final MeCraft app;
    private final boolean[] keys = new boolean[10];
    private final int[] hotbar = new int[] {
        Block.DIRT, Block.STONE, Block.LOG, Block.SAND, Block.PLANKS,
        Block.LEAVES, Block.COAL, Block.IRON, Block.TORCH
    };
    private final int[] inventory = new int[ItemCatalog.COUNT];
    private static final int ARMOR_HELMET = 0, ARMOR_CHEST = 1, ARMOR_LEGS = 2, ARMOR_BOOTS = 3;
    private static final int ARMOR_SAVE_MAGIC = 0x4D434941;
    private static final int SURVIVAL_SLOTS_SAVE_MAGIC = 0x4D435356;
    private final int[] equippedArmor = new int[4];
    private boolean armorInventoryLoaded;
    private boolean playerInventorySlotsInitialized;
    private int lastInventoryMode = -1;
    private final int[] playerSlotItems = new int[PLAYER_INVENTORY_SLOTS];
    private final int[] playerInventoryPickupCapacity = new int[ItemCatalog.COUNT];
    private final int[] playerSlotCounts = new int[PLAYER_INVENTORY_SLOTS];
    private final int[] playerInventoryOverflow = new int[ItemCatalog.COUNT];
    private int playerInventorySelection;
    private int playerInventoryHeldItem;
    private int playerInventoryHeldCount;
    private volatile boolean running;
    private volatile boolean visible;
    private volatile long profileUpdateWait, profileUpdateWork, profileRenderSync;
    private volatile long profileRenderWork, profileHudWork;
    private volatile long profileMaxUpdateWait, profileMaxUpdateWork, profileMaxRenderSync;
    private volatile long profileMaxRenderWork, profileMaxHudWork;
    private volatile long profileLastReport;
    private int adaptiveDistanceLevel;
    private int adaptiveSlowWindows;
    private int adaptiveFastWindows;
    private int appliedAdaptiveDistance = -1;
    private volatile int state = MENU;
    private int menuSelection = MENU_SINGLEPLAYER;
    private int debugMenuSequence;
    private int debugItemScroll;
    private int settingsSelection;
    private int settingsScroll;
    private int settingsReturnState = MENU;
    private int skinReturnState = SETTINGS;
    private int debugPlayerSelection;
    private int debugPlayerSkin;
    private int debugPlayerPose;
    private int debugArmorMaterial = -1;
    private int debugArmorPart;
    private InventoryPlayerPreview debugPlayerPreview;
    private int debugPreviewSkin = -1;
    private int touchSetupSelection;
    private int language = Language.ENGLISH;
    private int cameraSensitivity = 2;
    private int gameVolume = 100;
    private boolean lightingEnabled;
    // Start with the short 3x3 chunk window on constrained J2ME devices.
    private int renderDistance = 0;
    private boolean economicMode;
    private boolean controlsReturnSettings;
    private final int[] controlCodes = new int[CONTROL_COUNT];
    private final boolean[] customControls = new boolean[CONTROL_COUNT];
    private int controlsSelection;
    private int controlsScroll;
    private boolean controlsListening;
    private String controlsMessage;
    private int skinSelection;
    private volatile int targetFrameRate = 20;
    private int worldSelection;
    private int worldDeleteSelection;
    private boolean worldDeleteFailed;
    private boolean worldDeleteFromOptions;
    private int worldDeleteButtonSelection = 1;
    private int worldOptionsSelection;
    private int worldOptionsIndex = -1;
    private boolean editingSavedWorldName;
    private int createSelection;
    private int newWorldMode;
    private int newWorldSize;
    private int newWorldType;
    private int newWorldDifficulty = VoxelWorld.DIFFICULTY_NORMAL;
    private String newWorldName = "Mundo 1";
    private String newWorldSeed = "";
    private boolean editingWorldSeed;
    private TextBox worldNameInput;
    private Command acceptWorldName;
    private Command cancelWorldName;
    private TextBox lanCodeInput;
    private Command acceptLanCode;
    private Command cancelLanCode;
    private int lanMenuSelection;
    private String lanRoomCode;
    private String lanStatus = "";
    private int lanPlayerCount = 1;
    private LanTransport lanTransport;
    private boolean lanGameActive;
    private int lanLocalPlayerId = -1;
    private int lanSyncTicks;
    private int lanLastWorldRevision;
    private final float[] lanRemoteX = new float[LanProtocol.MAX_PLAYERS];
    private final float[] lanRemoteY = new float[LanProtocol.MAX_PLAYERS];
    private final float[] lanRemoteZ = new float[LanProtocol.MAX_PLAYERS];
    private final float[] lanRemoteYaw = new float[LanProtocol.MAX_PLAYERS];
    private final float[] lanRemotePitch = new float[LanProtocol.MAX_PLAYERS];
    private final int[] lanRemoteHealth = new int[LanProtocol.MAX_PLAYERS];
    private final boolean[] lanRemotePresent = new boolean[LanProtocol.MAX_PLAYERS];
    private final byte[][] lanPacketQueue = new byte[16][];
    private final int[] lanPacketPlayers = new int[16];
    private int lanPacketHead, lanPacketTail, lanPacketCount;
    private boolean lanApplyingPacket;
    private final int[] lanChangeX = new int[32];
    private final int[] lanChangeY = new int[32];
    private final int[] lanChangeZ = new int[32];
    private int pauseSelection;
    private int gameOverSelection;
    private int gameOverTicks;
    private VoxelWorld.SavedWorld[] savedWorlds = new VoxelWorld.SavedWorld[0];
    private final PlayerPhysics playerPhysics = new PlayerPhysics();
    private boolean jumpHeld;
    private boolean descendHeld;
    private boolean perspectiveModifierHeld;
    private boolean perspectiveUpHeld;
    private boolean perspectiveChordConsumed;
    private boolean flying;
    private boolean hasJumpTap;
    private long lastJumpTap;
    // Classic sprint double-tap window: seven 20 Hz gameplay ticks.
    private int sprintToggleTimer;
    private boolean sprinting;
    private float cameraPitch = -5.0f;
    private boolean lookUp, lookDown, lookLeft, lookRight;
    private VoxelWorld world;
    private VoxelWorld autosaveWorld;
    private long nextAutosaveAt;
    private boolean autosavePending;
    private ChunkRenderer renderer;
    private String gameUpdateStage = "inicio del tick";
    private int reportedSubsystemFailures;
    private static final int UPDATE_FAILURE_HAND = 1;
    private static final int UPDATE_FAILURE_LIGHTING = 2;
    private static final int UPDATE_FAILURE_MOBS = 4;
    private static final int UPDATE_FAILURE_DROPS = 8;
    private static final int UPDATE_FAILURE_CAMERA = 16;
    private static final int UPDATE_FAILURE_PARTICLES = 32;
    private boolean ridingBoat;
    private boolean ridingMinecart;
    private boolean sleepingInBed;
    private int sleepTicks, sleepBedX, sleepBedY, sleepBedZ, sleepBedFacing;
    private boolean hasBedSpawn;
    private int bedSpawnX, bedSpawnY, bedSpawnZ, bedSpawnFacing, bedSpawnDimension;
    private int wakeFadeTicks;
    private float sleepSavedYaw, sleepSavedPitch;
    private MusicController music;
    private SkinGallery skinGallery;
    private static final String[] MENU_SPLASHES = {
        "Made in Sweden!",
        "Not on Steam!",
        "Reticulating splines!",
        "Falling with style!",
        "Don't feed chocolate to parrots!",
        "The Creeper is a spy!",
        "Also try Terraria!",
        "Lives in a pineapple under the sea!",
        "12345 is a bad password!",
        "Follow the train, CJ!",
        "Tip your waiter!",
        "Spiders everywhere!",
        "Jeb has amazing hair!",
        "Pixels!",
        "Explore the far lands!",
        "Claude make MC J2ME, no mistakes!"
    };
    private String menuSplashText;
    private Image title;
    private Image skybox;
    private MenuPanorama menuPanorama;
    private int panoramaTick;
    private Image guiTexture;
    private Image iconsTexture;
    private Image containerTexture;
    private Image inventoryTexture;
    private InventoryPlayerPreview inventoryPlayerPreview;
    private int inventoryPreviewSkin = -1;
    private InventoryPlayerPreview menuPlayerPreview;
    private int menuPreviewSkin = -1;
    private Image terrainTexture;
    private final Image[] blockIcons = new Image[Block.COUNT];
    private final Image[] itemIcons = new Image[ItemCatalog.COUNT];
    private final Image[] mutedItemIcons = new Image[ItemCatalog.COUNT];
    private int randomSeed = 0x4D454352;
    private int blazeRodUseCount;
    private String errorMessage;
    private volatile String loadingMessage = "Preparando...";
    private boolean diagnosticError;
    private int diagnosticScroll;
    private boolean touchEnabled;
    private int touchKey;
    private boolean touchLooking;
    private int touchLastX, touchLastY;
    private Image dpadTexture;
    private boolean touchMoveUp, touchMoveDown, touchMoveLeft, touchMoveRight;
    private boolean touchJumpActive;
    private boolean touchActionPending, touchMiningStarted;
    private long touchActionStart;
    private float touchActionPlayerX, touchActionPlayerY, touchActionPlayerZ;
    private float touchMiningLastX, touchMiningLastY, touchMiningLastZ;
    private static final long TOUCH_MINE_DELAY = 260L;
    private int recipeSelection;
    private int recipeScroll;
    private int inventoryPage;
    private final int[] furnaceItems = new int[3];
    private final int[] furnaceCounts = new int[3];
    private int furnaceX, furnaceY, furnaceZ, furnaceSelection, furnacePlayerSelection;
    private String furnaceStoreName;
    private int furnaceBurnTicks, furnaceCookTicks, furnaceSaveTicks;
    private static final int FURNACE_COOK_TICKS = 200, FURNACE_COAL_TICKS = 1600;
    private Image furnaceTexture;
    private final int[] chestItems = new int[27];
    private final int[] chestCounts = new int[27];
    private int chestX, chestY, chestZ, chestSelection;
    private String chestStoreName;
    private boolean chestContentsStored;
    private int creativeSelection;
    private int miningX = -1, miningY = -1, miningZ = -1;
    private int miningFaceX, miningFaceY, miningFaceZ;
    private float miningDamage;
    private int miningHitWait;
    private int pendingIronDoorX = Integer.MIN_VALUE, pendingIronDoorY, pendingIronDoorZ;
    private int pendingIronDoorTicks;
    private final int[] traceResult = new int[6];
    private float traceHitY;
    private float lookRayYaw, lookRayPitch;
    private boolean lookRayValid;
    private double lookRaySinYaw, lookRayCosYaw, lookRaySinPitch, lookRayCosPitch;
    private double lookRayX, lookRayY, lookRayZ;
    private static final int MAX_AIR = 300;
    private int airTicks = MAX_AIR;
    private int hurtTicks;
    private int cactusDamageCooldown;
    private int netherLavaDamageCooldown;
    private int playerFireTicks;
    private int playerBurnDamageTicks = 20;
    private int playerLavaBurnTicks;
    private int playerLavaDamageTicks = 20;
    private int portalChargeTicks;
    // Prevent an arrival portal from immediately sending the player back.
    private int aetherPortalCooldownTicks;
    private boolean aetherPortalMustExit;
    private volatile boolean endPortalTransitionPending;
    private volatile boolean endPortalTransitionRunning;
    private volatile boolean endPortalWorldReady;
    private volatile String endPortalTransitionFailure;
    private volatile Throwable endPortalTransitionProblem;
    private volatile int endPortalTargetDimension = VoxelWorld.DIM_END;
    private float overworldPortalReturnX, overworldPortalReturnY, overworldPortalReturnZ;
    private float netherPortalReturnX, netherPortalReturnY, netherPortalReturnZ;
    private boolean hasOverworldPortalReturn, hasNetherPortalReturn;
    private final float[] dimensionReturnX = new float[VoxelWorld.DIMENSION_COUNT];
    private final float[] dimensionReturnY = new float[VoxelWorld.DIMENSION_COUNT];
    private final float[] dimensionReturnZ = new float[VoxelWorld.DIMENSION_COUNT];
    private final float[] dimensionReturnYaw = new float[VoxelWorld.DIMENSION_COUNT];
    private final boolean[] hasDimensionReturn = new boolean[VoxelWorld.DIMENSION_COUNT];
    private static final int PORTAL_CHARGE_TICKS = 100;
    private Image waterTint;
    private Image lavaTint;
    private Image chestOverlayImage;
    private Image hurtTint;
    private Image pauseTint;
    private Image deathTint;
    private Image dirtMenuTile;

    GameCanvas(MeCraft app) {
        this.app = app;
        int[] settings = new int[] { 20, cameraSensitivity,
                                     selectedPlayerSkin, language, renderDistance, -1, 0, 100, 0 };
        GameSettings.load(settings, controlCodes, customControls);
        targetFrameRate = clamp(settings[0], MIN_FRAME_RATE, MAX_FRAME_RATE);
        cameraSensitivity = clamp(settings[1], 0, 4);
        selectedPlayerSkin = clamp(settings[2], 0, 4);
        language = clamp(settings[3], Language.ENGLISH, Language.SPANISH);
        renderDistance = clamp(settings[4], 0, 4);
        touchEnabled = settings[5] == 1;
        economicMode = settings[6] == 1;
        gameVolume = clamp(settings[7], 0, 100);
        lightingEnabled = settings[8] == 1;
        VoxelWorld.economicModeEnabled = economicMode;
        Language.set(language);
        try { music = new MusicController(); music.setVolume(gameVolume); }
        catch (NoClassDefFoundError unsupported) { music = null; }
        setFullScreenMode(true);
        loadTitle();
        loadHudTextures();
        refreshWorldList();
        menuSelection = MENU_SINGLEPLAYER;
        state = settings[5] < 0 ? TOUCH_SETUP : MENU;
    }

    void start() {
        if (running) return;
        running = true;
        visible = true;
        Thread loop = new Thread(this);
        loop.start();
    }

    synchronized void stop() {
        running = false;
        if (music != null) music.close();
        closeLanSession();
        saveIfNeeded();
    }

    synchronized void pauseGame() {
        visible = false;
        if (music != null) music.update(MusicController.OFF);
        closeLanSession();
        if (state == LAN_HOSTING || state == LAN_CONNECTING || state == LAN_CONNECTED)
            state = LAN_MENU;
        clearKeys();
        saveIfNeeded();
    }

    void resumeGame() {
        visible = true;
    }

    public void run() {
        boolean loopFailureReported = false;
        boolean musicFailureReported = false;
        long previousTime = System.currentTimeMillis();
        long nextFrameTime = previousTime;
        long updateAccumulator = 0L;
        int frameRemainder = 0;
        int scheduledFrameRate = targetFrameRate;
        while (running) {
            long start = System.currentTimeMillis();
            long elapsed = start - previousTime;
            previousTime = start;
            if (elapsed < 0L) elapsed = 0L;
            // Ignore long pauses (for example, switching apps) instead of
            // trying to simulate seconds of missed gameplay after resuming.
            if (elapsed > GAME_TICK_MILLIS * MAX_UPDATES_PER_FRAME)
                elapsed = GAME_TICK_MILLIS * MAX_UPDATES_PER_FRAME;
            updateAccumulator += elapsed;

            int updates = 0;
            while (updateAccumulator >= GAME_TICK_MILLIS &&
                    updates < MAX_UPDATES_PER_FRAME) {
                if (visible && state == PLAYING) {
                    try {
                        updateGame();
                        autosavePending = true;
                        loopFailureReported = false;
                    } catch (Throwable problem) {
                        if (!loopFailureReported) {
                            String stage = gameUpdateStage;
                            System.out.println("MeCraft: excepción en el bucle de juego (" + stage + "): " + problem);
                            problem.printStackTrace();
                            loopFailureReported = true;
                            // Do not keep retrying a broken tick invisibly; show the
                            // existing diagnostic screen with the exact failing stage.
                            synchronized (GameCanvas.this) {
                                if (problem instanceof OutOfMemoryError)
                                    showError("Memoria insuficiente durante la actualizacion del mundo.");
                                else showDiagnostic(stage, problem);
                            }
                        }
                    }
                }
                if (visible && state == GAME_OVER) {
                    try {
                        updateGameOver();
                    } catch (Throwable problem) {
                        if (!loopFailureReported) {
                            String stage = gameUpdateStage;
                            System.out.println("MeCraft: excepción al actualizar el mundo tras la muerte: " + problem);
                            problem.printStackTrace();
                            loopFailureReported = true;
                            synchronized (GameCanvas.this) {
                                if (problem instanceof OutOfMemoryError)
                                    showError("Memoria insuficiente durante la actualizacion del mundo.");
                                else showDiagnostic(stage, problem);
                            }
                        }
                    }
                }
                if (visible && state == FURNACE_INVENTORY) {
                    try {
                        updateFurnace();
                    } catch (Throwable problem) {
                        synchronized (GameCanvas.this) {
                            if (problem instanceof OutOfMemoryError)
                                showError("Memoria insuficiente al actualizar el horno.");
                            else showDiagnostic("actualizando el horno", problem);
                        }
                    }
                }
                if (visible && state == GAME_OVER && gameOverTicks < 12) gameOverTicks++;

                // Keep audio work on the original 20 Hz gameplay cadence.
                // A faster render loop must not multiply its CPU cost.
                if (music != null) {
                    try {
                        music.update(visible ? musicModeForState() : MusicController.OFF);
                        musicFailureReported = false;
                    } catch (Throwable problem) {
                        if (!musicFailureReported) {
                            System.out.println("MeCraft: excepción en el audio: " + problem);
                            problem.printStackTrace();
                            musicFailureReported = true;
                        }
                        try { music.close(); } catch (Throwable ignored) { }
                        music = null;
                    }
                }
                updateAccumulator -= GAME_TICK_MILLIS;
                updates++;
            }

            // Changes remain in memory until the explicit Save and Exit action.

            try {
                if (visible) repaint();
            } catch (Throwable problem) {
                if (visible) repaint();
            }

            long frameWork = System.currentTimeMillis() - start;
            reportFrameProfile(start, frameWork);

            // Distribute frame intervals using the millisecond clock available
            // on this Java ME target, averaging the selected FPS limit.
            int frameRate = targetFrameRate;
            if (frameRate < MIN_FRAME_RATE) frameRate = MIN_FRAME_RATE;
            if (frameRate > MAX_FRAME_RATE) frameRate = MAX_FRAME_RATE;
            long now = System.currentTimeMillis();
            if (scheduledFrameRate != frameRate) {
                scheduledFrameRate = frameRate;
                frameRemainder = 0;
                nextFrameTime = now;
            }
            frameRemainder += 1000;
            nextFrameTime += frameRemainder / scheduledFrameRate;
            frameRemainder %= scheduledFrameRate;
            if (nextFrameTime < now - 250L) {
                nextFrameTime = now;
                frameRemainder = 0;
            }
            long wait = nextFrameTime - now;
            if (wait > 0L) {
                try { Thread.sleep(wait); } catch (InterruptedException ignored) { }
            }
        }
    }

    private void reportFrameProfile(long now, long frameTime) {
        if (now - profileLastReport < 2000L) return;
        profileLastReport = now;
        if (frameTime >= 80L || profileMaxUpdateWait >= 20L ||
                profileMaxUpdateWork >= 35L || profileMaxRenderSync >= 35L ||
                profileMaxRenderWork >= 35L || profileMaxHudWork >= 20L) {
            System.out.println("MeCraft STALL ms: loop=" + frameTime +
                " updateWait=" + profileUpdateWait + " update=" + profileUpdateWork +
                " sync=" + profileRenderSync + " render=" + profileRenderWork +
                " hud=" + profileHudWork + " maxWait=" + profileMaxUpdateWait +
                " maxUpdate=" + profileMaxUpdateWork + " maxSync=" + profileMaxRenderSync +
                " maxRender=" + profileMaxRenderWork + " maxHud=" + profileMaxHudWork);
        }
        updateAdaptiveRenderDistance(frameTime);
        profileMaxUpdateWait = 0L;
        profileMaxUpdateWork = 0L;
        profileMaxRenderSync = 0L;
        profileMaxRenderWork = 0L;
        profileMaxHudWork = 0L;
    }

    /**
     * Trim visible chunks only after repeated slow windows; restore gradually
     * after sustained headroom. The saved/user setting remains the upper bound.
     */
    private void updateAdaptiveRenderDistance(long frameTime) {
        if (state != PLAYING || renderer == null) {
            appliedAdaptiveDistance = -1;
            return;
        }
        if (renderDistance >= 4) {
            adaptiveDistanceLevel = adaptiveSlowWindows = adaptiveFastWindows = 0;
        } else {
            boolean slow = frameTime >= 60L || profileMaxRenderSync >= 40L ||
                    profileMaxRenderWork >= 45L || profileMaxUpdateWork >= 45L;
            boolean fast = frameTime <= 35L && profileMaxRenderSync <= 25L &&
                    profileMaxRenderWork <= 30L && profileMaxUpdateWork <= 30L;
            if (slow) {
                adaptiveSlowWindows++;
                adaptiveFastWindows = 0;
                if (adaptiveSlowWindows >= 3) {
                    int limit = renderDistance == 0 ? 1 : renderDistance;
                    if (adaptiveDistanceLevel < limit) adaptiveDistanceLevel++;
                    adaptiveSlowWindows = 0;
                }
            } else if (fast) {
                adaptiveFastWindows++;
                adaptiveSlowWindows = 0;
                if (adaptiveFastWindows >= 6) {
                    if (adaptiveDistanceLevel > 0) adaptiveDistanceLevel--;
                    adaptiveFastWindows = 0;
                }
            } else {
                adaptiveSlowWindows = adaptiveFastWindows = 0;
            }
        }

        int target = renderDistance;
        if (renderDistance < 4 && adaptiveDistanceLevel > 0)
            target = renderDistance == 0 ? 4 : renderDistance - adaptiveDistanceLevel;
        if (target != appliedAdaptiveDistance) {
            renderer.setRenderDistance(target);
            appliedAdaptiveDistance = target;
        }
    }

    private int musicModeForState() {
        if (state == PLAYING || state == PAUSED || state == INVENTORY || state == WORKBENCH ||
                state == CREATIVE_INVENTORY || state == CHEST_INVENTORY || state == FURNACE_INVENTORY ||
                state == SURVIVAL_INVENTORY || state == GAME_OVER) return MusicController.GAMEPLAY;
        if (state == MENU || state == WORLD_SELECT || state == WORLD_CREATE ||
                state == WORLD_DELETE || state == WORLD_NAME || state == SETTINGS ||
                state == SKIN_SELECT || state == CONTROLS || state == LAN_MENU ||
                state == LAN_HOSTING || state == LAN_CONNECTING || state == LAN_CONNECTED)
            return MusicController.MENU;
        return MusicController.OFF;
    }

    /**
     * Keep the world alive behind the death menu without moving or animating
     * the player. The camera and player coordinates stay exactly where death
     * occurred until the player chooses Respawn or Title Screen.
     */
    private void updateGameOver() {
        synchronized (this) {
            if (!visible || state != GAME_OVER || world == null || renderer == null) return;
            gameUpdateStage = "avanzando el tiempo tras la muerte";
            world.tickTime();
            try {
                renderer.updateDayNight(world);
                reportedSubsystemFailures &= ~UPDATE_FAILURE_LIGHTING;
            } catch (Throwable problem) {
                reportGameUpdateFailure(UPDATE_FAILURE_LIGHTING, "iluminación tras la muerte", problem);
            }

            gameUpdateStage = "actualizando fluidos tras la muerte";
            world.updateFluids();

            gameUpdateStage = "actualizando entidades tras la muerte";
            try {
                ensureLookRay();
                // Mobs and their projectiles keep moving, but damage is ignored:
                // the player is already dead and must remain in the death pose.
                renderer.updateMobs(world, (float)lookRayX, (float)lookRayY,
                        (float)lookRayZ);
                reportedSubsystemFailures &= ~UPDATE_FAILURE_MOBS;
            } catch (Throwable problem) {
                reportGameUpdateFailure(UPDATE_FAILURE_MOBS, "entidades tras la muerte", problem);
            }

            gameUpdateStage = "actualizando objetos caídos tras la muerte";
            try {
                // Keep item physics running while preventing automatic pickup
                // before the player explicitly respawns.
                for (int i = 0; i < playerInventoryPickupCapacity.length; i++)
                    playerInventoryPickupCapacity[i] = 0;
                renderer.updateDroppedItems(world, inventory, playerInventoryPickupCapacity,
                        playerPhysics, true);
                reportedSubsystemFailures &= ~UPDATE_FAILURE_DROPS;
            } catch (Throwable problem) {
                reportGameUpdateFailure(UPDATE_FAILURE_DROPS, "objetos tras la muerte", problem);
            }

            gameUpdateStage = "actualizando partículas tras la muerte";
            try {
                renderer.updateParticles(world, world.yaw, cameraPitch);
            } catch (Throwable ignored) { }
            try {
                renderer.updateCamera(world, cameraPitch);
            } catch (Throwable ignored) { }
        }
    }

    private void updateGame() {
        handleInventoryModeChange();
        long waitingSince = System.currentTimeMillis();
        synchronized (this) {
            long enteredAt = System.currentTimeMillis();
            long waited = enteredAt - waitingSince;
            profileUpdateWait = waited;
            if (waited > profileMaxUpdateWait) profileMaxUpdateWait = waited;
            updateGameLocked();
            long work = System.currentTimeMillis() - enteredAt;
            profileUpdateWork = work;
            if (work > profileMaxUpdateWork) profileMaxUpdateWork = work;
        }
    }

    private void updateGameLocked() {
        if (endPortalTransitionPending || !visible || state != PLAYING || world == null || renderer == null) return;
        gameUpdateStage = "procesando controles";
        if (lanGameActive) processLanPacketsLocked();
        if (sprintToggleTimer > 0) sprintToggleTimer--;
        if (pendingIronDoorTicks > 0 && --pendingIronDoorTicks == 0)
            pendingIronDoorX = Integer.MIN_VALUE;
        float sensitivity = cameraSensitivityScale();
        if (lookLeft) world.yaw += 3.0f * sensitivity;
        if (lookRight) world.yaw -= 3.0f * sensitivity;
        if (world.yaw < 0.0f) world.yaw += 360.0f;
        if (world.yaw >= 360.0f) world.yaw -= 360.0f;
        if (lookUp) cameraPitch += 2.5f * sensitivity;
        if (lookDown) cameraPitch -= 2.5f * sensitivity;
        if (cameraPitch > 80.0f) cameraPitch = 80.0f;
        if (cameraPitch < -80.0f) cameraPitch = -80.0f;
        try {
            renderer.updateHandAnimation();
            reportedSubsystemFailures &= ~UPDATE_FAILURE_HAND;
        } catch (Throwable problem) {
            reportGameUpdateFailure(UPDATE_FAILURE_HAND, "animación de la mano", problem);
        }

        gameUpdateStage = "avanzando el tiempo del mundo";
        world.tickTime();
        gameUpdateStage = "actualizando iluminación";
        try {
            renderer.updateDayNight(world);
            reportedSubsystemFailures &= ~UPDATE_FAILURE_LIGHTING;
        } catch (Throwable problem) {
            reportGameUpdateFailure(UPDATE_FAILURE_LIGHTING, "iluminación", problem);
        }

        if (sleepingInBed) {
            if (jumpHeld) leaveBed(false);
            else if (++sleepTicks >= 100) {
                leaveBed(true);
                try { renderer.updateDayNight(world); } catch (Throwable ignored) { }
            }
        } else if (wakeFadeTicks > 0) {
            wakeFadeTicks--;
        }
        // Sleeping suppresses player controls, not the simulation: fluids,
        // mobs, drops, particles and the world clock keep advancing.
        boolean sleepingThisTick = sleepingInBed;
        gameUpdateStage = "actualizando fluidos";
        world.updateFluids();
        float forward = 0.0f;
        float strafe = 0.0f;
        if (keys[2]) forward += 1.0f;
        if (keys[8]) forward -= 1.0f;
        if (keys[6]) strafe += 1.0f;
        if (keys[4]) strafe -= 1.0f;
        if (sleepingThisTick) { forward = 0.0f; strafe = 0.0f; }
        boolean canKeepSprinting = !sleepingThisTick && keys[2] && !keys[8] &&
                !(world.mode == 1 && flying) && !playerPhysics.isInLiquid(world);
        if (sprinting && !canKeepSprinting) sprinting = false;
        boolean sprint = sprinting;
        MinecartEntity activeMinecart = renderer.minecart();
        if (activeMinecart != null && !activeMinecart.alive) {
            if (ridingMinecart) ridingMinecart = false;
            renderer.removeMinecart();
            activeMinecart = null;
        }
        if (ridingMinecart && (activeMinecart == null || jumpHeld)) {
            if (activeMinecart != null && jumpHeld) {
                world.playerX = activeMinecart.x + 0.8f;
                world.playerY = activeMinecart.y + 0.35f;
                world.playerZ = activeMinecart.z;
            }
            ridingMinecart = false;
            playerPhysics.reset();
        }
        if (activeMinecart != null) {
            activeMinecart.update(world, ridingMinecart ? forward : 0.0f, ridingMinecart);
            if (ridingMinecart) {
                world.playerX = activeMinecart.x;
                world.playerY = activeMinecart.y + 0.55f;
                world.playerZ = activeMinecart.z;
                playerPhysics.reset();
            }
        }
        BoatEntity activeBoat = renderer.boat();
        if (activeBoat != null && !activeBoat.alive) {
            if (ridingBoat) ridingBoat = false;
            int bx = floorBlock(activeBoat.x), by = floorBlock(activeBoat.y), bz = floorBlock(activeBoat.z);
            renderer.spawnDroppedItem(Block.PLANKS, bx, by, bz);
            renderer.spawnDroppedItem(Block.PLANKS, bx, by, bz);
            renderer.spawnDroppedItem(Block.PLANKS, bx, by, bz);
            renderer.spawnDroppedItem(ItemCatalog.STICK, bx, by, bz);
            renderer.spawnDroppedItem(ItemCatalog.STICK, bx, by, bz);
            renderer.removeBoat();
            activeBoat = null;
        }
        if (ridingBoat && (activeBoat == null || jumpHeld)) {
            if (activeBoat != null && jumpHeld) {
                // Step off the hull instead of leaving the player embedded in it.
                world.playerX = activeBoat.x + 0.85f;
                world.playerY = activeBoat.y + 0.45f;
                world.playerZ = activeBoat.z;
            }
            ridingBoat = false;
            playerPhysics.reset();
        }
        int fallDamage = 0;
        if (activeBoat != null && activeBoat.alive) {
            if (ridingBoat) {
                activeBoat.yaw = world.yaw;
                activeBoat.update(world, forward, strafe, true);
                world.playerX = activeBoat.x;
                world.playerY = activeBoat.y + 0.15f;
                world.playerZ = activeBoat.z;
                playerPhysics.reset();
            } else {
                activeBoat.update(world, 0.0f, 0.0f, false);
            }
        }
        if (!ridingBoat && !ridingMinecart && !sleepingThisTick) {
            gameUpdateStage = "actualizando física del jugador";
            fallDamage = playerPhysics.update(world, forward, strafe, jumpHeld,
                    world.mode == 1 && flying, descendHeld, sprint);
        }
        if (sprinting && playerPhysics.hasHorizontalCollision()) sprinting = false;
        if (world.mode == 0 && fallDamage > 0) {
            if (world.difficulty == VoxelWorld.DIFFICULTY_EASY) fallDamage++;
            damagePlayer(fallDamage);
        }
        boolean touchingRegularPortal = world.touchesPortal(world.playerX, world.playerY, world.playerZ);
        if (aetherPortalCooldownTicks > 0) {
            aetherPortalCooldownTicks--;
            portalChargeTicks = 0;
            if (!touchingRegularPortal) aetherPortalMustExit = false;
        } else if (aetherPortalMustExit) {
            // Do not re-arm while the player is still standing inside the
            // destination portal; require leaving it after the arrival delay.
            portalChargeTicks = 0;
            if (!touchingRegularPortal) aetherPortalMustExit = false;
        } else if (world.touchesEndPortal(world.playerX, world.playerY, world.playerZ)) {
            // End portals transfer immediately, without the Nether's charge.
            portalChargeTicks = 0;
            travelThroughEndPortal();
        } else if (touchingRegularPortal) {
            if (++portalChargeTicks >= PORTAL_CHARGE_TICKS) {
                portalChargeTicks = 0;
                travelThroughPortal();
            }
        } else {
            portalChargeTicks = 0;
        }
        if (endPortalTransitionPending || state != PLAYING) return;
        gameUpdateStage = "actualizando entidades del End";
        int mobDamage = 0;
        try {
            ensureLookRay();
            mobDamage = renderer.updateMobs(world, (float)lookRayX, (float)lookRayY,
                    (float)lookRayZ);
            reportedSubsystemFailures &= ~UPDATE_FAILURE_MOBS;
        } catch (Throwable problem) {
            reportGameUpdateFailure(UPDATE_FAILURE_MOBS, "entidades", problem);
        }
        if (renderer.consumeEnderPearlTeleport()) {
            playerPhysics.reset();
            copyInventoryToWorld();
            requestAutosave();
        }
        if (world.mode == 0 && mobDamage > 0) damagePlayer(mobDamage);
        if (state != PLAYING) return;
        if (world.mode == 0) {
            tickPlayerFire();
            tickPlayerLavaBurn();
        }
        if (state != PLAYING) return;
        if (cactusDamageCooldown > 0) cactusDamageCooldown--;
        if (netherLavaDamageCooldown > 0) netherLavaDamageCooldown--;
        if (world.mode == 0 && cactusDamageCooldown == 0 && playerPhysics.touchesCactus(world)) {
            damagePlayer(1);
            cactusDamageCooldown = 10;
        }
        // Lava damage is handled by tickPlayerLavaBurn() above, including after escape.
        if (state != PLAYING) return;
        tickAirAndHurt();
        if (state != PLAYING) return;
        int healthBeforeDrops = world.health;
        gameUpdateStage = "actualizando objetos del mundo";
        int pickedItem = 0;
        try {
            ensurePlayerInventorySlotsInitialized();
            updatePlayerInventoryPickupCapacity();
            pickedItem = renderer.updateDroppedItems(world, inventory,
                    playerInventoryPickupCapacity, playerPhysics, world.mode == 1);
            reportedSubsystemFailures &= ~UPDATE_FAILURE_DROPS;
        } catch (Throwable problem) {
            reportGameUpdateFailure(UPDATE_FAILURE_DROPS, "objetos del mundo", problem);
        }
        if (world.mode == 0 && world.health < healthBeforeDrops) {
            hurtTicks = 10;
            if (world.health <= 0) enterGameOver();
        }
        if (state != PLAYING) return;
        if (pickedItem > Block.AIR) {
            ensurePlayerInventorySlotsInitialized();
            reconcilePlayerInventorySlots();
        }
        if (touchActionPending && !touchMiningStarted &&
                System.currentTimeMillis() - touchActionStart >= TOUCH_MINE_DELAY) {
            boolean movementInput = touchMoveUp || touchMoveDown || touchMoveLeft || touchMoveRight ||
                    keys[2] || keys[8] || keys[4] || keys[6];
            boolean movedBeforeMining = Math.abs(world.playerX - touchActionPlayerX) > 0.025f ||
                    Math.abs(world.playerY - touchActionPlayerY) > 0.025f ||
                    Math.abs(world.playerZ - touchActionPlayerZ) > 0.025f;
            if (!movementInput && !movedBeforeMining) {
                touchMiningStarted = true;
                touchLooking = false;
                keys[1] = true;
                touchMiningLastX = world.playerX;
                touchMiningLastY = world.playerY;
                touchMiningLastZ = world.playerZ;
                if (renderer != null) renderer.swingHand();
            } else {
                touchActionPending = false;
                touchLooking = false;
            }
        }
        if (touchMiningStarted) {
            boolean movedWhileMining = Math.abs(world.playerX - touchMiningLastX) > 0.002f ||
                    Math.abs(world.playerY - touchMiningLastY) > 0.002f ||
                    Math.abs(world.playerZ - touchMiningLastZ) > 0.002f;
            boolean movementInput = touchMoveUp || touchMoveDown || touchMoveLeft || touchMoveRight ||
                    keys[2] || keys[8] || keys[4] || keys[6];
            if (movedWhileMining || movementInput) {
                keys[1] = false;
                cancelMining();
                touchMiningStarted = false;
                touchActionPending = false;
                touchLooking = false;
            } else {
                touchMiningLastX = world.playerX;
                touchMiningLastY = world.playerY;
                touchMiningLastZ = world.playerZ;
            }
        }
        gameUpdateStage = "procesando acciones y minería";
        if (!sleepingThisTick && keys[1]) updateMining();
        gameUpdateStage = "actualizando cámara";
        try {
            renderer.updateFieldOfView(sprinting);
            renderer.setPlayerArmor(equippedArmor);
            renderer.updateCamera(world, cameraPitch);
            renderer.setHurtCameraRoll(hurtCameraRoll());
            reportedSubsystemFailures &= ~UPDATE_FAILURE_CAMERA;
        } catch (Throwable problem) {
            reportGameUpdateFailure(UPDATE_FAILURE_CAMERA, "cámara", problem);
        }
        try {
            renderer.updateParticles(world, world.yaw, cameraPitch);
            reportedSubsystemFailures &= ~UPDATE_FAILURE_PARTICLES;
        } catch (Throwable problem) {
            reportGameUpdateFailure(UPDATE_FAILURE_PARTICLES, "partículas", problem);
        }
        if (lanGameActive) updateLanSynchronization();
    }

    private void reportGameUpdateFailure(int flag, String subsystem, Throwable problem) {
        if ((reportedSubsystemFailures & flag) != 0) return;
        reportedSubsystemFailures |= flag;
        System.out.println("MeCraft: se omitió una actualización de " + subsystem + ": " + problem);
        problem.printStackTrace();
    }

    /** Indev drains 300 air ticks, waits another 20 ticks, then deals a heart. */
    private void tickAirAndHurt() {
        if (hurtTicks > 0) hurtTicks--;
        if (world.mode != 0) {
            airTicks = MAX_AIR;
            return;
        }
        if (cameraUnderwater()) {
            if (airTicks > -20) airTicks--;
            if (airTicks <= -20) {
                airTicks = 0;
                damagePlayer(2);
            }
        } else {
            airTicks = MAX_AIR;
        }
    }

    private boolean cameraUnderwater() {
        if (world == null || world.nether) return false;
        return world.get(floorBlock(world.playerX), floorBlock(world.playerY + PLAYER_EYE_HEIGHT),
                         floorBlock(world.playerZ)) == Block.WATER;
    }

    private boolean cameraUnderLava() {
        if (world == null) return false;
        return world.get(floorBlock(world.playerX), floorBlock(world.playerY + PLAYER_EYE_HEIGHT),
                         floorBlock(world.playerZ)) == Block.LAVA;
    }

    private boolean playerTouchesLava() {
        float x = world.playerX, y = world.playerY, z = world.playerZ;
        int minX = floorBlock(x - PLAYER_RADIUS), maxX = floorBlock(x + PLAYER_RADIUS);
        int minY = floorBlock(y), maxY = floorBlock(y + PLAYER_HEIGHT - 0.0001f);
        int minZ = floorBlock(z - PLAYER_RADIUS), maxZ = floorBlock(z + PLAYER_RADIUS);
        for (int by = minY; by <= maxY; by++)
            for (int bx = minX; bx <= maxX; bx++)
                for (int bz = minZ; bz <= maxZ; bz++)
                    if (world.get(bx, by, bz) == Block.LAVA) return true;
        return false;
    }

    private boolean playerTouchesFire() {
        float x = world.playerX, y = world.playerY, z = world.playerZ;
        int minX = floorBlock(x - PLAYER_RADIUS), maxX = floorBlock(x + PLAYER_RADIUS);
        int minY = floorBlock(y), maxY = floorBlock(y + PLAYER_HEIGHT - 0.0001f);
        int minZ = floorBlock(z - PLAYER_RADIUS), maxZ = floorBlock(z + PLAYER_RADIUS);
        for (int by = minY; by <= maxY; by++)
            for (int bx = minX; bx <= maxX; bx++)
                for (int bz = minZ; bz <= maxZ; bz++)
                    if (world.get(bx, by, bz) == Block.FIRE) return true;
        return false;
    }

    /** Fire lasts 300 ticks after contact and deals one health point every 20 ticks. */
    private void tickPlayerFire() {
        if (playerTouchesFire()) {
            if (playerFireTicks <= 0) playerBurnDamageTicks = 20;
            playerFireTicks = 300;
        }
        if (playerFireTicks <= 0) return;
        playerFireTicks--;
        if (--playerBurnDamageTicks <= 0) {
            playerBurnDamageTicks = 20;
            damagePlayer(2);
        }
    }

    /** Lava leaves a longer, more dangerous burn than ordinary fire. */
    private void tickPlayerLavaBurn() {
        boolean touchingLava = playerTouchesLava() ||
                playerPhysics.isInLava(world);
        if (touchingLava) {
            if (playerLavaBurnTicks <= 0) playerLavaDamageTicks = 20;
            playerLavaBurnTicks = 300;
        }
        if (playerLavaBurnTicks <= 0) return;
        playerLavaBurnTicks--;
        if (--playerLavaDamageTicks <= 0) {
            playerLavaDamageTicks = 20;
            damagePlayer(4);
        }
    }

    private void damagePlayer(int amount) {
        if (world == null || world.mode != 0 || world.health <= 0) return;
        if (world.difficulty == VoxelWorld.DIFFICULTY_PEACEFUL) amount /= 2;
        if (amount <= 0) return;
        int armor = totalArmorPoints();
        if (armor > 0) amount = Math.max(1, (amount * (25 - armor) + 24) / 25);
        world.health -= amount;
        if (world.health < 0) world.health = 0;
        hurtTicks = 10;
        if (world.health == 0) enterGameOver();
    }

    /** Matches Indev's hurt camera pulse, with a 14 degree roll. */
    private float hurtCameraRoll() {
        if (hurtTicks <= 0) return 0.0f;
        float progress = hurtTicks / 10.0f;
        float squared = progress * progress;
        return (float)Math.sin(squared * squared * Math.PI) * 14.0f;
    }

    private void respawn() {
        if (world == null) return;
        if (!tryRespawnAtBed()) {
            world.playerX = VoxelWorld.WIDTH / 2 + 0.5f;
            world.playerZ = VoxelWorld.DEPTH / 2 + 0.5f;
            world.playerY = world.surfaceY(VoxelWorld.WIDTH / 2, VoxelWorld.DEPTH / 2) + 1.0f;
        }
        world.health = 20;
        playerPhysics.reset();
        airTicks = MAX_AIR;
        hurtTicks = 0;
        cactusDamageCooldown = 0;
        netherLavaDamageCooldown = 0;
        playerFireTicks = 0;
        playerBurnDamageTicks = 20;
        playerLavaBurnTicks = 0;
        playerLavaDamageTicks = 20;
        sleepingInBed = false;
        ridingBoat = false;
        ridingMinecart = false;
        sprinting = false;
        jumpHeld = false;
        clearKeys();
        if (renderer != null) renderer.updateCamera(world, cameraPitch);
    }

    private boolean tryRespawnAtBed() {
        if (!hasBedSpawn || world == null || bedSpawnDimension != world.dimensionId) return false;
        int x = bedSpawnX, y = bedSpawnY, z = bedSpawnZ, facing = bedSpawnFacing;
        int hx = x + (facing == 1 ? -1 : (facing == 3 ? 1 : 0));
        int hz = z + (facing == 0 ? 1 : (facing == 2 ? -1 : 0));
        int footMeta = world.metadataAt(x, y, z);
        int headMeta = world.metadataAt(hx, y, hz);
        if (world.get(x, y, z) != Block.WOOL || !Block.isBedMeta(footMeta) ||
                Block.isBedHead(footMeta) || Block.bedFacing(footMeta) != facing ||
                world.get(hx, y, hz) != Block.WOOL || !Block.isBedMeta(headMeta) ||
                !Block.isBedHead(headMeta) || Block.bedFacing(headMeta) != facing) return false;

        int fx = facing == 1 ? -1 : (facing == 3 ? 1 : 0);
        int fz = facing == 0 ? 1 : (facing == 2 ? -1 : 0);
        int sx = facing == 0 ? -1 : (facing == 2 ? 1 : 0);
        int sz = facing == 1 ? -1 : (facing == 3 ? 1 : 0);
        int[] exitX = new int[] { x + sx, x - sx, x - fx, x + fx };
        int[] exitZ = new int[] { z + sz, z - sz, z - fz, z + fz };
        for (int i = 0; i < exitX.length; i++) {
            int ex = exitX[i], ez = exitZ[i];
            byte floor = world.get(ex, y - 1, ez);
            byte feet = world.get(ex, y, ez);
            byte head = world.get(ex, y + 1, ez);
            if (Block.solid(floor) && !Block.solid(feet) && !Block.solid(head) &&
                    !Block.isFluid(feet) && !Block.isFluid(head)) {
                world.playerX = ex + 0.5f;
                world.playerY = y;
                world.playerZ = ez + 0.5f;
                world.yaw = facing * 90.0f;
                return true;
            }
        }
        return false;
    }

    private String bedSpawnStoreName() {
        String base = world == null || world.saveStoreName == null ? "mecraft-save" : world.saveStoreName;
        return "mcbs" + Integer.toHexString(base.hashCode());
    }

    private void saveBedSpawn() {
        if (world == null || world.saveStoreName == null || !hasBedSpawn) return;
        RecordStore rs = null;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(32);
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(0x4D434253);
            out.writeInt(bedSpawnX); out.writeInt(bedSpawnY); out.writeInt(bedSpawnZ);
            out.writeInt(bedSpawnFacing); out.writeInt(bedSpawnDimension);
            out.flush();
            byte[] data = bytes.toByteArray();
            rs = RecordStore.openRecordStore(bedSpawnStoreName(), true);
            if (rs.getNumRecords() == 0) rs.addRecord(data, 0, data.length);
            else rs.setRecord(1, data, 0, data.length);
            out.close();
        } catch (Exception ignored) { }
        finally { if (rs != null) try { rs.closeRecordStore(); } catch (Exception ignored) { } }
    }

    private void loadBedSpawn() {
        hasBedSpawn = false;
        if (world == null || world.saveStoreName == null) return;
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(bedSpawnStoreName(), false);
            if (rs.getNumRecords() > 0) {
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(rs.getRecord(1)));
                if (in.readInt() == 0x4D434253) {
                    int x = in.readInt(), y = in.readInt(), z = in.readInt();
                    int facing = in.readInt(), dimension = in.readInt();
                    if (y > 0 && y < VoxelWorld.HEIGHT && facing >= 0 && facing <= 3 &&
                            dimension >= 0 && dimension < VoxelWorld.DIMENSION_COUNT) {
                        bedSpawnX = x; bedSpawnY = y; bedSpawnZ = z;
                        bedSpawnFacing = facing; bedSpawnDimension = dimension;
                        hasBedSpawn = true;
                    }
                }
                in.close();
            }
        } catch (Exception ignored) { }
        finally { if (rs != null) try { rs.closeRecordStore(); } catch (Exception ignored) { } }
    }

    private void dropInventoryOnDeath() {
        if (world == null || world.mode != 0 || renderer == null) return;
        if (!loadPlayerInventorySlots()) buildPlayerInventorySlots();
        reconcilePlayerInventorySlots();
        int bx = floorBlock(world.playerX);
        int by = floorBlock(world.playerY + PLAYER_HEIGHT - 0.2f);
        int bz = floorBlock(world.playerZ);
        playerInventoryHeldItem = 0;
        playerInventoryHeldCount = 0;
        for (int id = 1; id < inventory.length; id++) {
            int amount = inventory[id];
            if (amount <= 0) continue;
            if (renderer.spawnDroppedStack(id, amount, bx, by, bz)) {
                inventory[id] = 0;
                for (int slot = 0; slot < PLAYER_INVENTORY_SLOTS; slot++) {
                    if (playerSlotItems[slot] == id) {
                        playerSlotItems[slot] = 0;
                        playerSlotCounts[slot] = 0;
                    }
                }
            }
        }
        for (int armorSlot = 0; armorSlot < equippedArmor.length; armorSlot++) {
            int armorId = equippedArmor[armorSlot];
            if (armorId > 0 && renderer.spawnDroppedStack(armorId, 1, bx, by, bz))
                equippedArmor[armorSlot] = 0;
        }
        reconcilePlayerInventorySlots();
        renderer.refreshDroppedItems();
        copyInventoryToWorld();
    }

    private void enterGameOver() {
        if (state == GAME_OVER) return;
        dropInventoryOnDeath();
        state = GAME_OVER;
        gameOverSelection = 0;
        gameOverTicks = 0;
        clearKeys();
        resetMining();
        repaint();
    }

    private void activateGameOverSelection() {
        if (world == null) return;
        if (gameOverSelection == 0) {
            respawn();
            state = PLAYING;
            saveIfNeeded();
        } else {
            saveIfNeeded();
            closeLanSession();
            renderer = null;
            world = null;
            System.gc();
            state = MENU;
            menuSelection = MENU_SINGLEPLAYER;
            refreshWorldList();
        }
        clearKeys();
        repaint();
    }

    private void startNewWorld(int mode, int size, int type, int difficulty, String name, int seed) {
        if (state == LOADING) return;
        state = LOADING;
        loadingMessage = Language.text("Preparando mundo...");
        clearKeys();
        repaint();
        serviceRepaints();
        final int requestedMode = mode;
        final int requestedSize = size;
        final int requestedType = type;
        final int requestedDifficulty = difficulty;
        final String requestedName = name;
        final int requestedSeed = seed;
        Thread loader = new Thread(new Runnable() {
            public void run() { createNewWorldNow(requestedMode, requestedSize, requestedType, requestedDifficulty, requestedName, requestedSeed); }
        });
        loader.start();
    }

    private void createNewWorldNow(int mode, int size, int type, int difficulty, String name, int seed) {
        long loadingStartedAt = System.currentTimeMillis();
        String stage = "preparando mundo";
        try {
            title = null;
            System.gc();
            if (renderer != null) {
                renderer = null;
                System.gc();
            }
            stage = "generando el terreno";
            loadingMessage = Language.text("Generando terreno...");
            world = new VoxelWorld(seed, mode, size, type);
            armorInventoryLoaded = false;
            playerInventorySlotsInitialized = false;
            lastInventoryMode = -1;
            for (int armorSlot = 0; armorSlot < equippedArmor.length; armorSlot++) equippedArmor[armorSlot] = 0;
            world.difficulty = difficulty < VoxelWorld.DIFFICULTY_PEACEFUL || difficulty > VoxelWorld.DIFFICULTY_HARD ? VoxelWorld.DIFFICULTY_NORMAL : difficulty;
            stage = "inicializando inventario y posición";
            world.worldName = name == null || name.trim().length() == 0 ? "Mundo" : name.trim();
            // Nether access is reached through a wool portal in the normal world.
            world.saveStoreName = VoxelWorld.nextWorldStoreName();
            hasBedSpawn = false;
            copyHotbarFromWorld();
            playerPhysics.reset();
            flying = false;
            hasJumpTap = false;
            sprinting = false;
            sprintToggleTimer = 0;
            airTicks = MAX_AIR;
            hurtTicks = 0;
            cactusDamageCooldown = 0;
            netherLavaDamageCooldown = 0;
            playerFireTicks = 0;
            playerBurnDamageTicks = 20;
            resetInventory(mode);
            copyInventoryToWorld();
            // A brand-new Survival world must start with genuinely empty
            // player slots. Do not inherit slot arrays or armor from the
            // previously opened world, and persist that empty state now.
            if (mode == 0) {
                for (int slot = 0; slot < PLAYER_INVENTORY_SLOTS; slot++) {
                    playerSlotItems[slot] = 0;
                    playerSlotCounts[slot] = 0;
                }
                for (int id = 0; id < playerInventoryOverflow.length; id++)
                    playerInventoryOverflow[id] = 0;
                for (int armorSlot = 0; armorSlot < equippedArmor.length; armorSlot++)
                    equippedArmor[armorSlot] = 0;
                playerInventorySlotsInitialized = true;
                armorInventoryLoaded = true;
                }
            stage = "guardando el mundo recién creado";
            loadingMessage = Language.text("Guardando mundo...");
            world.save();
            stage = "cargando /mecraft/textures.png y creando escena M3G";
            ridingBoat = false;
            ridingMinecart = false;
            renderer = new ChunkRenderer(getWidth(), getHeight());
            renderer.setPlayerSkinIndex(selectedPlayerSkin);
            renderer.setRenderDistance(renderDistance);
            renderer.setLightingEnabled(lightingEnabled);
            stage = "configurando cámara M3G";
            renderer.updateCamera(world, cameraPitch);
            stage = "construyendo sectores visibles M3G";
            loadingMessage = Language.text("Construyendo chunks visibles...");
            renderer.sync(world);
            waitForMinimumLoadingTime(loadingStartedAt, 5000L);
            state = PLAYING;
            repaint();
        } catch (OutOfMemoryError exhausted) {
            showError("No hay memoria suficiente para crear el mundo. Libera memoria y vuelve a intentarlo.");
        } catch (Throwable problem) {
            if ("generando el terreno".equals(stage)) {
                stage = VoxelWorld.getGenerationDiagnosticStage();
            }
            showDiagnostic(stage, problem);
        }
    }

    private void waitForMinimumLoadingTime(long startedAt, long minimumMillis) {
        long remaining = minimumMillis - (System.currentTimeMillis() - startedAt);
        if (remaining <= 0L) return;
        try {
            Thread.sleep(remaining);
        } catch (InterruptedException ignored) {
        }
    }

    private void openSavedWorld(final VoxelWorld.SavedWorld savedWorld) {
        if (state == LOADING) return;
        state = LOADING;
        loadingMessage = Language.text("Cargando mundo guardado...");
        clearKeys();
        repaint();
        serviceRepaints();
        Thread loader = new Thread(new Runnable() {
            public void run() { loadSavedWorldNow(savedWorld); }
        });
        loader.start();
    }

    private void loadSavedWorldNow(VoxelWorld.SavedWorld savedWorld) {
        title = null;
        System.gc();
        VoxelWorld saved = VoxelWorld.load(savedWorld.storeName);
        if (saved == null) {
            showError("No se pudo cargar el mundo guardado.");
            return;
        }
        String stage = "restaurando partida guardada";
        try {
            if (renderer != null) { renderer = null; System.gc(); }
            world = saved;
            armorInventoryLoaded = false;
            playerInventorySlotsInitialized = false;
            lastInventoryMode = -1;
            for (int armorSlot = 0; armorSlot < equippedArmor.length; armorSlot++) equippedArmor[armorSlot] = 0;
            loadBedSpawn();
            world.health = clamp(world.health, 0, 20);
            playerPhysics.reset();
            flying = false;
            hasJumpTap = false;
            sprinting = false;
            sprintToggleTimer = 0;
            airTicks = MAX_AIR;
            hurtTicks = 0;
            cactusDamageCooldown = 0;
            netherLavaDamageCooldown = 0;
            playerFireTicks = 0;
            playerBurnDamageTicks = 20;
            copyHotbarFromWorld();
            resetInventory(world.mode);
            for (int i = 0; i < inventory.length; i++) inventory[i] = world.inventory[i];
            // Apply the saved Survival slot record before exposing the inventory.
            ensurePlayerInventorySlotsInitialized();
            world.selectedSlot = clamp(world.selectedSlot, 0, hotbar.length - 1);
            stage = "cargando /mecraft/textures.png y creando escena M3G";
            renderer = new ChunkRenderer(getWidth(), getHeight());
            renderer.setPlayerSkinIndex(selectedPlayerSkin);
            renderer.setRenderDistance(renderDistance);
            renderer.setLightingEnabled(lightingEnabled);
            stage = "configurando cámara M3G";
            renderer.updateCamera(world, cameraPitch);
            stage = "construyendo sectores visibles M3G";
            renderer.sync(world);
            state = world.mode == 0 && world.health <= 0 ? GAME_OVER : PLAYING;
            if (state == GAME_OVER) {
                gameOverSelection = 0;
                gameOverTicks = 0;
            }
        } catch (OutOfMemoryError exhausted) {
            showError("No hay memoria suficiente para cargar el mundo guardado.");
        } catch (Throwable problem) {
            showDiagnostic(stage, problem);
        }
    }

    private void handleInventoryModeChange() {
        if (world == null) return;
        int currentMode = world.mode;
        if (lastInventoryMode < 0) {
            lastInventoryMode = currentMode;
            return;
        }
        if (lastInventoryMode == 1 && currentMode == 0) {
            ensurePlayerInventorySlotsInitialized();
            // Creative -> Survival: retain only the nine quickbar slots.
            for (int i = 0; i < 27; i++) {
                playerSlotItems[i] = 0;
                playerSlotCounts[i] = 0;
            }
            for (int id = 0; id < inventory.length; id++) inventory[id] = 0;
            for (int i = 0; i < 9; i++) {
                int id = playerSlotItems[27 + i];
                int count = playerSlotCounts[27 + i];
                if (id > 0 && id < inventory.length && count > 0)
                    inventory[id] += count;
                hotbar[i] = id;
            }
            for (int id = 0; id < playerInventoryOverflow.length; id++)
                playerInventoryOverflow[id] = 0;
            world.selectedSlot = clamp(world.selectedSlot, 0, 8);
            copyInventoryToWorld();
            requestAutosave();
        }
        lastInventoryMode = currentMode;
    }

    private void resetInventory(int mode) {
        for (int i = 0; i < inventory.length; i++) {
            inventory[i] = mode == 1 ? ItemCatalog.maxStack(i) : 0;
        }
    }

    private void showError(String message) {
        errorMessage = Language.text(message);
        diagnosticError = false;
        diagnosticScroll = 0;
        state = ERROR;
    }

    private void showDiagnostic(String stage, Throwable problem) {
        String message = problem.getMessage();
        if (message == null || message.length() == 0) message = "(sin mensaje)";
        String m3gVersion = readProperty("microedition.m3g.version");
        String requiredProfile = readAppProperty("MicroEdition-Profile");
        String runtimeProfiles = readProperty("microedition.profiles");
        String requiredConfig = readAppProperty("MicroEdition-Configuration");
        String runtimeConfig = readProperty("microedition.configuration");
        errorMessage = Language.text("Etapa") + ": " + Language.text(stage) + " | " +
                       Language.text("Tipo") + ": " + problem.getClass().getName() +
                       " | " + Language.text("Mensaje") + ": " + Language.text(message) +
                       " | M3G runtime: " + m3gVersion +
                       " | " + Language.text("Perfil solicitado por la app (JAD): ") + requiredProfile +
                       " | " + Language.text("Perfiles que soporta el emulador: ") + runtimeProfiles +
                       " | " + Language.text("Config solicitada (JAD): ") + requiredConfig +
                       " | " + Language.text("Config que soporta el emulador: ") + runtimeConfig;
        diagnosticError = true;
        diagnosticScroll = 0;
        state = ERROR;
    }

    private String readProperty(String name) {
        try {
            String value = System.getProperty(name);
            return value == null ? "no informado" : value;
        } catch (Throwable ignored) {
            return "no disponible";
        }
    }

    private String readAppProperty(String name) {
        try {
            String value = app.getAppProperty(name);
            return value == null ? "no informado" : value;
        } catch (Throwable ignored) {
            return "no disponible";
        }
    }

    private void copyInventoryToWorld() {
        if (world == null) return;
        for (int i = 0; i < inventory.length; i++) world.inventory[i] = inventory[i];
        for (int i = 0; i < hotbar.length; i++) world.hotbar[i] = hotbar[i];
    }

    private void copyHotbarFromWorld() {
        if (world == null) return;
        for (int i = 0; i < hotbar.length; i++) {
            int id = world.hotbar[i];
            hotbar[i] = id < Block.AIR || id >= ItemCatalog.COUNT ?
                    DEFAULT_HOTBAR[i] : id;
        }
    }

    private void requestAutosave() {
        autosavePending = true;
    }

    /**
     * Synchronizes transient UI inventory state into the live world object.
     * This method deliberately performs no RecordStore writes.
     */
    private void saveIfNeeded() {
        if (state == SURVIVAL_INVENTORY) closeSurvivalInventory();
        if (state == CHEST_INVENTORY) saveChestContents();
        if (state == FURNACE_INVENTORY) saveFurnaceContents();
        if (world != null && state != MENU && state != ERROR)
            copyInventoryToWorld();
    }

    /**
     * The only normal gameplay persistence point: invoked by explicit
     * Save and Exit actions. The armor/inventory sidecar is written first.
     */
    private boolean saveWorldAndPlayerData() {
        if (world == null || state == MENU || state == ERROR) return false;
        if (state == SURVIVAL_INVENTORY) closeSurvivalInventory();
        if (state == CHEST_INVENTORY) saveChestContents();
        if (state == FURNACE_INVENTORY) saveFurnaceContents();
        ensurePlayerInventorySlotsInitialized();
        reconcilePlayerInventorySlots();
        copyInventoryToWorld();
        if (!savePlayerInventorySlots()) {
            showError("No se pudo guardar el inventario y la armadura. Inténtalo de nuevo.");
            return false;
        }
        world.save();
        autosaveWorld = world;
        autosavePending = false;
        nextAutosaveAt = 0L;
        refreshWorldList();
        return true;
    }

    private void refreshWorldList() {
        savedWorlds = VoxelWorld.listWorlds();
    }

    private void mineTarget() {
        if (world != null) {
            ensureLookRay();
            int mobHit = renderer.hitMob(world, (float)lookRayX, (float)lookRayY,
                    (float)lookRayZ, heldAttackDamage());
            if (mobHit >= 0) {
                if (mobHit > 0) onMobHit(mobHit);
                return;
            }
            renderer.swingHand();
            advanceMining(trace(5.0f));
        }
    }

    private int heldAttackDamage() {
        int item = hotbar[world.selectedSlot];
        if (!ItemCatalog.isTool(item) || ItemCatalog.kind(item) != ItemCatalog.SWORD) return 1;
        int tier = ItemCatalog.tier(item);
        // Indev swords deal 4 base damage plus their material bonus; gold uses wood's bonus.
        return 4 + (tier == ItemCatalog.GOLD ? 0 : tier);
    }

    private void onMobHit() {
        renderer.swingHand();
        int item = hotbar[world.selectedSlot];
        if (ItemCatalog.isTool(item) && ItemCatalog.kind(item) == ItemCatalog.SWORD)
            damageTool(item, 1);
    }

    private void onMobHit(int hitType) {
        onMobHit();
        if (hitType == 2) {
            playerPhysics.addExplosionImpulse(-((float)lookRayX) * 0.38f, 0.16f,
                    -((float)lookRayZ) * 0.38f);
            copyInventoryToWorld();
            requestAutosave();
        }
    }

    private void updateMining() {
        if (world == null) return;
        ensureLookRay();
        int mobHit = renderer.hitMob(world, (float)lookRayX, (float)lookRayY,
                (float)lookRayZ, heldAttackDamage());
        if (mobHit >= 0) {
            if (mobHit > 0) onMobHit(mobHit);
            resetMining();
            return;
        }
        if (miningHitWait > 0) {
            miningHitWait--;
            // A hit cooldown is not active block mining. Never leave the arm
            // looping or a stale crack overlay visible during this pause.
            renderer.setHandLooping(false);
            renderer.setMiningCracks(-1, -1, -1, 0, 0, 0, -1);
            return;
        }
        MinecartEntity cart = renderer.minecart();
        if (cart != null && cart.alive && minecartInCrosshair(cart)) {
            // The minecart is a complete target: attack breaks the entity, not
            // the rail or block behind it, and drops one minecart item.
            cart.alive = false;
            renderer.spawnDroppedItem(ItemCatalog.MINECART,
                    floorBlock(cart.x), floorBlock(cart.y), floorBlock(cart.z));
            renderer.swingHand();
            miningHitWait = 6;
            resetMining();
            requestAutosave();
            return;
        }
        BoatEntity boat = renderer.boat();
        if (boat != null && boat.alive && boatInCrosshair(boat)) {
            boat.damage(heldAttackDamage());
            onMobHit();
            miningHitWait = 6;
            resetMining();
            return;
        }
        advanceMining(trace(5.0f));
        renderer.setHandLooping(miningX >= 0);
        if (miningX >= 0) {
            int stage = (int)(miningDamage * 10.0f);
            if (stage > 9) stage = 9;
            renderer.setMiningCracks(miningX, miningY, miningZ, miningFaceX, miningFaceY, miningFaceZ, stage);
        } else renderer.setMiningCracks(-1, -1, -1, 0, 0, 0, -1);
    }

    /** Ray-pick the full minecart bounds, stopping when a solid block occludes it. */
    private boolean minecartInCrosshair(MinecartEntity cart) {
        if (world == null || cart == null || !cart.alive) return false;
        ensureLookRay();
        float ox = world.playerX, oy = world.playerY + PLAYER_EYE_HEIGHT, oz = world.playerZ;
        double rx = lookRayX, ry = lookRayY, rz = lookRayZ;
        for (float d = 0.20f; d <= 5.0f; d += 0.05f) {
            float px = ox + (float)(rx * d);
            float py = oy + (float)(ry * d);
            float pz = oz + (float)(rz * d);
            if (px >= cart.x - 0.68f && px <= cart.x + 0.68f &&
                    py >= cart.y - 0.32f && py <= cart.y + 0.42f &&
                    pz >= cart.z - 0.68f && pz <= cart.z + 0.68f) return true;
            byte block = world.get(floorBlock(px), floorBlock(py), floorBlock(pz));
            if (block != Block.AIR && !Block.isFluid(block)) return false;
        }
        return false;
    }

    private boolean boatInCrosshair(BoatEntity boat) {
        ensureLookRay();
        float ox = world.playerX, oy = world.playerY + PLAYER_EYE_HEIGHT, oz = world.playerZ;
        float dx = boat.x - ox, dy = boat.y - oy, dz = boat.z - oz;
        double rx = lookRayX, ry = lookRayY, rz = lookRayZ;
        double along = dx * rx + dy * ry + dz * rz;
        if (along < 0.0 || along > 5.0) return false;
        double ex = dx - rx * along, ey = dy - ry * along, ez = dz - rz * along;
        return ex * ex + ey * ey + ez * ez < 1.8 * 1.8;
    }

    private void advanceMining(int[] target) {
        if (target == null) { resetMining(); return; }
        int x = target[0], y = target[1], z = target[2];
        byte id = world.get(x, y, z);
        if (id == Block.AIR || id == Block.BEDROCK || Block.isFluid(id)) { resetMining(); return; }
        // Indev TNT is primed by the attack; it never drops or breaks as a
        // regular block. Replace it with the fuse entity immediately.
        if (id == Block.TNT) {
            if (!world.set(x, y, z, Block.AIR)) {
                miningDamage = 0.99f;
                return;
            }
            // The entity pool is bounded. If it is full, restore the TNT block
            // instead of silently deleting it without starting a fuse.
            if (!renderer.spawnPrimedTnt(x, y, z, 80)) {
                world.set(x, y, z, Block.TNT);
                renderer.syncEditedBlock(world, x, y, z);
                miningDamage = 0.99f;
                return;
            }
            renderer.swingHand();
            renderer.syncEditedBlock(world, x, y, z);
            resetMining();
            miningHitWait = 5;
            return;
        }
        if (id == Block.CHEST) {
            loadChestContents(x, y, z);
            for (int i = 0; i < chestItems.length; i++) {
                int item = chestItems[i], amount = chestCounts[i];
                if (item > 0 && amount > 0) {
                    int room = Math.max(0, 64 - inventory[item]);
                    int moved = Math.min(room, amount);
                    inventory[item] += moved;
                    // Overflow still appears in the world as a dropped stack.
                    if (amount > moved) renderer.spawnDroppedItem(item, x, y, z);
                }
            }
            copyInventoryToWorld();
            clearChestContents();
        }
        if (Block.isDoor(id)) {
            int meta = world.doorMetadata(x, y, z);
            int lowerY = (meta & 8) != 0 ? y - 1 : y;
            int drop = Block.dropId(id);
            if (!world.removeDoor(x, y, z)) {
                miningDamage = 0.99f;
                return;
            }
            if (world.mode == 0)
                renderer.spawnDroppedItem(drop, x, lowerY, z);
            renderer.swingHand();
            if (world.mode == 0)
                damageTool(hotbar[world.selectedSlot],
                        ItemCatalog.durabilityCost(hotbar[world.selectedSlot]));
            renderer.syncEditedBlock(world, x, lowerY, z);
            // The shared 24-slot particle pool keeps door debris bounded too.
            renderer.spawnBlockDestroy(x, lowerY, z, Block.sideTile(id));
            resetMining();
            miningHitWait = 5;
            return;
        }
        if (x != miningX || y != miningY || z != miningZ) {
            miningX = x; miningY = y; miningZ = z; miningDamage = 0.0f;
            miningFaceX = target[3]; miningFaceY = target[4]; miningFaceZ = target[5];
            renderer.setHandLooping(true);
            return;
        }

        // The player can keep the same block targeted while moving the
        // crosshair across its faces. Refresh the face every tick: otherwise
        // the crack quad can remain on the hidden/back face and seem to vanish
        // in particular areas or viewing angles.
        miningFaceX = target[3];
        miningFaceY = target[4];
        miningFaceZ = target[5];
        boolean grounded = playerPhysics.isOnGround();
        boolean submerged = playerPhysics.isInLiquid(world);
        if (world.mode == 1) miningDamage = 1.0f;
        else miningDamage += Block.breakStrength(id, grounded, submerged, hotbar[world.selectedSlot]);
        if (miningDamage >= 1.0f) {
            int heldItem = hotbar[world.selectedSlot];
            int blockMeta = world.metadataAt(x, y, z);
            if (id == Block.WOOL && Block.isBedMeta(blockMeta)) {
                breakBed(x, y, z, blockMeta);
                if (world.mode == 0)
                    damageTool(heldItem, ItemCatalog.durabilityCost(heldItem));
                resetMining(); miningHitWait = 5; return;
            }
            boolean canHarvest = Block.canHarvest(id, heldItem);
            int dropId = world.dropItemId(x, y, z);
            int dropCount = Block.isSlab(id) &&
                    (world.metadataAt(x, y, z) & 3) == Block.SLAB_DOUBLE ? 2 : 1;
            if (!world.set(x, y, z, Block.AIR)) {
                miningDamage = 0.99f;
                return;
            }
            if (world.mode == 0 && Block.dropsItem(id) && canHarvest) {
                for (int drop = 0; drop < dropCount; drop++)
                    renderer.spawnDroppedItem(dropId, x, y, z);
            }
            renderer.swingHand();
            if (y + 1 < VoxelWorld.HEIGHT) {
                byte above = world.get(x, y + 1, z);
                // Flowers are attached to the block below: breaking their support
                // removes them too and drops the flower item in survival.
                if (above == Block.RED_FLOWER || above == Block.YELLOW_FLOWER) {
                    if (world.set(x, y + 1, z, Block.AIR)) {
                        if (world.mode == 0)
                            renderer.spawnDroppedItem(Block.dropId(above), x, y + 1, z);
                        renderer.spawnBlockDestroy(x, y + 1, z, Block.sideTile(above));
                    }
                } else if (above == Block.FIRE) {
                    // Fire simply vanishes when its support is removed: no drops,
                    // particles, or extra break effects.
                    world.set(x, y + 1, z, Block.AIR);
                } else if (Block.isDoor(above) && !Block.solid(world.get(x, y, z))) {
                    if (world.mode == 0) renderer.spawnDroppedItem(Block.dropId(above), x, y + 1, z);
                    world.removeDoor(x, y + 1, z);
                }
            }
            if (world.mode == 0 && id != Block.FIRE)
                damageTool(heldItem, ItemCatalog.durabilityCost(heldItem));
            // Prioritize the edited chunk so the terrain change is visible as soon as
            // its bounded mesh build completes; unrelated chunks remain incremental.
            renderer.syncEditedBlock(world, x, y, z);
            // Four atlas fragments from the fixed shared pool. Use the block's
            // top face so special blocks (End Stone, grass, logs, etc.) keep
            // their own texture instead of a generic dirt particle.
            if (id != Block.FIRE && id != Block.END_PORTAL_FRAME &&
                    id != Block.END_PORTAL)
                renderer.spawnBlockDestroy(x, y, z, Block.faceTile(id, 0));
            resetMining();
            miningHitWait = 5;
        }
    }

    private void resetMining() {
        miningX = miningY = miningZ = -1;
        miningFaceX = miningFaceY = miningFaceZ = 0;
        miningDamage = 0.0f;
        if (renderer != null) { renderer.setHandLooping(false); renderer.setMiningCracks(-1, -1, -1, 0, 0, 0, -1); }
    }

    private void cancelMining() {
        keys[1] = false;
        resetMining();
        miningHitWait = 0;
    }

    private void damageTool(int itemId, int amount) {
        if (!ItemCatalog.isTool(itemId) || amount <= 0 || inventory[itemId] <= 0) return;
        world.itemDamage[itemId] += amount;
        // Indev ItemStack breaks only once damage exceeds maxDamage.
        if (world.itemDamage[itemId] > ItemCatalog.maxDamage(itemId)) {
            inventory[itemId] = 0;
            world.itemDamage[itemId] = 0;
            restoreHotbarItem(itemId);
        }
    }

    /** ItemHoe.onItemUse: turn exposed grass/dirt into farmland and wear one use. */
    private void tillSoil(int x, int y, int z, int hoe) {
        if (y <= 0 || y >= VoxelWorld.HEIGHT - 1) return;
        byte soil = world.get(x, y, z);
        if ((soil != Block.GRASS && soil != Block.DIRT) || Block.solid(world.get(x, y + 1, z))) return;
        if (!world.set(x, y, z, Block.FARMLAND)) return;
        renderer.syncEditedBlock(world, x, y, z);
        damageTool(hoe, 1);
        if (soil == Block.GRASS && (nextRandom() & 7) == 0 && inventory[ItemCatalog.SEEDS] < 64)
            inventory[ItemCatalog.SEEDS]++;
        renderer.swingHand();
        copyInventoryToWorld();
    }

    private int nextRandom() {
        randomSeed = randomSeed * 1664525 + 1013904223;
        return randomSeed >>> 1;
    }

    private void placeBlock() {
        if (world == null) return;
        int[] target = trace(5.0f);
        byte targetBlock = target == null ? Block.AIR : world.get(target[0], target[1], target[2]);
        if (targetBlock == Block.WOOL && Block.isBedMeta(world.metadataAt(target[0], target[1], target[2]))) {
            int bedMeta = world.metadataAt(target[0], target[1], target[2]);
            if (world.isNight()) enterBed(target[0], target[1], target[2], bedMeta);
            return;
        }
        if (targetBlock == Block.CRAFTING_TABLE) {
            openCrafting(true);
            return;
        }
        if (targetBlock == Block.CHEST) {
            openChest(target[0], target[1], target[2]);
            return;
        }
        if (targetBlock == Block.FURNACE) {
            openFurnace(target[0], target[1], target[2]);
            return;
        }
        if (Block.isDoor(targetBlock)) {
            byte targetedDoor = targetBlock;
            if (targetedDoor == Block.IRON_DOOR) {
                int meta = world.doorMetadata(target[0], target[1], target[2]);
                int lowerY = (meta & 8) != 0 ? target[1] - 1 : target[1];
                if (pendingIronDoorTicks > 0 && pendingIronDoorX == target[0] &&
                    pendingIronDoorY == lowerY && pendingIronDoorZ == target[2]) {
                    pendingIronDoorTicks = 0;
                    pendingIronDoorX = Integer.MIN_VALUE;
                    if (world.toggleDoor(target[0], target[1], target[2])) {
                        renderer.swingHand();
                        renderer.syncEditedBlock(world, target[0], lowerY, target[2]);
                    }
                } else {
                    pendingIronDoorX = target[0]; pendingIronDoorY = lowerY;
                    pendingIronDoorZ = target[2]; pendingIronDoorTicks = 12;
                }
            } else if (world.toggleDoor(target[0], target[1], target[2])) {
                pendingIronDoorTicks = 0;
                pendingIronDoorX = Integer.MIN_VALUE;
                renderer.swingHand();
                int meta = world.doorMetadata(target[0], target[1], target[2]);
                renderer.syncEditedBlock(world, target[0],
                        (meta & 8) != 0 ? target[1] - 1 : target[1], target[2]);
            }
            return;
        }
        int selectedItem = hotbar[world.selectedSlot];
        if (selectedItem == ItemCatalog.BED) { placeBed(target); return; }
        boolean coloredWool = ItemCatalog.isColoredWool(selectedItem);
        // A click on the open half of a matching slab completes its double form.
        if (target != null && Block.isSlab((byte)selectedItem) &&
                targetBlock == (byte)selectedItem) {
            int existingMeta = world.metadataAt(target[0], target[1], target[2]) & 3;
            boolean existingTopHalf = existingMeta == Block.SLAB_TOP;
            boolean oppositeHalf = target[4] == 1 && !existingTopHalf ||
                    target[4] == -1 && existingTopHalf ||
                    target[4] == 0 && ((traceHitY > target[1] + 0.5f) != existingTopHalf);
            if (existingMeta != Block.SLAB_DOUBLE && oppositeHalf) {
                if (world.mode == 0 && inventory[selectedItem] <= 0) return;
                if (world.setBlockState(target[0], target[1], target[2],
                        (byte)selectedItem, Block.SLAB_DOUBLE)) {
                    renderer.syncEditedBlock(world, target[0], target[1], target[2]);
                    renderer.swingHand();
                    if (world.mode == 0) {
                        inventory[selectedItem]--;
                        if (inventory[selectedItem] == 0) restoreHotbarItem(selectedItem);
                    }
                }
                return;
            }
        }
        if (target == null || target[3] == Integer.MIN_VALUE) {
            // Rails can be laid directly beneath the player, as in Alpha:
            // use the block underfoot as the support when the ray misses.
            if (selectedItem != Block.RAIL) return;
            int railX = (int)Math.floor(world.playerX);
            int railY = (int)Math.floor(world.playerY);
            int railZ = (int)Math.floor(world.playerZ);
            if (railY <= 0 || railY >= VoxelWorld.HEIGHT ||
                    !Block.solid(world.get(railX, railY - 1, railZ)) ||
                    !Block.replaceable(world.get(railX, railY, railZ))) return;
            target = new int[] { railX, railY - 1, railZ, 0, 1, 0 };
        }
        if (ItemCatalog.isTool(selectedItem) && ItemCatalog.kind(selectedItem) == ItemCatalog.HOE) {
            tillSoil(target[0], target[1], target[2], selectedItem);
            return;
        }
        if (selectedItem == Block.AIR ||
            selectedItem >= Block.COUNT && selectedItem != ItemCatalog.IRON_DOOR && !coloredWool) return;
        int block = coloredWool ? Block.WOOL : selectedItem;
        int x = target[0] + target[3];
        int y = target[1] + target[4];
        int z = target[2] + target[5];
        if (y <= 0 || y >= VoxelWorld.HEIGHT) return;
        if (selectedItem == Block.DOOR || selectedItem == ItemCatalog.IRON_DOOR) {
            // Both door items place a two-cell door on the upper face of support.
            int doorItem = selectedItem;
            byte doorBlock = selectedItem == ItemCatalog.IRON_DOOR ?
                    Block.IRON_DOOR : Block.DOOR;
            if (target[4] != 1 || world.mode == 0 && inventory[doorItem] <= 0) return;
            int doorY = target[1] + 1;
            int orientation = doorOrientation(x, doorY, z);
            float px = world.playerX, py = world.playerY, pz = world.playerZ;
            if (x + 1.0f > px - PLAYER_RADIUS && x < px + PLAYER_RADIUS &&
                z + 1.0f > pz - PLAYER_RADIUS && z < pz + PLAYER_RADIUS &&
                doorY + 2.0f > py && doorY < py + PLAYER_HEIGHT) return;
            if (!world.placeDoor(x, doorY, z, orientation, doorBlock)) return;
            renderer.syncEditedBlock(world, x, doorY, z);
            renderer.swingHand();
            if (world.mode == 0) {
                inventory[doorItem]--;
                if (inventory[doorItem] == 0) restoreHotbarItem(doorItem);
            }
            return;
        }
        if (block == Block.TORCH) {
            // Floor torches stand on the top face; side clicks attach to that
            // exact wall face and store the direction for the leaning model.
            boolean topFace = target[3] == 0 && target[4] == 1 && target[5] == 0;
            boolean sideFace = target[4] == 0 &&
                    (Math.abs(target[3]) + Math.abs(target[5]) == 1);
            if (!topFace && !sideFace) return;
            if (!Block.solid(world.get(target[0], target[1], target[2]))) return;
        }
        // Alpha rails are non-solid flat pieces and require a solid block beneath them.
        if (block == Block.RAIL && !Block.solid(world.get(x, y - 1, z))) return;
        if (!canPlaceAlphaPlant((byte)block, x, y, z)) return;
        float px = world.playerX, py = world.playerY, pz = world.playerZ;
        if (block != Block.RAIL && !Block.isFlower((byte)block)) {
            if (Block.isPartial((byte)block)) {
                int placementMeta = placementMetadata((byte)block, target, x, y, z);
                if (Block.intersectsPlayer((byte)block, placementMeta, x, y, z,
                        px, py, pz, PLAYER_RADIUS, PLAYER_HEIGHT)) return;
            } else if (x + 1.0f > px - PLAYER_RADIUS && x < px + PLAYER_RADIUS &&
                    z + 1.0f > pz - PLAYER_RADIUS && z < pz + PLAYER_RADIUS &&
                    y + 1.0f > py && y < py + PLAYER_HEIGHT) return;
        }
        if (world.mode == 0 && inventory[selectedItem] <= 0) return;
        if (!Block.replaceable(world.get(x, y, z))) return;
        int placementMeta = Block.isPartial((byte)block) ?
                placementMetadata((byte)block, target, x, y, z) :
                (block == Block.TORCH ? torchPlacementMetadata(target) : 0);
        boolean placed = coloredWool ? world.setWool(x, y, z,
                ItemCatalog.woolColor(selectedItem)) :
                (Block.isPartial((byte)block) || block == Block.TORCH ?
                    world.setBlockState(x, y, z, (byte)block, placementMeta) :
                    world.set(x, y, z, (byte)block));
        if (!placed) return;
        if (block == Block.END_PORTAL_FRAME) {
            int facing = (floorBlock(world.yaw * 4.0f / 360.0f + 0.5f) + 2) & 3;
            world.setEndPortalFrameFacing(x, y, z, facing);
        }
        if (block == Block.CHEST) {
            // Match the horizontal direction the player is looking toward.
            int facing = floorBlock((world.yaw + 45.0f) / 90.0f) & 3;
            world.setChestFacing(x, y, z, facing);
        }
        if (block == Block.RAIL) {
            // Alpha 1.2.6 derives rail metadata from connected rails, including
            // corners and uphill/downhill links, then refreshes nearby pieces.
            orientRailNetwork(x, y, z);
        }
        renderer.syncEditedBlock(world, x, y, z);
        renderer.swingHand();
        if (world.mode == 0) {
            inventory[selectedItem]--;
            if (inventory[selectedItem] == 0) restoreHotbarItem(selectedItem);
        }
    }


    private int placementMetadata(byte block, int[] target, int x, int y, int z) {
        boolean upsideDown = target[4] == -1 ||
                (target[4] == 0 && traceHitY > target[1] + 0.5f);
        if (Block.isSlab(block)) return upsideDown ? Block.SLAB_TOP : Block.SLAB_BOTTOM;
        int facing = (2 - floorBlock((world.yaw + 45.0f) / 90.0f)) & 3;
        return facing | (upsideDown ? Block.STAIR_TOP : 0);
    }

    /** Alpha torch metadata: 1-4 are wall mounts, 5 is an upright floor torch. */
    private int torchPlacementMetadata(int[] target) {
        if (target[3] == 1) return 1;
        if (target[3] == -1) return 2;
        if (target[5] == 1) return 3;
        if (target[5] == -1) return 4;
        return 5;
    }

    private boolean railExistsNear(int x, int y, int z) {
        return world.get(x, y, z) == Block.RAIL ||
               world.get(x, y + 1, z) == Block.RAIL ||
               world.get(x, y - 1, z) == Block.RAIL;
    }

    private void orientRailNetwork(int x, int y, int z) {
        orientRailAt(x, y, z);
        orientRailAt(x - 1, y, z);
        orientRailAt(x + 1, y, z);
        orientRailAt(x, y, z - 1);
        orientRailAt(x, y, z + 1);
        orientRailAt(x - 1, y + 1, z);
        orientRailAt(x + 1, y + 1, z);
        orientRailAt(x, y + 1, z - 1);
        orientRailAt(x, y + 1, z + 1);
        orientRailAt(x - 1, y - 1, z);
        orientRailAt(x + 1, y - 1, z);
        orientRailAt(x, y - 1, z - 1);
        orientRailAt(x, y - 1, z + 1);
    }

    /** Compact port of Alpha's MinecartTrackLogic connection/metadata rules. */
    private void orientRailAt(int x, int y, int z) {
        if (world.get(x, y, z) != Block.RAIL) return;
        boolean north = railExistsNear(x, y, z - 1);
        boolean south = railExistsNear(x, y, z + 1);
        boolean west = railExistsNear(x - 1, y, z);
        boolean east = railExistsNear(x + 1, y, z);
        int orientation = -1;
        if ((north || south) && !west && !east) orientation = 0;
        if ((west || east) && !north && !south) orientation = 1;
        if (south && east && !north && !west) orientation = 6;
        if (south && west && !north && !east) orientation = 7;
        if (north && west && !south && !east) orientation = 8;
        if (north && east && !south && !west) orientation = 9;
        if (orientation < 0) {
            if (north || south) orientation = 0;
            if (west || east) orientation = 1;
        }
        if (orientation == 0) {
            if (world.get(x, y + 1, z - 1) == Block.RAIL) orientation = 4;
            if (world.get(x, y + 1, z + 1) == Block.RAIL) orientation = 5;
        } else if (orientation == 1) {
            if (world.get(x + 1, y + 1, z) == Block.RAIL) orientation = 2;
            if (world.get(x - 1, y + 1, z) == Block.RAIL) orientation = 3;
        }
        if (orientation < 0) orientation = 0;
        world.setRailMetadata(x, y, z, orientation);
    }

    private boolean canPlaceAlphaPlant(byte block, int x, int y, int z) {
        byte below = world.get(x, y - 1, z);
        if (block == Block.SAPLING) return below == Block.GRASS || below == Block.DIRT;
        if (block == Block.CROPS) return below == Block.FARMLAND;
        if (block == Block.REED) {
            if (below != Block.GRASS && below != Block.DIRT && below != Block.SAND &&
                    below != Block.REED) return false;
            return world.get(x - 1, y - 1, z) == Block.WATER ||
                   world.get(x + 1, y - 1, z) == Block.WATER ||
                   world.get(x, y - 1, z - 1) == Block.WATER ||
                   world.get(x, y - 1, z + 1) == Block.WATER;
        }
        if (block == Block.CACTUS) {
            if (below != Block.SAND && below != Block.CACTUS) return false;
            return !Block.solid(world.get(x - 1, y, z)) &&
                   !Block.solid(world.get(x + 1, y, z)) &&
                   !Block.solid(world.get(x, y, z - 1)) &&
                   !Block.solid(world.get(x, y, z + 1));
        }
        return true;
    }

    /** Mirrors Alpha ItemDoor's yaw quadrant and nearby-wall hinge selection. */
    private int doorOrientation(int x, int y, int z) {
        int orientation = floorBlock((float)((world.yaw + 180.0f) * 4.0f / 360.0f) - 0.5f) & 3;
        int sideX = orientation == 1 ? -1 : (orientation == 3 ? 1 : 0);
        int sideZ = orientation == 0 ? 1 : (orientation == 2 ? -1 : 0);
        int nearWalls = (Block.solid(world.get(x - sideX, y, z - sideZ)) ? 1 : 0) +
                        (Block.solid(world.get(x - sideX, y + 1, z - sideZ)) ? 1 : 0);
        int farWalls = (Block.solid(world.get(x + sideX, y, z + sideZ)) ? 1 : 0) +
                       (Block.solid(world.get(x + sideX, y + 1, z + sideZ)) ? 1 : 0);
        boolean nearDoor = Block.isDoor(world.get(x - sideX, y, z - sideZ)) ||
                           Block.isDoor(world.get(x - sideX, y + 1, z - sideZ));
        boolean farDoor = Block.isDoor(world.get(x + sideX, y, z + sideZ)) ||
                          Block.isDoor(world.get(x + sideX, y + 1, z + sideZ));
        boolean reverseHinge = nearDoor && !farDoor || farWalls > nearWalls;
        if (reverseHinge) orientation = (orientation - 1) & 3 | 4;
        return orientation;
    }

    /** Places a two-block bed with Beta 1.8.1 foot/head orientation metadata. */
    private void placeBed(int[] target) {
        if (world == null || target == null || target[4] != 1) return;
        int x=target[0], y=target[1]+1, z=target[2];
        int facing=((int)Math.floor(world.yaw*4.0f/360.0f+0.5f))&3;
        int dx=facing==1?-1:(facing==3?1:0), dz=facing==0?1:(facing==2?-1:0);
        int hx=x+dx, hz=z+dz;
        byte supportFoot=world.get(x,y-1,z), supportHead=world.get(hx,y-1,hz);
        if(y<=0||y>=VoxelWorld.HEIGHT||!Block.solid(supportFoot)||!Block.solid(supportHead)||
           Block.isPartial(supportFoot,world.metadataAt(x,y-1,z))||
           Block.isPartial(supportHead,world.metadataAt(hx,y-1,hz))||
           world.get(x,y,z)!=Block.AIR||world.get(hx,y,hz)!=Block.AIR) return;
        if(world.mode==0&&inventory[ItemCatalog.BED]<=0)return;
        if(x+1.0f>world.playerX-PLAYER_RADIUS&&x<world.playerX+PLAYER_RADIUS&&
           z+1.0f>world.playerZ-PLAYER_RADIUS&&z<world.playerZ+PLAYER_RADIUS&&
           y+9.0f/16.0f>world.playerY&&y<world.playerY+PLAYER_HEIGHT)return;
        if(hx+1.0f>world.playerX-PLAYER_RADIUS&&hx<world.playerX+PLAYER_RADIUS&&
           hz+1.0f>world.playerZ-PLAYER_RADIUS&&hz<world.playerZ+PLAYER_RADIUS&&
           y+9.0f/16.0f>world.playerY&&y<world.playerY+PLAYER_HEIGHT)return;
        int meta=Block.BED_MARKER|(facing<<Block.BED_FACING_SHIFT);
        if(!world.setBlockState(x,y,z,Block.WOOL,meta))return;
        if(!world.setBlockState(hx,y,hz,Block.WOOL,meta|Block.BED_HEAD)){
            world.set(x,y,z,Block.AIR); return;
        }
        if(world.mode==0){
            inventory[ItemCatalog.BED]--;
            if(inventory[ItemCatalog.BED]==0)restoreHotbarItem(ItemCatalog.BED);
        }
        renderer.syncEditedBlock(world,x,y,z); renderer.syncEditedBlock(world,hx,y,hz);
        renderer.swingHand(); copyInventoryToWorld();
    }

    private void enterBed(int x,int y,int z,int meta) {
        if(sleepingInBed)return;
        int facing=Block.bedFacing(meta);
        if(Block.isBedHead(meta)){
            x-=facing==1?-1:(facing==3?1:0);
            z-=facing==0?1:(facing==2?-1:0);
            meta &= ~Block.BED_HEAD;
        }
        int headX=x+(facing==1?-1:(facing==3?1:0));
        int headZ=z+(facing==0?1:(facing==2?-1:0));
        int footMeta=world.metadataAt(x,y,z);
        int headMeta=world.metadataAt(headX,y,headZ);
        if(world.get(x,y,z)!=Block.WOOL || !Block.isBedMeta(footMeta) ||
           Block.isBedHead(footMeta) || Block.bedFacing(footMeta)!=facing ||
           world.get(headX,y,headZ)!=Block.WOOL || !Block.isBedMeta(headMeta) ||
           !Block.isBedHead(headMeta) || Block.bedFacing(headMeta)!=facing) return;
        bedSpawnX=x; bedSpawnY=y; bedSpawnZ=z; bedSpawnFacing=facing;
        bedSpawnDimension=world.dimensionId; hasBedSpawn=true; saveBedSpawn();
        if(!world.isNight()) return;
        sleepingInBed=true; sleepTicks=0; wakeFadeTicks=0;
        sleepSavedYaw=world.yaw; sleepSavedPitch=cameraPitch;
        sleepBedX=x; sleepBedY=y; sleepBedZ=z; sleepBedFacing=facing;
        int dx=facing==1?-1:(facing==3?1:0);
        int dz=facing==0?1:(facing==2?-1:0);
        // Lay the camera just above the mattress, near the pillow, instead of
        // leaving it at the normal standing eye height.
        world.playerX=x+0.5f+dx*0.62f;
        world.playerY=y-1.0f;
        world.playerZ=z+0.5f+dz*0.62f;
        world.yaw=facing*90.0f;
        cameraPitch=8.0f;
        playerPhysics.reset(); cancelMining();
    }

    /** Jump exits immediately; 100 gameplay ticks (five seconds at 20 Hz) skip to dawn. */
    private void leaveBed(boolean wokeAtDawn) {
        if(!sleepingInBed)return;
        int fx=sleepBedFacing==1?-1:(sleepBedFacing==3?1:0);
        int fz=sleepBedFacing==0?1:(sleepBedFacing==2?-1:0);
        int sx=sleepBedFacing==0?-1:(sleepBedFacing==2?1:0);
        int sz=sleepBedFacing==1?-1:(sleepBedFacing==3?1:0);
        int[] exitX={sleepBedX+sx,sleepBedX-sx,sleepBedX-fx,sleepBedX+fx};
        int[] exitZ={sleepBedZ+sz,sleepBedZ-sz,sleepBedZ-fz,sleepBedZ+fz};
        boolean foundExit=false;
        for(int i=0;i<4;i++){
            int ex=exitX[i], ez=exitZ[i];
            if(Block.solid(world.get(ex,sleepBedY-1,ez)) &&
               !Block.solid(world.get(ex,sleepBedY,ez)) &&
               !Block.solid(world.get(ex,sleepBedY+1,ez))){
                world.playerX=ex+0.5f; world.playerY=sleepBedY; world.playerZ=ez+0.5f;
                foundExit=true; break;
            }
        }
        if(!foundExit){
            world.playerX=sleepBedX+0.5f+sx*0.8f;
            world.playerY=sleepBedY;
            world.playerZ=sleepBedZ+0.5f+sz*0.8f;
        }
        sleepingInBed=false; sleepTicks=0;
        cameraPitch=sleepSavedPitch;
        world.yaw=sleepSavedYaw;
        wakeFadeTicks=10;
        if(wokeAtDawn)world.dayTime=0;
        playerPhysics.reset();
    }

    private void breakBed(int x,int y,int z,int meta) {
        int facing=Block.bedFacing(meta); boolean head=Block.isBedHead(meta);
        int fx=x-(head?(facing==1?-1:(facing==3?1:0)):0);
        int fz=z-(head?(facing==0?1:(facing==2?-1:0)):0);
        int hx=fx+(facing==1?-1:(facing==3?1:0));
        int hz=fz+(facing==0?1:(facing==2?-1:0));
        if(world.get(fx,y,fz)==Block.WOOL&&Block.isBedMeta(world.metadataAt(fx,y,fz)))world.set(fx,y,fz,Block.AIR);
        if(world.get(hx,y,hz)==Block.WOOL&&Block.isBedMeta(world.metadataAt(hx,y,hz)))world.set(hx,y,hz,Block.AIR);
        if(world.mode==0)renderer.spawnDroppedItem(ItemCatalog.BED,fx,y,fz);
        renderer.spawnBlockDestroy(x,y,z,Block.sideTile(Block.WOOL));
        renderer.syncEditedBlock(world,fx,y,fz); renderer.syncEditedBlock(world,hx,y,hz);
        renderer.swingHand();
    }

    /** Key 3 uses raw pork when selected; other items retain their place action. */
    private void useSelectedItem() {
        if (world == null) return;
        // Mount only when the minecart itself is the object under the crosshair.
        // A nearby cart must not steal clicks intended for blocks or other objects.
        MinecartEntity targetedMinecart = renderer == null ? null : renderer.minecart();
        if (targetedMinecart != null && targetedMinecart.alive &&
                !ridingMinecart && !ridingBoat && minecartInCrosshair(targetedMinecart)) {
            ridingMinecart = true;
            playerPhysics.reset();
            return;
        }
        BoatEntity nearbyBoat = renderer == null ? null : renderer.boat();
        if (nearbyBoat != null && nearbyBoat.alive &&
                distanceSquared(world.playerX, world.playerZ, nearbyBoat.x, nearbyBoat.z) < 3.5f * 3.5f) {
            ridingBoat = true;
            world.yaw = nearbyBoat.yaw;
            return;
        }
        int selected = hotbar[world.selectedSlot];
        if (selected == ItemCatalog.BLAZE_ROD) {
            useBlazeRod();
            return;
        }
        if (ItemCatalog.isSpawnEgg(selected)) {
            useSpawnEgg(selected);
            return;
        }
        if (selected == ItemCatalog.END_PORTAL_EYE) {
            if (world.mode == 0 && inventory[selected] <= 0) return;
            int[] target = trace(5.0f);
            if (target != null && world.get(target[0], target[1], target[2]) == Block.END_PORTAL_FRAME &&
                    world.insertEndPortalEye(target[0], target[1], target[2])) {
                if (world.mode == 0) inventory[selected]--;
                renderer.swingHand();
                copyInventoryToWorld();
                renderer.sync(world);
                requestAutosave();
                repaint();
                return;
            }
            throwSelectedItem(selected, 2);
            return;
        }
        if (selected == ItemCatalog.SNOWBALL) {
            throwSelectedItem(selected, 0);
            return;
        }
        if (selected == ItemCatalog.EGG) {
            throwSelectedItem(selected, 1);
            return;
        }
        if (selected == ItemCatalog.BOAT) {
            placeBoat();
            return;
        }
        if (selected == ItemCatalog.MINECART) {
            placeMinecart();
            return;
        }
        if (ItemCatalog.isTool(selected) && ItemCatalog.kind(selected) == ItemCatalog.SWORD &&
                ItemCatalog.tier(selected) == ItemCatalog.DIAMOND_TIER) {
            int[] target = trace(5.0f);
            if (target != null && world.activatePortalAtWool(target[0], target[1], target[2])) {
                renderer.swingHand();
                if (world.mode == 0) damageTool(selected, 1);
                renderer.sync(world);
                resetMining();
                copyInventoryToWorld();
                requestAutosave();
                repaint();
                return;
            }
        }
        if (selected == ItemCatalog.BOW) {
            if ((world.mode == 1 || inventory[ItemCatalog.ARROW] > 0) &&
                    renderer.shootPlayerArrow(world, cameraPitch)) {
                if (world.mode == 0) inventory[ItemCatalog.ARROW]--;
                renderer.swingHand();
                copyInventoryToWorld();
                requestAutosave();
                repaint();
            }
            return;
        }
        if (selected == ItemCatalog.ENDER_PEARL) {
            if ((world.mode == 1 || inventory[selected] > 0) &&
                    renderer.shootPlayerEnderPearl(world, cameraPitch)) {
                if (world.mode == 0) {
                    inventory[selected]--;
                    if (inventory[selected] <= 0) restoreHotbarItem(selected);
                }
                renderer.swingHand();
                copyInventoryToWorld();
                requestAutosave();
                repaint();
            }
            return;
        }
        if (selected == ItemCatalog.FLINT_AND_STEEL) {
            igniteBlock();
            return;
        }
        if (selected == ItemCatalog.EMPTY_BUCKET || selected == ItemCatalog.WATER_BUCKET ||
                selected == ItemCatalog.LAVA_BUCKET) {
            useBucket(selected);
            return;
        }
        if (world.mode == 0 && ItemCatalog.isFood(selected)) {
            if (inventory[selected] > 0 && world.health < 20) {
                world.health += ItemCatalog.foodHealing(selected);
                if (world.health > 20) world.health = 20;
                inventory[selected]--;
                if (selected == ItemCatalog.MUSHROOM_STEW &&
                        inventory[ItemCatalog.BOWL] < ItemCatalog.maxStack(ItemCatalog.BOWL))
                    inventory[ItemCatalog.BOWL]++;
                if (inventory[selected] == 0) restoreHotbarItem(selected);
                if (renderer != null) renderer.swingHand();
                copyInventoryToWorld();
                repaint();
            }
            return;
        }
        placeBlock();
    }

    /** Throws a snowball, egg or Ender Eye and consumes one item in survival. */
    private void throwSelectedItem(int item, int projectileKind) {
        if (world == null || renderer == null ||
                (world.mode == 0 && inventory[item] <= 0)) return;
        if (!renderer.shootPlayerItem(world, cameraPitch, projectileKind)) return;
        if (world.mode == 0) {
            inventory[item]--;
            if (inventory[item] <= 0) restoreHotbarItem(item);
        }
        renderer.swingHand();
        copyInventoryToWorld();
        requestAutosave();
        repaint();
    }

    /** Using the Blaze Rod once attempts to spawn one Blaze nearby. */
    private void useBlazeRod() {
        if (world == null || renderer == null) return;

        int baseX = floorBlock(world.playerX);
        int baseY = floorBlock(world.playerY);
        int baseZ = floorBlock(world.playerZ);
        boolean spawned = false;
        for (int radius = 1; radius <= 3 && !spawned; radius++) {
            for (int dx = -radius; dx <= radius && !spawned; dx++) {
                for (int dz = -radius; dz <= radius && !spawned; dz++) {
                    if (Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
                    for (int dy = -1; dy <= 1 && !spawned; dy++) {
                        int x = baseX + dx;
                        int y = baseY + dy;
                        int z = baseZ + dz;
                        if (y < 1 || y + 3 >= VoxelWorld.HEIGHT ||
                                world.get(x, y, z) != Block.AIR ||
                                world.get(x, y + 1, z) != Block.AIR ||
                                world.get(x, y + 2, z) != Block.AIR) continue;
                        spawned = renderer.spawnBlaze(world, x + 0.5f, (float)y, z + 0.5f);
                    }
                }
            }
        }
        renderer.swingHand();
        repaint();
    }

    private void useSpawnEgg(int item) {
        if (world == null || renderer == null) return;
        int[] target = trace(5.0f);
        if (target == null) return;
        int x = target[0] + target[3];
        int y = target[1] + target[4];
        int z = target[2] + target[5];
        if (y < 1 || y + 2 >= VoxelWorld.HEIGHT) return;
        if (world.get(x, y, z) != Block.AIR || world.get(x, y + 1, z) != Block.AIR) return;
        if (world.mode == 0 && inventory[item] <= 0) return;
        if (!renderer.spawnMobFromEgg(world, ItemCatalog.spawnEggType(item),
                x + 0.5f, (float)y, z + 0.5f)) return;
        if (world.mode == 0) {
            inventory[item]--;
            if (inventory[item] <= 0) restoreHotbarItem(item);
        }
        renderer.swingHand();
        copyInventoryToWorld();
        requestAutosave();
        repaint();
    }

    private void placeBoat() {
        if (world == null || renderer == null) return;
        int selected = hotbar[world.selectedSlot];
        if (world.mode == 0 && inventory[selected] <= 0) return;
        ensureLookRay();
        double dirX = lookRayX, dirY = lookRayY, dirZ = lookRayZ;
        int bx = 0, by = 0, bz = 0;
        boolean found = false;
        // Block targeting intentionally skips fluids; boats therefore use a dedicated
        // short ray that finds the first water voxel rather than the shoreline behind it.
        for (float d = 0.35f; d <= 5.0f && !found; d += 0.12f) {
            int tx = floorBlock(world.playerX + (float)(dirX * d));
            int ty = floorBlock(world.playerY + PLAYER_EYE_HEIGHT + (float)(dirY * d));
            int tz = floorBlock(world.playerZ + (float)(dirZ * d));
            if (world.get(tx, ty, tz) == Block.WATER) {
                bx = tx; by = ty; bz = tz; found = true;
            }
        }
        if (!found) return;
        if (world.mode == 0) {
            inventory[selected]--;
            if (inventory[selected] <= 0) restoreHotbarItem(selected);
            copyInventoryToWorld();
        }
        renderer.spawnBoat(bx + 0.5f, by + 0.72f, bz + 0.5f);
        renderer.swingHand();
        requestAutosave();
        repaint();
    }

    /** Mining/attack input breaks a nearby cart and drops it in survival. */
    private boolean breakNearbyMinecart() {
        if (renderer == null || world == null) return false;
        MinecartEntity cart = renderer.minecart();
        if (cart == null || !cart.alive) return false;
        float dx = world.playerX - cart.x;
        float dz = world.playerZ - cart.z;
        float dy = (world.playerY + PLAYER_EYE_HEIGHT) - cart.y;
        if (dx * dx + dz * dz > 2.7f * 2.7f || dy < -1.2f || dy > 2.2f) return false;
        int dropX = floorBlock(cart.x);
        int dropY = floorBlock(cart.y);
        int dropZ = floorBlock(cart.z);
        cart.alive = false;
        if (world.mode == 0) renderer.spawnDroppedItem(ItemCatalog.MINECART, dropX, dropY, dropZ);
        if (ridingMinecart) ridingMinecart = false;
        renderer.removeMinecart();
        renderer.swingHand();
        requestAutosave();
        return true;
    }

    /** Alpha 1.2.6 ItemMinecart only places a cart on a rail block. */
    private void placeMinecart() {
        if (world == null || renderer == null) return;
        int selected = hotbar[world.selectedSlot];
        // This first implementation tracks one minecart at a time; do not
        // consume another item or silently replace the cart already in-world.
        if (renderer.minecart() != null) return;
        if (world.mode == 0 && inventory[selected] <= 0) return;
        int[] target = trace(5.0f);
        if (target == null || world.get(target[0], target[1], target[2]) != Block.RAIL) return;
        int x = target[0], y = target[1], z = target[2];
        if (world.mode == 0) {
            inventory[selected]--;
            if (inventory[selected] <= 0) restoreHotbarItem(selected);
            copyInventoryToWorld();
        }
        renderer.spawnMinecart(x + 0.5f, y + 0.18f, z + 0.5f);
        renderer.swingHand();
        requestAutosave();
        repaint();
    }

    private static float distanceSquared(float x1, float z1, float x2, float z2) {
        float dx = x1 - x2, dz = z1 - z2;
        return dx * dx + dz * dz;
    }

    private void igniteBlock() {
        int[] target = trace(5.0f);
        if (target == null) return;
        ensureLookRay();
        if (world.mode == 1 && renderer.igniteCreeper(world, (float)lookRayX,
                (float)lookRayY, (float)lookRayZ)) {
            renderer.swingHand();
            return;
        }
        if (world.mode == 1 && world.get(target[0], target[1], target[2]) == Block.TNT) {
            int tx = target[0], ty = target[1], tz = target[2];
            if (!renderer.spawnPrimedTnt(tx, ty, tz, 80)) return;
            world.set(tx, ty, tz, Block.AIR);
            renderer.swingHand();
            renderer.syncEditedBlock(world, tx, ty, tz);
            copyInventoryToWorld();
            requestAutosave();
            return;
        }
        if (target[3] == Integer.MIN_VALUE) return;
        int x = target[0] + target[3], y = target[1] + target[4], z = target[2] + target[5];
        if (y <= 0 || y >= VoxelWorld.HEIGHT || !Block.replaceable(world.get(x, y, z)) ||
                !Block.solid(world.get(x, y - 1, z))) return;
        if (!world.set(x, y, z, Block.FIRE)) return;
        renderer.swingHand();
        renderer.syncEditedBlock(world, x, y, z);
        copyInventoryToWorld();
        requestAutosave();
    }

    private void useBucket(int selected) {
        // Empty buckets need to ray-hit the fluid source itself.
        int[] target = trace(5.0f, selected == ItemCatalog.EMPTY_BUCKET);
        if (target == null) return;
        int x = target[0], y = target[1], z = target[2];
        byte hit = world.get(x, y, z);
        int resultItem = selected;
        boolean changedBlock = false;
        boolean fullRendererSync = false;

        if (selected == ItemCatalog.WATER_BUCKET &&
                world.activateAetherPortalAtGlowstone(x, y, z)) {
            if (world.mode == 0) {
                inventory[selected]--;
                inventory[ItemCatalog.EMPTY_BUCKET]++;
                resultItem = ItemCatalog.EMPTY_BUCKET;
            }
            fullRendererSync = true;
        } else if (selected == ItemCatalog.EMPTY_BUCKET && Block.isFluid(hit) &&
                world.fluidLevel(x, y, z) == 0) {
            if (!world.set(x, y, z, Block.AIR)) return;
            changedBlock = true;
            if (world.mode == 0) {
                inventory[selected]--;
                resultItem = hit == Block.LAVA ||
                        (world.nether && hit == Block.WATER) ?
                        ItemCatalog.LAVA_BUCKET : ItemCatalog.WATER_BUCKET;
                inventory[resultItem]++;
            }
        } else if (selected != ItemCatalog.EMPTY_BUCKET) {
            x += target[3]; y += target[4]; z += target[5];
            if (y <= 0 || y >= VoxelWorld.HEIGHT ||
                    !Block.replaceable(world.get(x, y, z))) return;
            if (world.nether && selected == ItemCatalog.WATER_BUCKET) {
                if (world.mode == 0) {
                    inventory[selected]--;
                    inventory[ItemCatalog.EMPTY_BUCKET]++;
                    resultItem = ItemCatalog.EMPTY_BUCKET;
                }
            } else {
                if (!world.set(x, y, z,
                        selected == ItemCatalog.LAVA_BUCKET ? Block.LAVA : Block.WATER)) return;
                changedBlock = true;
                if (world.mode == 0) {
                    inventory[selected]--;
                    inventory[ItemCatalog.EMPTY_BUCKET]++;
                    resultItem = ItemCatalog.EMPTY_BUCKET;
                }
            }
        } else return;

        // A bucket is a single-use item: put its new state in the same selected
        // hotbar slot instead of restoring the default item and hiding the result
        // in the main inventory.
        if (world.mode == 0 && resultItem != selected && inventory[selected] <= 0) {
            hotbar[world.selectedSlot] = resultItem;
        }
        renderer.swingHand();
        if (fullRendererSync) renderer.sync(world);
        else if (changedBlock) renderer.syncEditedBlock(world, x, y, z);
        copyInventoryToWorld();
        requestAutosave();
    }

    private void travelThroughEndPortal() {
        if (endPortalTransitionPending || world == null || renderer == null ||
                state != PLAYING) return;
        final int sourceDimension = world.dimensionId;
        final int targetDimension;
        if (sourceDimension == VoxelWorld.DIM_OVERWORLD)
            targetDimension = VoxelWorld.DIM_END;
        else if (sourceDimension == VoxelWorld.DIM_END && world.isEndExitPortalActive())
            targetDimension = VoxelWorld.DIM_OVERWORLD;
        else return;

        if (sourceDimension == VoxelWorld.DIM_OVERWORLD) {
            dimensionReturnX[VoxelWorld.DIM_OVERWORLD] = world.playerX;
            dimensionReturnY[VoxelWorld.DIM_OVERWORLD] = world.playerY;
            dimensionReturnZ[VoxelWorld.DIM_OVERWORLD] = world.playerZ;
            dimensionReturnYaw[VoxelWorld.DIM_OVERWORLD] = world.yaw;
            hasDimensionReturn[VoxelWorld.DIM_OVERWORLD] = true;
        }

        // Generate and save voxel data on a separate thread. The Canvas paint
        // thread must never wait for full-dimension generation or RMS writes.
        endPortalTransitionPending = true;
        endPortalTransitionRunning = true;
        endPortalWorldReady = false;
        endPortalTargetDimension = targetDimension;
        endPortalTransitionFailure = null;
        endPortalTransitionProblem = null;
        loadingMessage = targetDimension == VoxelWorld.DIM_END ?
                Language.text("Generando el End...") : Language.text("Regresando al Overworld...");
        state = LOADING;
        portalChargeTicks = 0;
        clearKeys();
        resetMining();
        repaint();

        final VoxelWorld transitionWorld = world;
        Thread generator = new Thread(new Runnable() {
            public void run() {
                try {
                    if (!transitionWorld.setDimension(targetDimension))
                        throw new IOException("No se pudo cambiar de dimensión");

                    if (targetDimension == VoxelWorld.DIM_END) {
                        int spawnX = InfdevTerrain.endSpawnPlatformX() + 2;
                        int spawnZ = InfdevTerrain.endSpawnPlatformZ();
                        transitionWorld.playerX = spawnX + 0.5f;
                        transitionWorld.playerZ = spawnZ + 0.5f;
                        transitionWorld.playerY = InfdevTerrain.endSpawnPlatformY(transitionWorld.seed) + 1.05f;
                    } else if (hasDimensionReturn[VoxelWorld.DIM_OVERWORLD]) {
                        float returnYaw = dimensionReturnYaw[VoxelWorld.DIM_OVERWORLD] *
                                (float)Math.PI / 180.0f;
                        float returnX = dimensionReturnX[VoxelWorld.DIM_OVERWORLD] -
                                (float)Math.sin(returnYaw) * 3.0f;
                        float returnZ = dimensionReturnZ[VoxelWorld.DIM_OVERWORLD] -
                                (float)Math.cos(returnYaw) * 3.0f;
                        int groundX = (int)returnX, groundZ = (int)returnZ;
                        if (groundX < 1) groundX = 1;
                        if (groundX > VoxelWorld.WIDTH - 2) groundX = VoxelWorld.WIDTH - 2;
                        if (groundZ < 1) groundZ = 1;
                        if (groundZ > VoxelWorld.DEPTH - 2) groundZ = VoxelWorld.DEPTH - 2;
                        transitionWorld.playerX = groundX + 0.5f;
                        transitionWorld.playerZ = groundZ + 0.5f;
                        transitionWorld.playerY = transitionWorld.surfaceY(groundX, groundZ) + 1.05f;
                        if (transitionWorld.touchesEndPortal(transitionWorld.playerX,
                                transitionWorld.playerY, transitionWorld.playerZ)) {
                            returnX -= (float)Math.sin(returnYaw) * 2.0f;
                            returnZ -= (float)Math.cos(returnYaw) * 2.0f;
                            groundX = (int)returnX;
                            groundZ = (int)returnZ;
                            if (groundX < 1) groundX = 1;
                            if (groundX > VoxelWorld.WIDTH - 2) groundX = VoxelWorld.WIDTH - 2;
                            if (groundZ < 1) groundZ = 1;
                            if (groundZ > VoxelWorld.DEPTH - 2) groundZ = VoxelWorld.DEPTH - 2;
                            transitionWorld.playerX = groundX + 0.5f;
                            transitionWorld.playerZ = groundZ + 0.5f;
                            transitionWorld.playerY = transitionWorld.surfaceY(groundX, groundZ) + 1.05f;
                        }
                    } else {
                        int centerX = VoxelWorld.WIDTH / 2;
                        int centerZ = VoxelWorld.DEPTH / 2;
                        transitionWorld.playerX = centerX + 0.5f;
                        transitionWorld.playerZ = centerZ + 0.5f;
                        transitionWorld.playerY = transitionWorld.surfaceY(centerX, centerZ) + 1.05f;
                    }
                    transitionWorld.yaw = 0.0f;
                    playerPhysics.reset();
                    copyInventoryToWorld();
                    // Persist before resuming gameplay, but never on the render thread.
                    transitionWorld.save();
                    endPortalWorldReady = true;
                } catch (OutOfMemoryError exhausted) {
                    endPortalTransitionFailure = targetDimension == VoxelWorld.DIM_END ?
                            "No hay memoria suficiente para cargar el End. Reduce la distancia de renderizado y vuelve a intentarlo." :
                            "No hay memoria suficiente para regresar al Overworld. Reduce la distancia de renderizado y vuelve a intentarlo.";
                } catch (Throwable problem) {
                    endPortalTransitionProblem = problem;
                } finally {
                    endPortalTransitionRunning = false;
                    repaint();
                }
            }
        });
        generator.start();
    }

    private void completeEndPortalTransition() {
        if (!endPortalTransitionPending || endPortalTransitionRunning) return;
        if (endPortalTransitionFailure != null) {
            showError(endPortalTransitionFailure);
            endPortalTransitionPending = false;
            return;
        }
        if (endPortalTransitionProblem != null) {
            showDiagnostic("generando y guardando el End", endPortalTransitionProblem);
            endPortalTransitionPending = false;
            return;
        }
        if (!endPortalWorldReady || world == null || renderer == null ||
                world.dimensionId != endPortalTargetDimension) return;

        try {
            // Only M3G scene mutations remain on the paint/render thread.
            renderer.onDimensionChanged(world);
            renderer.updateDayNight(world);
            renderer.updateCamera(world, cameraPitch);
            endPortalWorldReady = false;
            endPortalTransitionPending = false;
            state = PLAYING;
        } catch (OutOfMemoryError exhausted) {
            showError("No hay memoria suficiente para preparar el renderizado de la dimensión.");
            endPortalTransitionPending = false;
        } catch (Throwable problem) {
            showDiagnostic("actualizando el renderer del End", problem);
            endPortalTransitionPending = false;
        }
    }

    private void travelThroughPortal() {
        int sourceDimension = world.dimensionId;
        if (sourceDimension == VoxelWorld.DIM_END) return;
        // A second call must never bypass the arrival lock.
        if (aetherPortalCooldownTicks > 0 || aetherPortalMustExit) return;
        // The Aether is its own dimension: any portal touched from inside it
        // is an exit to the Overworld, even if old saved metadata is missing.
        int portalType = world.portalTypeAt(world.playerX, world.playerY, world.playerZ);
        int targetDimension;
        if (sourceDimension == VoxelWorld.DIM_AETHER) {
            targetDimension = VoxelWorld.DIM_OVERWORLD;
        } else if (portalType == 2) {
            targetDimension = VoxelWorld.DIM_AETHER;
        } else if (portalType == 1) {
            targetDimension = sourceDimension == VoxelWorld.DIM_END ?
                    VoxelWorld.DIM_OVERWORLD : VoxelWorld.DIM_END;
        } else {
            targetDimension = sourceDimension == VoxelWorld.DIM_NETHER ?
                    VoxelWorld.DIM_OVERWORLD : VoxelWorld.DIM_NETHER;
        }
        float sourceX = world.playerX, sourceY = world.playerY, sourceZ = world.playerZ;
        int sx = (int)sourceX, sy = (int)sourceY, sz = (int)sourceZ;
        int[] source = null;
        for (int y = sy - 1; y <= sy + 2 && source == null; y++)
            for (int z = sz - 1; z <= sz + 1 && source == null; z++)
                for (int x = sx - 1; x <= sx + 1 && source == null; x++)
                    source = world.portalFrameAt(x, y, z);
        int axis = source == null ? 0 : source[3];
        dimensionReturnX[sourceDimension] = sourceX;
        dimensionReturnY[sourceDimension] = sourceY;
        dimensionReturnZ[sourceDimension] = sourceZ;
        hasDimensionReturn[sourceDimension] = true;

        float tx = sourceX, tz = sourceZ;
        if (targetDimension == VoxelWorld.DIM_END) {
            tx = VoxelWorld.WIDTH * 0.5f;
            tz = VoxelWorld.DEPTH * 0.5f;
        } else if (sourceDimension == VoxelWorld.DIM_NETHER) {
            tx = sourceX * 8.0f;
            tz = sourceZ * 8.0f;
        } else if (targetDimension == VoxelWorld.DIM_NETHER) {
            tx = sourceX / 8.0f;
            tz = sourceZ / 8.0f;
        }
        if (!world.setDimension(targetDimension)) {
            portalChargeTicks = 0;
            return;
        }

        if (targetDimension == VoxelWorld.DIM_AETHER) {
            // Ensure the Aether has a real, upright return portal on its
            // central island. Reuse the same Glowstone-frame activation path
            // as a player-built portal, then arrive inside its portal blocks.
            int[] destination = world.createAetherPortalAtSpawn();
            if (destination == null) {
                // A failed return-portal placement must never cancel the
                // dimension change. Keep the player on the central Aether
                // island; the return portal can be rebuilt on a later visit.
                world.playerX = VoxelWorld.WIDTH * 0.5f + 0.5f;
                world.playerZ = VoxelWorld.DEPTH * 0.5f + 0.5f;
                world.playerY = 36.05f;
            } else {
                world.playerX = destination[3] == 0 ?
                        destination[0] + 2.5f : destination[0] + 0.5f;
                world.playerZ = destination[3] == 0 ?
                        destination[2] + 0.5f : destination[2] + 2.5f;
                world.playerY = destination[1] + 1.05f;
            }
        } else if (hasDimensionReturn[targetDimension]) {
            world.playerX = dimensionReturnX[targetDimension];
            world.playerY = dimensionReturnY[targetDimension];
            world.playerZ = dimensionReturnZ[targetDimension];
        } else {
            int[] destination = null;
            if (targetDimension == VoxelWorld.DIM_END) {
                int bx = VoxelWorld.WIDTH / 2 - 2;
                int bz = VoxelWorld.DEPTH / 2 - 2;
                int by = world.surfaceY(VoxelWorld.WIDTH / 2, VoxelWorld.DEPTH / 2) + 1;
                destination = world.createPortalAt(bx, by, bz, axis);
                if (destination != null) world.setPortalTypeAtFrame(destination, 1);
            } else {
                destination = world.findPortalNear((int)tx, (int)tz);
                if (destination == null) {
                    int bx = (int)tx, bz = (int)tz;
                    if (bx < 2) bx = 2;
                    if (bz < 2) bz = 2;
                    if (bx > VoxelWorld.WIDTH - 6) bx = VoxelWorld.WIDTH - 6;
                    if (bz > VoxelWorld.DEPTH - 6) bz = VoxelWorld.DEPTH - 6;
                    int by = world.surfaceY(bx + 1, bz + 1) + 1;
                    if (by < 1) by = 1;
                    if (by > VoxelWorld.HEIGHT - 6) by = VoxelWorld.HEIGHT - 6;
                    destination = world.createPortalAt(bx, by, bz, axis);
                    if (destination != null && portalType == 1) world.setPortalTypeAtFrame(destination, 1);
                }
            }
            if (destination == null) {
                world.setDimension(sourceDimension);
                portalChargeTicks = 0;
                return;
            }
            world.playerX = destination[3] == 0 ? destination[0] + 2.5f : destination[0] + 0.5f;
            world.playerZ = destination[3] == 0 ? destination[2] + 0.5f : destination[2] + 2.5f;
            world.playerY = destination[1] + 1.05f;
        }

        int px = (int)world.playerX, pz = (int)world.playerZ;
        int floor = world.surfaceY(px, pz);
        if (targetDimension != VoxelWorld.DIM_AETHER && portalType != 2 &&
                (world.playerY < floor + 1.0f || world.playerY > VoxelWorld.HEIGHT - 2))
            world.playerY = floor + 1.05f;
        portalChargeTicks = 0;
        if (sourceDimension == VoxelWorld.DIM_AETHER ||
                targetDimension == VoxelWorld.DIM_AETHER) {
            aetherPortalCooldownTicks = PORTAL_CHARGE_TICKS;
            aetherPortalMustExit = true;
        }
        resetMining();
        renderer.sync(world);
        renderer.updateDayNight(world);
        renderer.updateCamera(world, cameraPitch);
        copyInventoryToWorld();
        // Dimension changes stay in memory until explicit Save and Exit.
        autosaveWorld = world;
        autosavePending = true;
    }

    private void openFurnace(int x,int y,int z) {
        if(state!=PLAYING||world==null)return;
        furnaceX=x;furnaceY=y;furnaceZ=z;furnaceSelection=0;furnacePlayerSelection=0;
        loadFurnaceContents(x,y,z);state=FURNACE_INVENTORY;clearKeys();repaint();
    }
    private String furnaceStoreName(int x,int y,int z) {
        String base=world==null||world.saveStoreName==null?"mecraft-save":world.saveStoreName;
        return "mcfu"+Integer.toHexString((base+":"+world.nether+":"+x+":"+y+":"+z).hashCode());
    }
    private void loadFurnaceContents(int x,int y,int z) {
        furnaceStoreName=furnaceStoreName(x,y,z);
        for(int i=0;i<3;i++){furnaceItems[i]=0;furnaceCounts[i]=0;}
        furnaceBurnTicks=furnaceCookTicks=furnaceSaveTicks=0;RecordStore rs=null;
        try {
            rs=RecordStore.openRecordStore(furnaceStoreName,false);
            if(rs.getNumRecords()>0){
                DataInputStream in=new DataInputStream(new ByteArrayInputStream(rs.getRecord(1)));
                if(in.readInt()==0x4D434655){
                    for(int i=0;i<3;i++){furnaceItems[i]=in.readInt();furnaceCounts[i]=in.readInt();
                        if(furnaceItems[i]<0||furnaceItems[i]>=ItemCatalog.COUNT||furnaceCounts[i]<0||furnaceCounts[i]>64){furnaceItems[i]=0;furnaceCounts[i]=0;}}
                    furnaceBurnTicks=Math.max(0,in.readInt());furnaceCookTicks=Math.max(0,in.readInt());
                }in.close();
            }
        }catch(Exception ignored){}finally{if(rs!=null)try{rs.closeRecordStore();}catch(Exception ignored){}}
    }
    private void saveFurnaceContents() {
        if(furnaceStoreName==null)return;RecordStore rs=null;
        try {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream(64);DataOutputStream out=new DataOutputStream(bytes);
            out.writeInt(0x4D434655);
            for(int i=0;i<3;i++){out.writeInt(furnaceItems[i]);out.writeInt(furnaceCounts[i]);}
            out.writeInt(furnaceBurnTicks);out.writeInt(furnaceCookTicks);out.flush();byte[] data=bytes.toByteArray();
            rs=RecordStore.openRecordStore(furnaceStoreName,true);
            if(rs.getNumRecords()==0)rs.addRecord(data,0,data.length);else rs.setRecord(1,data,0,data.length);
            chestContentsStored=true;
            out.close();
        }catch(Exception ignored){}finally{if(rs!=null)try{rs.closeRecordStore();}catch(Exception ignored){}}
    }
    private int furnaceResult(int item) {
        if(item==Block.IRON)return ItemCatalog.IRON_INGOT;
        if(item==Block.GOLD_ORE)return ItemCatalog.GOLD_INGOT;
        if(item==ItemCatalog.PORK_RAW)return ItemCatalog.PORK_COOKED;
        if(item==ItemCatalog.FISH_RAW)return ItemCatalog.FISH_COOKED;
        return 0;
    }
    private boolean furnaceCanSmelt() {
        int result=furnaceResult(furnaceItems[0]);
        return result>0&&furnaceCounts[0]>0&&(furnaceItems[2]==0||
            (furnaceItems[2]==result&&furnaceCounts[2]<ItemCatalog.maxStack(result)));
    }
    private void updateFurnace() {
        if(furnaceBurnTicks>0)furnaceBurnTicks--;
        if(furnaceBurnTicks==0&&furnaceCanSmelt()&&furnaceItems[1]==ItemCatalog.COAL_ITEM&&furnaceCounts[1]>0){
            furnaceBurnTicks=FURNACE_COAL_TICKS;furnaceCounts[1]--;
            if(furnaceCounts[1]<=0){furnaceItems[1]=0;furnaceCounts[1]=0;}
        }
        if(furnaceBurnTicks>0&&furnaceCanSmelt()){
            furnaceCookTicks++;
            if(furnaceCookTicks>=FURNACE_COOK_TICKS){
                int result=furnaceResult(furnaceItems[0]);if(furnaceItems[2]==0)furnaceItems[2]=result;
                furnaceCounts[2]++;furnaceCounts[0]--;
                if(furnaceCounts[0]<=0){furnaceItems[0]=0;furnaceCounts[0]=0;}
                furnaceCookTicks=0;
            }
        }else furnaceCookTicks=0;
        if(++furnaceSaveTicks>=20){furnaceSaveTicks=0;saveFurnaceContents();}
    }
    private void transferFurnaceSlot() {
        if(world==null)return;
        if(furnaceSelection<3){
            int slot=furnaceSelection,id=furnaceItems[slot],amount=furnaceCounts[slot];
            if(slot==2&&id>0&&amount>0){
                int moved=Math.min(amount,Math.max(0,ItemCatalog.maxStack(id)-inventory[id]));
                if(moved>0){inventory[id]+=moved;furnaceCounts[slot]-=moved;if(furnaceCounts[slot]<=0){furnaceItems[slot]=0;furnaceCounts[slot]=0;}}
            }else if(id>0&&amount>0){
                int moved=Math.min(amount,Math.max(0,64-inventory[id]));
                if(moved>0){inventory[id]+=moved;furnaceCounts[slot]-=moved;if(furnaceCounts[slot]<=0){furnaceItems[slot]=0;furnaceCounts[slot]=0;}}
            }else if(slot!=2){
                int source=furnacePlayerSelection>=27?hotbar[furnacePlayerSelection-27]:inventoryCellItem(furnacePlayerSelection);
                if(source>0&&source<ItemCatalog.COUNT&&inventory[source]>0&&(slot==1?source==ItemCatalog.COAL_ITEM:furnaceResult(source)>0)){
                    furnaceItems[slot]=source;furnaceCounts[slot]=Math.min(64,inventory[source]);
                    inventory[source]-=furnaceCounts[slot];if(inventory[source]<=0){inventory[source]=0;restoreHotbarItem(source);}
                }
            }
        }else{
            furnacePlayerSelection=furnaceSelection-3;
            int source=furnaceSelection>=30?hotbar[furnaceSelection-30]:inventoryCellItem(furnaceSelection-3);
            if(source>0&&source<ItemCatalog.COUNT&&inventory[source]>0){
                int slot=furnaceResult(source)>0?0:(source==ItemCatalog.COAL_ITEM?1:-1);
                if(slot>=0&&(furnaceItems[slot]==0||furnaceItems[slot]==source)){
                    int moved=Math.min(inventory[source],64-furnaceCounts[slot]);
                    if(furnaceItems[slot]==0)furnaceItems[slot]=source;
                    furnaceCounts[slot]+=moved;inventory[source]-=moved;
                    if(inventory[source]<=0){inventory[source]=0;restoreHotbarItem(source);}
                }
            }
        }
        copyInventoryToWorld();saveFurnaceContents();repaint();
    }
    private void moveFurnaceSelection(int delta){furnaceSelection=(furnaceSelection+delta+39)%39;if(furnaceSelection>=3)furnacePlayerSelection=furnaceSelection-3;repaint();}
    private void drawFurnace(Graphics g) {
        int w=getWidth(),h=getHeight(),left=(w-176)/2,top=(h-166)/2;
        if(furnaceTexture!=null&&furnaceTexture.getWidth()>=176&&furnaceTexture.getHeight()>=166)
            g.drawRegion(furnaceTexture,0,0,176,166,Sprite.TRANS_NONE,left,top,Graphics.TOP|Graphics.LEFT);
        else{g.setColor(198,198,198);g.fillRect(left,top,176,166);g.setColor(35,35,35);g.drawRect(left,top,175,165);}
        g.setColor(35,35,35);g.drawString(Language.text("Horno"),left+60,top+6,Graphics.TOP|Graphics.LEFT);
        g.drawString(Language.text("Inventario"),left+8,top+73,Graphics.TOP|Graphics.LEFT);
        int[] sx={56,56,116},sy={17,53,35};
        for(int i=0;i<3;i++){int x=left+sx[i],y=top+sy[i];if(furnaceSelection==i){g.setColor(255,255,160);g.drawRect(x-1,y-1,17,17);}
            if(furnaceItems[i]>0&&furnaceCounts[i]>0){drawIcon(g,furnaceItems[i],x,y,false);if(furnaceCounts[i]>1)drawOutlinedCount(g,Integer.toString(furnaceCounts[i]),x+16,y+16,Graphics.RIGHT|Graphics.BOTTOM);}}
        int progress=furnaceCookTicks*24/FURNACE_COOK_TICKS;
        if(progress>0){g.setColor(230,150,40);g.fillRect(left+79,top+35,progress,5);}
        for(int i=0;i<27;i++){int x=left+8+(i%9)*18,y=top+85+(i/9)*18;if(furnaceSelection==i+3){g.setColor(255,255,160);g.drawRect(x-1,y-1,17,17);}
            int id=inventoryCellItem(i);if(id>0&&id<ItemCatalog.COUNT&&inventory[id]>0){drawIcon(g,id,x,y,false);if(inventory[id]>1)drawOutlinedCount(g,Integer.toString(inventory[id]),x+16,y+16,Graphics.RIGHT|Graphics.BOTTOM);}}
        for(int i=0;i<9;i++){int x=left+8+i*18,y=top+143;if(furnaceSelection==i+30){g.setColor(255,255,160);g.drawRect(x-1,y-1,17,17);}
            int id=hotbar[i];if(id>0&&id<ItemCatalog.COUNT&&inventory[id]>0){drawIcon(g,id,x,y,false);if(inventory[id]>1)drawOutlinedCount(g,Integer.toString(inventory[id]),x+16,y+16,Graphics.RIGHT|Graphics.BOTTOM);}}
    }

    private void openChest(int x, int y, int z) {
        if (state != PLAYING || world == null) return;
        chestX=x; chestY=y; chestZ=z; chestSelection=0;
        loadChestContents(x,y,z);
        initializeStrongholdLoot(x, y, z);
        initializeAetherLoot(x, y, z);
        state=CHEST_INVENTORY;
        clearKeys();
        repaint();
    }

    private void initializeStrongholdLoot(int x, int y, int z) {
        if (world == null || world.dimensionId != VoxelWorld.DIM_OVERWORLD ||
                !StrongholdGenerator.isLootChest(world.seed, x, y, z,
                        VoxelWorld.WIDTH, VoxelWorld.DEPTH)) return;
        boolean empty = true;
        for (int i = 0; i < 27; i++) {
            if (chestItems[i] > 0 && chestCounts[i] > 0) { empty = false; break; }
        }
        if (chestContentsStored || !empty) return;
        int random = world.seed ^ (x * 73428767) ^ (y * 912931) ^ (z * 42317861);
        int rolls = 4 + ((random >>> 1) & 3);
        for (int n = 0; n < rolls; n++) {
            random = random * 1664525 + 1013904223;
            int slot = (random & 0x7FFFFFFF) % 27;
            while (chestItems[slot] != 0) slot = (slot + 1) % 27;
            random = random * 1664525 + 1013904223;
            int roll = (random >>> 1) % 100;
            int item, amount;
            if (roll < 24) { item = ItemCatalog.IRON_INGOT; amount = 3 + ((random >>> 8) & 4); }
            else if (roll < 42) { item = ItemCatalog.GOLD_INGOT; amount = 2 + ((random >>> 9) & 3); }
            else if (roll < 57) { item = ItemCatalog.DIAMOND; amount = 1 + ((random >>> 10) & 2); }
            else if (roll < 69) { item = ItemCatalog.ENDER_PEARL; amount = 1 + ((random >>> 11) & 2); }
            else if (roll < 78) { item = ItemCatalog.GOLDEN_APPLE; amount = 1; }
            else if (roll < 88) { item = ItemCatalog.tool(ItemCatalog.SWORD, ItemCatalog.IRON); amount = 1; }
            else if (roll < 95) { item = ItemCatalog.tool(ItemCatalog.PICKAXE, ItemCatalog.IRON); amount = 1; }
            else { item = ItemCatalog.END_PORTAL_EYE; amount = 1; }
            chestItems[slot] = item;
            chestCounts[slot] = amount;
        }
        // Persist the generated contents so reopening an emptied chest never rerolls.
        saveChestContents();
    }

    private void initializeAetherLoot(int x, int y, int z) {
        if (world == null || world.dimensionId != VoxelWorld.DIM_AETHER ||
                !InfdevTerrain.isAetherLootChest(world.seed, x, y, z)) return;
        boolean empty = true;
        for (int i = 0; i < 27; i++) {
            if (chestItems[i] > 0 && chestCounts[i] > 0) { empty = false; break; }
        }
        if (chestContentsStored || !empty) return;
        int random = world.seed ^ (x * 73428767) ^ (y * 912931) ^ (z * 42317861);
        int rolls = 3 + ((random >>> 2) & 3);
        for (int n = 0; n < rolls; n++) {
            random = random * 1664525 + 1013904223;
            int slot = (random & 0x7FFFFFFF) % 27;
            while (chestItems[slot] != 0) slot = (slot + 1) % 27;
            random = random * 1664525 + 1013904223;
            int roll = (random >>> 1) % 100;
            int item, amount;
            if (roll < 25) { item = ItemCatalog.GOLD_INGOT; amount = 2 + ((random >>> 8) & 3); }
            else if (roll < 45) { item = ItemCatalog.IRON_INGOT; amount = 3 + ((random >>> 9) & 3); }
            else if (roll < 60) { item = ItemCatalog.DIAMOND; amount = 1 + ((random >>> 10) & 1); }
            else if (roll < 73) { item = ItemCatalog.GOLDEN_APPLE; amount = 1; }
            else if (roll < 85) { item = ItemCatalog.ENDER_PEARL; amount = 1 + ((random >>> 11) & 2); }
            else if (roll < 94) { item = ItemCatalog.BLAZE_ROD; amount = 1 + ((random >>> 12) & 2); }
            else { item = ItemCatalog.tool(ItemCatalog.PICKAXE, ItemCatalog.IRON); amount = 1; }
            chestItems[slot] = item;
            chestCounts[slot] = amount;
        }
        saveChestContents();
    }

    private String chestStoreName(int x, int y, int z) {
        String base = world == null || world.saveStoreName == null ? "mecraft-save" : world.saveStoreName;
        return "mcch" + Integer.toHexString((base + ":" + world.dimensionId + ":" + world.nether + ":" + x + ":" + y + ":" + z).hashCode());
    }

    private void loadChestContents(int x, int y, int z) {
        chestStoreName=chestStoreName(x,y,z);
        chestContentsStored=false;
        for(int i=0;i<27;i++){chestItems[i]=0;chestCounts[i]=0;}
        RecordStore rs=null;
        try {
            rs=RecordStore.openRecordStore(chestStoreName,false);
            if(rs.getNumRecords()>0){
                byte[] data=rs.getRecord(1);
                DataInputStream in=new DataInputStream(new ByteArrayInputStream(data));
                if(in.readInt()==0x4D434843){
                    chestContentsStored=true;
                    for(int i=0;i<27;i++){chestItems[i]=in.readInt();chestCounts[i]=in.readInt();
                        if(chestItems[i]<0||chestItems[i]>=ItemCatalog.COUNT||chestCounts[i]<0||chestCounts[i]>64){chestItems[i]=0;chestCounts[i]=0;}}
                }
                in.close();
            }
        } catch(Exception ignored) { }
        finally { if(rs!=null) try{rs.closeRecordStore();}catch(Exception ignored){} }
    }

    private void saveChestContents() {
        if(chestStoreName==null)return;
        RecordStore rs=null;
        try {
            ByteArrayOutputStream bytes=new ByteArrayOutputStream(220);
            DataOutputStream out=new DataOutputStream(bytes);
            out.writeInt(0x4D434843);
            for(int i=0;i<27;i++){out.writeInt(chestItems[i]);out.writeInt(chestCounts[i]);}
            out.flush(); byte[] data=bytes.toByteArray();
            rs=RecordStore.openRecordStore(chestStoreName,true);
            if(rs.getNumRecords()==0)rs.addRecord(data,0,data.length);else rs.setRecord(1,data,0,data.length);
            chestContentsStored=true;
            out.close();
        } catch(Exception ignored) { }
        finally {if(rs!=null)try{rs.closeRecordStore();}catch(Exception ignored){}}
    }

    private void clearChestContents() {
        if(chestStoreName==null)return;
        try{RecordStore.deleteRecordStore(chestStoreName);}catch(Exception ignored){}
        chestStoreName=null;
        chestContentsStored=false;
    }

    private void transferChestSlot() {
        if (world == null) return;
        int row = chestSelection / 9, col = chestSelection % 9;
        if (row < 3) {
            int slot = row * 9 + col;
            int id = chestItems[slot], amount = chestCounts[slot];
            if (id > 0 && amount > 0) {
                int moved = Math.min(Math.max(0, 64 - inventory[id]), amount);
                if (moved > 0) {
                    inventory[id] += moved;
                    chestCounts[slot] -= moved;
                    if (chestCounts[slot] <= 0) { chestItems[slot] = 0; chestCounts[slot] = 0; }
                    if (hotbarIndex(id) < 0) hotbar[world.selectedSlot] = id;
                }
            }
        } else {
            int id = row < 6 ? inventoryCellItem((row - 3) * 9 + col) : hotbar[col];
            if (id > 0 && id < ItemCatalog.COUNT && inventory[id] > 0) {
                int destination = -1;
                for (int i = 0; i < 27; i++) {
                    if (chestItems[i] == id && chestCounts[i] < 64) { destination = i; break; }
                    if (destination < 0 && chestItems[i] == 0) destination = i;
                }
                if (destination >= 0) {
                    int room = chestItems[destination] == id ? 64 - chestCounts[destination] : 64;
                    int moved = Math.min(room, inventory[id]);
                    if (moved > 0) {
                        if (chestItems[destination] == 0) chestItems[destination] = id;
                        chestCounts[destination] += moved;
                        inventory[id] -= moved;
                        if (inventory[id] <= 0) { inventory[id] = 0; restoreHotbarItem(id); }
                    }
                }
            }
        }
        copyInventoryToWorld();
        saveChestContents();
        repaint();
    }

    private void drawChest(Graphics g) {
        int w = getWidth(), h = getHeight(), pw = 176, ph = 166;
        int left = (w - pw) / 2, top = (h - ph) / 2;

        // Alpha 1.2.6 container.png chest background is exactly 176x166.
        // Never crop the extra atlas area below it: that area belongs to
        // other GUI elements and is what made the chest look like the title UI.
        if (containerTexture != null && containerTexture.getWidth() >= pw &&
                containerTexture.getHeight() >= ph) {
            g.drawRegion(containerTexture, 0, 0, pw, ph, Sprite.TRANS_NONE,
                    left, top, Graphics.TOP | Graphics.LEFT);
        } else {
            g.setColor(198, 198, 198); g.fillRect(left, top, pw, ph);
            g.setColor(35, 35, 35); g.drawRect(left, top, pw - 1, ph - 1);
        }

        g.setColor(35, 35, 35);
        g.drawString(Language.text("Cofre"), left + 8, top + 6, Graphics.TOP | Graphics.LEFT);
        g.drawString(Language.text("Inventario"), left + 8, top + 73, Graphics.TOP | Graphics.LEFT);

        // Chest inventory: 3 rows x 9 columns, matching vanilla slot anchors.
        for (int i = 0; i < 27; i++) {
            int x = left + 8 + (i % 9) * 18;
            int y = top + 18 + (i / 9) * 18;
            if (i == chestSelection) {
                g.setColor(255, 255, 160);
                g.drawRect(x - 1, y - 1, 17, 17);
            }
            if (chestItems[i] > 0 && chestCounts[i] > 0) {
                drawIcon(g, chestItems[i], x, y, false);
                if (chestCounts[i] > 1)
                    drawOutlinedCount(g, Integer.toString(chestCounts[i]), x + 16, y + 16,
                            Graphics.RIGHT | Graphics.BOTTOM);
            }
        }

        // Player inventory: 3 rows and a hotbar, all 36 slots. These rows
        // were missing before, leaving the chest GUI visibly incomplete.
        for (int i = 0; i < 27; i++) {
            int x = left + 8 + (i % 9) * 18;
            int y = top + 85 + (i / 9) * 18;
            if (chestSelection >= 27 && chestSelection < 54 && i == chestSelection - 27) {
                g.setColor(255, 255, 160); g.drawRect(x - 1, y - 1, 17, 17);
            }
            int id = inventoryCellItem(i);
            if (id > 0 && id < ItemCatalog.COUNT) {
                drawIcon(g, id, x, y, false);
                if (!ItemCatalog.isTool(id) && inventory[id] > 1)
                    drawOutlinedCount(g, Integer.toString(inventory[id]), x + 16, y + 16,
                            Graphics.RIGHT | Graphics.BOTTOM);
            }
        }
        for (int i = 0; i < 9; i++) {
            int x = left + 8 + i * 18, y = top + 143;
            if (i == world.selectedSlot) {
                g.setColor(255, 255, 160);
                g.drawRect(x - 1, y - 1, 17, 17);
            }
            if (chestSelection >= 54 && chestSelection - 54 == i) {
                g.setColor(255, 255, 160); g.drawRect(x - 1, y - 1, 17, 17);
            }
            int id = hotbar[i];
            if (id > 0 && id < ItemCatalog.COUNT && inventory[id] > 0) {
                drawIcon(g, id, x, y, false);
                if (!ItemCatalog.isTool(id) && inventory[id] > 1)
                    drawOutlinedCount(g, Integer.toString(inventory[id]), x + 16, y + 16,
                            Graphics.RIGHT | Graphics.BOTTOM);
            }
        }
    }

    private String playerInventoryStoreName() {
        String base = world == null || world.saveStoreName == null ? "mecraft-save" : world.saveStoreName;
        return "mciv" + Integer.toHexString(base.hashCode());
    }

    private boolean loadPlayerInventorySlots() {
        String store = playerInventoryStoreName();
        RecordStore rs = null;
        boolean loaded = false;
        try {
            rs = RecordStore.openRecordStore(store, false);
            if (rs.getNumRecords() > 0) {
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(rs.getRecord(1)));
                if (in.readInt() == 0x4D434956) {
                    for (int i = 0; i < PLAYER_INVENTORY_SLOTS; i++) {
                        int id = in.readInt(), count = in.readInt();
                        if (id < 0 || id >= ItemCatalog.COUNT || count < 0 || count > 4096 ||
                                (id == 0 && count != 0) || (id != 0 && count == 0)) {
                            id = 0; count = 0;
                        }
                        playerSlotItems[i] = id;
                        playerSlotCounts[i] = count;
                    }
                    for (int i = 0; i < equippedArmor.length; i++) equippedArmor[i] = 0;
                    if (in.available() >= 4 + equippedArmor.length * 4 &&
                            in.readInt() == ARMOR_SAVE_MAGIC) {
                        for (int i = 0; i < equippedArmor.length; i++) {
                            int id = in.readInt();
                            equippedArmor[i] = armorSlotForItem(id) == i ? id : 0;
                        }
                    }
                    // In Survival, the slot record is authoritative. This prevents
                    // the legacy aggregate inventory saved in the world header from
                    // recreating Creative-only backpack contents on the next load.
                    if (in.available() >= 4 && in.readInt() == SURVIVAL_SLOTS_SAVE_MAGIC) {
                        for (int id = 0; id < inventory.length; id++) inventory[id] = 0;
                        for (int slot = 0; slot < PLAYER_INVENTORY_SLOTS; slot++) {
                            int id = playerSlotItems[slot], count = playerSlotCounts[slot];
                            if (id > 0 && id < inventory.length && count > 0)
                                inventory[id] += count;
                        }
                    }
                    loaded = true;
                }
                in.close();
            }
        } catch (Exception ignored) { }
        finally { if (rs != null) try { rs.closeRecordStore(); } catch (Exception ignored) { } }
        armorInventoryLoaded = true;
        playerInventorySlotsInitialized = loaded;
        if (loaded) reconcilePlayerInventorySlots();
        return loaded;
    }

    private void updatePlayerInventoryPickupCapacity() {
        for (int id = 0; id < playerInventoryPickupCapacity.length; id++)
            playerInventoryPickupCapacity[id] = 0;
        int emptySlots = 0;
        for (int slot = 0; slot < PLAYER_INVENTORY_SLOTS; slot++) {
            int id = playerSlotItems[slot];
            int count = playerSlotCounts[slot];
            if (id <= 0 || id >= ItemCatalog.COUNT || count <= 0) {
                emptySlots++;
            } else {
                int max = ItemCatalog.maxStack(id);
                int room = max - count;
                if (room > 0) playerInventoryPickupCapacity[id] += room;
            }
        }
        for (int id = 1; id < ItemCatalog.COUNT; id++)
            playerInventoryPickupCapacity[id] += emptySlots * ItemCatalog.maxStack(id);
    }

    private void reconcilePlayerInventorySlots() {
        int[] represented = new int[ItemCatalog.COUNT];
        for (int i = 0; i < PLAYER_INVENTORY_SLOTS; i++) {
            int id = playerSlotItems[i];
            if (id > 0 && id < ItemCatalog.COUNT && playerSlotCounts[i] > 0)
                represented[id] += playerSlotCounts[i];
        }
        for (int id = 1; id < ItemCatalog.COUNT; id++) {
            int desired = inventory[id];
            if (represented[id] > desired) {
                int remove = represented[id] - desired;
                // Remove from the backpack first so quick-access slots remain stable.
                for (int i = 26; i >= 0 && remove > 0; i--) {
                    if (playerSlotItems[i] != id) continue;
                    int taken = Math.min(remove, playerSlotCounts[i]);
                    playerSlotCounts[i] -= taken; remove -= taken;
                    if (playerSlotCounts[i] <= 0) { playerSlotItems[i] = 0; playerSlotCounts[i] = 0; }
                }
                for (int i = 35; i >= 27 && remove > 0; i--) {
                    if (playerSlotItems[i] != id) continue;
                    int taken = Math.min(remove, playerSlotCounts[i]);
                    playerSlotCounts[i] -= taken; remove -= taken;
                    if (playerSlotCounts[i] <= 0) { playerSlotItems[i] = 0; playerSlotCounts[i] = 0; }
                }
            } else if (represented[id] < desired) {
                int add = desired - represented[id];
                if (!ItemCatalog.isTool(id)) {
                    for (int i = 27; i < 36 && add > 0; i++) {
                        if (playerSlotItems[i] != id) continue;
                        int moved = Math.min(ItemCatalog.maxStack(id) - playerSlotCounts[i], add);
                        playerSlotCounts[i] += moved; add -= moved;
                    }
                    for (int i = 0; i < 27 && add > 0; i++) {
                        if (playerSlotItems[i] != id) continue;
                        int moved = Math.min(ItemCatalog.maxStack(id) - playerSlotCounts[i], add);
                        playerSlotCounts[i] += moved; add -= moved;
                    }
                }
                // New items always take the next empty hotbar slot before the backpack.
                for (int i = 27; i < 36 && add > 0; i++) {
                    if (playerSlotItems[i] != 0) continue;
                    int moved = ItemCatalog.isTool(id) ? 1 : Math.min(ItemCatalog.maxStack(id), add);
                    playerSlotItems[i] = id; playerSlotCounts[i] = moved; add -= moved;
                }
                for (int i = 0; i < 27 && add > 0; i++) {
                    if (playerSlotItems[i] != 0) continue;
                    int moved = ItemCatalog.isTool(id) ? 1 : Math.min(ItemCatalog.maxStack(id), add);
                    playerSlotItems[i] = id; playerSlotCounts[i] = moved; add -= moved;
                }
            }
        }
        for (int id = 0; id < playerInventoryOverflow.length; id++) playerInventoryOverflow[id] = 0;
        for (int id = 1; id < ItemCatalog.COUNT; id++) {
            int count = inventory[id];
            for (int i = 0; i < PLAYER_INVENTORY_SLOTS; i++)
                if (playerSlotItems[i] == id) count -= playerSlotCounts[i];
            if (count > 0) playerInventoryOverflow[id] = count;
        }
        for (int i = 0; i < 9; i++) hotbar[i] = playerSlotItems[27 + i];
    }

    private int armorSlotForItem(int id) {
        if (id >= ItemCatalog.LEATHER_HELMET && id <= ItemCatalog.GOLD_BOOTS) {
            int offset = id - ItemCatalog.LEATHER_HELMET;
            int material = offset / 4;
            int piece = offset % 4;
            // Item IDs are grouped by material: leather, chain, iron, diamond, gold.
            if (material >= 0 && material <= 4) return piece;
        }
        return -1;
    }

    private int armorPointsForItem(int id) {
        int slot = armorSlotForItem(id);
        if (slot < 0) return 0;
        int material = (id - ItemCatalog.LEATHER_HELMET) / 4;
        if (material == 0) return slot == ARMOR_CHEST ? 3 : (slot == ARMOR_LEGS ? 2 : 1);
        if (material == 1) return slot == ARMOR_CHEST ? 5 : (slot == ARMOR_LEGS ? 4 : (slot == ARMOR_HELMET ? 2 : 1));
        if (material == 2) return slot == ARMOR_CHEST ? 6 : (slot == ARMOR_LEGS ? 5 : (slot == ARMOR_HELMET ? 2 : 2));
        if (material == 3) return slot == ARMOR_CHEST ? 8 : (slot == ARMOR_LEGS ? 6 : 3);
        return slot == ARMOR_CHEST ? 5 : (slot == ARMOR_LEGS ? 3 : (slot == ARMOR_HELMET ? 2 : 1));
    }

    private int totalArmorPoints() {
        if (!armorInventoryLoaded && world != null) loadPlayerInventorySlots();
        int points = 0;
        for (int i = 0; i < equippedArmor.length; i++) points += armorPointsForItem(equippedArmor[i]);
        return Math.min(20, points);
    }

    private boolean equipSelectedArmor() {
        int source = playerInventoryHeldItem > 0 ? -1 : playerInventorySelection;
        int id = source < 0 ? playerInventoryHeldItem :
                (source >= 0 && source < PLAYER_INVENTORY_SLOTS ? playerSlotItems[source] : 0);
        int amount = source < 0 ? playerInventoryHeldCount :
                (source >= 0 && source < PLAYER_INVENTORY_SLOTS ? playerSlotCounts[source] : 0);
        int armorSlot = armorSlotForItem(id);
        if (armorSlot < 0 || amount <= 0) return false;
        int previous = equippedArmor[armorSlot];
        equippedArmor[armorSlot] = id;
        if (source < 0) {
            playerInventoryHeldItem = previous;
            playerInventoryHeldCount = previous == 0 ? 0 : 1;
        } else {
            playerSlotItems[source] = previous;
            playerSlotCounts[source] = previous == 0 ? 0 : 1;
        }
        repaint();
        return true;
    }


    private boolean savePlayerInventorySlots() {
        if (world == null || world.saveStoreName == null) return false;
        RecordStore rs = null;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(320);
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(0x4D434956);
            for (int i = 0; i < PLAYER_INVENTORY_SLOTS; i++) {
                int id = playerSlotItems[i];
                int count = playerSlotCounts[i];
                if (id < 0 || id >= ItemCatalog.COUNT || count <= 0 ||
                        (id == 0 && count != 0)) {
                    id = 0;
                    count = 0;
                }
                out.writeInt(id);
                out.writeInt(count);
            }
            // Store each equipped piece explicitly, independently of the
            // aggregate inventory counts saved in the world record.
            out.writeInt(ARMOR_SAVE_MAGIC);
            for (int i = 0; i < equippedArmor.length; i++) {
                int id = equippedArmor[i];
                out.writeInt(armorSlotForItem(id) == i ? id : 0);
            }
            if (world.mode == 0) out.writeInt(SURVIVAL_SLOTS_SAVE_MAGIC);
            out.flush();
            byte[] data = bytes.toByteArray();
            rs = RecordStore.openRecordStore(playerInventoryStoreName(), true);
            if (rs.getNumRecords() == 0) rs.addRecord(data, 0, data.length);
            else rs.setRecord(1, data, 0, data.length);
            out.close();
            return true;
        } catch (Exception problem) {
            System.out.println("MeCraft: no se pudo guardar inventario/armadura: " + problem);
            return false;
        } catch (OutOfMemoryError exhausted) {
            System.out.println("MeCraft: memoria insuficiente al guardar inventario/armadura");
            return false;
        } finally {
            if (rs != null) try { rs.closeRecordStore(); } catch (RecordStoreException ignored) { }
        }
    }

    private void openSurvivalInventory() {
        if (state != PLAYING || world == null || world.mode != 0) return;
        ensurePlayerInventorySlotsInitialized();
        reconcilePlayerInventorySlots();
        playerInventorySelection = clamp(world.selectedSlot, 0, 8) + 27;
        playerInventoryHeldItem = 0;
        playerInventoryHeldCount = 0;
        state = SURVIVAL_INVENTORY;
        clearKeys();
        repaint();
    }

    private void ensurePlayerInventorySlotsInitialized() {
        if (playerInventorySlotsInitialized) return;
        if (!loadPlayerInventorySlots()) {
            for (int i = 0; i < equippedArmor.length; i++) equippedArmor[i] = 0;
            buildPlayerInventorySlots();
        }
    }

    private void buildPlayerInventorySlots() {
        playerInventorySlotsInitialized = true;
        for (int i = 0; i < PLAYER_INVENTORY_SLOTS; i++) {
            playerSlotItems[i] = 0;
            playerSlotCounts[i] = 0;
        }
        for (int id = 0; id < playerInventoryOverflow.length; id++) playerInventoryOverflow[id] = 0;
        int[] remaining = new int[ItemCatalog.COUNT];
        for (int id = 1; id < ItemCatalog.COUNT; id++) remaining[id] = inventory[id];
        for (int slot = 0; slot < 9; slot++) {
            int id = hotbar[slot];
            if (id <= 0 || id >= ItemCatalog.COUNT || remaining[id] <= 0) continue;
            int amount = ItemCatalog.isTool(id) ? 1 :
                    Math.min(ItemCatalog.maxStack(id), remaining[id]);
            playerSlotItems[27 + slot] = id;
            playerSlotCounts[27 + slot] = amount;
            remaining[id] -= amount;
        }
        int slot = 0;
        for (int id = 1; id < ItemCatalog.COUNT && slot < PLAYER_MAIN_SLOTS; id++) {
            while (remaining[id] > 0 && slot < PLAYER_MAIN_SLOTS) {
                int amount = ItemCatalog.isTool(id) ? 1 : Math.min(ItemCatalog.maxStack(id), remaining[id]);
                playerSlotItems[slot] = id;
                playerSlotCounts[slot] = amount;
                remaining[id] -= amount;
                slot++;
            }
        }
        // Preserve item types that do not fit in the 36 visible slots.
        // They remain in the legacy inventory count until the player frees space.
        for (int id = 1; id < ItemCatalog.COUNT; id++)
            playerInventoryOverflow[id] = remaining[id];
    }

    private void closeSurvivalInventory() {
        if (state != SURVIVAL_INVENTORY || world == null) return;
        // Never lose a stack that is still attached to the cursor when closing.
        if (playerInventoryHeldItem > 0) {
            int target = playerInventorySelection;
            if (playerSlotItems[target] != 0) {
                target = -1;
                for (int i = 0; i < PLAYER_INVENTORY_SLOTS; i++)
                    if (playerSlotItems[i] == 0) { target = i; break; }
                if (target < 0) {
                    for (int i = 0; i < PLAYER_INVENTORY_SLOTS; i++) {
                        if (playerSlotItems[i] == playerInventoryHeldItem &&
                                !ItemCatalog.isTool(playerInventoryHeldItem) &&
                                playerSlotCounts[i] + playerInventoryHeldCount <= ItemCatalog.maxStack(playerInventoryHeldItem)) {
                            target = i; break;
                        }
                    }
                }
            }
            if (target >= 0) {
                if (playerSlotItems[target] == playerInventoryHeldItem)
                    playerSlotCounts[target] += playerInventoryHeldCount;
                else {
                    playerSlotItems[target] = playerInventoryHeldItem;
                    playerSlotCounts[target] = playerInventoryHeldCount;
                }
            } else {
                playerInventoryOverflow[playerInventoryHeldItem] += playerInventoryHeldCount;
            }
            playerInventoryHeldItem = 0;
            playerInventoryHeldCount = 0;
        }
        for (int id = 0; id < inventory.length; id++) inventory[id] = playerInventoryOverflow[id];
        for (int slot = 0; slot < PLAYER_INVENTORY_SLOTS; slot++) {
            int id = playerSlotItems[slot], amount = playerSlotCounts[slot];
            if (id > 0 && id < inventory.length && amount > 0) inventory[id] += amount;
        }
        for (int slot = 0; slot < 9; slot++) hotbar[slot] = playerSlotItems[27 + slot];
        copyInventoryToWorld();
        state = PLAYING;
        repaint();
    }

    private void movePlayerInventorySelection(int delta) {
        int row = playerInventorySelection / 9, col = playerInventorySelection % 9;
        if (delta == -1) col = (col + 8) % 9;
        else if (delta == 1) col = (col + 1) % 9;
        else row = clamp(row + (delta < 0 ? -1 : 1), 0, 3);
        playerInventorySelection = row * 9 + col;
    }

    private void clickPlayerInventorySlot() {
        int slot = clamp(playerInventorySelection, 0, PLAYER_INVENTORY_SLOTS - 1);
        int id = playerSlotItems[slot], amount = playerSlotCounts[slot];
        if (playerInventoryHeldItem == 0) {
            if (id == 0 || amount <= 0) return;
            playerInventoryHeldItem = id;
            playerInventoryHeldCount = amount;
            playerSlotItems[slot] = 0;
            playerSlotCounts[slot] = 0;
            return;
        }
        if (id == playerInventoryHeldItem && !ItemCatalog.isTool(id)) {
            int room = ItemCatalog.maxStack(id) - amount;
            if (room > 0) {
                int moved = Math.min(room, playerInventoryHeldCount);
                playerSlotItems[slot] = id;
                playerSlotCounts[slot] = amount + moved;
                playerInventoryHeldCount -= moved;
                if (playerInventoryHeldCount <= 0) {
                    playerInventoryHeldItem = 0;
                    playerInventoryHeldCount = 0;
                }
                return;
            }
        }
        playerSlotItems[slot] = playerInventoryHeldItem;
        playerSlotCounts[slot] = playerInventoryHeldCount;
        playerInventoryHeldItem = id;
        playerInventoryHeldCount = amount;
    }

    private void drawSurvivalInventory(Graphics g) {
        int w = getWidth(), h = getHeight();
        int left = (w - 176) / 2, top = (h - 166) / 2;
        if (inventoryTexture != null && inventoryTexture.getWidth() >= 176 &&
                inventoryTexture.getHeight() >= 166) {
            g.drawRegion(inventoryTexture, 0, 0, 176, 166, Sprite.TRANS_NONE,
                    left, top, Graphics.TOP | Graphics.LEFT);
        } else {
            g.setColor(198, 198, 198); g.fillRect(left, top, 176, 166);
            g.setColor(35, 35, 35); g.drawRect(left, top, 175, 165);
        }

        // inventory.png layout: preview x=25..78/y=7..78;
        // backpack slots begin at (7,83), hotbar at (7,141), 18px pitch.
        for (int slot = 0; slot < PLAYER_INVENTORY_SLOTS; slot++) {
            int x = left + 7 + (slot % 9) * 18;
            int y = slot < 27 ? top + 83 + (slot / 9) * 18 : top + 141;
            int id = playerSlotItems[slot], amount = playerSlotCounts[slot];
            if (slot == playerInventorySelection) {
                g.setColor(255, 255, 255);
                g.drawRect(x, y, 17, 17);
            }
            if (id > 0 && id < ItemCatalog.COUNT && amount > 0) {
                drawIcon(g, id, x + 1, y + 1, false);
                if (amount > 1 && !ItemCatalog.isTool(id))
                    drawOutlinedCount(g, Integer.toString(amount), x + 16, y + 16,
                            Graphics.RIGHT | Graphics.BOTTOM);
                if (ItemCatalog.isTool(id)) drawDurability(g, id, x + 1, y + 16);
            }
        }
        if (playerInventoryHeldItem > 0) {
            int x = left + 8 + (playerInventorySelection % 9) * 18;
            int y = playerInventorySelection < 27 ?
                    top + 84 + (playerInventorySelection / 9) * 18 : top + 142;
            drawIcon(g, playerInventoryHeldItem, x, y, false);
            if (playerInventoryHeldCount > 1)
                drawOutlinedCount(g, Integer.toString(playerInventoryHeldCount), x + 16, y + 16,
                        Graphics.RIGHT | Graphics.BOTTOM);
        }
        // Four dedicated armor slots are already drawn in inventory.png beside the player preview.
        for (int armorSlot = 0; armorSlot < 4; armorSlot++) {
            int armorId = equippedArmor[armorSlot];
            if (armorId > 0) drawIcon(g, armorId, left + 8, top + 8 + armorSlot * 18, false);
        }
        drawInventoryPlayerPreview(g, left, top);
        // Controls hint sits just below the inventory panel.
        g.setColor(35, 35, 35);
        g.drawString(Language.text("3 equipar  5 mover  # cerrar  * crafteo"),
                w / 2, top + 168, Graphics.TOP | Graphics.HCENTER);
    }

    private void drawInventoryPlayerPreview(Graphics g, int left, int top) {
        try {
            if (inventoryPlayerPreview == null || inventoryPreviewSkin != skinSelection) {
                Image skin = GameAssets.playerSkin(skinSelection);
                inventoryPlayerPreview = new InventoryPlayerPreview(skin, 54, 72);
                inventoryPreviewSkin = skinSelection;
            }
            int selectedColumn = playerInventorySelection % 9;
            int selectedRow = playerInventorySelection < 27 ?
                    playerInventorySelection / 9 : 3;
            float lookYaw = -22.0f + (selectedColumn - 4) * 5.0f;
            float lookPitch = (selectedRow - 1) * 4.0f;
            inventoryPlayerPreview.lookAt(lookYaw, lookPitch);
            inventoryPlayerPreview.setArmor(equippedArmor);
            Graphics3D graphics3D = Graphics3D.getInstance();
            graphics3D.bindTarget(g);
            try {
                graphics3D.setViewport(left + 25, top + 7, 54, 72);
                inventoryPlayerPreview.render(graphics3D);
            } finally {
                graphics3D.releaseTarget();
            }
        } catch (Throwable ignored) {
            // Keep the inventory usable if a device lacks enough M3G resources.
        }
    }

    private void openCrafting(boolean workbench) {
        if (state != PLAYING || world == null || (world.mode == 1 && !workbench)) return;
        state = workbench ? WORKBENCH : INVENTORY;
        recipeSelection = 0;
        recipeScroll = 0;
        inventoryPage = 0;
        clearKeys();
        repaint();
    }

    private void closeCrafting() {
        if (state == CHEST_INVENTORY) { saveChestContents(); state = PLAYING; repaint(); return; }
        if (state == SURVIVAL_INVENTORY) { closeSurvivalInventory(); return; }
        if (state == FURNACE_INVENTORY) { saveFurnaceContents(); state = PLAYING; repaint(); return; }
        if (state != INVENTORY && state != WORKBENCH) return;
        state = PLAYING;
        repaint();
    }

    private void craftSelected() {
        boolean workbench = state == WORKBENCH;
        if (state != INVENTORY && !workbench) return;
        int recipeCount = Crafting.count(workbench);
        if (recipeSelection < 0 || recipeSelection >= recipeCount) return;
        if (!workbench && Crafting.requiresWorkbench(recipeSelection)) return;
        if (!Crafting.craft(recipeSelection, inventory, world.mode == 1)) return;
        // Route crafted output through the same stable-slot allocator as pickups.
        ensurePlayerInventorySlotsInitialized();
        reconcilePlayerInventorySlots();
        copyInventoryToWorld();
        repaint();
    }

    private void moveRecipeSelection(int delta) {
        int count = Crafting.count(state == WORKBENCH);
        recipeSelection += delta;
        if (recipeSelection < 0) recipeSelection = count - 1;
        if (recipeSelection >= count) recipeSelection = 0;
        if (recipeSelection < recipeScroll) recipeScroll = recipeSelection;
        if (recipeSelection >= recipeScroll + 6) recipeScroll = recipeSelection - 5;
        repaint();
    }

    private void moveInventoryPage(int delta) {
        int pages = inventoryPageCount();
        inventoryPage = (inventoryPage + delta + pages) % pages;
        repaint();
    }

    private int inventoryPageCount() {
        int visibleBlocks = 0;
        for (int id = 1; id < Block.DECORATIVE_START; id++)
            if (id != Block.WATER && id != Block.BEDROCK && id != Block.LAVA) visibleBlocks++;
        int pageSize = 27 - visibleBlocks - 1;
        int items = ItemCatalog.COUNT - Block.COUNT;
        return Math.max(1, (items + pageSize - 1) / pageSize);
    }

    private void ensureLookRay() {
        if (lookRayValid && lookRayYaw == world.yaw && lookRayPitch == cameraPitch) return;
        double yaw = world.yaw * Math.PI / 180.0;
        double pitch = cameraPitch * Math.PI / 180.0;
        lookRaySinYaw = Math.sin(yaw);
        lookRayCosYaw = Math.cos(yaw);
        lookRaySinPitch = Math.sin(pitch);
        lookRayCosPitch = Math.cos(pitch);
        lookRayX = lookRaySinYaw * lookRayCosPitch;
        lookRayY = lookRaySinPitch;
        lookRayZ = lookRayCosYaw * lookRayCosPitch;
        lookRayYaw = world.yaw;
        lookRayPitch = cameraPitch;
        lookRayValid = true;
    }

    /** Short ray march; returns hit voxel and the previous empty voxel offset. */
    private int[] trace(float reach) {
        return trace(reach, false);
    }

    /** Ray trace variant used by empty buckets, which must be able to hit liquid voxels. */
    private int[] trace(float reach, boolean includeFluids) {
        ensureLookRay();
        float ox = world.playerX;
        float oy = world.playerY + PLAYER_EYE_HEIGHT;
        float oz = world.playerZ;
        float dirX = (float)lookRayX, dirY = (float)lookRayY, dirZ = (float)lookRayZ;
        int oldX = floorBlock(ox), oldY = floorBlock(oy), oldZ = floorBlock(oz);

        // Start at the same 0.35-block near offset as the old ray marcher, then
        // visit each voxel crossed by the ray exactly once (Amanatides-Woo DDA).
        float start = 0.35f;
        float enteredAt = start;
        int bx = floorBlock(ox + dirX * start);
        int by = floorBlock(oy + dirY * start);
        int bz = floorBlock(oz + dirZ * start);
        int stepX = dirX > 0.0f ? 1 : (dirX < 0.0f ? -1 : 0);
        int stepY = dirY > 0.0f ? 1 : (dirY < 0.0f ? -1 : 0);
        int stepZ = dirZ > 0.0f ? 1 : (dirZ < 0.0f ? -1 : 0);
        float deltaX = stepX == 0 ? Float.MAX_VALUE : Math.abs(1.0f / dirX);
        float deltaY = stepY == 0 ? Float.MAX_VALUE : Math.abs(1.0f / dirY);
        float deltaZ = stepZ == 0 ? Float.MAX_VALUE : Math.abs(1.0f / dirZ);
        float maxX = stepX > 0 ? (bx + 1.0f - ox) / dirX :
                (stepX < 0 ? (bx - ox) / dirX : Float.MAX_VALUE);
        float maxY = stepY > 0 ? (by + 1.0f - oy) / dirY :
                (stepY < 0 ? (by - oy) / dirY : Float.MAX_VALUE);
        float maxZ = stepZ > 0 ? (bz + 1.0f - oz) / dirZ :
                (stepZ < 0 ? (bz - oz) / dirZ : Float.MAX_VALUE);

        while (true) {
            byte id = world.get(bx, by, bz);
            if (id != Block.AIR && (includeFluids || !Block.isFluid(id))) {
                if (Block.isPartial(id, world.metadataAt(bx, by, bz))) {
                    float hitDistance = Block.rayHitDistance(id, world.metadataAt(bx, by, bz),
                            ox, oy, oz, dirX, dirY, dirZ, bx, by, bz);
                    if (hitDistance < 0.0f || hitDistance > reach) {
                        // The ray crossed the voxel's empty portion; keep walking.
                    } else {
                        traceHitY = oy + dirY * hitDistance;
                        int[] hit = traceResult;
                        hit[0] = bx; hit[1] = by; hit[2] = bz;
                        hit[3] = oldX - bx; hit[4] = oldY - by; hit[5] = oldZ - bz;
                        return hit;
                    }
                } else {
                    traceHitY = oy + dirY * enteredAt;
                    int[] hit = traceResult;
                    hit[0] = bx; hit[1] = by; hit[2] = bz;
                    hit[3] = oldX - bx; hit[4] = oldY - by; hit[5] = oldZ - bz;
                    return hit;
                }
            }
            oldX = bx; oldY = by; oldZ = bz;
            float next = Math.min(maxX, Math.min(maxY, maxZ));
            if (next > reach) return null;
            // Advance all axes crossed at a voxel edge/corner together.
            if (maxX <= next + 0.00001f) { bx += stepX; maxX += deltaX; }
            if (maxY <= next + 0.00001f) { by += stepY; maxY += deltaY; }
            if (maxZ <= next + 0.00001f) { bz += stepZ; maxZ += deltaZ; }
            enteredAt = next;
        }
    }

    private int hotbarIndex(int id) {
        for (int i = 0; i < hotbar.length; i++) if (hotbar[i] == id) return i;
        return -1;
    }

    private int emptyHotbarIndex() {
        for (int i = 0; i < hotbar.length; i++)
            if (playerInventorySlotsInitialized ? playerSlotItems[27 + i] == 0 : inventory[hotbar[i]] == 0) return i;
        return -1;
    }

    private void ensureHotbarItem(int id) {
        if (hotbarIndex(id) >= 0) return;
        ensurePlayerInventorySlotsInitialized();
        reconcilePlayerInventorySlots();
    }

    private void restoreHotbarItem(int id) {
        for (int i = 0; i < hotbar.length; i++) {
            if (hotbar[i] == id) hotbar[i] = DEFAULT_HOTBAR[i];
        }
    }

    /** Java ME compatible floor conversion, including negative coordinates. */
    private int floorBlock(double value) {
        int result = (int)value;
        return value < result ? result - 1 : result;
    }

    public synchronized void keyPressed(int keyCode) {
        if (endPortalTransitionPending) return;
        if (state == PLAYER_DEBUG) {
            int action = gameAction(keyCode);
            if (keyCode == KEY_NUM0 || keyCode == KEY_POUND) {
                state = SETTINGS;
            } else if (keyCode == KEY_NUM2 || action == UP) {
                debugPlayerSelection = (debugPlayerSelection + 3) % 4;
            } else if (keyCode == KEY_NUM8 || action == DOWN) {
                debugPlayerSelection = (debugPlayerSelection + 1) % 4;
            } else if (keyCode == KEY_NUM4 || action == LEFT) {
                changeDebugPlayerOption(-1);
            } else if (keyCode == KEY_NUM6 || action == RIGHT ||
                    keyCode == KEY_NUM5 || action == FIRE) {
                changeDebugPlayerOption(1);
            }
            repaint();
            return;
        }
        if (state == DEBUG_ITEMS) {
            int action = gameAction(keyCode);
            if (keyCode == KEY_NUM0 || keyCode == KEY_POUND) {
                state = MENU;
                debugItemScroll = 0;
            } else if (keyCode == KEY_NUM2 || action == UP) {
                if (debugItemScroll > 0) debugItemScroll--;
            } else if (keyCode == KEY_NUM8 || action == DOWN) {
                int visible = Math.max(1, (getHeight() - 48) / 18);
                int maxScroll = Math.max(0, ItemCatalog.COUNT - 1 - visible);
                if (debugItemScroll < maxScroll) debugItemScroll++;
            } else if (keyCode == KEY_NUM4 || action == LEFT) {
                debugItemScroll = Math.max(0, debugItemScroll - 8);
            } else if (keyCode == KEY_NUM6 || action == RIGHT) {
                int visible = Math.max(1, (getHeight() - 48) / 18);
                int maxScroll = Math.max(0, ItemCatalog.COUNT - 1 - visible);
                debugItemScroll = Math.min(maxScroll, debugItemScroll + 8);
            }
            repaint();
            return;
        }
        if (state == LAN_MENU) {
            int action = gameAction(keyCode);
            if (action == UP || keyCode == KEY_NUM2) lanMenuSelection = (lanMenuSelection + 2) % 3;
            else if (action == DOWN || keyCode == KEY_NUM8) lanMenuSelection = (lanMenuSelection + 1) % 3;
            else if (action == FIRE || keyCode == KEY_NUM5) activateLanSelection();
            else if (keyCode == KEY_NUM0) { state = MENU; repaint(); }
            repaint();
            return;
        }
        if (state == LAN_HOSTING || state == LAN_CONNECTING || state == LAN_CONNECTED) {
            if (keyCode == KEY_NUM0 || keyCode == KEY_STAR || isLeftSoftkey(keyCode)) {
                closeLanSession();
                state = LAN_MENU;
                lanStatus = lanLabel("Sesion cerrada", "Session closed");
                repaint();
            } else if (keyCode == KEY_NUM5 || gameAction(keyCode) == FIRE) {
                if (state == LAN_HOSTING && lanPlayerCount < 2) {
                    lanStatus = lanLabel("Espera a que se una otro jugador.", "Waiting for another player.");
                } else if (state == LAN_HOSTING || state == LAN_CONNECTED) {
                    startLanWorld();
                }
                repaint();
            }
            return;
        }
        if (state == LAN_MENU) {
            int action = gameAction(keyCode);
            if (action == UP || keyCode == KEY_NUM2) lanMenuSelection = (lanMenuSelection + 2) % 3;
            else if (action == DOWN || keyCode == KEY_NUM8) lanMenuSelection = (lanMenuSelection + 1) % 3;
            else if (action == FIRE || keyCode == KEY_NUM5) activateLanSelection();
            else if (keyCode == KEY_NUM0) { state = MENU; repaint(); }
            repaint();
            return;
        }
        if (state == LAN_HOSTING || state == LAN_CONNECTING || state == LAN_CONNECTED) {
            if (keyCode == KEY_NUM0 || keyCode == KEY_STAR || isLeftSoftkey(keyCode)) {
                closeLanSession();
                state = LAN_MENU;
                lanStatus = lanLabel("Sesion cerrada", "Session closed");
                repaint();
            }
            return;
        }
        if (state == TOUCH_SETUP) {
            int action = gameAction(keyCode);
            if (keyCode == KEY_NUM2 || keyCode == KEY_NUM4 || action == UP || action == LEFT) {
                touchSetupSelection = 0;
                repaint();
            } else if (keyCode == KEY_NUM8 || keyCode == KEY_NUM6 || action == DOWN || action == RIGHT) {
                touchSetupSelection = 1;
                repaint();
            } else if (keyCode == KEY_NUM1) chooseTouchMode(true);
            else if (keyCode == KEY_NUM0 || keyCode == KEY_NUM3) chooseTouchMode(false);
            else if (keyCode == KEY_NUM5 || action == FIRE) chooseTouchMode(touchSetupSelection == 0);
            return;
        }
        if (state == ERROR && diagnosticError) {
            int action = gameAction(keyCode);
            if (action == UP || keyCode == KEY_NUM2) {
                if (diagnosticScroll > 0) diagnosticScroll--;
                repaint();
            } else if (action == DOWN || keyCode == KEY_NUM8) {
                int max = Math.max(12, getWidth() / Math.max(5, Font.getDefaultFont().charWidth('M')));
                int total = wrappedLineCount(errorMessage, max);
                int visible = Math.max(1, (getHeight() - 58) / (Font.getDefaultFont().getHeight() + 2));
                if (diagnosticScroll < total - visible) diagnosticScroll++;
                repaint();
            } else if (action == FIRE || keyCode == KEY_NUM5 || keyCode == KEY_NUM0) {
                backToMenu();
            }
            return;
        }
        if (state == WORLD_SELECT) {
            int action = gameAction(keyCode);
            if (keyCode == KEY_NUM2 || action == UP) moveWorldSelection(-1);
            else if (keyCode == KEY_NUM8 || action == DOWN) moveWorldSelection(1);
            else if (keyCode == KEY_NUM1 && worldSelection < savedWorlds.length) {
                worldDeleteSelection = worldSelection;
                worldDeleteFailed = false;
                worldDeleteFromOptions = false;
                worldDeleteButtonSelection = 1;
                state = WORLD_DELETE;
                repaint();
            }
            else if (keyCode == KEY_NUM6 || action == RIGHT) openWorldOptions(worldSelection);
            else if (keyCode == KEY_NUM5 || action == FIRE) activateWorldSelection();
            else if (keyCode == KEY_NUM0) backToMainMenu();
            return;
        }
        if (state == WORLD_OPTIONS) {
            int action = gameAction(keyCode);
            if (keyCode == KEY_NUM2 || action == UP) worldOptionsSelection = (worldOptionsSelection + 4) % 5;
            else if (keyCode == KEY_NUM8 || action == DOWN) worldOptionsSelection = (worldOptionsSelection + 1) % 5;
            else if (worldOptionsSelection == 0 && (keyCode == KEY_NUM5 || action == FIRE)) openSavedWorldNameInput();
            else if ((worldOptionsSelection == 1 || worldOptionsSelection == 2) &&
                    (keyCode == KEY_NUM4 || action == LEFT || keyCode == KEY_NUM6 || action == RIGHT || keyCode == KEY_NUM5 || action == FIRE))
                changeSavedWorldOption(worldOptionsSelection, (keyCode == KEY_NUM4 || action == LEFT) ? -1 : 1);
            else if (worldOptionsSelection == 3 && (keyCode == KEY_NUM5 || action == FIRE)) {
                worldDeleteSelection = worldOptionsIndex;
                worldDeleteFailed = false;
                worldDeleteFromOptions = true;
                worldDeleteButtonSelection = 1;
                state = WORLD_DELETE;
                repaint();
            } else if (worldOptionsSelection == 4 && (keyCode == KEY_NUM5 || action == FIRE || keyCode == KEY_NUM0)) {
                state = WORLD_SELECT;
                repaint();
            } else if (keyCode == KEY_NUM0) { state = WORLD_SELECT; repaint(); }
            repaint();
            return;
        }
        if (state == WORLD_DELETE) {
            int action = gameAction(keyCode);
            if (keyCode == KEY_NUM4 || action == LEFT || keyCode == KEY_NUM6 || action == RIGHT)
                worldDeleteButtonSelection = 1 - worldDeleteButtonSelection;
            else if (keyCode == KEY_NUM5 || action == FIRE) {
                if (worldDeleteButtonSelection == 0) {
                    if (worldDeleteSelection >= 0 && worldDeleteSelection < savedWorlds.length &&
                        VoxelWorld.deleteWorld(savedWorlds[worldDeleteSelection].storeName)) {
                        refreshWorldList();
                        worldSelection = worldDeleteSelection;
                        if (worldSelection > savedWorlds.length) worldSelection = savedWorlds.length;
                        state = WORLD_SELECT;
                    } else worldDeleteFailed = true;
                } else {
                    state = worldDeleteFromOptions ? WORLD_OPTIONS : WORLD_SELECT;
                    worldDeleteFailed = false;
                }
                repaint();
            } else if (keyCode == KEY_NUM0) {
                state = worldDeleteFromOptions ? WORLD_OPTIONS : WORLD_SELECT;
                worldDeleteFailed = false;
                repaint();
            }
            return;
        }
        if (state == WORLD_CREATE) {
            int action = gameAction(keyCode);
            if (keyCode == KEY_NUM2 || action == UP) {
                if (createSelection > 0) createSelection--;
                repaint();
            } else if (keyCode == KEY_NUM8 || action == DOWN) {
                if (createSelection < 7) createSelection++;
                repaint();
            } else if (keyCode == KEY_NUM4 || action == LEFT) changeCreateOption(-1);
            else if (keyCode == KEY_NUM6 || action == RIGHT) changeCreateOption(1);
            else if (keyCode == KEY_NUM5 || action == FIRE) activateCreateSelection();
            else if (keyCode == KEY_NUM0) { state = WORLD_SELECT; repaint(); }
            return;
        }
        if (state == WORLD_NAME) {
            return;
        }
        if (state == SETTINGS) {
            int action = gameAction(keyCode);
            if (keyCode == KEY_NUM2 || action == UP) {
                settingsSelection = (settingsSelection + 9) % 10;
                repaint();
            } else if (keyCode == KEY_NUM8 || action == DOWN) {
                settingsSelection = (settingsSelection + 1) % 10;
                repaint();
            } else if (settingsSelection == 0 && (keyCode == KEY_NUM4 || action == LEFT)) changeFrameRate(-1);
            else if (settingsSelection == 0 && (keyCode == KEY_NUM6 || action == RIGHT)) changeFrameRate(1);
            else if (settingsSelection == 1 && (keyCode == KEY_NUM4 || action == LEFT)) changeSensitivity(-1);
            else if (settingsSelection == 1 && (keyCode == KEY_NUM6 || action == RIGHT)) changeSensitivity(1);
            else if (settingsSelection == 2 && (keyCode == KEY_NUM4 || action == LEFT)) changeRenderDistance(-1);
            else if (settingsSelection == 2 && (keyCode == KEY_NUM6 || action == RIGHT)) changeRenderDistance(1);
            else if (settingsSelection == 3 && (keyCode == KEY_NUM5 || action == FIRE)) { skinReturnState=SETTINGS; openSkinSelect(); }
            else if (settingsSelection == 4 && (keyCode == KEY_NUM4 || action == LEFT ||
                    keyCode == KEY_NUM6 || action == RIGHT)) changeLanguage();
            else if (settingsSelection == 5 && (keyCode == KEY_NUM5 || action == FIRE)) {
                controlsReturnSettings = true;
                state = CONTROLS;
                repaint();
            } else if (settingsSelection == 6 && (keyCode == KEY_NUM4 || action == LEFT ||
                    keyCode == KEY_NUM6 || action == RIGHT || keyCode == KEY_NUM5 || action == FIRE)) {
                touchEnabled = !touchEnabled;
                saveSettings();
                repaint();
            } else if (settingsSelection == 7 && (keyCode == KEY_NUM4 || action == LEFT ||
                    keyCode == KEY_NUM6 || action == RIGHT || keyCode == KEY_NUM5 || action == FIRE)) {
                economicMode = !economicMode;
                VoxelWorld.economicModeEnabled = economicMode;
                saveSettings();
                repaint();
            } else if (settingsSelection == 8 && (keyCode == KEY_NUM4 || action == LEFT)) {
                changeGameVolume(-10);
            } else if (settingsSelection == 8 && (keyCode == KEY_NUM6 || action == RIGHT)) {
                changeGameVolume(10);
            } else if (settingsSelection == 9 && (keyCode == KEY_NUM4 || action == LEFT ||
                    keyCode == KEY_NUM6 || action == RIGHT || keyCode == KEY_NUM5 || action == FIRE)) {
                lightingEnabled = !lightingEnabled;
                if (renderer != null) renderer.setLightingEnabled(lightingEnabled);
                saveSettings();
                repaint();
            } else if (keyCode == KEY_NUM0 || keyCode == KEY_POUND) {
                state = settingsReturnState;
                repaint();
            }
            return;
        }
        if (state == CONTROLS) {
            int action = gameAction(keyCode);
            if (controlsListening) {
                if (keyCode == KEY_NUM0) {
                    controlsListening = false;
                    controlsMessage = "Asignacion cancelada";
                } else assignControl(keyCode);
                repaint();
            } else if (keyCode == KEY_NUM7) {
                customControls[controlsSelection] = false;
                controlCodes[controlsSelection] = 0;
                controlsMessage = "Control restaurado";
                saveSettings();
                repaint();
            } else if (keyCode == KEY_NUM2 || action == UP) moveControlSelection(-1);
            else if (keyCode == KEY_NUM8 || action == DOWN) moveControlSelection(1);
            else if (keyCode == KEY_NUM5 || action == FIRE) {
                controlsListening = true;
                controlsMessage = "Pulsa una tecla nueva (0 cancela)";
                repaint();
            } else if (keyCode == KEY_NUM0 || keyCode == KEY_POUND) {
                controlsListening = false;
                state = controlsReturnSettings ? SETTINGS : MENU;
                repaint();
            }
            return;
        }
        if (state == SKIN_SELECT) {
            if (keyCode == KEY_NUM4 || gameAction(keyCode) == LEFT) {
                skinSelection = (skinSelection + 4) % 5;
                if (skinGallery != null) skinGallery.selectSkin(skinSelection);
                repaint();
            } else if (keyCode == KEY_NUM6 || gameAction(keyCode) == RIGHT) {
                skinSelection = (skinSelection + 1) % 5;
                if (skinGallery != null) skinGallery.selectSkin(skinSelection);
                repaint();
            } else if (keyCode == KEY_NUM5 || gameAction(keyCode) == FIRE) {
                selectedPlayerSkin = skinSelection;
                if (renderer != null) renderer.setPlayerSkinIndex(selectedPlayerSkin);
                saveSettings();
                skinGallery = null;
                state = skinReturnState;
                repaint();
            } else if (keyCode == KEY_NUM0 || keyCode == KEY_POUND) {
                skinGallery = null;
                state = skinReturnState;
                repaint();
            }
            return;
        }
        if (state == GAME_OVER) {
            int action = gameAction(keyCode);
            if (keyCode == KEY_NUM2 || action == UP) {
                gameOverSelection = (gameOverSelection + 1) % 2;
                repaint();
            } else if (keyCode == KEY_NUM8 || action == DOWN) {
                gameOverSelection = (gameOverSelection + 1) % 2;
                repaint();
            } else if (keyCode == KEY_NUM5 || action == FIRE) activateGameOverSelection();
            else if (keyCode == KEY_NUM0) {
                gameOverSelection = 1;
                activateGameOverSelection();
            }
            return;
        }
        if (state == MENU && keyCode >= KEY_NUM1 && keyCode <= KEY_NUM9) {
            int digit = keyCode - KEY_NUM0;
            if (digit == debugMenuSequence + 1) {
                debugMenuSequence++;
                if (debugMenuSequence == 9) {
                    debugMenuSequence = 0;
                    debugItemScroll = 0;
                    state = DEBUG_ITEMS;
                }
            } else {
                debugMenuSequence = digit == 1 ? 1 : 0;
            }
            repaint();
            return;
        }
        if (state == MENU || state == PAUSED || state == ERROR) {
            if (state == MENU) debugMenuSequence = 0;
            int action = gameAction(keyCode);
            if (action == UP || keyCode == KEY_NUM2) moveSelection(-1);
            else if (action == DOWN || keyCode == KEY_NUM8) moveSelection(1);
            else if (action == FIRE || keyCode == KEY_NUM5) activateSelection();
            else if (keyCode == KEY_NUM0) backToMenu();
            return;
        }
        if (state == SURVIVAL_INVENTORY) {
            int action = gameAction(keyCode);
            if (keyCode == KEY_POUND || keyCode == KEY_NUM0) closeSurvivalInventory();
            else if (keyCode == KEY_STAR) { closeSurvivalInventory(); openCrafting(false); }
            else if (keyCode == KEY_NUM2 || action == UP) movePlayerInventorySelection(-9);
            else if (keyCode == KEY_NUM8 || action == DOWN) movePlayerInventorySelection(9);
            else if (keyCode == KEY_NUM4 || action == LEFT) movePlayerInventorySelection(-1);
            else if (keyCode == KEY_NUM6 || action == RIGHT) movePlayerInventorySelection(1);
            else if (keyCode == KEY_NUM3) equipSelectedArmor();
            else if (keyCode == KEY_NUM5 || action == FIRE) clickPlayerInventorySlot();
            repaint();
            return;
        }
        if (state == FURNACE_INVENTORY) {
            int action=gameAction(keyCode);
            if(keyCode==KEY_POUND||keyCode==KEY_NUM0)closeCrafting();
            else if(keyCode==KEY_NUM2||action==UP)moveFurnaceSelection(-9);
            else if(keyCode==KEY_NUM8||action==DOWN)moveFurnaceSelection(9);
            else if(keyCode==KEY_NUM4||action==LEFT)moveFurnaceSelection(-1);
            else if(keyCode==KEY_NUM6||action==RIGHT)moveFurnaceSelection(1);
            else if(keyCode==KEY_NUM5||action==FIRE)transferFurnaceSlot();
            repaint();return;
        }
        if (state == CHEST_INVENTORY) {
            int action = gameAction(keyCode);
            if (keyCode == KEY_POUND || keyCode == KEY_NUM0) closeCrafting();
            else if (keyCode == KEY_NUM2 || action == UP) chestSelection = (chestSelection + 54) % 63;
            else if (keyCode == KEY_NUM8 || action == DOWN) chestSelection = (chestSelection + 9) % 63;
            else if (keyCode == KEY_NUM4 || action == LEFT) chestSelection = chestSelection % 9 == 0 ? chestSelection + 8 : chestSelection - 1;
            else if (keyCode == KEY_NUM6 || action == RIGHT) chestSelection = chestSelection % 9 == 8 ? chestSelection - 8 : chestSelection + 1;
            else if (keyCode == KEY_NUM5 || action == FIRE) transferChestSlot();
            repaint();
            return;
        }
        if (state == INVENTORY || state == WORKBENCH) {
            int action = gameAction(keyCode);
            if (keyCode == KEY_POUND || keyCode == KEY_NUM0) closeCrafting();
            else if (keyCode == KEY_NUM2 || action == UP) moveRecipeSelection(-1);
            else if (keyCode == KEY_NUM8 || action == DOWN) moveRecipeSelection(1);
            else if (keyCode == KEY_NUM4 || action == LEFT) moveInventoryPage(-1);
            else if (keyCode == KEY_NUM6 || action == RIGHT) moveInventoryPage(1);
            else if (keyCode == KEY_NUM5 || action == FIRE) craftSelected();
            return;
        }
        if (state == CREATIVE_INVENTORY) {
            int action = gameAction(keyCode);
            if (keyCode == KEY_POUND || keyCode == KEY_NUM0) closeCreativeInventory();
            else if (keyCode == KEY_NUM2 || action == UP) moveCreativeSelection(-9);
            else if (keyCode == KEY_NUM8 || action == DOWN) moveCreativeSelection(9);
            else if (keyCode == KEY_NUM4 || action == LEFT) moveCreativeSelection(-1);
            else if (keyCode == KEY_NUM6 || action == RIGHT) moveCreativeSelection(1);
            else if (keyCode == KEY_NUM5 || action == FIRE) selectCreativeBlock();
            return;
        }
        if (state != PLAYING) return;
        // Handle the S730's left softkey as a normal Canvas key when the MIDP
        // implementation exposes a recognizable softkey name. Do not add a
        // Command: that would hand the key to the native MIDP command bar.
        if (isLeftSoftkey(keyCode)) {
            togglePerspective();
            return;
        }
        if (isControlKey(CONTROL_INVENTORY, keyCode, KEY_POUND, 0)) {
            if (world.mode == 1) openCreativeInventory();
            else openSurvivalInventory();
            return;
        }
        if (isControlKey(CONTROL_FORWARD, keyCode, KEY_NUM2, 0)) {
            if (!keys[2]) {
                boolean canStartSprint = playerPhysics.isOnGround() &&
                        !(world.mode == 1 && flying) && !playerPhysics.isInLiquid(world);
                if (canStartSprint && sprintToggleTimer > 0) {
                    sprinting = true;
                    sprintToggleTimer = 0;
                } else {
                    sprinting = false;
                    sprintToggleTimer = canStartSprint ? 7 : 0;
                }
            }
            keys[2] = true;
        }
        else if (isControlKey(CONTROL_BACK, keyCode, KEY_NUM8, 0)) keys[8] = true;
        else if (isControlKey(CONTROL_STRAFE_LEFT, keyCode, KEY_NUM4, 0)) keys[4] = true;
        else if (isControlKey(CONTROL_STRAFE_RIGHT, keyCode, KEY_NUM6, 0)) keys[6] = true;
        else if (isControlKey(CONTROL_MINE, keyCode, KEY_NUM1, 0)) {
            if (!keys[1] && renderer != null) {
                if (breakNearbyMinecart()) {
                    keys[1] = true;
                    return;
                }
                ensureLookRay();
                int mobHit = renderer.hitMob(world, (float)lookRayX, (float)lookRayY,
                        (float)lookRayZ, heldAttackDamage());
                if (mobHit >= 0) {
                    if (mobHit > 0) onMobHit(mobHit);
                    keys[1] = true;
                    return;
                }
                renderer.swingHand();
            }
            keys[1] = true;
        }
        if (isControlKey(CONTROL_LOOK_UP, keyCode, 0, UP)) {
            perspectiveUpHeld = true;
            if (perspectiveModifierHeld) {
                if (!perspectiveChordConsumed) {
                    togglePerspective();
                    perspectiveChordConsumed = true;
                }
                lookUp = false;
                descendHeld = false;
            } else lookUp = true;
        }
        if (isControlKey(CONTROL_LOOK_DOWN, keyCode, 0, DOWN)) lookDown = true;
        if (isControlKey(CONTROL_LOOK_LEFT, keyCode, 0, LEFT)) lookLeft = true;
        if (isControlKey(CONTROL_LOOK_RIGHT, keyCode, 0, RIGHT)) lookRight = true;
        boolean toggledFlight = false;
        if (isControlKey(CONTROL_JUMP, keyCode, KEY_NUM5, 0)) {
            if (!jumpHeld && world.mode == 1) {
                long now = System.currentTimeMillis();
                if (hasJumpTap && now - lastJumpTap <= 350L) {
                    flying = !flying;
                    toggledFlight = true;
                    hasJumpTap = false;
                    playerPhysics.clearVerticalMotion();
                } else {
                    hasJumpTap = true;
                    lastJumpTap = now;
                }
            }
            jumpHeld = !(toggledFlight && !flying);
        }
        if (isControlKey(CONTROL_DESCEND, keyCode, KEY_NUM0, 0)) {
            perspectiveModifierHeld = true;
            if (perspectiveUpHeld) {
                if (!perspectiveChordConsumed) {
                    togglePerspective();
                    perspectiveChordConsumed = true;
                }
                lookUp = false;
                descendHeld = false;
            } else if (world.mode == 1) descendHeld = true;
        }
        if (isControlKey(CONTROL_USE, keyCode, KEY_NUM3, 0)) useSelectedItem();
        if (isControlKey(CONTROL_SLOT_PREVIOUS, keyCode, KEY_NUM7, 0)) cycleSlot(-1);
        if (isControlKey(CONTROL_SLOT_NEXT, keyCode, KEY_NUM9, 0)) cycleSlot(1);
        if (isControlKey(CONTROL_PAUSE, keyCode, KEY_STAR, 0)) openPause();
    }

    public synchronized void keyReleased(int keyCode) {
        if (isControlKey(CONTROL_JUMP, keyCode, KEY_NUM5, 0)) jumpHeld = false;
        if (isControlKey(CONTROL_DESCEND, keyCode, KEY_NUM0, 0)) {
            descendHeld = false;
            perspectiveModifierHeld = false;
            perspectiveChordConsumed = false;
        }
        if (isControlKey(CONTROL_MINE, keyCode, KEY_NUM1, 0)) cancelMining();
        else if (isControlKey(CONTROL_FORWARD, keyCode, KEY_NUM2, 0)) {
            keys[2] = false;
            sprinting = false;
        }
        else if (isControlKey(CONTROL_BACK, keyCode, KEY_NUM8, 0)) keys[8] = false;
        else if (isControlKey(CONTROL_STRAFE_LEFT, keyCode, KEY_NUM4, 0)) keys[4] = false;
        else if (isControlKey(CONTROL_STRAFE_RIGHT, keyCode, KEY_NUM6, 0)) keys[6] = false;
        if (isControlKey(CONTROL_LOOK_UP, keyCode, 0, UP)) {
            lookUp = false;
            perspectiveUpHeld = false;
            perspectiveChordConsumed = false;
        }
        if (isControlKey(CONTROL_LOOK_DOWN, keyCode, 0, DOWN)) lookDown = false;
        if (isControlKey(CONTROL_LOOK_LEFT, keyCode, 0, LEFT)) lookLeft = false;
        if (isControlKey(CONTROL_LOOK_RIGHT, keyCode, 0, RIGHT)) lookRight = false;
    }

    private void moveSelection(int delta) {
        if (state == MENU) {
            menuSelection = (menuSelection + delta + 5) % 5;
        } else if (state == PAUSED) {
            pauseSelection = (pauseSelection + delta + PAUSE_ROWS.length) % PAUSE_ROWS.length;
        }
    }

    private void changeFrameRate(int delta) {
        targetFrameRate += delta * 10;
        if (targetFrameRate < MIN_FRAME_RATE) targetFrameRate = MAX_FRAME_RATE;
        if (targetFrameRate > MAX_FRAME_RATE) targetFrameRate = MIN_FRAME_RATE;
        saveSettings();
        repaint();
    }

    private float cameraSensitivityScale() {
        if (cameraSensitivity == 0) return 0.5f;
        if (cameraSensitivity == 1) return 0.75f;
        if (cameraSensitivity == 3) return 1.25f;
        if (cameraSensitivity >= 4) return 1.5f;
        return 1.0f;
    }

    private void changeSensitivity(int delta) {
        cameraSensitivity = (cameraSensitivity + delta + 5) % 5;
        saveSettings();
        repaint();
    }

    private void changeRenderDistance(int delta) {
        renderDistance += delta;
        if (renderDistance < 0) renderDistance = 4;
        if (renderDistance > 4) renderDistance = 0;
        saveSettings();
        repaint();
    }

    private void changeGameVolume(int delta) {
        gameVolume += delta;
        if (gameVolume < 0) gameVolume = 100;
        if (gameVolume > 100) gameVolume = 0;
        if (music != null) music.setVolume(gameVolume);
        saveSettings();
        repaint();
    }

    private void saveSettings() {
        GameSettings.save(new int[] { targetFrameRate, cameraSensitivity, selectedPlayerSkin,
                                      language, renderDistance, touchEnabled ? 1 : 0,
                                      economicMode ? 1 : 0, gameVolume, lightingEnabled ? 1 : 0 },
                controlCodes, customControls);
    }

    private void changeLanguage() {
        language = language == Language.ENGLISH ? Language.SPANISH : Language.ENGLISH;
        Language.set(language);
        if ("World 1".equals(newWorldName) || "Mundo 1".equals(newWorldName))
            newWorldName = defaultWorldName(savedWorlds.length + 1);
        saveSettings();
        repaint();
    }

    private String defaultWorldName(int number) {
        return Language.text("Mundo") + " " + number;
    }

    private boolean isControlKey(int control, int keyCode, int defaultKeyCode, int defaultAction) {
        if (customControls[control]) return controlCodes[control] == keyCode;
        for (int i = 0; i < customControls.length; i++)
            if (i != control && customControls[i] && controlCodes[i] == keyCode) return false;
        if (defaultKeyCode != 0 && keyCode == defaultKeyCode) return true;
        return defaultAction != 0 && !isNumericKey(keyCode) && gameAction(keyCode) == defaultAction;
    }

    private boolean isNumericKey(int keyCode) {
        return keyCode >= KEY_NUM0 && keyCode <= KEY_NUM9;
    }

    private void assignControl(int keyCode) {
        for (int i = 0; i < customControls.length; i++) {
            if (i != controlsSelection && customControls[i] && controlCodes[i] == keyCode) {
                controlsMessage = "Esa tecla ya esta asignada";
                return;
            }
        }
        controlCodes[controlsSelection] = keyCode;
        customControls[controlsSelection] = true;
        controlsListening = false;
        controlsMessage = "Control guardado";
        saveSettings();
    }

    private void moveControlSelection(int delta) {
        controlsSelection = (controlsSelection + delta + CONTROL_COUNT) % CONTROL_COUNT;
        int rows = controlsVisibleRows();
        if (controlsSelection < controlsScroll) controlsScroll = controlsSelection;
        else if (controlsSelection >= controlsScroll + rows) controlsScroll = controlsSelection - rows + 1;
        controlsMessage = null;
        repaint();
    }

    private int controlsVisibleRows() {
        int height = getHeight();
        int panelY = Math.max(12, (height - 238) / 2);
        int panelHeight = Math.min(height - panelY - 8, 238);
        int rowHeight = Font.getDefaultFont().getHeight() + 3;
        return Math.max(1, (panelHeight - 86) / rowHeight);
    }

    private String controlKeyName(int control) {
        if (!customControls[control]) {
            if (control == CONTROL_LOOK_UP) return "Dpad arriba";
            if (control == CONTROL_LOOK_DOWN) return "Dpad abajo";
            if (control == CONTROL_LOOK_LEFT) return "Dpad izquierda";
            if (control == CONTROL_LOOK_RIGHT) return "Dpad derecha";
            if (control == CONTROL_FORWARD) return "2";
            if (control == CONTROL_BACK) return "8";
            if (control == CONTROL_STRAFE_LEFT) return "4";
            if (control == CONTROL_STRAFE_RIGHT) return "6";
            if (control == CONTROL_JUMP) return "5";
            if (control == CONTROL_MINE) return "1";
            if (control == CONTROL_USE) return "3";
            if (control == CONTROL_INVENTORY) return "#";
            if (control == CONTROL_SLOT_PREVIOUS) return "7";
            if (control == CONTROL_SLOT_NEXT) return "9";
            if (control == CONTROL_PAUSE) return "*";
            if (control == CONTROL_DESCEND) return "0";
        }
        int code = controlCodes[control];
        if (code >= KEY_NUM0 && code <= KEY_NUM9) return Integer.toString(code - KEY_NUM0);
        if (code == KEY_POUND) return "#";
        if (code == KEY_STAR) return "*";
        int action = gameAction(code);
        if (action == UP) return "Dpad arriba";
        if (action == DOWN) return "Dpad abajo";
        if (action == LEFT) return "Dpad izquierda";
        if (action == RIGHT) return "Dpad derecha";
        return Integer.toString(code);
    }

    private void openSkinSelect() {
        skinSelection = selectedPlayerSkin;
        try {
            skinGallery = new SkinGallery(getWidth(), Math.max(1, getHeight() - 120));
            skinGallery.selectSkin(skinSelection);
            state = SKIN_SELECT;
            repaint();
        } catch (IOException unavailable) {
            showError("No se pudieron cargar las texturas de jugador.");
        }
    }

    private void openCreativeInventory() {
        if (state != PLAYING || world == null || world.mode != 1) return;
        state = CREATIVE_INVENTORY;
        creativeSelection = 0;
        clearKeys();
        repaint();
    }

    private void closeCreativeInventory() {
        if (state != CREATIVE_INVENTORY) return;
        state = PLAYING;
        repaint();
    }

    private void moveCreativeSelection(int delta) {
        int count = creativeItemCount();
        creativeSelection = (creativeSelection + delta) % count;
        if (creativeSelection < 0) creativeSelection += count;
        repaint();
    }

    private void selectCreativeBlock() {
        int item = creativeItemAt(creativeSelection);
        if (item <= Block.AIR || item >= ItemCatalog.COUNT) return;
        hotbar[world.selectedSlot] = item;
        inventory[item] = ItemCatalog.maxStack(item);
        copyInventoryToWorld();
        closeCreativeInventory();
    }

    private int creativeItemCount() {
        return Block.CREATIVE_PALETTE.length + ItemCatalog.COUNT - Block.COUNT;
    }

    private int creativeItemAt(int index) {
        int toolItems = 1 + ItemCatalog.TOOL_KINDS * ItemCatalog.TOOL_TIERS;
        if (index < toolItems) return Block.COUNT + index;
        index -= toolItems;
        if (index < Block.CREATIVE_PALETTE.length) return Block.CREATIVE_PALETTE[index];
        index -= Block.CREATIVE_PALETTE.length;
        return ItemCatalog.IRON_INGOT + index;
    }

    private void moveWorldSelection(int delta) {
        int count = savedWorlds.length + 2;
        worldSelection = (worldSelection + delta + count) % count;
        repaint();
    }

    private void openWorldOptions(int index) {
        if (index < 0 || index >= savedWorlds.length) return;
        worldOptionsIndex = index;
        worldOptionsSelection = 0;
        state = WORLD_OPTIONS;
        repaint();
    }

    private void changeSavedWorldOption(int option, int delta) {
        if (worldOptionsIndex < 0 || worldOptionsIndex >= savedWorlds.length) return;
        VoxelWorld.SavedWorld entry = savedWorlds[worldOptionsIndex];
        int mode = entry.mode;
        int difficulty = entry.difficulty;
        if (option == 1) mode = 1 - mode;
        else if (option == 2) difficulty = (difficulty + (delta > 0 ? 1 : 3)) % 4;
        if (!VoxelWorld.updateWorldSettings(entry.storeName, entry.name, mode, difficulty)) {
            showError(worldUiText("No se pudieron guardar los ajustes del mundo.", "Could not save world settings."));
            return;
        }
        refreshWorldList();
        repaint();
    }

    private void openSavedWorldNameInput() {
        if (worldOptionsIndex < 0 || worldOptionsIndex >= savedWorlds.length) return;
        try {
            VoxelWorld.SavedWorld entry = savedWorlds[worldOptionsIndex];
            String initialName = entry.name == null ? "" : entry.name;
            if (initialName.length() > 32) initialName = initialName.substring(0, 32);
            worldNameInput = new TextBox(worldUiText("Nombre del mundo", "World name"), initialName, 32, TextField.ANY);
            acceptWorldName = new Command(Language.text("Aceptar"), Command.OK, 1);
            cancelWorldName = new Command(Language.text("Cancelar"), Command.CANCEL, 2);
            worldNameInput.addCommand(acceptWorldName);
            worldNameInput.addCommand(cancelWorldName);
            worldNameInput.setCommandListener(this);
            editingSavedWorldName = true;
            state = WORLD_NAME;
            Display.getDisplay(app).setCurrent(worldNameInput);
        } catch (RuntimeException unavailable) {
            editingSavedWorldName = false;
            state = WORLD_OPTIONS;
            repaint();
        }
    }

    private String worldUiText(String spanish, String english) {
        return Language.isEnglish() ? english : spanish;
    }

    private void activateWorldSelection() {
        if (worldSelection < savedWorlds.length) {
            openSavedWorld(savedWorlds[worldSelection]);
        } else if (worldSelection == savedWorlds.length) {
            newWorldName = defaultWorldName(savedWorlds.length + 1);
            newWorldSeed = "";
            newWorldMode = 0;
            newWorldSize = VoxelWorld.SIZE_INFINITE;
            newWorldType = VoxelWorld.TYPE_STANDARD;
            newWorldDifficulty = VoxelWorld.DIFFICULTY_NORMAL;
            createSelection = 0;
            state = WORLD_CREATE;
            repaint();
        } else {
            backToMainMenu();
        }
    }

    private void activateCreateSelection() {
        if (createSelection == 0) {
            editingWorldSeed = false;
            openNativeWorldNameInput();
        } else if (createSelection == 5) {
            editingWorldSeed = true;
            openNativeWorldNameInput();
        } else if (createSelection >= 1 && createSelection <= 4) {
            changeCreateOption(1);
        } else if (createSelection == 6) {
            String name = newWorldName == null ? "" : newWorldName.trim();
            if (name.length() == 0) name = defaultWorldName(savedWorlds.length + 1);
            startNewWorld(newWorldMode, newWorldSize, newWorldType, newWorldDifficulty, name, parseWorldSeed(newWorldSeed));
        } else {
            state = WORLD_SELECT;
            repaint();
        }
    }

    private int parseWorldSeed(String value) {
        if (value == null || value.trim().length() == 0)
            return (int)(System.currentTimeMillis() ^ (System.currentTimeMillis() >>> 32));
        String seedText = value.trim();
        try { return Integer.parseInt(seedText); }
        catch (NumberFormatException notNumeric) { return seedText.hashCode(); }
    }

    private void changeCreateOption(int delta) {
        if (createSelection == 1) newWorldMode = 1 - newWorldMode;
        else if (createSelection == 2) newWorldSize = 1 - newWorldSize;
        else if (createSelection == 3) {
            if (delta > 0) {
                newWorldType = newWorldType == VoxelWorld.TYPE_STANDARD ? VoxelWorld.TYPE_FLAT :
                        (newWorldType == VoxelWorld.TYPE_FLAT ? VoxelWorld.TYPE_ECONOMIC : VoxelWorld.TYPE_STANDARD);
            } else {
                newWorldType = newWorldType == VoxelWorld.TYPE_STANDARD ? VoxelWorld.TYPE_ECONOMIC :
                        (newWorldType == VoxelWorld.TYPE_ECONOMIC ? VoxelWorld.TYPE_FLAT : VoxelWorld.TYPE_STANDARD);
            }
        }
        else if (createSelection == 4) newWorldDifficulty = (newWorldDifficulty + (delta > 0 ? 1 : 3)) % 4;
        repaint();
    }

    /** Opens MIDP's native text editor so hardware QWERTY keyboards work. */
    private void openNativeWorldNameInput() {
        try {
            String initialName = editingWorldSeed ? (newWorldSeed == null ? "" : newWorldSeed) :
                    (newWorldName == null ? "" : newWorldName);
            if (initialName.length() > 32) initialName = initialName.substring(0, 32);
            worldNameInput = new TextBox(Language.text(editingWorldSeed ? "Semilla del mundo" : "Nombre del mundo"),
                    initialName, 32, TextField.ANY);
            acceptWorldName = new Command(Language.text("Aceptar"), Command.OK, 1);
            cancelWorldName = new Command(Language.text("Cancelar"), Command.CANCEL, 2);
            worldNameInput.addCommand(acceptWorldName);
            worldNameInput.addCommand(cancelWorldName);
            worldNameInput.setCommandListener(this);
            state = WORLD_NAME;
            Display.getDisplay(app).setCurrent(worldNameInput);
        } catch (RuntimeException unavailable) {
            worldNameInput = null;
            state = WORLD_CREATE;
            repaint();
        }
    }

    public synchronized void commandAction(Command command, Displayable displayable) {
        if (displayable == lanCodeInput && state == LAN_CODE_INPUT) {
            String code = lanCodeInput.getString().trim();
            boolean join = command == acceptLanCode;
            lanCodeInput = null;
            acceptLanCode = null;
            cancelLanCode = null;
            Display.getDisplay(app).setCurrent(this);
            if (join && LanProtocol.isValidRoomCode(code)) startLanJoin(code);
            else {
                state = LAN_MENU;
                lanStatus = join ? lanLabel("El codigo debe tener 6 digitos.", "Code must contain 6 digits.") : "";
                repaint();
            }
            return;
        }
        if (displayable != worldNameInput || state != WORLD_NAME) return;
        if (editingSavedWorldName) {
            if (command != acceptWorldName && command != cancelWorldName) return;
            if (command == acceptWorldName && worldOptionsIndex >= 0 && worldOptionsIndex < savedWorlds.length) {
                VoxelWorld.SavedWorld entry = savedWorlds[worldOptionsIndex];
                String value = worldNameInput.getString().trim();
                if (value.length() == 0) value = entry.name;
                if (!VoxelWorld.updateWorldSettings(entry.storeName, value, entry.mode, entry.difficulty))
                    showError(worldUiText("No se pudo cambiar el nombre del mundo.", "Could not rename world."));
                refreshWorldList();
            }
            editingSavedWorldName = false;
            worldNameInput = null;
            acceptWorldName = null;
            cancelWorldName = null;
            state = WORLD_OPTIONS;
            Display.getDisplay(app).setCurrent(this);
            repaint();
            return;
        }
        if (command == acceptWorldName) {
            String value = worldNameInput.getString().trim();
            if (editingWorldSeed) newWorldSeed = value;
            else newWorldName = value.length() == 0 ? defaultWorldName(savedWorlds.length + 1) : value;
        } else if (command != cancelWorldName) return;
        worldNameInput = null;
        acceptWorldName = null;
        cancelWorldName = null;
        state = WORLD_CREATE;
        Display.getDisplay(app).setCurrent(this);
        repaint();
    }

    private void activateSelection() {
        if (state == MENU) {
            if (menuSelection == 4) { skinReturnState = MENU; openSkinSelect(); }
            else if (menuSelection == MENU_SINGLEPLAYER) {
                refreshWorldList();
                worldSelection = 0;
                state = WORLD_SELECT;
                repaint();
            }
            else if (menuSelection == MENU_LAN) {
                lanMenuSelection = 0;
                lanStatus = "";
                state = LAN_MENU;
                repaint();
            }
            else if (menuSelection == MENU_SETTINGS) {
                settingsReturnState = MENU;
                state = SETTINGS;
                repaint();
            }
            else if (menuSelection == MENU_EXIT) app.closeGame();
        } else if (state == PAUSED) {
            if (pauseSelection == 0) { state = PLAYING; }
            else if (pauseSelection == 1) {
                settingsReturnState = PAUSED;
                settingsSelection = 0;
                state = SETTINGS;
                repaint();
            } else if (pauseSelection == 2) {
                if (saveWorldAndPlayerData()) backToMainMenu();
            } else {
                if (saveWorldAndPlayerData()) app.closeGame();
            }
        } else if (state == ERROR) {
            if (errorMessage != null && errorMessage.indexOf("Controles") >= 0) state = MENU;
            else backToMenu();
        }
    }

    private void openPause() {
        if (state == PLAYING) {
            state = PAUSED;
            pauseSelection = 0;
            clearKeys();
            // Pausing is not a save operation; changes remain in memory.
        }
    }

    private void backToMenu() {
        saveIfNeeded();
        backToMainMenu();
    }

    private void backToMainMenu() {
        closeLanSession();
        refreshWorldList();
        state = MENU;
        menuSelection = MENU_SINGLEPLAYER;
        clearKeys();
        renderer = null;
        world = null;
        System.gc();
        loadTitle();
    }

    private void loadTitle() {
        try {
            Image source = GameAssets.image("title.png");
            title = scaleMenuLogo(source);
        } catch (Throwable ignored) { title = null; }
        // Select once, not per frame, so the splash remains stable while the menu is open.
        if (menuSplashText == null) {
            int pick = (int)((System.currentTimeMillis() >>> 4) % MENU_SPLASHES.length);
            menuSplashText = MENU_SPLASHES[pick];
        }
    }

    /** Preserve the logo's aspect ratio and scale it to the active device display. */
    private Image scaleMenuLogo(Image source) {
        final int cropX = 17, cropY = 66, cropWidth = 340, cropHeight = 102;
        if (source.getWidth() < cropX + cropWidth || source.getHeight() < cropY + cropHeight)
            return source;
        int outputWidth = Math.min(getWidth() * 4 / 5, getHeight() * 3 / 5);
        if (outputWidth < 1) outputWidth = 1;
        int outputHeight = outputWidth * cropHeight / cropWidth;
        if (outputHeight > getHeight() / 5) {
            outputHeight = getHeight() / 5;
            outputWidth = outputHeight * cropWidth / cropHeight;
        }
        if (outputWidth < 1 || outputHeight < 1) return source;
        int[] pixels = new int[outputWidth * outputHeight];
        int[] upper = new int[cropWidth];
        int[] lower = new int[cropWidth];
        for (int y = 0; y < outputHeight; y++) {
            float sourceY = ((y + 0.5f) * cropHeight / outputHeight) - 0.5f;
            int y0 = (int)sourceY;
            if (y0 < 0) y0 = 0;
            int y1 = y0 + 1;
            if (y1 >= cropHeight) y1 = cropHeight - 1;
            float fy = sourceY - y0;
            source.getRGB(upper, 0, cropWidth, cropX, cropY + y0, cropWidth, 1);
            source.getRGB(lower, 0, cropWidth, cropX, cropY + y1, cropWidth, 1);
            for (int x = 0; x < outputWidth; x++) {
                float sourceX = ((x + 0.5f) * cropWidth / outputWidth) - 0.5f;
                int x0 = (int)sourceX;
                if (x0 < 0) x0 = 0;
                int x1 = x0 + 1;
                if (x1 >= cropWidth) x1 = cropWidth - 1;
                float fx = sourceX - x0;
                int p00 = upper[x0], p10 = upper[x1], p01 = lower[x0], p11 = lower[x1];
                int a = bilinearChannel(p00 >>> 24, p10 >>> 24, p01 >>> 24, p11 >>> 24, fx, fy);
                int r = bilinearChannel(p00 >> 16 & 255, p10 >> 16 & 255,
                        p01 >> 16 & 255, p11 >> 16 & 255, fx, fy);
                int g = bilinearChannel(p00 >> 8 & 255, p10 >> 8 & 255,
                        p01 >> 8 & 255, p11 >> 8 & 255, fx, fy);
                int b = bilinearChannel(p00 & 255, p10 & 255, p01 & 255, p11 & 255, fx, fy);
                pixels[y * outputWidth + x] = a << 24 | r << 16 | g << 8 | b;
            }
        }
        return Image.createRGBImage(pixels, outputWidth, outputHeight, true);
    }

    private int bilinearChannel(int p00, int p10, int p01, int p11, float fx, float fy) {
        float upper = p00 + (p10 - p00) * fx;
        float lower = p01 + (p11 - p01) * fx;
        return (int)(upper + (lower - upper) * fy + 0.5f);
    }

    /** Downscale the 227px touch pad using one source row at a time to limit peak heap use. */
    private Image scaleDpadTexture(Image source, int size) {
        if (source == null || size < 1) return source;
        int sourceWidth = source.getWidth(), sourceHeight = source.getHeight();
        if (sourceWidth == size && sourceHeight == size) return source;
        int[] pixels = new int[size * size];
        int[] row = new int[sourceWidth];
        for (int y = 0; y < size; y++) {
            int sourceY = y * sourceHeight / size;
            source.getRGB(row, 0, sourceWidth, 0, sourceY, sourceWidth, 1);
            for (int x = 0; x < size; x++) {
                pixels[y * size + x] = row[x * sourceWidth / size];
            }
        }
        return Image.createRGBImage(pixels, size, size, true);
    }

    private void loadHudTextures() {
        try { guiTexture = GameAssets.image("gui.png"); } catch (IOException ignored) { guiTexture = null; }
        try { iconsTexture = GameAssets.image("icons.png"); } catch (IOException ignored) { iconsTexture = null; }
        try { containerTexture = GameAssets.image("container.png"); } catch (IOException ignored) { containerTexture = null; }
        try { inventoryTexture = GameAssets.image("inventory.png"); } catch (IOException ignored) { inventoryTexture = null; }
        try { furnaceTexture = GameAssets.image("furnace.png"); } catch (IOException ignored) { furnaceTexture = null; }
        try {
            Image sourceDpad = GameAssets.image("dpad.png");
            int targetSize = Math.min(100, Math.max(72, getWidth() / 2 - 28));
            dpadTexture = scaleDpadTexture(sourceDpad, targetSize);
        } catch (Throwable ignored) { dpadTexture = null; }
        int[] blueTintPixels = new int[16 * 16];
        int[] orangeTintPixels = new int[16 * 16];
        int[] hurtTintPixels = new int[16 * 16];
        int[] pauseTintPixels = new int[16 * 16];
        int deathHeight = getHeight() > 0 ? getHeight() : 320;
        int[] deathTintPixels = new int[16 * deathHeight];
        for (int i = 0; i < blueTintPixels.length; i++) {
            blueTintPixels[i] = 0x500035A0;
            orangeTintPixels[i] = 0x60D65A08;
            hurtTintPixels[i] = 0x503F0000;
            pauseTintPixels[i] = 0xA0000000;
        }
        int deathTop = 0x60500000;
        int deathBottom = 0xA0803030;
        for (int y = 0; y < deathHeight; y++) {
            int step = deathHeight <= 1 ? 0 : y * 255 / (deathHeight - 1);
            int a = ((deathTop >>> 24) * (255 - step) + (deathBottom >>> 24) * step) / 255;
            int r = ((deathTop >> 16 & 255) * (255 - step) + (deathBottom >> 16 & 255) * step) / 255;
            int green = ((deathTop >> 8 & 255) * (255 - step) + (deathBottom >> 8 & 255) * step) / 255;
            int b = ((deathTop & 255) * (255 - step) + (deathBottom & 255) * step) / 255;
            int color = a << 24 | r << 16 | green << 8 | b;
            for (int x = 0; x < 16; x++) deathTintPixels[y * 16 + x] = color;
        }
        try { waterTint = Image.createRGBImage(blueTintPixels, 16, 16, true); } catch (Throwable ignored) { waterTint = null; }
        try { lavaTint = Image.createRGBImage(orangeTintPixels, 16, 16, true); } catch (Throwable ignored) { lavaTint = null; }
        try { hurtTint = Image.createRGBImage(hurtTintPixels, 16, 16, true); } catch (Throwable ignored) { hurtTint = null; }
        try { pauseTint = Image.createRGBImage(pauseTintPixels, 16, 16, true); } catch (Throwable ignored) { pauseTint = null; }
        try { deathTint = Image.createRGBImage(deathTintPixels, 16, deathHeight, true); } catch (Throwable ignored) { deathTint = null; }
        blueTintPixels = null;
        orangeTintPixels = null;
        hurtTintPixels = null;
        pauseTintPixels = null;
        deathTintPixels = null;
        Image source = null;
        try {
            source = GameAssets.terrain();
            terrainTexture = source;
            int[] sourcePixels = new int[14 * 14];
            int[] iconPixels = new int[16 * 16];
            for (int block = 1; block < Block.COUNT; block++) {
                if ((Block.isDecorative((byte)block) && !Block.isPartial((byte)block)) || block == Block.TNT) continue;
                // Inventory icons show the chest's front (latch) face,
                // never its top texture. This is independent of world facing.
                int tile = block == Block.CHEST ?
                        Block.renderTile((byte)block, 3, 0) : Block.sideTile((byte)block);
                int cropX = (tile & 15) * 16 + 1;
                int cropY = (tile >> 4) * 16 + 1;
                source.getRGB(sourcePixels, 0, 14, cropX, cropY, 14, 14);
                for (int y = 0; y < 16; y++) {
                    for (int x = 0; x < 16; x++) {
                        int sourceX = x * 14 / 16, sourceY = y * 14 / 16;
                        iconPixels[y * 16 + x] = sourcePixels[sourceY * 14 + sourceX];
                    }
                }
                if (block == Block.LEAVES) AlphaTint.apply(iconPixels, AlphaTint.LEAVES);
                blockIcons[block] = Image.createRGBImage(iconPixels, 16, 16, true);
                itemIcons[block] = blockIcons[block];
                mutedItemIcons[block] = makeMutedIcon(blockIcons[block]);
            }
        } catch (Throwable unavailableAtlas) {
            for (int i = 0; i < blockIcons.length; i++) blockIcons[i] = null;
        }
        try {
            Image portalSource = GameAssets.image("portal.png");
            int[] portalPixels = new int[16 * 16];
            portalSource.getRGB(portalPixels, 0, 16, 0, 0, 16, 16);
            blockIcons[Block.PORTAL] = Image.createRGBImage(portalPixels, 16, 16, true);
            itemIcons[Block.PORTAL] = blockIcons[Block.PORTAL];
            mutedItemIcons[Block.PORTAL] = makeMutedIcon(blockIcons[Block.PORTAL]);
        } catch (Throwable unavailablePortalTexture) {
            blockIcons[Block.PORTAL] = null;
            itemIcons[Block.PORTAL] = null;
            mutedItemIcons[Block.PORTAL] = null;
        }
        source = null;
        Image woolSource = null;
        try {
            Image eggAtlas = GameAssets.image("eggs.png");
            int[] eggPixels = new int[16 * 16];
            for (int egg = 0; egg < ItemCatalog.SPAWN_EGG_COUNT; egg++) {
                int id = ItemCatalog.SPAWN_EGG_PIG + egg;
                // eggs.png follows the 1.2.5 EntityList egg order after 8 template/empty cells:
                // Creeper, Skeleton, Spider, Zombie, Slime, Ghast, PigZombie, Pig, Sheep, Cow, Chicken.
                final int[] atlasTileByMob = new int[] { 15, 16, 11, 8, 9, 17, 18, 10, 12, 13, 14 };
                int atlasTile = atlasTileByMob[egg];
                eggAtlas.getRGB(eggPixels, 0, 16, (atlasTile & 7) * 16, (atlasTile >> 3) * 16, 16, 16);
                itemIcons[id] = Image.createRGBImage(eggPixels, 16, 16, true);
                mutedItemIcons[id] = makeMutedIcon(itemIcons[id]);
            }
        } catch (Throwable unavailableEggAtlas) {
            for (int id = ItemCatalog.SPAWN_EGG_PIG; id < ItemCatalog.COUNT; id++) {
                itemIcons[id] = null;
                mutedItemIcons[id] = null;
            }
        }
        try {
            woolSource = GameAssets.terrain();
            source = GameAssets.image("items.png");
            int[] iconPixels = new int[16 * 16];
            // The wooden door is a block ID, but its inventory appearance is
            // the single 16x16 item sprite from items.png, not terrain.png.
            int woodenDoorTile = ItemCatalog.iconIndex(Block.DOOR);
            if (woodenDoorTile >= 0) {
                source.getRGB(iconPixels, 0, 16, (woodenDoorTile & 15) * 16,
                        (woodenDoorTile >> 4) * 16, 16, 16);
                itemIcons[Block.DOOR] = Image.createRGBImage(iconPixels, 16, 16, true);
                mutedItemIcons[Block.DOOR] = makeMutedIcon(itemIcons[Block.DOOR]);
            }
            for (int id = Block.COUNT; id < ItemCatalog.COUNT; id++) {
                if (ItemCatalog.isColoredWool(id)) {
                    if (woolSource != null) {
                        itemIcons[id] = WoolColors.texture(woolSource, ItemCatalog.woolColor(id));
                        mutedItemIcons[id] = makeMutedIcon(itemIcons[id]);
                    }
                    continue;
                }
                int tile = ItemCatalog.iconIndex(id);
                if (tile < 0) continue;
                source.getRGB(iconPixels, 0, 16, (tile & 15) * 16, (tile >> 4) * 16, 16, 16);
                itemIcons[id] = Image.createRGBImage(iconPixels, 16, 16, true);
                mutedItemIcons[id] = makeMutedIcon(itemIcons[id]);
            }
        } catch (Throwable unavailableItemsAtlas) {
            for (int i = Block.COUNT; i < itemIcons.length; i++) itemIcons[i] = null;
        }
        woolSource = null;
        source = null;
        System.gc();
    }

    private Image makeMutedIcon(Image source) {
        if (source == null) return null;
        int[] pixels = new int[16 * 16];
        source.getRGB(pixels, 0, 16, 0, 0, 16, 16);
        for (int i = 0; i < pixels.length; i++) {
            int color = pixels[i];
            int alpha = color >>> 24;
            int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255;
            int gray = (red * 30 + green * 59 + blue * 11) / 100;
            pixels[i] = alpha << 24 | gray << 16 | gray << 8 | gray;
        }
        try { return Image.createRGBImage(pixels, 16, 16, true); }
        catch (Throwable ignored) { return source; }
    }

    private void clearKeys() {
        for (int i = 0; i < keys.length; i++) keys[i] = false;
        sprinting = false;
        sprintToggleTimer = 0;
        jumpHeld = false;
        descendHeld = false;
        lookUp = lookDown = lookLeft = lookRight = false;
        perspectiveModifierHeld = perspectiveUpHeld = perspectiveChordConsumed = false;
        resetMining();
        miningHitWait = 0;
    }

    private void togglePerspective() {
        if (renderer != null && world != null) {
            renderer.cycleCameraMode();
            renderer.updateCamera(world, cameraPitch);
            repaint();
        }
    }

    /** Identify the left softkey without guessing OEM-specific numeric key codes. */
    private boolean isLeftSoftkey(int keyCode) {
        String name;
        try {
            name = getKeyName(keyCode);
        } catch (IllegalArgumentException ignored) {
            return false;
        }
        if (name == null) return false;
        name = name.toLowerCase();
        if (name.indexOf("soft") < 0) return "lsk".equals(name);
        return name.indexOf("left") >= 0 || name.indexOf("soft1") >= 0 ||
               name.indexOf("softkey1") >= 0 || name.indexOf("soft-1") >= 0;
    }

    private void cycleSlot(int delta) {
        world.selectedSlot = (world.selectedSlot + delta + hotbar.length) % hotbar.length;
    }

    private int gameAction(int keyCode) {
        try { return getGameAction(keyCode); } catch (IllegalArgumentException ignored) { return 0; }
    }

    protected synchronized void sizeChanged(int width, int height) {
        if (renderer != null) renderer.resize(width, height);
        if (skinGallery != null) skinGallery.resize(width - 16, Math.max(1, height - 120));
        if (state == MENU && width > 0 && height > 0) loadTitle();
    }

    protected synchronized void paint(Graphics g) {

        // The background worker only prepares voxel data. Final scene changes
        // happen here, where M3G is already owned by the rendering thread.
        if (state == LOADING && endPortalTransitionPending && !endPortalTransitionRunning)
            completeEndPortalTransition();

        if (state == MENU || state == TOUCH_SETUP) panoramaTick++;
        if (state == TOUCH_SETUP) {
            drawTouchSetup(g);
        } else if (state == PLAYING || state == PAUSED || state == INVENTORY || state == WORKBENCH ||
            state == CREATIVE_INVENTORY || state == GAME_OVER || state == CHEST_INVENTORY ||
            state == FURNACE_INVENTORY || state == SURVIVAL_INVENTORY) {
            String stage = "actualizando mallas M3G";
            try {
                completeEndPortalTransition();
                long syncStarted = System.currentTimeMillis();
                renderer.sync(world);
                long syncTime = System.currentTimeMillis() - syncStarted;
                profileRenderSync = syncTime;
                if (syncTime > profileMaxRenderSync) profileMaxRenderSync = syncTime;
                int heldBlock = hotbar[world.selectedSlot];
                renderer.updateHeldItem(heldBlock,
                    world.mode == 1 || inventory[heldBlock] > 0);
                stage = "actualizando Ender Dragon M3G";
                renderer.updateEnderDragonVisual(world);
                stage = "obteniendo contexto Graphics3D";
                Graphics3D graphics3D = Graphics3D.getInstance();
                stage = "enlazando Graphics del Canvas a M3G";
                graphics3D.bindTarget(g);
                try {
                    stage = "configurando viewport M3G";
                    graphics3D.setViewport(0, 0, getWidth(), getHeight());
                    stage = "dibujando World M3G";
                    long renderStarted = System.currentTimeMillis();
                    renderer.render(graphics3D);
                    profileRenderWork = System.currentTimeMillis() - renderStarted;
                    if (profileRenderWork > profileMaxRenderWork)
                        profileMaxRenderWork = profileRenderWork;
                }
                finally { graphics3D.releaseTarget(); }
                stage = "dibujando HUD 2D";
                long hudStarted = System.currentTimeMillis();
                if (state == CHEST_INVENTORY) {
                    drawTint(g, chestOverlay());
                    drawChest(g);
                } else if (state == FURNACE_INVENTORY) {
                    drawTint(g, chestOverlay());
                    drawFurnace(g);
                }
                if (state == PLAYING || state == PAUSED) {
                    if (cameraUnderLava()) drawTint(g, lavaTint);
                    else if (cameraUnderwater()) drawTint(g, waterTint);
                    if (hurtTicks > 0) drawTint(g, hurtTint);
                    drawHud(g);
                    if (sleepingInBed || wakeFadeTicks > 0) drawSleepOverlay(g);
                    if (touchEnabled && state == PLAYING) drawTouchControls(g);
                }
                if (state == PAUSED) drawPause(g);
                if (state == GAME_OVER) {
                    drawDeathGradient(g);
                    drawGameOver(g);
                }
                if (state == INVENTORY || state == WORKBENCH) drawCrafting(g, state == WORKBENCH);
                if (state == SURVIVAL_INVENTORY) drawSurvivalInventory(g);
                if (state == CREATIVE_INVENTORY) drawCreativeInventory(g);
                profileHudWork = System.currentTimeMillis() - hudStarted;
                if (profileHudWork > profileMaxHudWork) profileMaxHudWork = profileHudWork;
            } catch (OutOfMemoryError exhausted) {
                showError("M3G agotó la memoria disponible durante el dibujo. Cierra y vuelve a abrir el mundo para liberar recursos.");
                drawError(g);
            } catch (Throwable problem) {
                showDiagnostic(stage, problem);
                drawError(g);
            }
        } else if (state == LOADING) drawLoading(g);
        else if (state == LAN_MENU) drawLanMenu(g);
        else if (state == LAN_HOSTING) drawLanHosting(g);
        else if (state == LAN_CONNECTING) drawLanConnecting(g);
        else if (state == LAN_CONNECTED) drawLanConnected(g);
        else if (state == ERROR) drawError(g);
        else if (state == WORLD_SELECT) drawWorldSelect(g);
        else if (state == WORLD_OPTIONS) drawWorldOptions(g);
        else if (state == WORLD_DELETE) drawWorldDelete(g);
        else if (state == WORLD_CREATE) drawWorldCreate(g);
        else if (state == SETTINGS) drawSettings(g);
        else if (state == PLAYER_DEBUG) drawPlayerDebug(g);
        else if (state == CONTROLS) drawControls(g);
        else if (state == SKIN_SELECT) drawSkinSelect(g);
        else if (state == DEBUG_ITEMS) drawDebugItems(g);
        else drawMenu(g);
        if (touchEnabled && isTouchBackState(state)) {
            drawTouchBackButton(g);
        } else if (isMenuBackHintState(state)) {
            // Keep the keyboard hint in the unused top-left margin, away from
            // bottom action buttons and selectable rows.
            g.setColor(235, 220, 190);
            g.drawString(lanLabel("0: Volver", "0: Back"), 5, 3,
                    Graphics.TOP | Graphics.LEFT);
        }
    }

    private boolean isMenuBackHintState(int currentState) {
        return currentState == WORLD_SELECT || currentState == WORLD_OPTIONS ||
                currentState == WORLD_DELETE || currentState == WORLD_CREATE ||
                currentState == SETTINGS || currentState == CONTROLS ||
                currentState == SKIN_SELECT || currentState == LAN_MENU ||
                currentState == PLAYER_DEBUG || currentState == DEBUG_ITEMS;
    }

    /** Black eyelids close over the view during sleep, then reopen after dawn. */
    private void drawSleepOverlay(Graphics g) {
        int height=getHeight(), width=getWidth();
        int closeTicks=10;
        int closed;
        if (sleepingInBed) closed=sleepTicks>=closeTicks?height/2:
                (height/2)*sleepTicks/closeTicks;
        else closed=(height/2)*wakeFadeTicks/10;
        if (closed<=0) return;
        g.setColor(0x000000);
        g.fillRect(0,0,width,closed);
        g.fillRect(0,height-closed,width,closed);
    }

    private boolean isTouchBackState(int currentState) {
        return currentState == WORLD_DELETE || currentState == WORLD_OPTIONS || currentState == SETTINGS ||
                currentState == CONTROLS || currentState == SKIN_SELECT ||
                currentState == PLAYER_DEBUG || currentState == LAN_MENU || currentState == LAN_HOSTING ||
                currentState == LAN_CONNECTING || currentState == LAN_CONNECTED ||
                currentState == ERROR || currentState == GAME_OVER ||
                currentState == INVENTORY || currentState == WORKBENCH ||
                currentState == CREATIVE_INVENTORY || currentState == CHEST_INVENTORY;
    }

    private boolean isTouchBackButtonHit(int currentState, int x, int y, int w, int h) {
        if (!touchEnabled || !isTouchBackState(currentState)) return false;
        int buttonWidth = Math.min(104, w - 24);
        int buttonY = h - 31;
        if (currentState == SKIN_SELECT) {
            int buttonX = (w - buttonWidth * 2 - 8) / 2;
            return x >= buttonX && x < buttonX + buttonWidth && y >= buttonY && y < buttonY + 25;
        }
        int buttonX = (w - buttonWidth) / 2;
        return x >= buttonX && x < buttonX + buttonWidth && y >= buttonY && y < buttonY + 25;
    }

    private void drawTouchBackButton(Graphics g) {
        int w = getWidth(), h = getHeight();
        int buttonWidth = Math.min(104, (w - 32) / 2);
        int buttonY = h - 31;
        if (state == SKIN_SELECT) {
            int leftX = (w - buttonWidth * 2 - 8) / 2;
            drawTouchButtonAt(g, "VOLVER", leftX, buttonY, buttonWidth);
            drawTouchButtonAt(g, "USAR", leftX + buttonWidth + 8, buttonY, buttonWidth);
            return;
        }
        buttonWidth = Math.min(104, w - 24);
        int buttonX = (w - buttonWidth) / 2;
        boolean inventoryState = state == INVENTORY || state == WORKBENCH ||
                state == CREATIVE_INVENTORY || state == CHEST_INVENTORY;
        drawTouchButtonAt(g, inventoryState ? "CERRAR" : "VOLVER", buttonX, buttonY, buttonWidth);
    }

    private void chooseTouchMode(boolean enabled) {
        touchEnabled = enabled;
        saveSettings();
        state = MENU;
        menuSelection = MENU_SINGLEPLAYER;
        clearKeys();
        repaint();
    }

    private void drawTouchSetup(Graphics g) {
        int w = getWidth(), h = getHeight();
        drawDioramaBackground(g);
        drawInsetPanel(g, 12, h / 2 - 76, w - 24, 152);
        g.setColor(255, 244, 210);
        g.drawString("MeCraft", w / 2, h / 2 - 61, Graphics.TOP | Graphics.HCENTER);
        g.setColor(255, 255, 255);
        g.drawString(Language.text("¿Dispositivo con pantalla tactil?"), w / 2, h / 2 - 30,
                Graphics.TOP | Graphics.HCENTER);
        drawTouchButton(g, Language.text("SI - controles tactiles"),  h / 2 - 4, touchSetupSelection == 0);
        drawTouchButton(g, Language.text("NO - teclado/botones"), h / 2 + 34, touchSetupSelection == 1);
        g.setColor(230, 220, 200);
    }

    private void drawTouchButton(Graphics g, String label, int y, boolean selected) {
        int w = getWidth();
        int x = 22, width = w - 44, height = 30;
        g.setColor(selected ? 100 : 65, selected ? 105 : 55, selected ? 70 : 40);
        g.fillRect(x, y, width, height);
        g.setColor(selected ? 255 : 170, selected ? 220 : 145, selected ? 125 : 100);
        g.drawRect(x, y, width - 1, height - 1);
        g.setColor(255, 255, 255);
        g.drawString(label, w / 2, y + 8, Graphics.TOP | Graphics.HCENTER);
    }

    private int touchDpadWidth() { return dpadTexture == null ? 88 : dpadTexture.getWidth(); }
    private int touchDpadHeight() { return dpadTexture == null ? 88 : dpadTexture.getHeight(); }
    private int touchDpadLeft() { return 8; }
    private int touchDpadTop() { return getHeight() - touchDpadHeight() - 40; }
    private int touchJumpSize() { return Math.max(52, Math.min(60, touchDpadHeight() - 12)); }
    private int touchJumpLeft() { return getWidth() - touchJumpSize() - 8; }
    private int touchJumpTop() { return touchDpadTop() + touchDpadHeight() - touchJumpSize(); }

    private void drawTouchControls(Graphics g) {
        int w = getWidth(), dpadW = touchDpadWidth(), dpadH = touchDpadHeight();
        int left = touchDpadLeft(), top = touchDpadTop();
        if (dpadTexture != null) g.drawImage(dpadTexture, left, top, Graphics.TOP | Graphics.LEFT);
        else {
            int cell = dpadW / 3;
            drawTouchButtonAt(g, "^", left + cell, top, cell);
            drawTouchButtonAt(g, "<", left, top + cell, cell);
            drawTouchButtonAt(g, "v", left + cell, top + cell * 2, cell);
            drawTouchButtonAt(g, ">", left + cell * 2, top + cell, cell);
        }
        drawTouchButtonAt(g, "SALTO", touchJumpLeft(), touchJumpTop(), touchJumpSize());
        // Navigation controls stay in the top corners, clear of the HUD.
        drawTouchButtonAt(g, "II", 8, 8, 42);
        drawTouchButtonAt(g, "INV", w - 58, 8, 50);
    }

    private void drawTouchButtonAt(Graphics g, String label, int x, int y, int width) {
        label = Language.text(label);
        int height = label.length() > 4 ? 29 : 27;
        g.setColor(28, 28, 28);
        g.fillRect(x + 1, y + 1, width, height);
        g.setColor(75, 75, 75);
        g.fillRect(x, y, width, height);
        g.setColor(205, 190, 160);
        g.drawRect(x, y, width - 1, height - 1);
        g.setColor(255, 255, 255);
        g.drawString(label, x + width / 2, y + (height - Font.getDefaultFont().getHeight()) / 2,
                Graphics.TOP | Graphics.HCENTER);
    }

    protected synchronized void pointerPressed(int x, int y) {
        if (state == TOUCH_SETUP) {
            int mid = getHeight() / 2;
            if (y >= mid - 8 && y < mid + 29) chooseTouchMode(true);
            else if (y >= mid + 30 && y < mid + 65) chooseTouchMode(false);
            return;
        }
        if (!touchEnabled) return;
        if (state == PLAYING && world != null) {
            int w = getWidth(), h = getHeight();
            if (y >= h - 27 && x >= w / 2 - 91 && x < w / 2 + 91) {
                int slot = (x - (w / 2 - 91)) / 20;
                if (slot >= 0 && slot < 9) world.selectedSlot = slot;
                repaint();
                return;
            }
            if (x >= 8 && x < 54 && y >= 8 && y < 39) {
                openPause();
                repaint();
                return;
            }
            if (x >= w - 58 && x < w - 8 && y >= 8 && y < 39) {
                if (world.mode == 1) openCreativeInventory(); else openCrafting(false);
                repaint();
                return;
            }
            int dpadW = touchDpadWidth(), dpadH = touchDpadHeight();
            int left = touchDpadLeft(), top = touchDpadTop();
            if (x >= left && x < left + dpadW && y >= top && y < top + dpadH) {
                int col = (x - left) * 3 / dpadW;
                int row = (y - top) * 3 / dpadH;
                if (row == 0 && col == 1) touchMoveUp = true;
                else if (row == 2 && col == 1) touchMoveDown = true;
                else if (row == 1 && col == 0) touchMoveLeft = true;
                else if (row == 1 && col == 2) touchMoveRight = true;
                applyTouchMovement();
                return;
            }
            int jumpSize = touchJumpSize();
            int jumpX = touchJumpLeft(), jumpY = touchJumpTop();
            if (x >= jumpX && x < jumpX + jumpSize && y >= jumpY && y < jumpY + jumpSize) {
                touchJumpPressed();
                return;
            }
            touchActionPending = true;
            touchMiningStarted = false;
            touchActionStart = System.currentTimeMillis();
            touchActionPlayerX = world.playerX;
            touchActionPlayerY = world.playerY;
            touchActionPlayerZ = world.playerZ;
            touchLooking = true;
            touchLastX = x;
            touchLastY = y;
            return;
        }
        handleTouchMenu(x, y);
    }

    private void applyTouchMovement() {
        keys[2] = touchMoveUp;
        keys[8] = touchMoveDown;
        keys[4] = touchMoveLeft;
        keys[6] = touchMoveRight;
        if (!touchMoveUp) sprinting = false;
    }

    private void touchJumpPressed() {
        if (!jumpHeld && world.mode == 1) {
            long now = System.currentTimeMillis();
            if (hasJumpTap && now - lastJumpTap <= 350L) {
                flying = !flying;
                hasJumpTap = false;
                playerPhysics.clearVerticalMotion();
            } else {
                hasJumpTap = true;
                lastJumpTap = now;
            }
        }
        jumpHeld = true;
        touchJumpActive = true;
    }

    protected synchronized void pointerDragged(int x, int y) {
        if (!touchEnabled || !touchLooking || state != PLAYING || world == null) return;
        int dx = x - touchLastX, dy = y - touchLastY;
        if (touchActionPending && (dx > 4 || dx < -4 || dy > 4 || dy < -4)) {
            touchActionPending = false;
        }
        float sensitivity = cameraSensitivityScale();
        world.yaw -= dx * 0.55f * sensitivity;
        while (world.yaw < 0.0f) world.yaw += 360.0f;
        while (world.yaw >= 360.0f) world.yaw -= 360.0f;
        cameraPitch -= dy * 0.45f * sensitivity;
        if (cameraPitch > 80.0f) cameraPitch = 80.0f;
        if (cameraPitch < -80.0f) cameraPitch = -80.0f;
        touchLastX = x; touchLastY = y;
        repaint();
    }

    protected synchronized void pointerReleased(int x, int y) {
        if (touchMoveUp || touchMoveDown || touchMoveLeft || touchMoveRight) {
            touchMoveUp = touchMoveDown = touchMoveLeft = touchMoveRight = false;
            applyTouchMovement();
        }
        if (touchJumpActive) {
            jumpHeld = false;
            touchJumpActive = false;
        }
        if (touchActionPending && !touchMiningStarted && state == PLAYING && world != null) {
            useSelectedItem();
            repaint();
        }
        if (touchMiningStarted) {
            keys[1] = false;
            cancelMining();
        }
        touchActionPending = false;
        touchMiningStarted = false;
        touchLooking = false;
    }

    private void handleTouchMenu(int x, int y) {
        int w = getWidth(), h = getHeight();
        if (state == GAME_OVER) {
            float progress = gameOverTicks / 12.0f;
            if (progress > 1.0f) progress = 1.0f;
            float eased = 1.0f - (1.0f - progress) * (1.0f - progress) * (1.0f - progress);
            int offset = (int)((1.0f - eased) * 14.0f);
            int firstY = h / 4 + 72 + offset;
            int secondY = h / 4 + 96 + offset;
            if (y >= firstY - 4 && y < firstY + 24) gameOverSelection = 0;
            else if ((y >= secondY - 4 && y < secondY + 24) ||
                    isTouchBackButtonHit(state, x, y, w, h)) gameOverSelection = 1;
            else return;
            keyPressed(KEY_NUM5);
            repaint();
            return;
        }
        if (isTouchBackButtonHit(state, x, y, w, h)) {
            if (state == GAME_OVER) backToMenu();
            else keyPressed(KEY_NUM0);
            repaint();
            return;
        }
        if (state == MENU) {
            int bh=Font.getDefaultFont().getHeight()+8, hangerSize=Math.min(36,Math.max(30,bh+4));
            int menuWidth=Math.min(330,Math.max(80,Math.min(w-hangerSize-32,(w*38)/100)));
            int menuX=(w-menuWidth)/2, hangerX=menuX+menuWidth+12;
            int playY=Math.max(Math.max(8,h/12)+(title!=null?title.getHeight():30)+24,h/2-bh-38);
            int secondY=playY+bh+5, bottomY=secondY+bh+5, halfWidth=(menuWidth-6)/2;
            int hangerY=secondY+(bh-hangerSize)/2;
            if(x>=hangerX-3&&x<hangerX+hangerSize+3&&y>=hangerY-3&&y<hangerY+hangerSize+3){menuSelection=4;skinReturnState=MENU;openSkinSelect();}
            else if(x>=menuX&&x<menuX+menuWidth&&y>=playY&&y<playY+bh){menuSelection=MENU_SINGLEPLAYER;activateSelection();}
            else if(x>=menuX&&x<menuX+menuWidth&&y>=secondY&&y<secondY+bh){menuSelection=MENU_LAN;activateSelection();}
            else if(y>=bottomY&&y<bottomY+bh&&x>=menuX&&x<menuX+menuWidth){
                menuSelection=x<menuX+halfWidth+3?MENU_SETTINGS:MENU_EXIT;activateSelection();
            }
        } else if (state == LAN_MENU) {
            int bh = Font.getDefaultFont().getHeight() + 8;
            int step = bh + 7;
            int first = h / 2 - 35;
            if (y >= first - 3 && y < first + step * 3) {
                int row = (y - first) / step;
                if (row >= 0 && row < 3) {
                    lanMenuSelection = row;
                    activateLanSelection();
                }
            }
        } else if (state == WORLD_SELECT) {
            final int rowHeight = 34;
            int visible = Math.max(1, Math.min(7, (h - 42 - 38 - 24) / rowHeight));
            int first = Math.max(0, Math.min(worldSelection - visible + 1,
                    savedWorlds.length + 2 - visible));
            int row = (y - 38) / rowHeight;
            if (y >= 38 && y < 38 + visible * rowHeight && row >= 0 && row < visible) {
                worldSelection = first + row;
                if (worldSelection >= savedWorlds.length + 2) worldSelection = savedWorlds.length + 1;
                if (worldSelection < savedWorlds.length && x >= w - 48)
                    openWorldOptions(worldSelection);
                else activateWorldSelection();
            } else if (y >= h - 36) backToMainMenu();
        } else if (state == WORLD_OPTIONS) {
            int rowTop = Math.max(38, (h - 5 * 31) / 2);
            int row = (y - rowTop) / 31;
            if (row >= 0 && row < 5) {
                worldOptionsSelection = row;
                if (row == 0) openSavedWorldNameInput();
                else if (row == 1 || row == 2) changeSavedWorldOption(row, 1);
                else if (row == 3) {
                    worldDeleteSelection = worldOptionsIndex;
                    worldDeleteFailed = false;
                    worldDeleteFromOptions = true;
                    worldDeleteButtonSelection = 1;
                    state = WORLD_DELETE;
                    repaint();
                } else { state = WORLD_SELECT; repaint(); }
            } else if (y >= h - 36) { state = WORLD_SELECT; repaint(); }
        } else if (state == WORLD_CREATE) {
            if (w > h) {
                int panelY = 8;
                int firstY = panelY + 31;
                int rowHeight = Math.min(34, Math.max(27, (h - panelY - 16 - 42) / 4));
                int row = (y - firstY) / rowHeight;
                if (row >= 0 && row < 4) {
                    createSelection = (x < w / 2 ? 0 : 4) + row;
                    activateCreateSelection();
                }
            } else {
                int firstY = 20 + 35;
                int panelHeight = h - 20 - 18;
                int rowHeight = Math.min(29, Math.max(25, (panelHeight - 48) / 8));
                int row = (y - firstY + rowHeight / 2) / rowHeight;
                if (row >= 0 && row < 8) { createSelection = row; activateCreateSelection(); }
            }
        } else if (state == PAUSED) {
            int panelY = (h - 174) / 2;
            int row = (y - (panelY + 40) + 13) / 27;
            if (row >= 0 && row < PAUSE_ROWS.length) { pauseSelection = row; activateSelection(); }
        } else if (state == SETTINGS) {
            int panelY=Math.max(5,(h-278)/2),panelHeight=Math.min(h-panelY-6,278),rowStep=24;
            int visible=Math.max(1,(panelHeight-48)/rowStep);
            int row=(y-(panelY+32)+rowStep/2)/rowStep+settingsScroll;
            if(row>=0&&row<10&&y<panelY+32+visible*rowStep){
                settingsSelection = row;
                if (row == 3 || row == 5 || row == 6 || row == 7 || row == 9)
                    keyPressed(KEY_NUM5);
                else if (row == 4) changeLanguage();
                else if (row == 0) changeFrameRate(1);
                else if (row == 1) changeSensitivity(1);
                else if (row == 2) changeRenderDistance(1);
                else if (row == 8) changeGameVolume(10);
            } else if (y > h - 28) { state = settingsReturnState; repaint(); }
        } else if (state == WORLD_DELETE) {
            int buttonW = Math.min(76, (w - 44) / 2);
            int gap = 12;
            int left = (w - buttonW * 2 - gap) / 2;
            int buttonY = h / 2 + 27;
            if (y >= buttonY - 4 && y < buttonY + 29) {
                worldDeleteButtonSelection = x < left + buttonW + gap / 2 ? 0 : 1;
                keyPressed(KEY_NUM5);
            } else if (y < h / 2) {
                worldDeleteButtonSelection = 0;
                keyPressed(KEY_NUM5);
            } else {
                worldDeleteButtonSelection = 1;
                keyPressed(KEY_NUM5);
            }
        } else if (state == ERROR) keyPressed(KEY_NUM5);
        else if (state == GAME_OVER) keyPressed(KEY_NUM5);
        else if (state == SURVIVAL_INVENTORY) {
            int left = (w - 176) / 2, top = (h - 166) / 2;
            if (x >= left + 7 && x < left + 169 && y >= top + 83 && y < top + 160) {
                int col = (x - (left + 7)) / 18;
                if (col < 0) col = 0; if (col > 8) col = 8;
                int row = y < top + 137 ? (y - (top + 83)) / 18 : 3;
                if (row < 0) row = 0; if (row > 3) row = 3;
                playerInventorySelection = row * 9 + col;
                clickPlayerInventorySlot();
            } else if (y > top + 166 || y < top || x < left || x > left + 176) closeSurvivalInventory();
            repaint();
        } else if (state == INVENTORY || state == WORKBENCH) {
            if (y > h - 45) craftSelected();
            else if (x < w / 2) moveRecipeSelection(y < h / 2 ? -1 : 1);
            else moveInventoryPage(y < h / 2 ? -1 : 1);
        } else if (state == CREATIVE_INVENTORY) {
            if (y > h - 45) closeCreativeInventory();
            else {
                int col = (x - (w / 2 - 4 * 22)) / 22;
                int row = (y - 54) / 22;
                if (col >= 0 && col < 9 && row >= 0 && row < 5) {
                    creativeSelection = (creativeSelection / 45) * 45 + row * 9 + col;
                    selectCreativeBlock();
                }
            }
        } else if (state == FURNACE_INVENTORY) {
            int left=(w-176)/2,top=(h-166)/2;int[] sx={56,56,116},sy={17,53,35};boolean hit=false;
            for(int i=0;i<3;i++)if(x>=left+sx[i]&&x<left+sx[i]+18&&y>=top+sy[i]&&y<top+sy[i]+18){furnaceSelection=i;hit=true;break;}
            if(!hit&&x>=left+8&&x<left+170&&y>=top+85&&y<top+162){int col=(x-left-8)/18;if(col<0)col=0;if(col>8)col=8;
                if(y<top+139){int row=(y-top-85)/18;if(row<0)row=0;if(row>2)row=2;furnaceSelection=3+row*9+col;furnacePlayerSelection=row*9+col;}
                else{furnaceSelection=30+col;furnacePlayerSelection=27+col;}}
            if(hit){if(furnaceSelection==2||furnaceCounts[furnaceSelection]>0)transferFurnaceSlot();}
            else if(x>=left+8&&x<left+170&&y>=top+85&&y<top+162)transferFurnaceSlot();
            else if(y>top+166||x<left||x>left+176)closeCrafting();repaint();
        } else if (state == CHEST_INVENTORY) {
            int left = (w - 176) / 2, top = (h - 166) / 2;
            if (x >= left + 7 && x < left + 8 + 9 * 18 &&
                    y >= top + 17 && y < top + 162) {
                int col = (x - (left + 8)) / 18;
                if (col < 0) col = 0;
                if (col > 8) col = 8;
                if (y < top + 73) chestSelection = ((y - (top + 18)) / 18) * 9 + col;
                else if (y < top + 141) {
                    int row = (y - (top + 85)) / 18;
                    if (row < 0) row = 0;
                    if (row > 2) row = 2;
                    chestSelection = 27 + row * 9 + col;
                } else chestSelection = 54 + col;
                if (chestSelection < 0) chestSelection = 0;
                if (chestSelection > 62) chestSelection = 62;
                transferChestSlot();
            } else if (y > top + 166 || x < left || x > left + 176) closeCrafting();
            repaint();
        } else if (state == SKIN_SELECT) {
            int slotY = h - 72;
            int slotWidth = Math.max(30, (w - 28) / 5);
            if (y >= slotY && y < slotY + 22) {
                int slot = (x - 9) / slotWidth;
                if (slot >= 0 && slot < 5 && x < 9 + slot * slotWidth + slotWidth - 3) {
                    skinSelection = slot;
                    if (skinGallery != null) skinGallery.selectSkin(skinSelection);
                }
            } else if (y >= h - 31 && x >= w / 2) {
                keyPressed(KEY_NUM5);
            }
            repaint();
        } else if (state == CONTROLS) {
            int rowHeight = Font.getDefaultFont().getHeight() + 3;
            int row = (y - (Math.max(12, (h - 238) / 2) + 40)) / rowHeight + controlsScroll;
            if (row >= 0 && row < CONTROL_COUNT) { controlsSelection = row; controlsListening = false; }
            else if (y > h - 35) keyPressed(KEY_NUM0);
            repaint();
        }
    }

    private void drawLoading(Graphics g) {
        int w = getWidth(), h = getHeight();
        g.setColor(25, 25, 25);
        g.fillRect(0, 0, w, h);
        g.setColor(205, 205, 205);
        g.fillRect(0, h / 2 - 16, w, 1);
        g.fillRect(0, h / 2 + 16, w, 1);
        g.setColor(255, 255, 255);
        Font old = g.getFont();
        g.setFont(Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_MEDIUM));
        g.drawString("MeCraft", w / 2, h / 2 - 48, Graphics.HCENTER | Graphics.TOP);
        g.setFont(Font.getDefaultFont());
        String message = Language.text(loadingMessage);
        if (message == null) message = Language.text("Cargando...");
        int maxChars = Math.max(8, (w - 16) / Math.max(1, g.getFont().charWidth('M')));
        if (message.length() > maxChars) message = message.substring(0, maxChars);
        g.drawString(message, w / 2, h / 2 - 8, Graphics.HCENTER | Graphics.TOP);
        int barWidth = Math.min(w - 32, 150);
        if (barWidth < 20) barWidth = Math.max(1, w - 8);
        int bx = (w - barWidth) / 2, by = h / 2 + 25;
        g.setColor(90, 90, 90);
        g.drawRect(bx, by, barWidth, 5);
        g.setColor(205, 175, 95);
        int pulse = (int)(System.currentTimeMillis() / 80L % Math.max(1, barWidth - 8));
        g.fillRect(bx + 2 + pulse, by + 2, Math.min(8, Math.max(1, barWidth - 4 - pulse)), 2);
        g.setFont(old);
    }

    /** M3G skybox cube; no procedural terrain or software pixel projection. */
    private void drawDioramaBackground(Graphics g) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (skybox == null) {
            try { skybox = GameAssets.image("skybox.png"); }
            catch (Throwable ignored) { skybox = null; }
        }
        if (skybox == null) {
            drawDirtBackground(g);
            return;
        }
        try {
            if (menuPanorama == null) menuPanorama = new MenuPanorama(skybox, w, h);
            menuPanorama.resize(w, h);
            menuPanorama.render(Graphics3D.getInstance(), g, panoramaTick, w, h);
        } catch (Throwable unavailable) {
            menuPanorama = null;
            drawDirtBackground(g);
        }
    }

    /**
     * Draw the classic tilted, pulsing title splash. The text is rendered to a
     * tiny transparent image and transformed with a nearest-neighbour rotate/
     * scale so it works on MIDP Graphics implementations without transforms.
     */
    private void drawAnimatedMenuSplash(Graphics g, String text, int centerX, int topY, int screenWidth) {
        Font font = Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_SMALL);
        int textWidth = font.stringWidth(text);
        int textHeight = font.getHeight();
        if (textWidth <= 0 || textHeight <= 0) return;

        Image source;
        try {
            source = Image.createImage(textWidth + 4, textHeight + 4);
        } catch (Throwable unavailable) {
            return;
        }
        Graphics sg = source.getGraphics();
        // Use a color key so the temporary MIDP image has a truly transparent
        // background on implementations that initialize mutable images opaque.
        sg.setColor(255, 0, 255);
        sg.fillRect(0, 0, textWidth + 4, textHeight + 4);
        sg.setFont(font);
        sg.setColor(45, 30, 0);
        sg.drawString(text, 3, 3, Graphics.TOP | Graphics.LEFT);
        sg.setColor(255, 255, 0);
        sg.drawString(text, 2, 2, Graphics.TOP | Graphics.LEFT);

        int sw = source.getWidth(), sh = source.getHeight();
        int[] sourcePixels = new int[sw * sh];
        source.getRGB(sourcePixels, 0, sw, 0, 0, sw, sh);
        for (int i = 0; i < sourcePixels.length; i++) {
            int pixel = sourcePixels[i];
            int red = (pixel >> 16) & 255;
            int green = (pixel >> 8) & 255;
            int blue = pixel & 255;

            // The glyphs are yellow/brown over a magenta color key. MIDP font
            // antialiasing blends edge pixels with that key; simply deleting
            // pure magenta leaves purple fringes. Recover the glyph coverage
            // and unblend the magenta from each edge pixel before rotation.
            int alpha = 255 - blue;
            if (alpha <= 2) {
                sourcePixels[i] = 0;
            } else {
                int inv = 255 - alpha;
                red = (red * 255 - 255 * inv) / alpha;
                green = (green * 255 - 0 * inv) / alpha;
                blue = (blue * 255 - 255 * inv) / alpha;
                if (red < 0) red = 0; else if (red > 255) red = 255;
                if (green < 0) green = 0; else if (green > 255) green = 255;
                if (blue < 0) blue = 0; else if (blue > 255) blue = 255;
                sourcePixels[i] = (alpha << 24) | (red << 16) | (green << 8) | blue;
            }
        }

        final double angle = -20.0 * Math.PI / 180.0;
        double cos = Math.cos(angle), sin = Math.sin(angle);
        long now = System.currentTimeMillis();
        float wave = (float)(0.5 + 0.5 * Math.sin(now * (Math.PI * 2.0 / 1400.0)));
        float pulse = 1.0f + 0.12f * wave;
        double rotatedWidth = Math.abs(sw * cos) + Math.abs(sh * sin);
        double fitScale = Math.min(1.0, (screenWidth - 16.0) / (rotatedWidth * 1.12));
        if (fitScale < 0.35) fitScale = 0.35;
        double scale = fitScale * pulse;
        int dw = Math.max(1, (int)Math.ceil(rotatedWidth * scale));
        int dh = Math.max(1, (int)Math.ceil((Math.abs(sw * sin) + Math.abs(sh * cos)) * scale));
        int[] output = new int[dw * dh];
        double sourceCx = sw * 0.5, sourceCy = sh * 0.5;
        double destCx = dw * 0.5, destCy = dh * 0.5;

        for (int y = 0; y < dh; y++) {
            for (int x = 0; x < dw; x++) {
                double dx = (x + 0.5 - destCx) / scale;
                double dy = (y + 0.5 - destCy) / scale;
                int sx = (int)Math.floor(cos * dx + sin * dy + sourceCx);
                int sy = (int)Math.floor(-sin * dx + cos * dy + sourceCy);
                if (sx >= 0 && sx < sw && sy >= 0 && sy < sh)
                    output[y * dw + x] = sourcePixels[sy * sw + sx];
            }
        }
        int drawX = centerX - dw / 2;
        int drawY = topY - Math.max(0, (dh - sh) / 2);
        g.drawRGB(output, 0, dw, drawX, drawY, dw, dh, true);
    }

    private void drawMenu(Graphics g) {
        int w = getWidth(), h = getHeight();
        drawDioramaBackground(g);
        int logoY = Math.max(8, h / 12);
        if (title != null) g.drawImage(title, w / 2, logoY, Graphics.TOP | Graphics.HCENTER);
        else {
            Font oldFont = g.getFont();
            g.setFont(Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE));
            g.setColor(255, 255, 255);
            g.drawString("MeCraft", w / 2, logoY, Graphics.TOP | Graphics.HCENTER);
            g.setFont(oldFont);
        }
        if (menuSplashText != null) {
            int logoWidth = title != null ? title.getWidth() :
                    Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE).stringWidth("MeCraft");
            int logoHeight = title != null ? title.getHeight() : Font.getDefaultFont().getHeight();
            drawAnimatedMenuSplash(g, menuSplashText, w / 2 + logoWidth / 3,
                    logoY + logoHeight - Font.getDefaultFont().getHeight() / 2
                    - Math.max(8, logoHeight / 6), w);
        }
        int bh = Font.getDefaultFont().getHeight() + 8;
        int hangerSize = Math.min(36, Math.max(30, bh + 4));
        int sideGap = 8;
        // Keep the button column compact even on wide landscape screens.
        int menuWidth = Math.min(330, Math.max(80, Math.min(w - hangerSize - 32, (w * 38) / 100)));
        // Center the button column itself; place the skin button snugly beside it.
        int menuX = (w - menuWidth) / 2;
        int hangerX = menuX + menuWidth + 12;
        int playY = Math.max(logoY + (title != null ? title.getHeight() : 30) + 24, h / 2 - bh - 38);
        int secondY = playY + bh + 5;
        int bottomY = secondY + bh + 5;
        int halfWidth = (menuWidth - 6) / 2;
        drawIndevMenuButtonAt(g, lanLabel("Un jugador", "Play"), menuX, playY, menuWidth, bh,
                menuSelection == MENU_SINGLEPLAYER);
        drawIndevMenuButtonAt(g, "LAN", menuX, secondY, menuWidth, bh, menuSelection == MENU_LAN);
        drawIndevMenuButtonAt(g, lanLabel("Ajustes", "Options"), menuX, bottomY, halfWidth, bh,
                menuSelection == MENU_SETTINGS);
        drawIndevMenuButtonAt(g, lanLabel("Salir", "Exit"), menuX + halfWidth + 6, bottomY,
                menuWidth - halfWidth - 6, bh, menuSelection == MENU_EXIT);
        // Put the hanger lower so a larger, front-facing player preview fits above it.
        int hangerY = bottomY + (bh - hangerSize) / 2;
        try {
            if (menuPlayerPreview == null || menuPreviewSkin != selectedPlayerSkin) {
                menuPlayerPreview = new InventoryPlayerPreview(
                        GameAssets.playerSkin(selectedPlayerSkin), 56, 76, true, 0.0f);
                menuPreviewSkin = selectedPlayerSkin;
            }
            Graphics3D graphics3D = Graphics3D.getInstance();
            graphics3D.bindTarget(g);
            try {
                int previewWidth = 52, previewHeight = 70;
                graphics3D.setViewport(hangerX + (hangerSize - previewWidth) / 2,
                        hangerY - previewHeight - 3, previewWidth, previewHeight);
                menuPlayerPreview.render(graphics3D);
            } finally {
                graphics3D.releaseTarget();
            }
        } catch (Throwable ignored) {
            // Keep the hanger button usable even on devices without preview support.
        }
        drawHangerButton(g, hangerX, hangerY, hangerSize, menuSelection == 4);
    }

    private void drawIndevMenuButtonAt(Graphics g, String label, int x, int y,
            int width, int height, boolean selected) {
        g.setColor(20, 20, 20);
        g.fillRect(x + 2, y + 2, width, height);
        g.setColor(selected ? 132 : 100, selected ? 132 : 100, selected ? 132 : 100);
        g.fillRect(x, y, width, height);
        g.setColor(selected ? 224 : 166, selected ? 224 : 166, selected ? 224 : 166);
        g.fillRect(x + 1, y + 1, width - 2, 2);
        g.setColor(selected ? 72 : 54, selected ? 72 : 54, selected ? 72 : 54);
        g.fillRect(x + 1, y + height - 3, width - 2, 2);
        g.setColor(selected ? 255 : 160, selected ? 226 : 160, selected ? 112 : 160);
        g.drawRect(x, y, width - 1, height - 1);
        g.setColor(245, 245, 245);
        g.drawString(Language.text(label), x + width / 2, y + (height - Font.getDefaultFont().getHeight()) / 2,
                Graphics.TOP | Graphics.HCENTER);
    }

    private void drawHangerButton(Graphics g, int x, int y, int size, boolean selected) {
        g.setColor(20, 20, 20); g.fillRect(x + 2, y + 2, size, size);
        g.setColor(100, 100, 100); g.fillRect(x, y, size, size);
        g.setColor(224, 224, 224); g.fillRect(x + 1, y + 1, size - 2, 2);
        g.setColor(54, 54, 54); g.fillRect(x + 1, y + size - 3, size - 2, 2);
        g.setColor(selected ? 255 : 160, selected ? 226 : 160, selected ? 112 : 160);
        g.drawRect(x, y, size - 1, size - 1);
        int cx = x + size / 2, top = y + size / 5;
        int left = x + size / 5, right = x + size - size / 5;
        g.setColor(25, 25, 25);
        // Hook curls over the top and opens downward, like a real clothes hanger.
        g.drawLine(cx, top + 9, cx, top + 5);
        g.drawLine(cx, top + 5, cx - 2, top + 3);
        g.drawLine(cx - 2, top + 3, cx - 2, top);
        g.drawLine(cx - 2, top, cx, top - 2);
        g.drawLine(cx, top - 2, cx + 4, top - 2);
        g.drawLine(cx + 4, top - 2, cx + 5, top);
        g.drawLine(cx + 5, top, cx + 4, top + 2);
        g.drawLine(cx, top + 9, cx, y + size / 2);
        g.drawLine(cx, y + size / 2, left, y + size - size / 4);
        g.drawLine(left, y + size - size / 4, right, y + size - size / 4);
        g.drawLine(right, y + size - size / 4, cx, y + size / 2);
        g.setColor(225, 225, 225);
        g.drawLine(cx + 1, top + 9, cx + 1, y + size / 2 - 1);
        g.drawLine(cx + 1, y + size / 2 - 1, left + 1, y + size - size / 4 - 1);
        g.drawLine(left + 1, y + size - size / 4 - 1, right - 1, y + size - size / 4 - 1);
        g.drawLine(right - 1, y + size - size / 4 - 1, cx + 1, y + size / 2 - 1);
    }

    /** Hidden diagnostics screen: every block/item ID, its displayed name and loaded icon. */
    private void drawDebugItems(Graphics g) {
        int w = getWidth(), h = getHeight();
        drawDirtBackground(g);
        drawInsetPanel(g, 5, 5, w - 10, h - 10);
        g.setColor(255, 255, 255);
        g.drawString(lanLabel("DEBUG: todos los items", "DEBUG: all items"),
                w / 2, 9, Graphics.TOP | Graphics.HCENTER);

        int rowHeight = 24;
        int listTop = 25;
        int visible = Math.max(1, (h - 34) / rowHeight);
        int total = ItemCatalog.COUNT - 1;
        int maxScroll = Math.max(0, total - visible);
        if (debugItemScroll > maxScroll) debugItemScroll = maxScroll;
        Font font = Font.getDefaultFont();
        int nameWidth = Math.max(24, w - 86);

        for (int row = 0; row < visible; row++) {
            int listIndex = debugItemScroll + row;
            if (listIndex >= total) break;
            // Keep all 11 spawn eggs together at the top of the debug catalog.
            int id;
            if (listIndex < ItemCatalog.SPAWN_EGG_COUNT) {
                id = ItemCatalog.SPAWN_EGG_PIG + listIndex;
            } else {
                id = listIndex - ItemCatalog.SPAWN_EGG_COUNT + 1;
                if (id >= ItemCatalog.SPAWN_EGG_PIG) id += ItemCatalog.SPAWN_EGG_COUNT;
            }
            if (id <= 0 || id >= ItemCatalog.COUNT) continue;
            int y = listTop + row * rowHeight;
            if ((row & 1) == 0) {
                g.setColor(45, 34, 26);
                g.fillRect(10, y, w - 20, rowHeight);
            }

            drawIcon(g, id, 12, y + 4, false);
            g.setColor(255, 244, 220);
            String label = Language.text(ItemCatalog.name(id));
            if (label == null) label = "";
            int split = label.length();
            while (split > 0 && font.stringWidth(label.substring(0, split)) > nameWidth) {
                split--;
            }
            if (split < label.length()) {
                int space = label.lastIndexOf(' ', split);
                if (space > 0) split = space;
            }
            String firstLine = label.substring(0, split).trim();
            String secondLine = split < label.length() ? label.substring(split).trim() : "";
            while (secondLine.length() > 0 && font.stringWidth(secondLine) > nameWidth) {
                secondLine = secondLine.substring(0, secondLine.length() - 1);
            }
            if (split < label.length() && secondLine.length() < label.substring(split).trim().length()
                    && secondLine.length() > 2) {
                secondLine = secondLine.substring(0, secondLine.length() - 2) + "..";
            }
            g.drawString(firstLine, 32, y, Graphics.TOP | Graphics.LEFT);
            if (secondLine.length() > 0) {
                g.drawString(secondLine, 32, y + 12, Graphics.TOP | Graphics.LEFT);
            }
            g.setColor(190, 170, 145);
            g.drawString("#" + id, w - 13, y + 5, Graphics.TOP | Graphics.RIGHT);
        }
    }

    private String lanLabel(String spanish, String english) {
        return Language.isEnglish() ? english : spanish;
    }

    private void activateLanSelection() {
        if (lanMenuSelection == 0) startLanHost();
        else if (lanMenuSelection == 1) openLanCodeInput();
        else { state = MENU; repaint(); }
    }

    private void openLanCodeInput() {
        try {
            lanCodeInput = new TextBox(lanLabel("Codigo de partida", "Room code"),
                    "", LanProtocol.CODE_LENGTH, TextField.NUMERIC);
            acceptLanCode = new Command(lanLabel("Unirse", "Join"), Command.OK, 1);
            cancelLanCode = new Command(lanLabel("Cancelar", "Cancel"), Command.CANCEL, 2);
            lanCodeInput.addCommand(acceptLanCode);
            lanCodeInput.addCommand(cancelLanCode);
            lanCodeInput.setCommandListener(this);
            state = LAN_CODE_INPUT;
            Display.getDisplay(app).setCurrent(lanCodeInput);
        } catch (Throwable unavailable) {
            lanCodeInput = null;
            state = LAN_MENU;
            lanStatus = lanLabel("No se pudo abrir el teclado.", "Could not open the keypad.");
            repaint();
        }
    }

    private void startLanHost() {
        closeLanSession();
        lanRoomCode = LanProtocol.createRoomCode();
        lanPlayerCount = 1;
        lanStatus = lanLabel("Iniciando sala...", "Starting room...");
        state = LAN_HOSTING;
        lanTransport = LanTransport.host(this, lanRoomCode, "Host");
        lanTransport.start();
        repaint();
    }

    private void startLanJoin(String code) {
        closeLanSession();
        lanRoomCode = code;
        lanStatus = lanLabel("Buscando anfitrion...", "Searching for host...");
        state = LAN_CONNECTING;
        lanTransport = LanTransport.join(this, code, "Jugador");
        lanTransport.start();
        repaint();
    }

    private void closeLanSession() {
        if (world != null) world.setLanTrackingEnabled(false);
        LanTransport current = lanTransport;
        lanTransport = null;
        if (current != null) current.stop();
        lanPlayerCount = 1;
        lanGameActive = false;
        lanLocalPlayerId = -1;
        lanPacketHead = lanPacketTail = lanPacketCount = 0;
        for (int i = 0; i < lanRemotePresent.length; i++) {
            lanRemotePresent[i] = false;
            if (renderer != null) renderer.removeLanPlayer(i);
        }
    }

    private int lanWorldSeed() {
        int value = 0x4D434C4E;
        if (lanRoomCode != null) {
            for (int i = 0; i < lanRoomCode.length(); i++)
                value = value * 31 + lanRoomCode.charAt(i);
        }
        return value;
    }

    private void startLanWorld() {
        if (lanTransport == null || lanGameActive || state == LOADING) return;
        state = LOADING;
        loadingMessage = lanLabel("Preparando mundo LAN...", "Preparing LAN world...");
        clearKeys();
        repaint();
        serviceRepaints();
        final int seed = lanWorldSeed();
        Thread loader = new Thread(new Runnable() {
            public void run() {
                String stage = "generando mundo LAN";
                try {
                    title = null;
                    if (renderer != null) { renderer = null; System.gc(); }
                    world = new VoxelWorld(seed, 0, VoxelWorld.SIZE_INFINITE,
                            VoxelWorld.TYPE_STANDARD);
                    armorInventoryLoaded = false;
            playerInventorySlotsInitialized = false;
            lastInventoryMode = -1;
                    for (int armorSlot = 0; armorSlot < equippedArmor.length; armorSlot++)
                        equippedArmor[armorSlot] = 0;
                    world.setLanTrackingEnabled(true);
                    world.clearLanChanges();
                    world.difficulty = VoxelWorld.DIFFICULTY_NORMAL;
                    world.worldName = "LAN " + lanRoomCode;
                    world.saveStoreName = "MeCraftLAN" + lanRoomCode;
                    world.clearLanChanges();
                    copyHotbarFromWorld();
                    resetInventory(0);
                    copyInventoryToWorld();
                    playerPhysics.reset();
                    flying = false;
                    sprinting = false;
                    sprintToggleTimer = 0;
                    airTicks = MAX_AIR;
                    hurtTicks = 0;
                    cactusDamageCooldown = 0;
                    netherLavaDamageCooldown = 0;
                    playerFireTicks = 0;
                    renderer = new ChunkRenderer(getWidth(), getHeight());
                    renderer.setPlayerSkinIndex(selectedPlayerSkin);
                    renderer.setRenderDistance(renderDistance);
                    renderer.updateCamera(world, cameraPitch);
                    renderer.sync(world);
                    lanLocalPlayerId = lanTransport == null ? -1 : lanTransport.localPlayerId();
                    if (lanLocalPlayerId < 0) throw new IOException("No se recibio la identidad LAN.");
                    if (lanLocalPlayerId > 0) {
                        world.playerX += lanLocalPlayerId * 1.5f;
                        renderer.updateCamera(world, cameraPitch);
                    }
                    lanLastWorldRevision = world.revision;
                    lanSyncTicks = 0;
                    lanGameActive = true;
                    state = PLAYING;
                    repaint();
                } catch (Throwable problem) {
                    lanGameActive = false;
                    if (world != null) world.setLanTrackingEnabled(false);
                    showDiagnostic(stage, problem);
                }
            }
        });
        loader.start();
    }

    private void updateLanSynchronization() {
        if (!lanGameActive || lanTransport == null || world == null) return;
        lanSyncTicks++;
        if ((lanSyncTicks & 1) == 0) {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream(24);
                DataOutputStream out = new DataOutputStream(bytes);
                out.writeByte(LanProtocol.PLAYER_STATE);
                out.writeByte(lanLocalPlayerId);
                out.writeFloat(world.playerX);
                out.writeFloat(world.playerY);
                out.writeFloat(world.playerZ);
                out.writeFloat(world.yaw);
                out.writeFloat(cameraPitch);
                out.writeByte(world.health);
                out.writeByte(selectedPlayerSkin);
                out.flush();
                byte[] packet = bytes.toByteArray();
                if (lanLocalPlayerId == 0) lanTransport.broadcast(packet);
                else lanTransport.sendToHost(packet);
            } catch (Throwable ignored) { }
        }
        if (lanLocalPlayerId == 0 && lanSyncTicks % 20 == 0) {
            try {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream(8);
                DataOutputStream out = new DataOutputStream(bytes);
                out.writeByte(LanProtocol.WORLD_TIME);
                out.writeInt(world.dayTime);
                out.flush();
                lanTransport.broadcast(bytes.toByteArray());
            } catch (Throwable ignored) { }
        }
        if (!lanApplyingPacket) {
            int changed = world.drainLanChanges(lanChangeX, lanChangeY, lanChangeZ,
                    lanChangeX.length);
            int offset = 0;
            while (offset < changed) {
                int batch = Math.min(32, changed - offset);
                try {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream(2 + batch * 13);
                    DataOutputStream out = new DataOutputStream(bytes);
                    int valid = 0;
                    for (int i = 0; i < batch; i++) {
                        int y = lanChangeY[offset + i];
                        if (y > 0 && y < VoxelWorld.HEIGHT) valid++;
                    }
                    out.writeByte(LanProtocol.BLOCK_BATCH);
                    out.writeByte(valid);
                    for (int i = 0; i < batch; i++) {
                        int x = lanChangeX[offset + i];
                        int y = lanChangeY[offset + i];
                        int z = lanChangeZ[offset + i];
                        if (y <= 0 || y >= VoxelWorld.HEIGHT) continue;
                        out.writeInt(x); out.writeShort(y); out.writeInt(z);
                        out.writeByte(world.get(x, y, z));
                        out.writeByte(world.metadataAt(x, y, z));
                    }
                    out.flush();
                    byte[] packet = bytes.toByteArray();
                    if (packet.length > 2) {
                        if (lanLocalPlayerId == 0) lanTransport.broadcast(packet);
                        else lanTransport.sendToHost(packet);
                    }
                } catch (Throwable ignored) { }
                offset += batch;
            }
            lanLastWorldRevision = world.revision;
        }
    }

    private void processLanPacketsLocked() {
        while (lanPacketCount > 0 && lanGameActive && world != null) {
            byte[] packet = lanPacketQueue[lanPacketHead];
            int playerId = lanPacketPlayers[lanPacketHead];
            lanPacketQueue[lanPacketHead] = null;
            lanPacketHead = (lanPacketHead + 1) % lanPacketQueue.length;
            lanPacketCount--;
            if (packet == null || packet.length < 1) continue;
            try {
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(packet));
                int opcode = in.readUnsignedByte();
                if (opcode == LanProtocol.PLAYER_STATE && packet.length == 24) {
                    int statePlayerId = in.readUnsignedByte();
                    if (statePlayerId < LanProtocol.MAX_PLAYERS &&
                            statePlayerId != lanLocalPlayerId &&
                            (lanLocalPlayerId != 0 || statePlayerId == playerId)) {
                        lanRemoteX[statePlayerId] = in.readFloat();
                        lanRemoteY[statePlayerId] = in.readFloat();
                        lanRemoteZ[statePlayerId] = in.readFloat();
                        lanRemoteYaw[statePlayerId] = in.readFloat();
                        lanRemotePitch[statePlayerId] = in.readFloat();
                        lanRemoteHealth[statePlayerId] = in.readUnsignedByte();
                        int skinIndex = in.readUnsignedByte();
                        lanRemotePresent[statePlayerId] = true;
                        if (renderer != null)
                            renderer.updateLanPlayer(statePlayerId, skinIndex,
                                    lanRemoteX[statePlayerId], lanRemoteY[statePlayerId],
                                    lanRemoteZ[statePlayerId], lanRemoteYaw[statePlayerId],
                                    lanRemotePitch[statePlayerId]);
                        if (lanLocalPlayerId == 0 && lanTransport != null)
                            lanTransport.broadcast(packet);
                    }
                } else if (opcode == LanProtocol.BLOCK_BATCH && packet.length >= 2 &&
                        (lanLocalPlayerId == 0 || playerId == 0)) {
                    int count = in.readUnsignedByte();
                    if (count > 32 || packet.length != 2 + count * 13) continue;
                    lanApplyingPacket = true;
                    for (int i = 0; i < count; i++) {
                        int x = in.readInt(), y = in.readUnsignedShort(), z = in.readInt();
                        byte id = in.readByte();
                        int metadata = in.readUnsignedByte();
                        if (y > 0 && y < VoxelWorld.HEIGHT &&
                                id >= Block.AIR && id < Block.COUNT)
                            world.setNetworkBlock(x, y, z, id, metadata);
                    }
                    lanLastWorldRevision = world.revision;
                    lanApplyingPacket = false;
                    if (lanLocalPlayerId == 0 && lanTransport != null)
                        lanTransport.broadcast(packet);
                } else if (opcode == LanProtocol.BLOCK_CHANGE && packet.length == 13) {
                    if (lanLocalPlayerId == 0 || playerId == 0) {
                        int x = in.readInt(), y = in.readUnsignedShort(), z = in.readInt();
                        byte id = in.readByte();
                        int metadata = in.readUnsignedByte();
                        if (y > 0 && y < VoxelWorld.HEIGHT && id >= Block.AIR && id < Block.COUNT) {
                            lanApplyingPacket = true;
                            world.setNetworkBlock(x, y, z, id, metadata);
                            lanLastWorldRevision = world.revision;
                            lanApplyingPacket = false;
                            if (lanLocalPlayerId == 0 && lanTransport != null)
                                lanTransport.broadcast(packet);
                        }
                    }
                } else if (opcode == LanProtocol.WORLD_TIME && packet.length == 5 &&
                        playerId == 0 && lanLocalPlayerId != 0) {
                    world.dayTime = in.readInt();
                } else if (opcode == LanProtocol.PLAYER_LEAVE && packet.length == 2) {
                    int leavingId = in.readUnsignedByte();
                    if (leavingId > 0 && leavingId < lanRemotePresent.length) {
                        lanRemotePresent[leavingId] = false;
                        if (renderer != null) renderer.removeLanPlayer(leavingId);
                    }
                    if (lanLocalPlayerId == 0 && lanTransport != null)
                        lanTransport.broadcast(packet);
                }
            } catch (Throwable malformed) {
                lanApplyingPacket = false;
            }
        }
    }

    public synchronized void onLanStatus(String status) {
        lanStatus = status == null ? "" : status;
        repaint();
    }

    public synchronized void onLanPeerCount(int count) {
        lanPlayerCount = count;
        repaint();
    }

    public synchronized void onLanConnected(String hostName) {
        lanStatus = lanLabel("Conectado al anfitrion. Pulsa 5 para entrar.",
                "Connected to host. Press 5 to join.");
        state = LAN_CONNECTED;
        repaint();
    }

    public synchronized void onLanPacket(int playerId, byte[] packet) {
        if (!lanGameActive || packet == null || packet.length < 1 ||
                packet.length > LanProtocol.MAX_PACKET_SIZE) return;
        if (lanPacketCount >= lanPacketQueue.length) {
            lanPacketHead = (lanPacketHead + 1) % lanPacketQueue.length;
            lanPacketCount--;
        }
        lanPacketQueue[lanPacketTail] = packet;
        lanPacketPlayers[lanPacketTail] = playerId;
        lanPacketTail = (lanPacketTail + 1) % lanPacketQueue.length;
        lanPacketCount++;
    }

    public synchronized void onLanError(String message) {
        lanStatus = message == null ? lanLabel("Error de red.", "Network error.") : message;
        if (lanGameActive) {
            lanGameActive = false;
            if (world != null) world.setLanTrackingEnabled(false);
            lanTransport = null;
            lanLocalPlayerId = -1;
            for (int i = 0; i < lanRemotePresent.length; i++) {
                lanRemotePresent[i] = false;
                if (renderer != null) renderer.removeLanPlayer(i);
            }
        }
        repaint();
    }

    private void drawLanPlayers(Graphics g) {
        int w = getWidth(), h = getHeight();
        ensureLookRay();
        double sy = lookRaySinYaw, cy = lookRayCosYaw;
        double sp = lookRaySinPitch, cp = lookRayCosPitch;
        double focal = w * 0.82;
        int i;
        for (i = 0; i < LanProtocol.MAX_PLAYERS; i++) {
            if (!lanRemotePresent[i]) continue;
            double dx = lanRemoteX[i] - world.playerX;
            double dy = (lanRemoteY[i] + 0.9) - (world.playerY + PLAYER_EYE_HEIGHT);
            double dz = lanRemoteZ[i] - world.playerZ;
            double depth = dx * sy * cp + dy * sp + dz * cy * cp;
            if (depth < 0.25) continue;
            double side = dx * cy - dz * sy;
            double vertical = -dx * sy * sp + dy * cp - dz * cy * sp;
            int sx = (int)(w * 0.5 + side * focal / depth);
            int syScreen = (int)(h * 0.5 - vertical * focal / depth);
            if (sx < 4 || sx > w - 4 || syScreen < 4 || syScreen > h - 4) continue;
            int size = (int)(focal * 0.32 / depth);
            if (size < 2) size = 2;
            if (size > 18) size = 18;
            int bodyHeight = size * 3;
            g.setColor(i == 0 ? 80 : 70 + (i * 47) % 150,
                    i == 0 ? 210 : 110 + (i * 31) % 120,
                    i == 0 ? 255 : 80 + (i * 67) % 160);
            g.fillRect(sx - size / 2, syScreen - bodyHeight, size, bodyHeight);
            g.fillRect(sx - size / 2, syScreen - bodyHeight - size, size, size);
            g.setColor(255, 255, 255);
            g.drawString("P" + (i + 1), sx, syScreen - bodyHeight - size - 2,
                    Graphics.BOTTOM | Graphics.HCENTER);
        }
    }

    private void drawLanMenu(Graphics g) {
        int w = getWidth(), h = getHeight();
        drawDirtBackground(g);
        drawInsetPanel(g, 12, h / 2 - 88, w - 24, 176);
        g.setColor(255, 244, 210);
        g.drawString(lanLabel("Multijugador LAN", "LAN Multiplayer"),
                w / 2, h / 2 - 72, Graphics.TOP | Graphics.HCENTER);
        int bh = Font.getDefaultFont().getHeight() + 8;
        int step = bh + 7;
        int y = h / 2 - 35;
        drawIndevMenuButton(g, lanLabel("Crear partida", "Host a game"),
                y, bh, lanMenuSelection == 0);
        drawIndevMenuButton(g, lanLabel("Unirse con codigo", "Join with code"),
                y + step, bh, lanMenuSelection == 1);
        drawIndevMenuButton(g, lanLabel("Volver", "Back"),
                y + step * 2, bh, lanMenuSelection == 2);
        if (lanStatus.length() > 0) {
            g.setColor(220, 205, 175);
            g.drawString(trimText(lanStatus, 30), w / 2, h / 2 + 65,
                    Graphics.TOP | Graphics.HCENTER);
        }
    }

    private void drawLanHosting(Graphics g) {
        int w = getWidth(), h = getHeight();
        drawDirtBackground(g);
        drawInsetPanel(g, 10, h / 2 - 100, w - 20, 200);
        g.setColor(255, 244, 210);
        g.drawString(lanLabel("Partida LAN", "LAN game"),
                w / 2, h / 2 - 82, Graphics.TOP | Graphics.HCENTER);
        g.setColor(255, 255, 255);
        g.drawString(lanLabel("CODIGO", "CODE"),
                w / 2, h / 2 - 48, Graphics.TOP | Graphics.HCENTER);
        Font old = g.getFont();
        g.setFont(Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE));
        g.setColor(255, 221, 110);
        String code = lanRoomCode == null ? "------" :
                lanRoomCode.substring(0, 3) + " " + lanRoomCode.substring(3);
        g.drawString(code, w / 2, h / 2 - 25, Graphics.TOP | Graphics.HCENTER);
        g.setFont(old);
        g.setColor(235, 225, 205);
        g.drawString(lanLabel("Jugadores: ", "Players: ") + lanPlayerCount + "/" +
                LanProtocol.MAX_PLAYERS, w / 2, h / 2 + 15,
                Graphics.TOP | Graphics.HCENTER);
        g.drawString(trimText(lanStatus, 30), w / 2, h / 2 + 38,
                Graphics.TOP | Graphics.HCENTER);
        g.setColor(195, 185, 165);
        g.drawString(lanLabel("Comparte el codigo en tu Wi-Fi", "Share the code on your Wi-Fi"),
                w / 2, h / 2 + 63, Graphics.TOP | Graphics.HCENTER);
        g.drawString(lanLabel("5: iniciar   0: cerrar", "5: start   0: close"),
                w / 2, h / 2 + 82, Graphics.TOP | Graphics.HCENTER);
    }

    private void drawLanConnecting(Graphics g) {
        drawLanMessage(g, lanLabel("Buscando partida", "Finding game"),
                lanStatus, lanLabel("0: cancelar", "0: cancel"));
    }

    private void drawLanConnected(Graphics g) {
        drawLanMessage(g, lanLabel("Conexion establecida", "Connection established"),
                lanLabel("Pulsa 5 para entrar al mundo compartido.",
                        "Press 5 to enter the shared world."),
                lanLabel("5: jugar   0: desconectar", "5: play   0: disconnect"));
    }

    private void drawLanMessage(Graphics g, String title, String message, String hint) {
        int w = getWidth(), h = getHeight();
        drawDirtBackground(g);
        drawInsetPanel(g, 10, h / 2 - 78, w - 20, 156);
        g.setColor(255, 244, 210);
        g.drawString(title, w / 2, h / 2 - 58, Graphics.TOP | Graphics.HCENTER);
        g.setColor(235, 225, 205);
        g.drawString(trimText(message, 30), w / 2, h / 2 - 12,
                Graphics.TOP | Graphics.HCENTER);
        g.setColor(195, 185, 165);
        g.drawString(hint, w / 2, h / 2 + 45, Graphics.TOP | Graphics.HCENTER);
    }

    /** Classic Indev gray button with a raised pixel border and gold focus. */
    private void drawIndevMenuButton(Graphics g, String label, int y,
            int height, boolean selected) {
        int w = getWidth();
        int width = Math.min(200, w - 32);
        if (width < 1) width = 1;
        int x = (w - width) / 2;
        g.setColor(20, 20, 20);
        g.fillRect(x + 2, y + 2, width, height);
        g.setColor(selected ? 132 : 100, selected ? 132 : 100, selected ? 132 : 100);
        g.fillRect(x, y, width, height);
        g.setColor(selected ? 224 : 166, selected ? 224 : 166, selected ? 224 : 166);
        g.fillRect(x + 1, y + 1, width - 2, 2);
        g.setColor(selected ? 72 : 54, selected ? 72 : 54, selected ? 72 : 54);
        g.fillRect(x + 1, y + height - 3, width - 2, 2);
        g.setColor(selected ? 255 : 160, selected ? 226 : 160, selected ? 112 : 160);
        g.drawRect(x, y, width - 1, height - 1);
        g.setColor(selected ? 255 : 245, selected ? 224 : 245, selected ? 125 : 245);
        g.drawString(Language.text(label), w / 2, y + (height - Font.getDefaultFont().getHeight()) / 2,
                Graphics.TOP | Graphics.HCENTER);
    }

    private void drawSettings(Graphics g) {
        int w=getWidth(),h=getHeight();
        drawDirtBackground(g);
        int panelY=Math.max(5,(h-278)/2), panelHeight=Math.min(h-panelY-6,278);
        final int rowStep=24, firstRowY=panelY+32, count=10;
        int visible=Math.max(1,(panelHeight-48)/rowStep);
        if(settingsSelection<settingsScroll)settingsScroll=settingsSelection;
        if(settingsSelection>=settingsScroll+visible)settingsScroll=settingsSelection-visible+1;
        if(settingsScroll>count-visible)settingsScroll=Math.max(0,count-visible);
        drawInsetPanel(g,12,panelY,w-24,panelHeight);
        g.setColor(255,244,200);g.drawString(Language.text("Ajustes"),w/2,panelY+10,Graphics.TOP|Graphics.HCENTER);
        String frameRateLabel=language==Language.ENGLISH?"FPS limit: ":"Límite FPS: ";
        String[] sensitivityNames={"Muy baja","Baja","Normal","Alta","Muy alta"};
        String[] distanceNames=language==Language.ENGLISH?new String[]{"Short","Normal","Far","Maximum","Shortest"}:new String[]{"Corta","Normal","Lejana","Máxima","Mínima"};
        String[] labels={
            frameRateLabel+targetFrameRate+" FPS",
            "Sensibilidad: "+sensitivityNames[cameraSensitivity],
            "Render: "+distanceNames[renderDistance],
            language==Language.ENGLISH?"Player skin":"Skin del jugador",
            "Idioma: "+(language==Language.ENGLISH?"English":"Español"),
            language==Language.ENGLISH?"Controls":"Controles",
            "Controles tactiles: "+(touchEnabled?"Si":"No"),
            "Modo económico: "+(economicMode?"Si":"No"),
            "Volumen del juego: "+gameVolume+"%",
            "Iluminación: "+(lightingEnabled?"Activada":"Desactivada")
        };
        for(int row=0;row<visible;row++){int index=settingsScroll+row;if(index>=count)break;drawMenuItem(g,labels[index],firstRowY+row*rowStep,settingsSelection==index);}
        if(settingsScroll>0){g.setColor(255,236,196);g.drawString("^",w-23,panelY+30,Graphics.TOP|Graphics.HCENTER);}
        if(settingsScroll+visible<count){g.setColor(255,236,196);g.drawString("v",w-23,panelY+panelHeight-19,Graphics.TOP|Graphics.HCENTER);}
    }

    private void openPlayerDebug() {
        debugPlayerSelection = 0;
        debugPlayerPose = 0;
        debugArmorMaterial = -1;
        debugArmorPart = 0;
        debugPlayerSkin = selectedPlayerSkin;
        debugPlayerPreview = null;
        debugPreviewSkin = -1;
        state = PLAYER_DEBUG;
        repaint();
    }

    private void changeDebugPlayerOption(int delta) {
        if (debugPlayerSelection == 0) {
            debugPlayerSkin = (debugPlayerSkin + delta + 5) % 5;
            debugPlayerPreview = null;
            debugPreviewSkin = -1;
        } else if (debugPlayerSelection == 1) {
            debugPlayerPose = (debugPlayerPose + delta + 5) % 5;
        } else if (debugPlayerSelection == 2) {
            debugArmorMaterial += delta;
            if (debugArmorMaterial < -1) debugArmorMaterial = 4;
            if (debugArmorMaterial > 4) debugArmorMaterial = -1;
        } else {
            debugArmorPart = (debugArmorPart + delta + 5) % 5;
        }
    }

    private void drawPlayerDebug(Graphics g) {
        int w = getWidth(), h = getHeight();
        drawDirtBackground(g);
        int panelY = Math.max(5, (h - 220) / 2);
        int panelHeight = Math.min(h - panelY - 6, 220);
        drawInsetPanel(g, 7, panelY, w - 14, panelHeight);
        g.setColor(255, 244, 200);
        g.drawString("DEBUG PLAYER", w / 2, panelY + 8, Graphics.TOP | Graphics.HCENTER);
        String[] poses = new String[] { "Idle", "Walk", "Run", "Jump", "Attack" };
        String[] materials = new String[] { "None", "Leather", "Chain", "Iron", "Diamond", "Gold" };
        String[] parts = new String[] { "All", "Helmet", "Chest", "Legs", "Boots" };
        int rowY = panelY + 30, step = 20;
        drawMenuItem(g, "Skin: " + debugPlayerSkin, rowY, debugPlayerSelection == 0);
        drawMenuItem(g, "Anim: " + poses[debugPlayerPose], rowY + step, debugPlayerSelection == 1);
        drawMenuItem(g, "Armor: " + materials[debugArmorMaterial + 1], rowY + step * 2,
                debugPlayerSelection == 2);
        drawMenuItem(g, "Part: " + parts[debugArmorPart], rowY + step * 3,
                debugPlayerSelection == 3);
        try {
            if (debugPlayerPreview == null || debugPreviewSkin != debugPlayerSkin) {
                debugPlayerPreview = new InventoryPlayerPreview(GameAssets.playerSkin(debugPlayerSkin), 72, 112);
                debugPreviewSkin = debugPlayerSkin;
            }
            int[] armor = new int[4];
            if (debugArmorMaterial >= 0) {
                int[] bases = new int[] { ItemCatalog.LEATHER_HELMET, ItemCatalog.CHAIN_HELMET,
                    ItemCatalog.IRON_HELMET, ItemCatalog.DIAMOND_HELMET, ItemCatalog.GOLD_HELMET };
                int base = bases[debugArmorMaterial];
                if (debugArmorPart == 0) {
                    for (int i = 0; i < 4; i++) armor[i] = base + i;
                } else armor[debugArmorPart - 1] = base + debugArmorPart - 1;
            }
            debugPlayerPreview.setArmor(armor);
            debugPlayerPreview.setDebugPose(debugPlayerPose, (int)(System.currentTimeMillis() / 100L));
            Graphics3D graphics3D = Graphics3D.getInstance();
            graphics3D.bindTarget(g);
            try {
                int previewX = (w - 72) / 2;
                graphics3D.setViewport(previewX, panelY + 116, 72, 88);
                debugPlayerPreview.render(graphics3D);
            } finally {
                graphics3D.releaseTarget();
            }
        } catch (Throwable ignored) {
            g.setColor(255, 255, 255);
            g.drawString("Preview unavailable", w / 2, panelY + 120,
                    Graphics.TOP | Graphics.HCENTER);
        }
        g.setColor(230, 230, 230);
        g.drawString("2/8 select  4/6 change  0 back", w / 2,
                panelY + panelHeight - 18, Graphics.TOP | Graphics.HCENTER);
    }

    private void drawControls(Graphics g) {
        int w = getWidth(), h = getHeight();
        drawDirtBackground(g);
        int panelY = Math.max(12, (h - 238) / 2);
        int panelHeight = Math.min(h - panelY - 8, 238);
        drawInsetPanel(g, 10, panelY, w - 20, panelHeight);
        g.setColor(255, 244, 200);
        g.drawString(Language.text("Controles"), w / 2, panelY + 10, Graphics.TOP | Graphics.HCENTER);
        if (controlsListening) {
            g.setColor(255, 215, 128);
            g.drawString(Language.text("Pulsa una tecla nueva (0 cancela)"), w / 2, panelY + 27,
                    Graphics.TOP | Graphics.HCENTER);
        }
        int rows = controlsVisibleRows();
        int rowHeight = Font.getDefaultFont().getHeight() + 3;
        int firstY = panelY + (controlsListening ? 48 : 34);
        for (int row = 0; row < rows; row++) {
            int index = controlsScroll + row;
            if (index >= CONTROL_COUNT) break;
            int y = firstY + row * rowHeight;
            boolean selected = index == controlsSelection;
            if (selected) {
                g.setColor(99, 69, 43);
                g.fillRect(15, y - 1, w - 30, rowHeight);
            }
            g.setColor(selected ? 255 : 225, selected ? 229 : 215, selected ? 166 : 195);
            g.drawString(Language.text(CONTROL_NAMES[index]), 18, y, Graphics.TOP | Graphics.LEFT);
            g.setColor(selected ? 255 : 190, selected ? 239 : 180, selected ? 177 : 145);
            g.drawString(Language.text(controlKeyName(index)), w - 18, y, Graphics.TOP | Graphics.RIGHT);
        }
        g.setColor(240, 224, 190);
        if (controlsMessage != null)
            g.drawString(Language.text(controlsMessage), w / 2, panelY + panelHeight - 42,
                    Graphics.TOP | Graphics.HCENTER);
    }

    private void drawSkinSelect(Graphics g) {
        int w = getWidth(), h = getHeight();
        drawDirtBackground(g);
        drawInsetPanel(g, 6, 5, w - 12, h - 10);
        g.setColor(255, 244, 200);
        g.drawString(Language.text("Skins"), w / 2, 9, Graphics.TOP | Graphics.HCENTER);

        int viewportX = 10, viewportY = 30;
        int viewportWidth = w - 20;
        int viewportHeight = Math.max(1, h - 116);
        if (skinGallery != null && viewportWidth > 0) {
            try {
                Graphics3D graphics3D = Graphics3D.getInstance();
                graphics3D.bindTarget(g);
                try {
                    graphics3D.setViewport(viewportX, viewportY, viewportWidth, viewportHeight);
                    skinGallery.render(graphics3D, System.currentTimeMillis());
                } finally { graphics3D.releaseTarget(); }
            } catch (Throwable problem) {
                g.setColor(255, 220, 180);
                g.drawString(Language.text("No se pudo mostrar la vista 3D"), w / 2,
                        viewportY + viewportHeight / 2, Graphics.TOP | Graphics.HCENTER);
            }
        }

        int slotY = h - 72;
        int slotWidth = Math.max(30, (w - 28) / 5);
        for (int i = 0; i < 5; i++) {
            int x = 9 + i * slotWidth;
            boolean selected = i == skinSelection;
            g.setColor(selected ? 198 : 76, selected ? 177 : 56, selected ? 116 : 38);
            g.fillRect(x, slotY, slotWidth - 3, 22);
            g.setColor(selected ? 255 : 164, selected ? 230 : 130, selected ? 176 : 91);
            g.drawRect(x, slotY, slotWidth - 4, 21);
            g.drawString(String.valueOf(i + 1), x + (slotWidth - 3) / 2, slotY + 3,
                    Graphics.TOP | Graphics.HCENTER);
        }
        g.setColor(240, 224, 190);
        if (skinGallery != null && skinGallery.isFallback(skinSelection)) {
            g.drawString(Language.text("Falta skin") + (skinSelection + 1) + ".png", w / 2, h - 46,
                    Graphics.TOP | Graphics.HCENTER);
        }
    }

    private void drawMenuItem(Graphics g, String label, int y, boolean selected) {
        int w = getWidth();
        int x = 24, width = w - 48, height = Font.getDefaultFont().getHeight() + 7;
        g.setColor(35, 27, 20); g.fillRect(x + 2, y + 2, width, height);
        g.setColor(selected ? 198 : 122, selected ? 177 : 122, selected ? 116 : 122);
        g.fillRect(x, y, width, height);
        g.setColor(selected ? 228 : 150, selected ? 210 : 150, selected ? 148 : 150);
        g.drawRect(x, y, width - 1, height - 1);
        g.setColor(selected ? 255 : 224, selected ? 244 : 224, selected ? 180 : 224);
        Font font = g.getFont();
        String marker = selected ? SELECT_MARKER : EMPTY_MARKER;
        String shownLabel = Language.text(label);
        int textWidth = font.stringWidth(marker) + font.stringWidth(shownLabel);
        int textX = (w - textWidth) / 2;
        g.drawString(marker, textX, y + 3, Graphics.TOP | Graphics.LEFT);
        g.drawString(shownLabel, textX + font.stringWidth(marker), y + 3, Graphics.TOP | Graphics.LEFT);
    }

    private void drawDirtBackground(Graphics g) {
        int w = getWidth(), h = getHeight();
        if (terrainTexture == null || terrainTexture.getWidth() < 48 || terrainTexture.getHeight() < 16) {
            g.setColor(67, 47, 32); g.fillRect(0, 0, w, h); return;
        }
        if (dirtMenuTile == null) {
            int tile = Block.atlasTile(Block.DIRT);
            int[] source = new int[16 * 16];
            terrainTexture.getRGB(source, 0, 16, (tile & 15) * 16, (tile >> 4) * 16, 16, 16);
            int[] enlarged = new int[32 * 32];
            for (int y = 0; y < 32; y++) {
                for (int x = 0; x < 32; x++) {
                    int color = source[(y >> 1) * 16 + (x >> 1)];
                    int red = ((color >> 16) & 255) * 3 / 5;
                    int green = ((color >> 8) & 255) * 3 / 5;
                    int blue = (color & 255) * 3 / 5;
                    enlarged[y * 32 + x] = 0xFF000000 | (red << 16) | (green << 8) | blue;
                }
            }
            dirtMenuTile = Image.createRGBImage(enlarged, 32, 32, false);
        }
        for (int y = 0; y < h; y += 32)
            for (int x = 0; x < w; x += 32)
                g.drawImage(dirtMenuTile, x, y, Graphics.TOP | Graphics.LEFT);
    }

    private void drawInsetPanel(Graphics g, int x, int y, int width, int height) {
        g.setColor(48, 34, 24); g.fillRect(x + 3, y + 3, width, height);
        g.setColor(93, 65, 42); g.fillRect(x, y, width, height);
        g.setColor(159, 121, 80); g.drawRect(x, y, width - 1, height - 1);
        g.setColor(68, 46, 31); g.drawRect(x + 3, y + 3, width - 7, height - 7);
    }

    private void drawWorldSelect(Graphics g) {
        int w = getWidth(), h = getHeight();
        drawDirtBackground(g);
        drawInsetPanel(g, 8, 7, w - 16, h - 42);
        g.setColor(255, 255, 255);
        g.drawString(Language.text("Seleccionar mundo"), w / 2, 12, Graphics.TOP | Graphics.HCENTER);
        int top = 38;
        final int rowHeight = 34;
        int visible = Math.max(1, Math.min(7, (h - 42 - top - 24) / rowHeight));
        int total = savedWorlds.length + 2;
        int first = worldSelection - visible + 1;
        if (first < 0) first = 0;
        int maxFirst = total - visible;
        if (maxFirst < 0) maxFirst = 0;
        if (first > maxFirst) first = maxFirst;
        for (int row = 0; row < visible; row++) {
            int index = first + row;
            if (index >= total) break;
            int y = top + row * rowHeight;
            boolean selected = index == worldSelection;
            g.setColor(selected ? 101 : 67, selected ? 73 : 49, selected ? 48 : 34);
            g.fillRect(15, y, w - 30, rowHeight - 2);
            g.setColor(selected ? 224 : 145, selected ? 191 : 115, selected ? 132 : 83);
            g.drawRect(15, y, w - 31, rowHeight - 3);
            g.setColor(255, 244, 220);
            if (index < savedWorlds.length) {
                VoxelWorld.SavedWorld entry = savedWorlds[index];
                String name = trimText(entry.name, 21);
                g.drawString(trimText(name, 17), 21, y + 2, Graphics.TOP | Graphics.LEFT);
                g.setColor(214, 196, 167);
                String mode = Language.text(entry.mode == 1 ? "Creativo" : "Supervivencia");
                String difficulty = worldDifficultyLabel(entry.difficulty);
                g.drawString(mode + "  |  " + difficulty, 21, y + 15, Graphics.TOP | Graphics.LEFT);
                drawWorldGear(g, w - 31, y + 5, index == worldSelection);
            } else {
                String label = index == savedWorlds.length ? "Crear mundo nuevo" : "Volver";
                g.drawString((selected ? "> " : "  ") + Language.text(label), w / 2, y + 7,
                        Graphics.TOP | Graphics.HCENTER);
            }
        }
        g.setColor(255, 236, 196);
        g.drawString(worldUiText("5 abrir  6 ajustes  1 borrar", "5 open  6 settings  1 delete"),
                w / 2, h - 31, Graphics.TOP | Graphics.HCENTER);
    }

    private String worldDifficultyLabel(int difficulty) {
        if (difficulty == VoxelWorld.DIFFICULTY_PEACEFUL) return worldUiText("Pacífico", "Peaceful");
        if (difficulty == VoxelWorld.DIFFICULTY_EASY) return worldUiText("Fácil", "Easy");
        if (difficulty == VoxelWorld.DIFFICULTY_HARD) return worldUiText("Difícil", "Hard");
        return worldUiText("Normal", "Normal");
    }

    private void drawWorldGear(Graphics g, int x, int y, boolean selected) {
        g.setColor(selected ? 255 : 190, selected ? 220 : 170, selected ? 130 : 120);
        g.drawRect(x - 2, y - 2, 18, 18);
        g.drawArc(x + 3, y + 3, 8, 8, 0, 360);
        g.fillRect(x + 6, y, 2, 4);
        g.fillRect(x + 6, y + 11, 2, 4);
        g.fillRect(x, y + 6, 4, 2);
        g.fillRect(x + 11, y + 6, 4, 2);
        g.setColor(75, 52, 34);
        g.fillArc(x + 6, y + 6, 3, 3, 0, 360);
    }

    private void drawWorldOptions(Graphics g) {
        int w = getWidth(), h = getHeight();
        drawDirtBackground(g);
        drawInsetPanel(g, 12, 12, w - 24, h - 48);
        if (worldOptionsIndex < 0 || worldOptionsIndex >= savedWorlds.length) {
            g.setColor(255, 255, 255);
            g.drawString(worldUiText("Mundo no disponible", "World unavailable"), w / 2, h / 2,
                    Graphics.TOP | Graphics.HCENTER);
            return;
        }
        VoxelWorld.SavedWorld entry = savedWorlds[worldOptionsIndex];
        g.setColor(255, 255, 255);
        g.drawString(worldUiText("Ajustes del mundo", "World settings"), w / 2, 22,
                Graphics.TOP | Graphics.HCENTER);
        String[] labels = new String[] {
            worldUiText("Nombre: ", "Name: ") + trimText(entry.name, 18),
            worldUiText("Modo de juego: ", "Game mode: ") +
                    Language.text(entry.mode == 1 ? "Creativo" : "Supervivencia"),
            worldUiText("Dificultad: ", "Difficulty: ") + worldDifficultyLabel(entry.difficulty),
            worldUiText("Borrar mundo", "Delete world"),
            worldUiText("Volver", "Back")
        };
        int top = Math.max(38, (h - 5 * 31) / 2);
        for (int i = 0; i < labels.length; i++) {
            int y = top + i * 31;
            boolean selected = i == worldOptionsSelection;
            g.setColor(selected ? 101 : 67, selected ? 73 : 49, selected ? 48 : 34);
            g.fillRect(22, y, w - 44, 27);
            g.setColor(selected ? 224 : 145, selected ? 191 : 115, selected ? 132 : 83);
            g.drawRect(22, y, w - 45, 26);
            g.setColor(255, 244, 220);
            String marker = selected ? "> " : "  ";
            g.drawString(marker + trimText(labels[i], 30), 29, y + 7, Graphics.TOP | Graphics.LEFT);
            if (i == 1 || i == 2) {
                g.setColor(255, 224, 160);
                g.drawString("<  >", w - 39, y + 7, Graphics.TOP | Graphics.LEFT);
            }
        }
        g.setColor(255, 236, 196);
        g.drawString(worldUiText("2/8 elegir  4/6 cambiar  5 aceptar  0 volver",
                "2/8 select  4/6 change  5 confirm  0 back"),
                w / 2, h - 28, Graphics.TOP | Graphics.HCENTER);
    }

    private void drawWorldDelete(Graphics g) {
        int w = getWidth(), h = getHeight();
        drawDirtBackground(g);
        drawInsetPanel(g, 12, h / 2 - 64, w - 24, 128);
        g.setColor(255, 255, 255);
        g.drawString(Language.text("Borrar mundo"), w / 2, h / 2 - 52,
                Graphics.TOP | Graphics.HCENTER);
        String name = worldDeleteSelection >= 0 && worldDeleteSelection < savedWorlds.length ?
                savedWorlds[worldDeleteSelection].name : Language.text("Mundo");
        g.setColor(255, 230, 205);
        g.drawString(trimText(name, 22), w / 2, h / 2 - 20,
                Graphics.TOP | Graphics.HCENTER);
        g.setColor(255, 110, 90);
        g.drawString(worldUiText(worldDeleteFailed ? "No se pudo borrar" : "Se eliminara para siempre",
                worldDeleteFailed ? "Could not delete world" : "This world will be deleted forever"),
                w / 2, h / 2 + 3, Graphics.TOP | Graphics.HCENTER);
        int buttonW = Math.min(76, (w - 44) / 2);
        int buttonY = h / 2 + 27;
        int gap = 12;
        int left = (w - buttonW * 2 - gap) / 2;
        drawTouchButtonAt(g, "YES", left, buttonY, buttonW);
        drawTouchButtonAt(g, "NO", left + buttonW + gap, buttonY, buttonW);
        g.setColor(255, 244, 220);
        g.drawRect(left + (worldDeleteButtonSelection == 0 ? 0 : buttonW + gap) - 2,
                buttonY - 2, buttonW + 3, 28);
    }

    private void drawWorldCreate(Graphics g) {
        int w = getWidth(), h = getHeight();
        boolean landscape = w > h;
        drawDirtBackground(g);
        int panelX = 8;
        int panelY = landscape ? 8 : 20;
        int panelWidth = w - 16;
        int panelHeight = h - panelY - (landscape ? 8 : 18);
        drawInsetPanel(g, panelX, panelY, panelWidth, panelHeight);
        g.setColor(255, 255, 255);
        g.drawString(Language.text("Crear mundo"), w / 2, panelY + 7,
                Graphics.TOP | Graphics.HCENTER);

        String[] difficultyNames = new String[] { "Pacifico", "Facil", "Normal", "Dificil" };
        String[] labels = new String[] {
            "Nombre: " + trimText(newWorldName, landscape ? 13 : 17),
            "Modo: " + (newWorldMode == 0 ? "Supervivencia" : "Creativo"),
            "Tamaño: " + (newWorldSize == VoxelWorld.SIZE_OLD ? "Old 240x240" : "Infinite"),
            "Tipo: " + (newWorldType == VoxelWorld.TYPE_FLAT ? "Plano" :
                    (newWorldType == VoxelWorld.TYPE_ECONOMIC ? "Economic" : "Standard")),
            "Dificultad: " + difficultyNames[clamp(newWorldDifficulty, 0, 3)],
            "Semilla: " + trimText(newWorldSeed.length() == 0 ? "Aleatoria" : newWorldSeed,
                    landscape ? 13 : 17),
            "Crear mundo",
            "Volver"
        };

        if (landscape) {
            int gap = 10;
            int columnWidth = (panelWidth - 3 * gap) / 2;
            int rowHeight = Math.min(34, Math.max(27, (panelHeight - 42) / 4));
            int firstY = panelY + 31;
            for (int i = 0; i < 8; i++) {
                int column = i < 4 ? 0 : 1;
                int row = i & 3;
                int x = panelX + gap + column * (columnWidth + gap);
                int y = firstY + row * rowHeight;
                drawCreateOption(g, labels[i], x, y, columnWidth, rowHeight - 4,
                        createSelection == i);
            }
        } else {
            int firstY = panelY + 35;
            int rowHeight = Math.min(29, Math.max(25, (panelHeight - 48) / 8));
            for (int i = 0; i < 8; i++) {
                drawMenuItem(g, labels[i], firstY + i * rowHeight, createSelection == i);
            }
        }
    }

    private void drawCreateOption(Graphics g, String label, int x, int y,
            int width, int height, boolean selected) {
        g.setColor(35, 27, 20);
        g.fillRect(x + 2, y + 2, width, height);
        g.setColor(selected ? 198 : 122, selected ? 177 : 122, selected ? 116 : 122);
        g.fillRect(x, y, width, height);
        g.setColor(selected ? 228 : 150, selected ? 210 : 150, selected ? 148 : 150);
        g.drawRect(x, y, width - 1, height - 1);
        g.setColor(selected ? 255 : 224, selected ? 244 : 224, selected ? 180 : 224);
        String marker = selected ? SELECT_MARKER : EMPTY_MARKER;
        String shown = Language.text(label);
        Font font = g.getFont();
        int available = width - font.stringWidth(marker) - 10;
        while (shown.length() > 3 && font.stringWidth(shown) > available)
            shown = shown.substring(0, shown.length() - 3) + "...";
        int textWidth = font.stringWidth(marker) + font.stringWidth(shown);
        int textX = x + (width - textWidth) / 2;
        g.drawString(marker, textX, y + (height - font.getHeight()) / 2,
                Graphics.TOP | Graphics.LEFT);
        g.drawString(shown, textX + font.stringWidth(marker),
                y + (height - font.getHeight()) / 2, Graphics.TOP | Graphics.LEFT);
    }

    private String trimText(String text, int maxChars) {
        if (text == null) return "Mundo";
        if (text.length() <= maxChars) return text;
        return text.substring(0, maxChars - 3) + "...";
    }

    private void drawHud(Graphics g) {
        int w = getWidth(), h = getHeight();
        int centerX = w / 2, centerY = h / 2;
        drawEnderDragonHealth(g, w);
        g.setColor(255, 255, 255);
        g.drawLine(centerX - 4, centerY, centerX + 4, centerY);
        g.drawLine(centerX, centerY - 4, centerX, centerY + 4);
        if (world.mode == 0) {
            drawArmor(g);
            drawHearts(g);
            if (cameraUnderwater()) drawBubbles(g);
        }
        int left = w / 2 - 91;
        int y = h - 22;
        if (guiTexture != null && guiTexture.getWidth() >= 182 && guiTexture.getHeight() >= 44) {
            g.drawRegion(guiTexture, 0, 0, 182, 22, Sprite.TRANS_NONE, left, y, Graphics.TOP | Graphics.LEFT);
            g.drawRegion(guiTexture, 0, 22, 24, 22, Sprite.TRANS_NONE, left - 1 + world.selectedSlot * 20,
                         y - 1, Graphics.TOP | Graphics.LEFT);
        }
        for (int i = 0; i < 9; i++) {
            int x = left + 2 + i * 20;
            int id = hotbar[i];
            if (id > Block.AIR && id < ItemCatalog.COUNT &&
                (world.mode == 1 || inventory[id] > 0)) drawIcon(g, id, x, y + 3, false);
            if (world.mode == 0 && inventory[id] > 0) {
                if (!ItemCatalog.isTool(id)) {
                    drawOutlinedCount(g, Integer.toString(inventory[id]), x + 17, y + 20,
                            Graphics.RIGHT | Graphics.BOTTOM);
                } else drawDurability(g, id, x + 2, y + 19);
            }
        }
        if (portalChargeTicks > 0) {
            int seconds = (PORTAL_CHARGE_TICKS - portalChargeTicks + 19) / 20;
            g.drawString(Language.text("Portal: sal para cancelar") + " " + seconds + "s",
                    centerX, 27, Graphics.TOP | Graphics.HCENTER);
        }
    }

    private void drawEnderDragonHealth(Graphics g, int screenWidth) {
        if (world == null || renderer == null || world.dimensionId != VoxelWorld.DIM_END)
            return;
        int health = renderer.enderDragonHealth();
        if (health < 0) return;
        if (health > 200) health = 200;
        int width = screenWidth - 32;
        if (width > 180) width = 180;
        if (width < 48) width = 48;
        int left = (screenWidth - width) / 2;
        g.setColor(24, 13, 36);
        g.fillRect(left - 4, 2, width + 8, 28);
        g.setColor(159, 93, 170);
        g.drawRect(left - 4, 2, width + 7, 27);
        g.setColor(255, 231, 255);
        g.drawString(Language.text("Ender Dragon"), screenWidth / 2, 3,
                Graphics.TOP | Graphics.HCENTER);
        g.setColor(62, 35, 67);
        g.fillRect(left, 18, width, 8);
        int filled = width * health / 200;
        if (filled > 0) {
            g.setColor(218, 52, 139);
            g.fillRect(left, 18, filled, 8);
        }
    }

    private void drawArmor(Graphics g) {
        int points = totalArmorPoints();
        if (points <= 0) return;
        int y = getHeight() - 41;
        for (int i = 0; i < 10; i++) {
            int x = getWidth() / 2 - 91 + i * 8;
            if (iconsTexture != null && iconsTexture.getWidth() >= 61 && iconsTexture.getHeight() >= 18) {
                int remaining = points - i * 2;
                int tileX = remaining >= 2 ? 34 : (remaining == 1 ? 43 : 25);
                g.drawRegion(iconsTexture, tileX, 9, 9, 9, Sprite.TRANS_NONE,
                        x, y, Graphics.TOP | Graphics.LEFT);
            }
        }
    }

    private void drawHearts(Graphics g) {
        int y = getHeight() - 32;
        for (int i = 0; i < 10; i++) {
            int x = getWidth() / 2 - 91 + i * 8;
            if (iconsTexture != null && iconsTexture.getWidth() >= 70 && iconsTexture.getHeight() >= 9) {
                int healthInHeart = world.health - i * 2;
                int tileX = healthInHeart >= 2 ? 52 : (healthInHeart == 1 ? 61 : 16);
                g.drawRegion(iconsTexture, tileX, 0, 9, 9, Sprite.TRANS_NONE, x, y, Graphics.TOP | Graphics.LEFT);
            } else {
                g.setColor(world.health > i * 2 ? 202 : 100, world.health > i * 2 ? 54 : 100,
                           world.health > i * 2 ? 47 : 100);
                g.fillArc(x, y, 7, 7, 0, 360);
            }
        }
    }

    private void drawBubbles(Graphics g) {
        int full = (airTicks * 10 + MAX_AIR - 1) / MAX_AIR;
        if (full < 0) full = 0;
        if (full > 10) full = 10;
        int y = getHeight() - 41;
        // Keep the air meter to the right of the centered armor meter.
        // The 10 bubbles occupy their own 80px strip and no longer overlap armor.
        int firstX = getWidth() / 2 + 12;
        for (int i = 0; i < 10; i++) {
            int x = firstX + i * 8;
            if (iconsTexture != null && iconsTexture.getWidth() >= 34 && iconsTexture.getHeight() >= 27) {
                g.drawRegion(iconsTexture, i < full ? 16 : 25, 18, 9, 9, Sprite.TRANS_NONE,
                        x, y, Graphics.TOP | Graphics.LEFT);
            }
        }
    }

    private Image chestOverlay() {
        if (chestOverlayImage == null) {
            int[] pixels = new int[16 * 16];
            for (int i = 0; i < pixels.length; i++) pixels[i] = 0x80000000;
            chestOverlayImage = Image.createRGBImage(pixels, 16, 16, true);
        }
        return chestOverlayImage;
    }

    /** Tile a tiny alpha image to tint the rendered world without a screen-sized heap buffer. */
    private void drawTint(Graphics g, Image tint) {
        if (tint == null) return;
        int width = getWidth(), height = getHeight();
        for (int y = 0; y < height; y += 16) {
            int tileHeight = Math.min(16, height - y);
            for (int x = 0; x < width; x += 16) {
                int tileWidth = Math.min(16, width - x);
                g.drawRegion(tint, 0, 0, tileWidth, tileHeight, Sprite.TRANS_NONE,
                        x, y, Graphics.TOP | Graphics.LEFT);
            }
        }
    }

    private int blockColor(int id) {
        if (id == Block.GRASS) return 0x4F9B3A;
        if (id == Block.DIRT) return 0x85552E;
        if (id == Block.STONE) return 0x858585;
        if (id == Block.SAND) return 0xD8C980;
        if (id == Block.LOG) return 0x79502E;
        if (id == Block.PLANKS) return 0xB08A55;
        if (id == Block.LEAVES) return 0x4F813B;
        if (id == Block.COAL) return 0x414141;
        if (id == Block.IRON) return 0xB8A98A;
        if (id == Block.CRAFTING_TABLE) return 0x9B6534;
        if (id == Block.COBBLESTONE) return 0x777777;
        return 0x777777;
    }

    private void drawCrafting(Graphics g, boolean workbench) {
        int w = getWidth(), h = getHeight();
        final int panelW = 176, panelH = 222;
        int left = (w - panelW) / 2;
        int top = (h - panelH) / 2;
        int count = Crafting.count(workbench);
        int selected = clamp(recipeSelection, 0, count - 1);
        boolean available = recipeAvailable(selected, workbench);

        if (containerTexture != null && containerTexture.getWidth() >= panelW &&
            containerTexture.getHeight() >= panelH) {
            g.drawRegion(containerTexture, 0, 0, panelW, panelH, Sprite.TRANS_NONE,
                    left, top, Graphics.TOP | Graphics.LEFT);
        } else {
            g.setColor(198, 198, 198); g.fillRect(left, top, panelW, panelH);
            g.setColor(40, 40, 40); g.drawRect(left, top, panelW - 1, panelH - 1);
        }

        // The reference container is 9 columns by 6 rows. Use those rows as a
        // compact recipe list; unavailable entries remain visible in gray.
        int first = recipeScroll;
        if (first > count - 6) first = count > 6 ? count - 6 : 0;
        g.setClip(left + 3, top + 1, panelW - 6, 15);
        g.setColor(35, 35, 35);
        g.drawString(Language.text(workbench ? "Recetas de la mesa" : "Crafteo 2x2"),
                left + panelW / 2, top + 1, Graphics.TOP | Graphics.HCENTER);
        g.drawString((inventoryPage + 1) + "/" + inventoryPageCount(),
                left + panelW - 7, top + 1, Graphics.TOP | Graphics.RIGHT);
        g.setClip(0, 0, w, h);
        for (int row = 0; row < 6; row++) {
            int recipe = first + row;
            if (recipe >= count) break;
            int y = top + 17 + row * 18;
            boolean rowAvailable = recipeAvailable(recipe, workbench);
            if (recipe == selected) {
                g.setColor(104, 104, 104);
                g.fillRect(left + 4, y, panelW - 8, 18);
            }
            int output = Crafting.OUTPUT[recipe];
            drawIcon(g, output, left + 6, y + 1, !rowAvailable);
            g.setColor(rowAvailable ? (recipe == selected ? 255 : 35) : 115,
                       rowAvailable ? (recipe == selected ? 230 : 35) : 115,
                       rowAvailable ? (recipe == selected ? 100 : 35) : 115);
            g.drawString(Language.text(Crafting.NAME[recipe]), left + 26, y + 2, Graphics.TOP | Graphics.LEFT);
            String amount = "x" + Crafting.OUTPUT_COUNT[recipe];
            g.drawString(amount, left + panelW - 7, y + 2, Graphics.TOP | Graphics.RIGHT);
        }

        // Player inventory: 27 item slots and the nine hotbar slots below it.
        for (int slot = 0; slot < 27; slot++) {
            int sx = left + 5 + (slot % 9) * 18;
            int sy = top + 139 + (slot / 9) * 18;
            int itemId = inventoryCellItem(slot);
            if (itemId < 0 || itemId >= ItemCatalog.COUNT) continue;
            drawInventoryCell(g, itemId, sx, sy);
        }
        for (int slot = 0; slot < hotbar.length; slot++) {
            int sx = left + 5 + slot * 18;
            int sy = top + 199;
            drawInventoryCell(g, hotbar[slot], sx, sy);
            if (hotbar[slot] > 0 && inventory[hotbar[slot]] > 0 && !ItemCatalog.isTool(hotbar[slot])) {
                drawOutlinedCount(g, Integer.toString(inventory[hotbar[slot]]), sx + 16, sy + 16,
                        Graphics.RIGHT | Graphics.BOTTOM);
            }
        }

        if (!available) {
            g.setColor(90, 90, 90);
            g.drawString(Language.text("No disponible"),
                    w / 2, top + panelH + 2, Graphics.TOP | Graphics.HCENTER);
        }
    }

    private boolean recipeAvailable(int recipe, boolean workbench) {
        return (!Crafting.requiresWorkbench(recipe) || workbench) &&
               Crafting.canCraft(recipe, inventory, world.mode == 1);
    }

    private int inventoryCellItem(int cell) {
        int visibleBlocks = 0;
        for (int id = 1; id < Block.DECORATIVE_START; id++) {
            if (id == Block.WATER || id == Block.BEDROCK || id == Block.LAVA) continue;
            if (visibleBlocks++ == cell) return id;
        }
        if (cell == visibleBlocks) return Block.DOOR;
        int pageSize = 27 - visibleBlocks - 1;
        int item = Block.COUNT + inventoryPage * pageSize + cell - visibleBlocks - 1;
        return item < ItemCatalog.COUNT ? item : -1;
    }

    private void drawCreativeInventory(Graphics g) {
        int w = getWidth(), h = getHeight();
        final int panelW = 176, panelH = 222, pageSize = 54;
        int left = (w - panelW) / 2;
        int top = (h - panelH) / 2;
        if (containerTexture != null && containerTexture.getWidth() >= panelW &&
            containerTexture.getHeight() >= panelH) {
            g.drawRegion(containerTexture, 0, 0, panelW, panelH, Sprite.TRANS_NONE,
                    left, top, Graphics.TOP | Graphics.LEFT);
        } else {
            g.setColor(198, 198, 198); g.fillRect(left, top, panelW, panelH);
            g.setColor(40, 40, 40); g.drawRect(left, top, panelW - 1, panelH - 1);
        }
        int first = creativeSelection / pageSize * pageSize;
        int pageCount = (creativeItemCount() + pageSize - 1) / pageSize;
        g.setColor(35, 35, 35);
        g.drawString(Language.text("Inventario creativo"), w / 2, top + 3, Graphics.TOP | Graphics.HCENTER);
        for (int cell = 0; cell < pageSize; cell++) {
            int paletteIndex = first + cell;
            if (paletteIndex >= creativeItemCount()) break;
            int block = creativeItemAt(paletteIndex);
            int x = left + 7 + (cell % 9) * 18;
            int y = top + 23 + (cell / 9) * 18;
            if (paletteIndex == creativeSelection) {
                g.setColor(255, 255, 255);
                g.fillRect(x - 1, y - 1, 18, 18);
                g.setColor(90, 90, 90);
                g.fillRect(x, y, 16, 16);
            }
            drawIcon(g, block, x, y, false);
        }
        for (int slot = 0; slot < hotbar.length; slot++) {
            int x = left + 7 + slot * 18;
            int y = top + 199;
            drawInventoryCell(g, hotbar[slot], x, y);
        }
        int selectedBlock = creativeItemAt(creativeSelection);
        g.setColor(35, 35, 35);
        if (ItemCatalog.isSpawnEgg(selectedBlock)) {
            g.drawString(Language.text("Huevo de spawn"), w / 2, top + 132, Graphics.TOP | Graphics.HCENTER);
            g.drawString(Language.text(ItemCatalog.spawnEggMobName(selectedBlock)), w / 2, top + 146,
                    Graphics.TOP | Graphics.HCENTER);
            g.drawString((creativeSelection / pageSize + 1) + "/" + pageCount,
                    left + panelW - 7, top + 132, Graphics.TOP | Graphics.RIGHT);
        } else {
            String name = Language.text(ItemCatalog.name(selectedBlock));
            if (name.length() > 16) name = name.substring(0, 16);
            g.drawString(name + "  " + (creativeSelection / pageSize + 1) + "/" + pageCount,
                    w / 2, top + 137, Graphics.TOP | Graphics.HCENTER);
        }
    }

    private void drawInventoryCell(Graphics g, int id, int x, int y) {
        if (id <= 0 || id >= ItemCatalog.COUNT) return;
        int amount = inventory[id];
        if (world.mode == 1 || amount > 0) {
            drawIcon(g, id, x + 1, y + 1, false);
            if (world.mode == 0 && amount > 1 && !ItemCatalog.isTool(id)) {
                drawOutlinedCount(g, Integer.toString(amount), x + 17, y + 17,
                        Graphics.RIGHT | Graphics.BOTTOM);
            }
            if (ItemCatalog.isTool(id) && amount > 0) drawDurability(g, id, x + 1, y + 16);
        }
    }

    private void drawOutlinedCount(Graphics g, String text, int x, int y, int anchor) {
        g.setColor(0, 0, 0);
        g.drawString(text, x - 1, y, anchor);
        g.drawString(text, x + 1, y, anchor);
        g.drawString(text, x, y - 1, anchor);
        g.drawString(text, x, y + 1, anchor);
        g.setColor(255, 255, 255);
        g.drawString(text, x, y, anchor);
    }

    private void drawIcon(Graphics g, int id, int x, int y, boolean muted) {
        if (id <= Block.AIR || id >= ItemCatalog.COUNT) return;
        if (terrainTexture != null && (id == Block.WOOD_SLAB || id == Block.STONE_SLAB ||
                id == Block.WOOD_STAIRS || id == Block.STONE_STAIRS)) {
            int tile = Block.atlasTile(id);
            int tx = (tile & 15) * 16, ty = (tile >> 4) * 16;
            if (id == Block.WOOD_SLAB || id == Block.STONE_SLAB) {
                // A slab occupies exactly half the inventory icon's height.
                g.drawRegion(terrainTexture, tx, ty + 4, 16, 8, Sprite.TRANS_NONE,
                        x, y + 4, Graphics.TOP | Graphics.LEFT);
            } else {
                // Side profile: full lower half plus the raised rear half.
                g.drawRegion(terrainTexture, tx, ty + 8, 16, 8, Sprite.TRANS_NONE,
                        x, y + 8, Graphics.TOP | Graphics.LEFT);
                g.drawRegion(terrainTexture, tx + 8, ty, 8, 8, Sprite.TRANS_NONE,
                        x + 8, y, Graphics.TOP | Graphics.LEFT);
            }
            return;
        }
        if (id == (Block.FURNACE & 255) && terrainTexture != null) {
            // The furnace recipe/inventory icon uses the front-facing terrain tile,
            // not the side tile used by its other block faces.
            int tile = Block.faceTile((byte)id, 3);
            g.drawRegion(terrainTexture, (tile & 15) * 16, (tile >> 4) * 16, 16, 16,
                    Sprite.TRANS_NONE, x, y, Graphics.TOP | Graphics.LEFT);
            return;
        }
        if (id < Block.COUNT && terrainTexture != null &&
            (Block.isDecorative((byte)id) || id == Block.TNT || id == (Block.CHEST & 255))) {
            // Some blocks use a face-specific inventory texture instead of their
            // nominal block tile. End Stone uses the same tile as its held/world top.
            int tile = id == (Block.CHEST & 255) ? 25 :
                    (id == (Block.END_STONE & 255) ? 175 : Block.atlasTile(id));
            g.drawRegion(terrainTexture, (tile & 15) * 16, (tile >> 4) * 16, 16, 16,
                    Sprite.TRANS_NONE, x, y, Graphics.TOP | Graphics.LEFT);
            return;
        }
        Image icon = muted ? mutedItemIcons[id] : itemIcons[id];
        if (id == Block.DOOR) {
            if (icon != null) g.drawImage(icon, x, y, Graphics.TOP | Graphics.LEFT);
            else {
                g.setColor(muted ? 120 : 0x9B713F);
                g.fillRect(x + 5, y + 1, 6, 14);
                g.setColor(0xE3C28A);
                g.fillRect(x + 6, y + 2, 4, 12);
            }
            return;
        }
        if (icon == null && id < blockIcons.length) icon = blockIcons[id];
        if (icon != null) g.drawImage(icon, x, y, Graphics.TOP | Graphics.LEFT);
        else {
            g.setColor(muted ? 120 : blockColor(id));
            g.fillRect(x + 2, y + 2, 12, 12);
        }
    }

    private void drawDurability(Graphics g, int id, int x, int y) {
        int max = ItemCatalog.maxDamage(id);
        if (max <= 0) return;
        int remaining = max - world.itemDamage[id];
        int width = remaining * 14 / max;
        if (width < 0) width = 0;
        g.setColor(0, 0, 0); g.fillRect(x, y, 14, 2);
        g.setColor(255 - width * 255 / 14, width * 255 / 14, 0);
        g.fillRect(x, y, width, 1);
    }

    private void drawPause(Graphics g) {
        int w = getWidth(), h = getHeight();
        drawTint(g, pauseTint);
        int panelWidth = Math.min(220, w - 20);
        int panelHeight = 174;
        int panelX = (w - panelWidth) / 2;
        int panelY = (h - panelHeight) / 2;
        drawInsetPanel(g, panelX, panelY, panelWidth, panelHeight);
        Font oldFont = g.getFont();
        g.setFont(Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE));
        g.setColor(255, 244, 210);
        g.drawString(Language.text("Menú del juego"), w / 2, panelY + 9,
                Graphics.HCENTER | Graphics.TOP);
        g.setFont(oldFont);
        g.setColor(52, 37, 26);
        g.drawLine(panelX + 9, panelY + 34, panelX + panelWidth - 10, panelY + 34);
        g.setColor(174, 140, 99);
        g.drawLine(panelX + 9, panelY + 35, panelX + panelWidth - 10, panelY + 35);
        for (int i = 0; i < PAUSE_ROWS.length; i++) {
            String label = PAUSE_ROWS[i];
            if (language == Language.ENGLISH) {
                if (i == 0) label = "Back";
                else if (i == 1) label = "Settings";
                else if (i == 2) label = "Save and title";
                else label = "Save and quit";
            }
            drawMenuItem(g, label, panelY + 40 + i * 27, i == pauseSelection);
        }
    }

    private void drawGameOver(Graphics g) {
        int w = getWidth(), h = getHeight();
        float progress = gameOverTicks / 12.0f;
        if (progress > 1.0f) progress = 1.0f;
        float eased = 1.0f - (1.0f - progress) * (1.0f - progress) * (1.0f - progress);
        int enterOffset = (int)((1.0f - eased) * 18.0f);
        Font oldFont = g.getFont();
        g.setFont(Font.getFont(Font.FACE_SYSTEM, Font.STYLE_BOLD, Font.SIZE_LARGE));
        g.setColor(255, 255, 255);
        String title = language == Language.SPANISH ? "¡Has muerto!" : "You died!";
        g.drawString(title, w / 2, h / 4 - 20 - enterOffset,
                Graphics.HCENTER | Graphics.TOP);
        g.setFont(oldFont);
        int buttonOffset = (int)((1.0f - eased) * 14.0f);
        String respawn = language == Language.SPANISH ? "Reaparecer" : "Respawn";
        String titleScreen = language == Language.SPANISH ? "Salir del mundo" : "Title Screen";
        drawGameOverButton(g, respawn, h / 4 + 72 + buttonOffset, gameOverSelection == 0);
        drawGameOverButton(g, titleScreen, h / 4 + 96 + buttonOffset, gameOverSelection == 1);
    }

    /** Fade the Indev red overlay in during the first twelve game-over frames. */
    private void drawDeathGradient(Graphics g) {
        int height = Math.min(getHeight(), deathTint == null ? getHeight() : deathTint.getHeight());
        int revealHeight = (height * gameOverTicks) / 12;
        if (revealHeight <= 0) return;
        if (deathTint == null) {
            g.setColor(112, 32, 32);
            g.fillRect(0, 0, getWidth(), revealHeight);
            return;
        }
        int width = getWidth();
        for (int x = 0; x < width; x += deathTint.getWidth()) {
            g.drawRegion(deathTint, 0, 0, deathTint.getWidth(), revealHeight,
                    Sprite.TRANS_NONE, x, 0, Graphics.TOP | Graphics.LEFT);
        }
    }

    /** Grey, inset button styling and positions follow GuiGameOver's 240x320 layout. */
    private void drawGameOverButton(Graphics g, String label, int y, boolean selected) {
        int width = Math.min(200, getWidth() - 16);
        int x = (getWidth() - width) / 2;
        int height = 20;
        int fill = selected ? 0x808080 : 0x606060;
        g.setColor(0, 0, 0);
        g.fillRect(x, y, width, height);
        g.setColor(0xA0A0A0);
        g.drawLine(x, y, x + width - 1, y);
        g.drawLine(x, y, x, y + height - 1);
        g.setColor(fill);
        g.fillRect(x + 1, y + 1, width - 2, height - 2);
        g.setColor(0x404040);
        g.drawLine(x + 1, y + height - 1, x + width - 1, y + height - 1);
        g.drawLine(x + width - 1, y + 1, x + width - 1, y + height - 1);
        g.setColor(255, 255, 255);
        g.drawString(label, getWidth() / 2, y + (height - Font.getDefaultFont().getHeight()) / 2,
                Graphics.TOP | Graphics.HCENTER);
    }

    private void drawError(Graphics g) {
        g.setColor(19, 26, 31); g.fillRect(0, 0, getWidth(), getHeight());
        g.setColor(255, 255, 255);
        g.drawString("MECRAFT", getWidth() / 2, 10, Graphics.HCENTER | Graphics.TOP);
        String text = errorMessage == null ? "Error" : errorMessage;
        int y = 32;
        int bottom = getHeight() - 24;
        int max = Math.max(12, getWidth() / Math.max(5, Font.getDefaultFont().charWidth('M')));
        int line = 0;
        while (text.length() > max) {
            int cut = text.lastIndexOf(' ', max);
            if (cut < 1) cut = max;
            if (line >= diagnosticScroll && y < bottom) {
                g.drawString(text.substring(0, cut), getWidth() / 2, y, Graphics.HCENTER | Graphics.TOP);
                y += Font.getDefaultFont().getHeight() + 2;
            }
            line++;
            text = text.substring(cut).trim();
        }
        if (line >= diagnosticScroll && y < bottom)
            g.drawString(text, getWidth() / 2, y, Graphics.HCENTER | Graphics.TOP);
    }

    private int wrappedLineCount(String value, int max) {
        String text = value == null ? "" : value;
        int lines = 1;
        while (text.length() > max) {
            int cut = text.lastIndexOf(' ', max);
            if (cut < 1) cut = max;
            text = text.substring(cut).trim();
            lines++;
        }
        return lines;
    }

    private int clamp(int value, int min, int max) {
        if (value < min) return min;
        if (value > max) return max;
        return value;
    }
}



