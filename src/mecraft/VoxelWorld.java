package mecraft;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import javax.microedition.rms.RecordStore;
import javax.microedition.rms.RecordEnumeration;
import javax.microedition.rms.RecordStoreException;

/** Infinite, seed-generated terrain with an editable saved starting area. */
final class VoxelWorld {
    private static String generationDiagnosticStage = "generación sin iniciar";

    static void setGenerationDiagnosticStage(String stage) {
        generationDiagnosticStage = stage;
    }

    static String getGenerationDiagnosticStage() {
        return generationDiagnosticStage;
    }

    static final int WIDTH = 48;
    static final int HEIGHT = 64;
    static final int DEPTH = 48;
    static final int SEA_LEVEL = 29;
    static final int CHUNK_XZ = 16;
    static final int CHUNK_Y = 8;
    static final int CHUNKS_X = WIDTH / CHUNK_XZ;
    static final int CHUNKS_Y = HEIGHT / CHUNK_Y;
    static final int CHUNKS_Z = DEPTH / CHUNK_XZ;
    private static final int BLOCK_COUNT = WIDTH * HEIGHT * DEPTH;
    int worldSize = SIZE_INFINITE;
    int worldType = TYPE_STANDARD;
    int difficulty = DIFFICULTY_NORMAL;
    static boolean economicModeEnabled;
    boolean economicMode;
    // Minecraft advances one world-time tick per game tick: 24,000 ticks at
    // 20 ticks/second gives the original 20-minute day/night cycle.
    private static final int DAY_TICKS_PER_UPDATE = 1;
    private static final int MCF6_BLOCK_COUNT = 15;
    private static final int MCF6_ITEM_COUNT = 45;
    private static final int MCF7_ITEM_COUNT = 47;
    private static final int MCF8_ITEM_COUNT = 48;
    private static final int MCF9_ITEM_COUNT = 51;
    private static final int PRE_ALPHA_BLOCK_COUNT = 81;
    private static final int ALPHA_ITEM_SAVE_MAGIC = 0x4D434645; // MCFE
    private static final int DEEP_WORLD_SAVE_MAGIC = 0x4D434646; // MCFF
    private static final int CONFIG_WORLD_SAVE_MAGIC = 0x4D434647; // MCFG
    private static final int DIFFICULTY_WORLD_SAVE_MAGIC = 0x4D434648; // MCFH
    private static final int SEEDED_NOISE_WORLD_SAVE_MAGIC = 0x4D434649; // MCFI
    private static final int DIMENSION_ID_WORLD_SAVE_MAGIC = 0x4D43464A;
    static final int SIZE_INFINITE = 0;
    static final int SIZE_OLD = 1;
    static final int TYPE_STANDARD = 0;
    static final int TYPE_FLAT = 1;
    static final int TYPE_ECONOMIC = 2;
    static final int DIFFICULTY_PEACEFUL = 0;
    static final int DIFFICULTY_EASY = 1;
    static final int DIFFICULTY_NORMAL = 2;
    static final int DIFFICULTY_HARD = 3;
    private static final int INFDEV_EDIT_MAGIC = 0x49464431;
    private static final int INFDEV_EDIT_POINTER_MAGIC = 0x49465031;
    private static final int INFDEV_EDIT_PAGE_MAGIC = 0x49465047;
    private static final int INFDEV_EDIT_PAGE_MAGIC_V2 = 0x49464432;
    private static final int INFDEV_EDIT_PAGE_MAGIC_V3 = 0x49464433;
    private static final int DIMENSION_STORE_MAGIC = 0x4D43444D; // MCDM
    private static final int DIMENSION_PAGE_MAGIC = 0x4D434450; // MCDP
    private static final int DIMENSION_PAGE_BYTES = 16000;
    private static final int INFDEV_EDITS_PER_PAGE = 128;
    static final int DAY_LENGTH = 24000;
    static final int DIMENSION_COUNT = 4;
    static final int DIM_OVERWORLD = 0, DIM_NETHER = 1, DIM_END = 2, DIM_AETHER = 3, DIM_RESERVED = DIM_AETHER;
    private static final int DIMENSION_SAVE_MAGIC_V2 = 0x4D43444E;
    byte[] blocks = new byte[BLOCK_COUNT];
    private byte[] waterLevels = new byte[BLOCK_COUNT];
    private final byte[][] dimensionBlocks = new byte[DIMENSION_COUNT][];
    private final byte[][] dimensionWaterLevels = new byte[DIMENSION_COUNT][];
    private byte[] otherDimensionBlocks;
    private byte[] otherDimensionWaterLevels;
    private boolean otherDimensionIsNether;
    int dimensionId = DIM_OVERWORLD;
    // Local reusable mask: TNT blast bounds are at most 19x19x19 blocks (radius 4).
    private static final int EXPLOSION_MASK_SIZE = 20;
    private static final int EXPLOSION_MASK_AREA = EXPLOSION_MASK_SIZE * EXPLOSION_MASK_SIZE;
    private final byte[] explosionBits = new byte[(EXPLOSION_MASK_SIZE * EXPLOSION_MASK_AREA + 7) / 8];
    // Reuse ray-sampled block IDs during each blast; sentinel is outside the block-ID range.
    private static final byte EXPLOSION_UNCACHED = 127;
    private final byte[] explosionBlockIds = new byte[EXPLOSION_MASK_SIZE * EXPLOSION_MASK_AREA];
    private static final int FLUID_QUEUE_SIZE = 2048;
    private final int[] fluidQueue = new int[FLUID_QUEUE_SIZE];
    private final byte[] fluidQueued = new byte[(BLOCK_COUNT + 7) / 8];
    // Keep the complete 3x3 short-distance window plus nearby chunks resident.
    // Each additional entry costs one compact 16x64x16 byte terrain chunk.
    private static final int PROCEDURAL_CACHE_SIZE = 16;
    private final byte[][] proceduralChunks =
            new byte[PROCEDURAL_CACHE_SIZE][InfdevTerrain.CHUNK_VOLUME];
    private final int[] proceduralChunkX = new int[PROCEDURAL_CACHE_SIZE];
    private final int[] proceduralChunkZ = new int[PROCEDURAL_CACHE_SIZE];
    private int proceduralCacheCursor;
    // Most collision/ray queries stay inside one procedural chunk; keep its
    // ring slot as a one-entry fast path before scanning the small cache.
    private int proceduralLastCache = -1;

    // One bounded terrain-prefetch worker. Results are copied into the main
    // procedural cache only on the game thread; no cache array is shared while
    // generation is in progress.
    private final Object proceduralPrefetchLock = new Object();
    private byte[] proceduralPrefetchBlocks = new byte[InfdevTerrain.CHUNK_VOLUME];
    private final int[] proceduralPrefetchHeights = new int[CHUNK_XZ * CHUNK_XZ];
    private final byte[] proceduralPrefetchBiomes = new byte[CHUNK_XZ * CHUNK_XZ];
    private static final int PROCEDURAL_PREFETCH_QUEUE_SIZE = 16;
    private final int[] proceduralPrefetchQueueX = new int[PROCEDURAL_PREFETCH_QUEUE_SIZE];
    private final int[] proceduralPrefetchQueueZ = new int[PROCEDURAL_PREFETCH_QUEUE_SIZE];
    private final int[] proceduralPrefetchQueueSeed = new int[PROCEDURAL_PREFETCH_QUEUE_SIZE];
    private final int[] proceduralPrefetchQueueNoiseVersion = new int[PROCEDURAL_PREFETCH_QUEUE_SIZE];
    private final int[] proceduralPrefetchQueueDimension = new int[PROCEDURAL_PREFETCH_QUEUE_SIZE];
    private int proceduralPrefetchQueueCount;
    private boolean proceduralPrefetchBusy;
    private volatile boolean proceduralPrefetchReady;
    private int proceduralPrefetchBusyX, proceduralPrefetchBusyZ, proceduralPrefetchBusyDimension;
    private int proceduralPrefetchReadyX, proceduralPrefetchReadyZ;
    private int proceduralPrefetchReadySeed, proceduralPrefetchReadyNoiseVersion;
    private int proceduralPrefetchReadyDimension;
    private Thread proceduralPrefetchThread;
    private final int[] proceduralHeights = new int[InfdevTerrain.CHUNK_SIZE * InfdevTerrain.CHUNK_SIZE];
    private final byte[] proceduralBiomes = new byte[InfdevTerrain.CHUNK_SIZE * InfdevTerrain.CHUNK_SIZE];

    private int[] editX = new int[128];
    private int[] editY = new int[128];
    private int[] editZ = new int[128];
    private byte[] editId = new byte[128];
    private byte[] editMeta = new byte[128];
    private byte[] editDimension = new byte[128];
    private int[] editLookup = new int[256];
    private int editCount;
    private int editGeneration;
    final int[] inventory = new int[ItemCatalog.COUNT];
    final int[] itemDamage = new int[ItemCatalog.COUNT];
    final int[] hotbar = new int[] {
        Block.DIRT, Block.STONE, Block.LOG, Block.SAND, Block.PLANKS,
        Block.LEAVES, Block.COAL, Block.IRON, Block.TORCH
    };
    int seed;
    int noiseVersion;
    int mode;
    String worldName = "Mundo";
    boolean nether;
    String saveStoreName;
    int selectedSlot;
    int health = 20;
    int dayTime;
    float playerX;
    float playerY;
    float playerZ;
    float yaw;
    int revision;
    int lightRevision;
    byte changedOldId;
    int changedX;
    int changedY;
    int changedZ;
    boolean fullRebuild;
    // Bounded dirty region used by multi-block terrain edits such as TNT.
    boolean bulkChangedPending;
    int bulkChangedMinX, bulkChangedMinY, bulkChangedMinZ;
    int bulkChangedMaxX, bulkChangedMaxY, bulkChangedMaxZ;
    private int explosionRandom = 0x51F15E;
    private int fluidQueueHead;
    private int fluidQueueTail;
    private int fluidQueueCount;
    private int fluidTickDelay;
    private int lavaTickCounter;
    private int fluidDirection;
    private static final int LAN_CHANGE_CAPACITY = 256;
    private final int[] lanChangeX = new int[LAN_CHANGE_CAPACITY];
    private final int[] lanChangeY = new int[LAN_CHANGE_CAPACITY];
    private final int[] lanChangeZ = new int[LAN_CHANGE_CAPACITY];
    private int lanChangeHead, lanChangeCount;
    private boolean suppressLanJournal;
    private boolean lanTrackingEnabled;

    void tickTime() {
        dayTime += DAY_TICKS_PER_UPDATE;
        if (dayTime >= DAY_LENGTH) dayTime -= DAY_LENGTH;
    }

    /** Night begins when the first stars become visible and ends as they fade at dawn. */
    boolean isNight() {
        return dayTime >= 10400 && dayTime < 20800;
    }

    VoxelWorld(int seed, int mode) { this(seed, mode, SIZE_INFINITE, TYPE_STANDARD, 1); }

    VoxelWorld(int seed, int mode, int worldSize, int worldType) {
        this(seed, mode, worldSize, worldType, 1);
    }

    VoxelWorld(int seed, int mode, int worldSize, int worldType, int noiseVersion) {
        setGenerationDiagnosticStage("VoxelWorld: asignando semilla");
        this.seed = seed;
        dimensionBlocks[DIM_OVERWORLD] = blocks;
        dimensionWaterLevels[DIM_OVERWORLD] = waterLevels;
        this.noiseVersion = noiseVersion <= 0 ? 0 : 1;
        InfdevTerrain.prepareNoise(seed, this.noiseVersion);
        setGenerationDiagnosticStage("VoxelWorld: asignando modo");
        this.mode = mode;
        this.worldSize = worldSize == SIZE_OLD ? SIZE_OLD : SIZE_INFINITE;
        this.worldType = worldType == TYPE_FLAT ? TYPE_FLAT :
                (worldType == TYPE_ECONOMIC ? TYPE_ECONOMIC : TYPE_STANDARD);
        this.economicMode = economicModeEnabled || this.worldType == TYPE_ECONOMIC;
        setGenerationDiagnosticStage("VoxelWorld: inicializando caché procedural");
        for (int i = 0; i < PROCEDURAL_CACHE_SIZE; i++) {
            setGenerationDiagnosticStage("VoxelWorld: inicializando caché [" + i + "]");
            proceduralChunkX[i] = Integer.MIN_VALUE;
            proceduralChunkZ[i] = Integer.MIN_VALUE;
        }
        setGenerationDiagnosticStage("VoxelWorld: entrando en generate()");
        generate();
        setGenerationDiagnosticStage("VoxelWorld: generate() terminó; posicionando jugador");
    }

    private int index(int x, int y, int z) {
        return (y * DEPTH + z) * WIDTH + x;
    }

    private boolean inside(int x, int z) {
        return x >= 0 && x < WIDTH && z >= 0 && z < DEPTH;
    }

    private boolean outsideWorld(int x, int z) {
        // The Aether is always an infinite sky realm, even when its Overworld
        // save originated from the old finite world format.
        return dimensionId != DIM_AETHER && worldSize == SIZE_OLD &&
                (x < 0 || x >= 240 || z < 0 || z >= 240);
    }

    private int floorChunk(int value) {
        int result = value / CHUNK_XZ;
        return value < 0 && value % CHUNK_XZ != 0 ? result - 1 : result;
    }

    /**
     * Prefer the bounded prefetch result for streamed terrain. Direct world
     * queries keep a synchronous fallback so collision and block reads stay exact
     * if gameplay outruns the worker.
     */
    private int findProceduralCache(int cx, int cz) {
        for (int i = 0; i < PROCEDURAL_CACHE_SIZE; i++)
            if (proceduralChunkX[i] == cx && proceduralChunkZ[i] == cz) return i;
        return -1;
    }

    private byte proceduralBlock(int x, int y, int z) {
        int cx = floorChunk(x), cz = floorChunk(z);
        int cache = proceduralLastCache;
        if (cache < 0 || proceduralChunkX[cache] != cx || proceduralChunkZ[cache] != cz)
            cache = findProceduralCache(cx, cz);
        if (cache < 0) {
            installPrefetchedProceduralChunk();
            cache = findProceduralCache(cx, cz);
        }
        if (cache < 0) {
            cache = proceduralCacheCursor++ & (PROCEDURAL_CACHE_SIZE - 1);
            generateChunk(cx, cz, proceduralChunks[cache]);
            proceduralChunkX[cache] = cx;
            proceduralChunkZ[cache] = cz;
        }
        proceduralLastCache = cache;
        int lx = x - cx * CHUNK_XZ, lz = z - cz * CHUNK_XZ;
        return proceduralChunks[cache][(lz * CHUNK_XZ + lx) * HEIGHT + y];
    }

    private boolean needsProceduralChunk(int cx, int cz) {
        // The End is bounded; the Aether uses its own infinite procedural island field.
        if (dimensionId == DIM_END) return false;
        int x0 = cx * CHUNK_XZ, z0 = cz * CHUNK_XZ;
        int x1 = x0 + CHUNK_XZ - 1, z1 = z0 + CHUNK_XZ - 1;
        if (dimensionId != DIM_AETHER && worldSize == SIZE_OLD &&
                (x1 < 0 || x0 >= 240 || z1 < 0 || z0 >= 240)) return false;
        return !(x0 >= 0 && x1 < WIDTH && z0 >= 0 && z1 < DEPTH);
    }

    /** Request terrain one chunk ahead; generation never writes into the live cache. */
    void prefetchProceduralChunk(int cx, int cz) {
        installPrefetchedProceduralChunk();
        if (worldType == TYPE_FLAT || !needsProceduralChunk(cx, cz) ||
                findProceduralCache(cx, cz) >= 0) return;
        requestProceduralPrefetch(cx, cz, false);
    }

    /**
     * Ensures the x/z chunks touched by a padded section snapshot are already
     * generated. Returning false defers the mesh request without doing terrain
     * generation on the game thread.
     */
    boolean prepareProceduralChunksForSection(int sectionX, int sectionZ) {
        installPrefetchedProceduralChunk();
        if (worldType == TYPE_FLAT) return true;
        int x0 = sectionX * CHUNK_XZ, z0 = sectionZ * CHUNK_XZ;
        int minX = floorChunk(x0 - 1), maxX = floorChunk(x0 + CHUNK_XZ);
        int minZ = floorChunk(z0 - 1), maxZ = floorChunk(z0 + CHUNK_XZ);
        boolean ready = true;
        // Queue the complete padded neighborhood in one pass. The worker still
        // generates one chunk at a time, but no longer waits for a separate
        // renderer sync to discover each subsequent missing neighbor.
        for (int cz = minZ; cz <= maxZ; cz++) {
            for (int cx = minX; cx <= maxX; cx++) {
                if (needsProceduralChunk(cx, cz) && findProceduralCache(cx, cz) < 0) {
                    requestProceduralPrefetch(cx, cz, true);
                    ready = false;
                }
            }
        }
        return ready;
    }

    private void requestProceduralPrefetch(int cx, int cz, boolean priority) {
        if (!needsProceduralChunk(cx, cz) || findProceduralCache(cx, cz) >= 0) return;
        synchronized (proceduralPrefetchLock) {
            // Remove queued requests from a previous seed, noise version or dimension
            // before deduplication, so stale work cannot block the current neighborhood.
            int kept = 0;
            for (int i = 0; i < proceduralPrefetchQueueCount; i++) {
                if (proceduralPrefetchQueueSeed[i] == seed &&
                        proceduralPrefetchQueueNoiseVersion[i] == noiseVersion &&
                        proceduralPrefetchQueueDimension[i] == dimensionId) {
                    if (kept != i) {
                        proceduralPrefetchQueueX[kept] = proceduralPrefetchQueueX[i];
                        proceduralPrefetchQueueZ[kept] = proceduralPrefetchQueueZ[i];
                        proceduralPrefetchQueueSeed[kept] = proceduralPrefetchQueueSeed[i];
                        proceduralPrefetchQueueNoiseVersion[kept] = proceduralPrefetchQueueNoiseVersion[i];
                        proceduralPrefetchQueueDimension[kept] = proceduralPrefetchQueueDimension[i];
                    }
                    kept++;
                }
            }
            proceduralPrefetchQueueCount = kept;
            if ((proceduralPrefetchBusy && proceduralPrefetchBusyX == cx &&
                    proceduralPrefetchBusyZ == cz && proceduralPrefetchBusyDimension == dimensionId) ||
                (proceduralPrefetchReady && proceduralPrefetchReadyX == cx &&
                    proceduralPrefetchReadyZ == cz && proceduralPrefetchReadyDimension == dimensionId))
                return;
            for (int i = 0; i < proceduralPrefetchQueueCount; i++) {
                if (proceduralPrefetchQueueX[i] == cx &&
                        proceduralPrefetchQueueZ[i] == cz &&
                        proceduralPrefetchQueueDimension[i] == dimensionId)
                    return;
            }
            if (proceduralPrefetchQueueCount >= PROCEDURAL_PREFETCH_QUEUE_SIZE) {
                if (!priority) return;
                proceduralPrefetchQueueCount--;
            }
            int insert = priority ? 0 : proceduralPrefetchQueueCount;
            if (priority) {
                for (int i = proceduralPrefetchQueueCount; i > 0; i--) {
                    proceduralPrefetchQueueX[i] = proceduralPrefetchQueueX[i - 1];
                    proceduralPrefetchQueueZ[i] = proceduralPrefetchQueueZ[i - 1];
                    proceduralPrefetchQueueSeed[i] = proceduralPrefetchQueueSeed[i - 1];
                    proceduralPrefetchQueueNoiseVersion[i] = proceduralPrefetchQueueNoiseVersion[i - 1];
                    proceduralPrefetchQueueDimension[i] = proceduralPrefetchQueueDimension[i - 1];
                }
            }
            proceduralPrefetchQueueX[insert] = cx;
            proceduralPrefetchQueueZ[insert] = cz;
            proceduralPrefetchQueueSeed[insert] = seed;
            proceduralPrefetchQueueNoiseVersion[insert] = noiseVersion;
            proceduralPrefetchQueueDimension[insert] = dimensionId;
            proceduralPrefetchQueueCount++;
            if (proceduralPrefetchThread == null) {
                try {
                    Thread worker = new Thread(new Runnable() {
                        public void run() { runProceduralPrefetchWorker(); }
                    });
                    try { worker.setPriority(Thread.MIN_PRIORITY); } catch (RuntimeException ignored) { }
                    proceduralPrefetchThread = worker;
                    worker.start();
                } catch (Throwable failed) {
                    proceduralPrefetchThread = null;
                    proceduralPrefetchQueueCount = 0;
                    proceduralPrefetchBusy = false;
                }
            } else {
                proceduralPrefetchLock.notifyAll();
            }
        }
    }

    private void runProceduralPrefetchWorker() {
        while (true) {
            int cx, cz, requestSeed, requestNoiseVersion;
            int dimension;
            synchronized (proceduralPrefetchLock) {
                while (proceduralPrefetchQueueCount == 0 || proceduralPrefetchReady) {
                    try { proceduralPrefetchLock.wait(10000L); }
                    catch (InterruptedException ignored) { }
                    if (proceduralPrefetchQueueCount == 0 && !proceduralPrefetchReady) {
                        proceduralPrefetchThread = null;
                        return;
                    }
                }
                cx = proceduralPrefetchQueueX[0];
                cz = proceduralPrefetchQueueZ[0];
                requestSeed = proceduralPrefetchQueueSeed[0];
                requestNoiseVersion = proceduralPrefetchQueueNoiseVersion[0];
                dimension = proceduralPrefetchQueueDimension[0];
                for (int i = 1; i < proceduralPrefetchQueueCount; i++) {
                    proceduralPrefetchQueueX[i - 1] = proceduralPrefetchQueueX[i];
                    proceduralPrefetchQueueZ[i - 1] = proceduralPrefetchQueueZ[i];
                    proceduralPrefetchQueueSeed[i - 1] = proceduralPrefetchQueueSeed[i];
                    proceduralPrefetchQueueNoiseVersion[i - 1] = proceduralPrefetchQueueNoiseVersion[i];
                    proceduralPrefetchQueueDimension[i - 1] = proceduralPrefetchQueueDimension[i];
                }
                proceduralPrefetchQueueCount--;
                proceduralPrefetchBusy = true;
                proceduralPrefetchBusyX = cx;
                proceduralPrefetchBusyZ = cz;
                proceduralPrefetchBusyDimension = dimension;
            }

            boolean generated = false;
            try {
                // Drop queued work from a world/dimension that has since changed.
                if (requestSeed == seed && requestNoiseVersion == noiseVersion &&
                        dimension == dimensionId) {
                    generateChunk(cx, cz, proceduralPrefetchBlocks,
                            proceduralPrefetchHeights, proceduralPrefetchBiomes, dimension);
                    generated = true;
                }
            } catch (Throwable failed) {
                generated = false;
            }
            synchronized (proceduralPrefetchLock) {
                proceduralPrefetchBusy = false;
                if (generated) {
                    proceduralPrefetchReadyX = cx;
                    proceduralPrefetchReadyZ = cz;
                    proceduralPrefetchReadyDimension = dimension;
                    proceduralPrefetchReadySeed = requestSeed;
                    proceduralPrefetchReadyNoiseVersion = requestNoiseVersion;
                    proceduralPrefetchReady = true;
                }
                proceduralPrefetchLock.notifyAll();
            }
        }
    }

    private void installPrefetchedProceduralChunk() {
        if (!proceduralPrefetchReady) return;
        synchronized (proceduralPrefetchLock) {
            if (!proceduralPrefetchReady) return;
            if (proceduralPrefetchReadySeed == seed &&
                    proceduralPrefetchReadyNoiseVersion == noiseVersion &&
                    proceduralPrefetchReadyDimension == dimensionId) {
                int cx = proceduralPrefetchReadyX, cz = proceduralPrefetchReadyZ;
                if (findProceduralCache(cx, cz) < 0) {
                    int cache = proceduralCacheCursor++ & (PROCEDURAL_CACHE_SIZE - 1);
                    byte[] recycled = proceduralChunks[cache];
                    proceduralChunks[cache] = proceduralPrefetchBlocks;
                    proceduralPrefetchBlocks = recycled;
                    proceduralChunkX[cache] = cx;
                    proceduralChunkZ[cache] = cz;
                    proceduralLastCache = cache;
                }
            }
            proceduralPrefetchReady = false;
            proceduralPrefetchLock.notifyAll();
        }
    }



    private int findEdit(int x, int y, int z) {
        return findEdit(x, y, z, dimensionId);
    }

    private int findEdit(int x, int y, int z, int dimension) {
        int hash = editHash(x, y, z, dimension);
        int slot = hash & (editLookup.length - 1);
        for (int probe = 0; probe < editLookup.length; probe++) {
            int value = editLookup[slot];
            if (value == 0) return -1;
            int i = value - 1;
            if (editX[i] == x && editY[i] == y && editZ[i] == z &&
                editDimension[i] == dimension) return i;
            slot = (slot + 1) & (editLookup.length - 1);
        }
        return -1;
    }

    private int ensureEdit(int x, int y, int z) {
        return ensureEdit(x, y, z, dimensionId);
    }

    private int ensureEdit(int x, int y, int z, int dimension) {
        int i = findEdit(x, y, z, dimension);
        if (i >= 0) return i;
        if (editCount == editX.length) growEditArrays();
        if ((editCount + 1) * 2 > editLookup.length) rehashEdits(editLookup.length * 2);
        i = editCount++;
        editX[i] = x; editY[i] = y; editZ[i] = z;
        editDimension[i] = (byte)dimension;
        int slot = editHash(x, y, z, dimension) & (editLookup.length - 1);
        while (editLookup[slot] != 0) slot = (slot + 1) & (editLookup.length - 1);
        editLookup[slot] = i + 1;
        return i;
    }

    private void growEditArrays() {
        int size = editX.length * 2;
        int[] nx = new int[size], ny = new int[size], nz = new int[size];
        byte[] ni = new byte[size], nm = new byte[size];
        byte[] nd = new byte[size];
        System.arraycopy(editX, 0, nx, 0, editCount);
        System.arraycopy(editY, 0, ny, 0, editCount);
        System.arraycopy(editZ, 0, nz, 0, editCount);
        System.arraycopy(editId, 0, ni, 0, editCount);
        System.arraycopy(editMeta, 0, nm, 0, editCount);
        System.arraycopy(editDimension, 0, nd, 0, editCount);
        editX = nx; editY = ny; editZ = nz; editId = ni; editMeta = nm; editDimension = nd;
    }

    private void rehashEdits(int size) {
        int[] lookup = new int[size];
        for (int i = 0; i < editCount; i++) {
            int slot = editHash(editX[i], editY[i], editZ[i], editDimension[i]) & (size - 1);
            while (lookup[slot] != 0) slot = (slot + 1) & (size - 1);
            lookup[slot] = i + 1;
        }
        editLookup = lookup;
    }

    private int editHash(int x, int y, int z, int dimension) {
        int hash = x * 73428767 ^ y * 912931 ^ z * 42317861;
        return hash ^ (dimension * 0x6D2B79F5);
    }

    int metadataAt(int x, int y, int z) {
        if (inside(x, z)) return waterLevels[index(x, y, z)] & 255;
        int i = findEdit(x, y, z);
        return i < 0 ? 0 : editMeta[i] & 255;
    }

    private void setMetadata(int x, int y, int z, int metadata) {
        int oldMetadata = metadataAt(x, y, z);
        byte id = get(x, y, z);
        if (inside(x, z)) waterLevels[index(x, y, z)] = (byte)metadata;
        else {
            int i = ensureEdit(x, y, z);
            if (i >= 0) editMeta[i] = (byte)metadata;
        }
        if (id == Block.FURNACE &&
                ((oldMetadata ^ metadata) & Block.FURNACE_LIT_META) != 0) lightRevision++;
        recordLanChange(x, y, z);
    }

    private void recordLanChange(int x, int y, int z) {
        if (!lanTrackingEnabled || suppressLanJournal) return;
        if (lanChangeCount >= LAN_CHANGE_CAPACITY) {
            lanChangeHead = (lanChangeHead + 1) % LAN_CHANGE_CAPACITY;
            lanChangeCount--;
        }
        int at = (lanChangeHead + lanChangeCount) % LAN_CHANGE_CAPACITY;
        lanChangeX[at] = x; lanChangeY[at] = y; lanChangeZ[at] = z;
        lanChangeCount++;
    }

    /** Drains a bounded batch of changed voxel coordinates for LAN replication. */
    int drainLanChanges(int[] xs, int[] ys, int[] zs, int maximum) {
        int count = Math.min(Math.min(maximum, lanChangeCount),
                Math.min(xs.length, Math.min(ys.length, zs.length)));
        for (int i = 0; i < count; i++) {
            int at = lanChangeHead;
            xs[i] = lanChangeX[at]; ys[i] = lanChangeY[at]; zs[i] = lanChangeZ[at];
            lanChangeHead = (lanChangeHead + 1) % LAN_CHANGE_CAPACITY;
            lanChangeCount--;
        }
        return count;
    }

    void clearLanChanges() {
        lanChangeHead = lanChangeCount = 0;
    }

    void setLanTrackingEnabled(boolean enabled) {
        lanTrackingEnabled = enabled;
        if (!enabled) clearLanChanges();
    }

    /** Four horizontal chest facings: 0=-Z, 1=+X, 2=+Z, 3=-X. */
    int chestFacing(int x, int y, int z) {
        if (get(x, y, z) != Block.CHEST) return 0;
        return metadataAt(x, y, z) & 3;
    }

    void setChestFacing(int x, int y, int z, int facing) {
        if (get(x, y, z) != Block.CHEST) return;
        int next = facing & 3;
        if (chestFacing(x, y, z) == next) return;
        setMetadata(x, y, z, next);
        changedOldId = Block.CHEST;
        changedX = x;
        changedY = y;
        changedZ = z;
        revision++;
    }

    /** Alpha 1.2.6 rail orientation metadata (0-9); shares the saved metadata byte. */
    int railMetadata(int x, int y, int z) {
        if (get(x, y, z) != Block.RAIL) return 0;
        return metadataAt(x, y, z) & 15;
    }

    void setRailMetadata(int x, int y, int z, int metadata) {
        if (get(x, y, z) != Block.RAIL) return;
        int next = metadata & 15;
        if (metadataAt(x, y, z) == next) return;
        setMetadata(x, y, z, next);
        changedOldId = Block.RAIL;
        changedX = x;
        changedY = y;
        changedZ = z;
        revision++;
    }

    byte get(int x, int y, int z) {
        if (y < 0 || y >= HEIGHT || outsideWorld(x, z) ||
                (dimensionId == DIM_END && !inside(x, z))) return Block.AIR;
        if (inside(x, z)) return blocks[index(x, y, z)];
        int edit = findEdit(x, y, z);
        return edit >= 0 ? editId[edit] : proceduralBlock(x, y, z);
    }


    /**
     * Fast lookup for light-source discovery. Torches can only be placed as
     * world edits; outside the saved terrain, avoid generating procedural
     * chunks merely to prove that a coordinate contains no torch.
     */
    byte getTorchCandidate(int x, int y, int z) {
        if (y < 0 || y >= HEIGHT || outsideWorld(x, z) ||
                (dimensionId == DIM_END && !inside(x, z))) return Block.AIR;
        if (inside(x, z)) return blocks[index(x, y, z)];
        int edit = findEdit(x, y, z);
        return edit >= 0 ? editId[edit] : Block.AIR;
    }

    /**
     * Collect sparse light sources without probing every coordinate in the
     * surrounding 3D box. Saved terrain is scanned directly; infinite-world
     * edits are enumerated from their compact edit list.
     */
    /**
     * Incremental counterpart to collectLightSources. state[0] is the scan
     * cursor and state[1] is the number of sources written so far.
     */
    private boolean isLightEmitter(byte id, int metadata) {
        return id == Block.TORCH || id == Block.LAVA || id == Block.FIRE ||
                (id == Block.FURNACE && (metadata & Block.FURNACE_LIT_META) != 0);
    }

    boolean collectLightSourcesStep(int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
            int[] sourceX, int[] sourceY, int[] sourceZ, byte[] radii,
            boolean[] lavaSources, int limit, int torchRadius, int lavaRadius,
            int maxChecks, int[] state) {
        int count = state[1];
        if (count >= limit) return true;

        int y0 = Math.max(0, minY);
        int y1 = Math.min(HEIGHT, maxY);
        int x0 = Math.max(0, minX);
        int x1 = Math.min(WIDTH, maxX);
        int z0 = Math.max(0, minZ);
        int z1 = Math.min(DEPTH, maxZ);
        int sizeX = x1 - x0, sizeY = y1 - y0, sizeZ = z1 - z0;
        int blockCount = sizeX * sizeY * sizeZ;
        int total = blockCount + editCount;
        int cursor = state[0];
        if (cursor == 0) {
            state[2] = x0;
            state[3] = z0;
            state[4] = y0;
        }
        int end = cursor + maxChecks;
        if (end > total) end = total;

        while (cursor < end && count < limit) {
            int scan = cursor++;
            byte id;
            int x, y, z;
            if (scan < blockCount) {
                x = state[2]; z = state[3]; y = state[4];
                id = blocks[index(x, y, z)];
                if (++state[2] >= x1) {
                    state[2] = x0;
                    if (++state[3] >= z1) {
                        state[3] = z0;
                        state[4]++;
                    }
                }
            } else {
                int edit = scan - blockCount;
                if (editDimension[edit] != dimensionId) continue;
                x = editX[edit]; y = editY[edit]; z = editZ[edit];
                if (inside(x, z) || outsideWorld(x, z) ||
                        x < minX || x >= maxX || y < y0 || y >= y1 ||
                        z < minZ || z >= maxZ) continue;
                id = editId[edit];
            }
            if (!isLightEmitter(id, metadataAt(x, y, z))) continue;
            sourceX[count] = x;
            sourceY[count] = y;
            sourceZ[count] = z;
            lavaSources[count] = id == Block.LAVA;
            radii[count] = (byte)(id == Block.LAVA ? lavaRadius : torchRadius);
            count++;
        }
        state[0] = count >= limit ? total : cursor;
        state[1] = count;
        return state[0] >= total;
    }

    int collectLightSources(int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
            int[] sourceX, int[] sourceY, int[] sourceZ, byte[] radii,
            boolean[] lavaSources, int limit, int torchRadius, int lavaRadius) {
        int count = 0;
        int y0 = Math.max(0, minY);
        int y1 = Math.min(HEIGHT, maxY);
        int x0 = Math.max(0, minX);
        int x1 = Math.min(WIDTH, maxX);
        int z0 = Math.max(0, minZ);
        int z1 = Math.min(DEPTH, maxZ);

        // The finite saved array is contiguous and cheap to scan directly.
        for (int y = y0; y < y1 && count < limit; y++) {
            for (int z = z0; z < z1 && count < limit; z++) {
                int row = index(x0, y, z);
                for (int x = x0; x < x1 && count < limit; x++) {
                    byte id = blocks[row + (x - x0)];
                    if (!isLightEmitter(id, metadataAt(x, y, z))) continue;
                    sourceX[count] = x;
                    sourceY[count] = y;
                    sourceZ[count] = z;
                    lavaSources[count] = id == Block.LAVA;
                    radii[count] = (byte)(id == Block.LAVA ? lavaRadius : torchRadius);
                    count++;
                }
            }
        }

        // Beyond the saved array, player-placed sources are sparse edits.
        for (int i = 0; i < editCount && count < limit; i++) {
            if (editDimension[i] != dimensionId) continue;
            int x = editX[i], y = editY[i], z = editZ[i];
            if (inside(x, z) || outsideWorld(x, z) ||
                    x < minX || x >= maxX || y < y0 || y >= y1 ||
                    z < minZ || z >= maxZ) continue;
            byte id = editId[i];
            if (!isLightEmitter(id, metadataAt(x, y, z))) continue;
            sourceX[count] = x;
            sourceY[count] = y;
            sourceZ[count] = z;
            lavaSources[count] = id == Block.LAVA;
            radii[count] = (byte)(id == Block.LAVA ? lavaRadius : torchRadius);
            count++;
        }
        return count;
    }

    boolean set(int x, int y, int z, byte id) {
        return setBlock(x, y, z, id, 0);
    }

    /** Sets a block together with its compact orientation/half metadata. */
    boolean setBlockState(int x, int y, int z, byte id, int metadata) {
        if (y <= 0 || y >= HEIGHT || outsideWorld(x, z) || id < 0 || id >= Block.COUNT)
            return false;
        byte old = get(x, y, z);
        int nextMeta = metadata & 255;
        boolean changed = old != id;
        if (changed && !setBlock(x, y, z, id, 0)) return false;
        if (metadataAt(x, y, z) != nextMeta) {
            setMetadata(x, y, z, nextMeta);
            revision++;
            changedX = x; changedY = y; changedZ = z;
            changed = true;
        }
        return changed;
    }

    int woolColor(int x, int y, int z) {
        if (get(x, y, z) != Block.WOOL) return 0;
        return metadataAt(x, y, z) & 15;
    }

    int dropItemId(int x, int y, int z) {
        return dropItemId(get(x, y, z), x, y, z);
    }

    private int dropItemId(byte id, int x, int y, int z) {
        return id == Block.WOOL ? ItemCatalog.woolItem(metadataAt(x, y, z) & 15) : Block.dropId(id);
    }

    boolean setWool(int x, int y, int z, int color) {
        if (y <= 0 || y >= HEIGHT || color < 0 || color >= WoolColors.COUNT) return false;
        if (!inside(x, z)) {
            byte old = get(x, y, z);
            if (old != Block.WOOL && !Block.replaceable(old)) return false;
            if (old == Block.WOOL && woolColor(x, y, z) == color) return false;
            int edit = ensureEdit(x, y, z);
            if (edit < 0) return false;
            editId[edit] = Block.WOOL;
            editMeta[edit] = (byte)color;
            changedX = x; changedY = y; changedZ = z; revision++;
            recordLanChange(x, y, z);
            return true;
        }
        int i = index(x, y, z);
        byte old = blocks[i];
        if (old != Block.WOOL && !Block.replaceable(old)) return false;
        if (old == Block.WOOL && (waterLevels[i] & 15) == color) return false;
        blocks[i] = Block.WOOL;
        waterLevels[i] = (byte)color;
        changedX = x; changedY = y; changedZ = z;
        revision++;
        recordLanChange(x, y, z);
        if (fluidPassable(old) || fluidPassable(Block.WOOL))
            scheduleFluidNeighbors(x, y, z);
        // Alpha rails are supported by the block below. Removing a support
        // block also removes any rail directly above it; this can cascade.
        if (y + 1 < HEIGHT && !Block.solid(get(x, y, z)) &&
                get(x, y + 1, z) == Block.RAIL) {
            setBlock(x, y + 1, z, Block.AIR, 0);
        }
        return true;
    }

    int doorMetadata(int x, int y, int z) {
        if (!Block.isDoor(get(x, y, z))) return 0;
        return metadataAt(x, y, z) & 15;
    }

    int doorState(int x, int y, int z) {
        int metadata = doorMetadata(x, y, z);
        return (metadata & 4) != 0 ? metadata & 3 : (metadata - 1) & 3;
    }

    boolean placeDoor(int x, int y, int z, int orientation) {
        return placeDoor(x, y, z, orientation, Block.DOOR);
    }

    boolean placeDoor(int x, int y, int z, int orientation, byte doorBlock) {
        if (!Block.isDoor(doorBlock) || y <= 0 || y + 1 >= HEIGHT ||
            !Block.solid(get(x, y - 1, z)) || !Block.replaceable(get(x, y, z)) ||
            !Block.replaceable(get(x, y + 1, z))) return false;
        if (!setBlock(x, y, z, doorBlock, 0)) return false;
        if (!setBlock(x, y + 1, z, doorBlock, 0)) {
            setBlock(x, y, z, Block.AIR, 0);
            return false;
        }
        int metadata = orientation & 7;
        setMetadata(x, y, z, metadata);
        setMetadata(x, y + 1, z, metadata | 8);
        revision++;
        changedX = x; changedY = y; changedZ = z;
        return true;
    }

    boolean toggleDoor(int x, int y, int z) {
        if (!Block.isDoor(get(x, y, z))) return false;
        int metadata = doorMetadata(x, y, z);
        if ((metadata & 8) != 0) { y--; metadata = doorMetadata(x, y, z); }
        if (!Block.isDoor(get(x, y, z)) || get(x, y + 1, z) != get(x, y, z)) return false;
        metadata ^= 4;
        setMetadata(x, y, z, metadata);
        setMetadata(x, y + 1, z, metadata | 8);
        revision++;
        changedX = x; changedY = y; changedZ = z;
        return true;
    }

    boolean removeDoor(int x, int y, int z) {
        if (!Block.isDoor(get(x, y, z))) return false;
        if ((doorMetadata(x, y, z) & 8) != 0) y--;
        byte doorBlock = get(x, y, z);
        if (!Block.isDoor(doorBlock)) return false;
        boolean hasUpper = y + 1 < HEIGHT && get(x, y + 1, z) == doorBlock;
        if (!setBlock(x, y, z, Block.AIR, 0)) return false;
        if (hasUpper && !setBlock(x, y + 1, z, Block.AIR, 0)) return false;
        return true;
    }

    boolean isSolidAt(int x, int y, int z) {
        // Old worlds have an invisible, non-editable collision wall at all four edges.
        // Keep get() returning AIR beyond the map so the barrier is never rendered.
        if (worldSize == SIZE_OLD && y >= 0 && y < HEIGHT && outsideWorld(x, z))
            return true;
        byte id = get(x, y, z);
        return Block.isDoor(id) ? (doorMetadata(x, y, z) & 4) == 0 : Block.solid(id);
    }

    /** Alpha 1.2.6 resistance-aware ray marching, using a local mask for finite and infinite worlds. */
    void explode(float x, float y, float z, float radius, DroppedItemSystem drops) {
        int minX = floorBlock(x - radius * 2.0f - 1.0f);
        int maxX = floorBlock(x + radius * 2.0f + 1.0f);
        int minY = Math.max(1, floorBlock(y - radius * 2.0f - 1.0f));
        int maxY = Math.min(HEIGHT - 1, floorBlock(y + radius * 2.0f + 1.0f));
        int minZ = floorBlock(z - radius * 2.0f - 1.0f);
        int maxZ = floorBlock(z + radius * 2.0f + 1.0f);
        int spanX = maxX - minX + 1;
        int spanY = maxY - minY + 1;
        int spanZ = maxZ - minZ + 1;
        if (spanX > EXPLOSION_MASK_SIZE || spanY > EXPLOSION_MASK_SIZE ||
            spanZ > EXPLOSION_MASK_SIZE) return;
        boolean fullRebuildBefore = fullRebuild;
        int revisionBefore = revision;
        for (int i = 0; i < explosionBits.length; i++) explosionBits[i] = 0;
        for (int i = 0; i < explosionBlockIds.length; i++) explosionBlockIds[i] = EXPLOSION_UNCACHED;

        // Eight samples per axis are enough for this deliberately small
        // Java ME blast. The old 16^3 shell cast 1,352 rays per explosion;
        // this shell casts 296 while retaining the same ray step and resistance.
        for (int rx = 0; rx < 8; rx++) {
            for (int ry = 0; ry < 8; ry++) {
                for (int rz = 0; rz < 8; rz++) {
                    if (rx != 0 && rx != 7 && ry != 0 && ry != 7 && rz != 0 && rz != 7) continue;
                    float dx = rx / 7.0f * 2.0f - 1.0f;
                    float dy = ry / 7.0f * 2.0f - 1.0f;
                    float dz = rz / 7.0f * 2.0f - 1.0f;
                    float length = (float)Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (length == 0.0f) continue;
                    dx /= length; dy /= length; dz /= length;
                    float strength = radius * (0.7f + randomFloat() * 0.6f);
                    float px = x, py = y, pz = z;
                    while (strength > 0.0f) {
                        int bx = floorBlock(px), by = floorBlock(py), bz = floorBlock(pz);
                        boolean inBounds = bx >= minX && bx <= maxX &&
                            by >= minY && by <= maxY && bz >= minZ && bz <= maxZ;
                        int local = 0;
                        byte id;
                        if (inBounds) {
                            local = ((by - minY) * EXPLOSION_MASK_SIZE + (bz - minZ)) *
                                EXPLOSION_MASK_SIZE + (bx - minX);
                            id = explosionBlockIds[local];
                            if (id == EXPLOSION_UNCACHED) {
                                id = get(bx, by, bz);
                                explosionBlockIds[local] = id;
                            }
                        } else {
                            id = get(bx, by, bz);
                        }
                        if (id != Block.AIR)
                            strength -= (explosionResistance(id) + 0.3f) * 0.3f;
                        if (strength > 0.0f && inBounds) {
                            explosionBits[local >> 3] |= (byte)(1 << (local & 7));
                        }
                        px += dx * 0.3f; py += dy * 0.3f; pz += dz * 0.3f;
                        strength -= 0.22500001f;
                    }
                }
            }
        }

        for (int by = minY; by <= maxY; by++) {
            for (int bz = minZ; bz <= maxZ; bz++) {
                for (int bx = minX; bx <= maxX; bx++) {
                    int local = ((by - minY) * EXPLOSION_MASK_SIZE + (bz - minZ)) *
                        EXPLOSION_MASK_SIZE + (bx - minX);
                    if ((explosionBits[local >> 3] & (1 << (local & 7))) == 0) continue;
                    // Door removal can mutate an adjacent voxel during this pass.
                    byte id = get(bx, by, bz);
                    if (id == Block.AIR) continue;
                    if (id == Block.TNT) {
                        // Keep the block intact if the bounded entity pool is full;
                        // never erase chain TNT unless its primed entity was created.
                        if (!drops.spawnChainTnt(bx, by, bz, 10 + randomInt(20))) continue;
                    } else if (Block.isDoor(id)) {
                        if (randomFloat() < 0.3f) drops.spawn(Block.dropId(id), bx, by, bz);
                        removeDoor(bx, by, bz);
                        continue;
                    } else if (Block.dropsItem(id) && randomFloat() < 0.3f) {
                        drops.spawn(dropItemId(id, bx, by, bz), bx, by, bz);
                    }
                    setBlockKnownOld(bx, by, bz, Block.AIR, 0, id);
                    if (by + 1 < HEIGHT) {
                        byte above = get(bx, by + 1, bz);
                        if (Block.isDoor(above)) {
                            if (randomFloat() < 0.3f) drops.spawn(Block.dropId(above), bx, by + 1, bz);
                            removeDoor(bx, by + 1, bz);
                        }
                    }
                }
            }
        }
        if (revision != revisionBefore) {
            if (!bulkChangedPending) {
                bulkChangedMinX = minX; bulkChangedMinY = minY; bulkChangedMinZ = minZ;
                bulkChangedMaxX = maxX; bulkChangedMaxY = maxY; bulkChangedMaxZ = maxZ;
            } else {
                if (minX < bulkChangedMinX) bulkChangedMinX = minX;
                if (minY < bulkChangedMinY) bulkChangedMinY = minY;
                if (minZ < bulkChangedMinZ) bulkChangedMinZ = minZ;
                if (maxX > bulkChangedMaxX) bulkChangedMaxX = maxX;
                if (maxY > bulkChangedMaxY) bulkChangedMaxY = maxY;
                if (maxZ > bulkChangedMaxZ) bulkChangedMaxZ = maxZ;
            }
            bulkChangedPending = true;
        }
        // The blast is covered by the local dirty region. Preserve a full rebuild
        // requested by another operation that happened earlier in this frame.
        fullRebuild = fullRebuildBefore;
    }

    private float explosionResistance(byte id) {
        // Alpha 1.2.6 blockResistance values, divided by five as in Block.func_227_a.
        if (id == Block.BEDROCK) return 3600000.0f;
        if (id == Block.OBSIDIAN) return 1200.0f;
        if (id == Block.STONE || id == Block.COBBLESTONE || id == Block.IRON)
            return 6.0f;
        if (id == Block.PLANKS || id == Block.LOG) return 3.0f;
        if (id == Block.GOLD_ORE || id == Block.DIAMOND_ORE ||
            id == Block.REDSTONE_ORE || id == Block.COAL) return 3.0f;
        if (id == Block.GOLD_BLOCK) return 3.0f;
        if (id == Block.IRON_BLOCK || id == Block.DIAMOND_BLOCK) return 5.0f;
        if (id == Block.CRAFTING_TABLE || id == Block.FURNACE) return 3.0f;
        if (id == Block.CHEST) return 2.5f;
        if (id == Block.WOOL) return 0.8f;
        if (id == Block.LEAVES || id == Block.NETHERRACK) return 0.2f;
        if (id == Block.GLASS || id == Block.GLOWSTONE) return 0.3f;
        if (id == Block.CACTUS) return 0.4f;
        if (id == Block.SNOW) return 0.1f;
        if (id == Block.GRASS || id == Block.DIRT || id == Block.SAND ||
            id == Block.GRAVEL || id == Block.FARMLAND || id == Block.CLAY_BLOCK ||
            id == Block.SOUL_SAND) return 0.5f;
        if (Block.isFluid(id)) return 100.0f;
        // Non-solid decoration (flowers, torches, rails, fire and TNT) has no blast resistance.
        if (id == Block.AIR || id == Block.TNT || id == Block.TORCH ||
            id == Block.FIRE || id == Block.RAIL || Block.isFlower(id)) return 0.0f;
        return 0.5f;
    }

    private int randomInt(int bound) {
        explosionRandom = explosionRandom * 1664525 + 1013904223;
        return (explosionRandom >>> 1) % bound;
    }

    private float randomFloat() {
        explosionRandom = explosionRandom * 1664525 + 1013904223;
        return (explosionRandom >>> 8 & 0xFFFF) / 65535.0f;
    }

    private int floorBlock(float value) {
        int result = (int)value;
        return value < result ? result - 1 : result;
    }

    private boolean setBlock(int x, int y, int z, byte id, int fluidLevel) {
        if (y <= 0 || y >= HEIGHT || outsideWorld(x, z)) return false;
        if (id < 0 || id >= Block.COUNT) return false;
        byte oldId = get(x, y, z);
        return setBlockKnownOld(x, y, z, id, fluidLevel, oldId);
    }

    /** Mutates a voxel whose current ID was just read by the caller. */
    private boolean setBlockKnownOld(int x, int y, int z, byte id, int fluidLevel, byte oldId) {
        if (y <= 0 || y >= HEIGHT || outsideWorld(x, z)) return false;
        if (id < 0 || id >= Block.COUNT) return false;
        if (oldId == id && (!Block.isFluid(id) || metadataAt(x, y, z) == fluidLevel)) return false;
        if (inside(x, z)) {
            int i = index(x, y, z);
            blocks[i] = id;
            waterLevels[i] = Block.isFluid(id) ? (byte)fluidLevel : 0;
        } else {
            int edit = ensureEdit(x, y, z);
            if (edit < 0) return false;
            editId[edit] = id;
            editMeta[edit] = Block.isFluid(id) ? (byte)fluidLevel : 0;
        }
        changedOldId = oldId;
        changedX = x;
        changedY = y;
        changedZ = z;
        revision++;
        if (oldId != id && (isLightEmitter(oldId, 0) || isLightEmitter(id, 0) ||
                oldId == Block.FIRE || id == Block.FIRE || oldId == Block.FURNACE ||
                id == Block.FURNACE)) lightRevision++;
        recordLanChange(x, y, z);
        // Re-evaluate nearby fluids only when this edit changes whether fluid
        // can occupy the voxel. Solid-to-solid swaps cannot alter liquid flow.
        if (fluidPassable(oldId) || fluidPassable(id))
            scheduleFluidNeighbors(x, y, z);
        return true;
    }

    /** Applies one authoritative LAN block state, including its metadata. */
    boolean setNetworkBlock(int x, int y, int z, byte id, int metadata) {
        if (y <= 0 || y >= HEIGHT || id < Block.AIR || id >= Block.COUNT) return false;
        boolean previousSuppress = suppressLanJournal;
        suppressLanJournal = true;
        try {
            if (id == Block.WOOL && !Block.isBedMeta(metadata)) return setWool(x, y, z, metadata & 15);
            int oldMeta = metadataAt(x, y, z);
            boolean changed = setBlock(x, y, z, id, Block.isFluid(id) ? metadata : 0);
            if (!Block.isFluid(id) && oldMeta != metadata) {
                setMetadata(x, y, z, metadata);
                if (!changed) {
                    changedOldId = id;
                    changedX = x; changedY = y; changedZ = z;
                    revision++;
                    changed = true;
                }
            }
            return changed;
        } finally {
            suppressLanJournal = previousSuppress;
        }
    }

    int fluidLevel(int x, int y, int z) {
        return Block.isFluid(get(x, y, z)) ? metadataAt(x, y, z) & 15 : -1;
    }

    private boolean setFlowingFluid(int x, int y, int z, byte fluid, int level) {
        if (level > 7) return false;
        byte old = get(x, y, z);
        if (old == fluid) {
            int oldLevel = metadataAt(x, y, z) & 15;
            return oldLevel > level && setBlock(x, y, z, fluid, level);
        }
        if (!Block.replaceable(old)) return false;
        return setBlock(x, y, z, fluid, level);
    }

    /** Alpha-style scheduled liquid spread: water updates quickly, lava slowly. */
    void updateFluids() {
        if (++fluidTickDelay < 5) return;
        fluidTickDelay = 0;
        lavaTickCounter += 5;
        boolean lavaDue = lavaTickCounter >= 30;
        if (lavaDue) lavaTickCounter = 0;

        // Process only the queue snapshot so newly scheduled neighbors are
        // handled on a later tick, keeping the work bounded on small devices.
        // Hard per-step budget: a dense liquid network must not monopolize
        // the gameplay thread for an entire tick. Remaining cells stay queued.
        int pending = fluidQueueCount;
        if (pending > 48) pending = 48;
        while (pending-- > 0 && fluidQueueCount > 0) {
            int i = fluidQueue[fluidQueueHead];
            fluidQueueHead++;
            if (fluidQueueHead == FLUID_QUEUE_SIZE) fluidQueueHead = 0;
            fluidQueueCount--;
            setFluidQueued(i, false);

            byte fluid = blocks[i];
            if (!Block.isFluid(fluid)) continue;
            if (fluid == Block.LAVA && !lavaDue) {
                scheduleFluid(i);
                continue;
            }

            int x = i % WIDTH;
            int z = (i / WIDTH) % DEPTH;
            int y = i / (WIDTH * DEPTH);
            int level = waterLevels[i] & 15;

            if (fluid == Block.LAVA && touchesWater(x, y, z)) {
                setBlock(x, y, z, level == 0 ? Block.OBSIDIAN : Block.COBBLESTONE, 0);
                continue;
            }

            // Try to fall first. Crucially, only stop here if the lower block
            // actually changed: if it already contains an equal-level fluid,
            // this block must still be allowed to spread sideways.
            if (y > 1 && canFluidEnter(get(x, y - 1, z), fluid)) {
                if (setFlowingFluid(x, y - 1, z, fluid, level)) {
                    scheduleFluid(i);
                    continue;
                }
            }

            int maxSideLevel = fluid == Block.LAVA ? 4 : 7;
            if (level >= maxSideLevel) continue;

            // Rotate the first direction between updates to avoid a fixed
            // directional bias, while allowing liquid to flow over ledges.
            for (int direction = 0; direction < 4; direction++) {
                int side = (fluidDirection + direction) & 3;
                int nx = x + (side == 0 ? -1 : (side == 1 ? 1 : 0));
                int nz = z + (side == 2 ? -1 : (side == 3 ? 1 : 0));
                if (nx <= 0 || nx >= WIDTH - 1 || nz <= 0 || nz >= DEPTH - 1) continue;
                if (!canFluidEnter(get(nx, y, nz), fluid)) continue;

                // Sideways flow is allowed when the destination is supported
                // or can immediately fall. This produces proper edges and
                // waterfalls rather than requiring a solid block below.
                byte below = get(nx, y - 1, nz);
                if (below == Block.AIR && y <= 1) continue;
                if (setFlowingFluid(nx, y, nz, fluid, level + 1)) {
                    scheduleFluid(i);
                    fluidDirection = (side + 1) & 3;
                }
            }
        }
    }

    private boolean canFluidEnter(byte id, byte fluid) {
        return id == Block.AIR || Block.isFlower(id) || id == fluid;
    }

    private boolean touchesWater(int x, int y, int z) {
        return get(x - 1, y, z) == Block.WATER || get(x + 1, y, z) == Block.WATER ||
               get(x, y - 1, z) == Block.WATER || get(x, y + 1, z) == Block.WATER ||
               get(x, y, z - 1) == Block.WATER || get(x, y, z + 1) == Block.WATER;
    }

    private boolean fluidPassable(byte id) {
        return id == Block.AIR || Block.isFlower(id) || Block.isFluid(id);
    }

    private void scheduleFluidNeighbors(int x, int y, int z) {
        scheduleFluid(x, y, z);
        scheduleFluid(x, y - 1, z);
        scheduleFluid(x, y + 1, z);
        scheduleFluid(x - 1, y, z);
        scheduleFluid(x + 1, y, z);
        scheduleFluid(x, y, z - 1);
        scheduleFluid(x, y, z + 1);
    }

    private void scheduleFluid(int x, int y, int z) {
        if (x < 0 || x >= WIDTH || z < 0 || z >= DEPTH || y < 0 || y >= HEIGHT) return;
        scheduleFluid(index(x, y, z));
    }

    private void scheduleFluid(int i) {
        if (!Block.isFluid(blocks[i]) || isFluidQueued(i) || fluidQueueCount == FLUID_QUEUE_SIZE) return;
        fluidQueue[fluidQueueTail] = i;
        fluidQueueTail++;
        if (fluidQueueTail == FLUID_QUEUE_SIZE) fluidQueueTail = 0;
        fluidQueueCount++;
        setFluidQueued(i, true);
    }

    private boolean isFluidQueued(int i) {
        return (fluidQueued[i >> 3] & (1 << (i & 7))) != 0;
    }

    private void setFluidQueued(int i, boolean queued) {
        int byteIndex = i >> 3;
        int bit = 1 << (i & 7);
        if (queued) fluidQueued[byteIndex] = (byte)(fluidQueued[byteIndex] | bit);
        else fluidQueued[byteIndex] = (byte)(fluidQueued[byteIndex] & ~bit);
    }

    private void queueSavedFlowingFluids() {
        for (int i = 0; i < blocks.length; i++) {
            if (Block.isFluid(blocks[i]) && waterLevels[i] != 0) scheduleFluid(i);
        }
    }

    private void generate() {
        setGenerationDiagnosticStage("VoxelWorld.generate: preparando bucle de chunks");
        for (int cz = 0; cz < CHUNKS_Z; cz++) {
            setGenerationDiagnosticStage("VoxelWorld.generate: comenzando fila de chunks cz=" + cz);
            for (int cx = 0; cx < CHUNKS_X; cx++) {
                setGenerationDiagnosticStage("VoxelWorld.generate: reservando caché para chunk cx=" + cx + ", cz=" + cz);
                int cache = proceduralCacheCursor++ & (PROCEDURAL_CACHE_SIZE - 1);
                setGenerationDiagnosticStage("VoxelWorld.generate: generando chunk cx=" + cx + ", cz=" + cz);
                generateChunk(cx, cz, proceduralChunks[cache]);
                setGenerationDiagnosticStage("VoxelWorld.generate: guardando coordenadas del chunk cx=" + cx + ", cz=" + cz);
                proceduralChunkX[cache] = cx; proceduralChunkZ[cache] = cz;
                for (int z = 0; z < CHUNK_XZ; z++) {
                    setGenerationDiagnosticStage("VoxelWorld.generate: copiando chunk cx=" + cx + ", cz=" + cz + ", z=" + z);
                    for (int x = 0; x < CHUNK_XZ; x++) {
                        int wx = cx * CHUNK_XZ + x, wz = cz * CHUNK_XZ + z;
                        for (int y = 0; y < HEIGHT; y++) {
                            blocks[index(wx, y, wz)] = proceduralChunks[cache][(z * CHUNK_XZ + x) * HEIGHT + y];
                        }
                    }
                }
            }
        }
        if (dimensionId == DIM_OVERWORLD && worldType != TYPE_FLAT) {
            setGenerationDiagnosticStage("VoxelWorld.generate: generando stronghold");
            StrongholdGenerator.generate(seed, blocks, waterLevels, WIDTH, HEIGHT, DEPTH);
        }
        setGenerationDiagnosticStage("VoxelWorld.generate: asignando posición X del jugador");
        int spawnCenter = worldSize == SIZE_OLD ? 120 : WIDTH / 2;
        playerX = spawnCenter + 0.5f;
        setGenerationDiagnosticStage("VoxelWorld.generate: asignando posición Z del jugador");
        playerZ = spawnCenter + 0.5f;
        setGenerationDiagnosticStage("VoxelWorld.generate: calculando altura inicial del jugador");
        int spawnHeight = dimensionId == DIM_END ? 33 : (dimensionId == DIM_AETHER ? 35 : (nether ? (economicMode ?
                InfdevTerrain.economicNetherFloorHeight(seed, spawnCenter, spawnCenter) :
                InfdevTerrain.netherFloorHeight(seed, spawnCenter, spawnCenter)) :
                (worldType == TYPE_FLAT ? 4 :
                 (economicMode ?
                  InfdevTerrain.economicSurfaceHeight(seed, spawnCenter, spawnCenter) :
                  InfdevTerrain.surfaceHeight(seed, spawnCenter, spawnCenter)))));
        playerY = spawnHeight + 1.0f;
        setGenerationDiagnosticStage("VoxelWorld.generate: asignando yaw inicial");
        yaw = 0f;
    }

    private void generateChunk(int cx, int cz, byte[] target) {
        generateChunk(cx, cz, target, proceduralHeights, proceduralBiomes, dimensionId);
    }

    private void generateChunk(int cx, int cz, byte[] target, int[] heights,
                               byte[] biomes, int dimension) {
        InfdevTerrain.prepareNoise(seed, noiseVersion);
        setGenerationDiagnosticStage("VoxelWorld.generateChunk: validando dimensión; chunk cx=" + cx + ", cz=" + cz);
        if (dimension == DIM_END) {
            setGenerationDiagnosticStage("VoxelWorld.generateChunk: InfdevTerrain.generateEnd; cx=" + cx + ", cz=" + cz);
            InfdevTerrain.generateEnd(seed, cx, cz, target, heights, biomes);
        } else if (dimension == DIM_AETHER) {
            setGenerationDiagnosticStage("VoxelWorld.generateChunk: InfdevTerrain.generateAether; cx=" + cx + ", cz=" + cz);
            InfdevTerrain.generateAether(seed, cx, cz, target, heights, biomes);
        } else if (dimension != DIM_NETHER && worldType == TYPE_FLAT) {
            for (int z = 0; z < CHUNK_XZ; z++) for (int x = 0; x < CHUNK_XZ; x++) {
                int base = (z * CHUNK_XZ + x) * HEIGHT;
                for (int y = 0; y < HEIGHT; y++)
                    target[base + y] = y == 0 ? Block.BEDROCK : (y <= 3 ? Block.DIRT : (y == 4 ? Block.GRASS : Block.AIR));
                heights[z * CHUNK_XZ + x] = 4;
                biomes[z * CHUNK_XZ + x] = 0;
            }
        } else if (dimension == DIM_NETHER) {
            setGenerationDiagnosticStage("VoxelWorld.generateChunk: InfdevTerrain.generateNether; cx=" + cx + ", cz=" + cz);
            if (economicMode) InfdevTerrain.generateEconomicNether(seed, cx, cz, target, heights);
            else InfdevTerrain.generateNether(seed, cx, cz, target, heights);
        } else if (economicMode) {
            setGenerationDiagnosticStage("VoxelWorld.generateChunk: InfdevTerrain.generateEconomic; cx=" + cx + ", cz=" + cz);
            InfdevTerrain.generateEconomic(seed, cx, cz, target, heights, biomes);
        } else {
            setGenerationDiagnosticStage("VoxelWorld.generateChunk: InfdevTerrain.generate; cx=" + cx + ", cz=" + cz);
            InfdevTerrain.generate(seed, cx, cz, target, heights, biomes);
        }

    }

    synchronized boolean setDimension(int targetDimension) {
        if (targetDimension < 0 || targetDimension >= DIMENSION_COUNT) return false;
        if (dimensionId == targetDimension) return true;
        // The End owns separate block and fluid arrays. Save the active bounded
        // dimension before reusing its arrays to keep the peak heap bounded.
        boolean createEndInCurrentArrays = (targetDimension == DIM_END || targetDimension == DIM_AETHER) &&
                (dimensionBlocks[targetDimension] == null ||
                 dimensionWaterLevels[targetDimension] == null);
        if (createEndInCurrentArrays) {
            if (saveStoreName != null &&
                    !saveDimensionStore(saveStoreName, dimensionId, blocks, waterLevels))
                return false;
            dimensionBlocks[dimensionId] = null;
            dimensionWaterLevels[dimensionId] = null;
            dimensionId = targetDimension;
            nether = false;
            dimensionBlocks[targetDimension] = blocks;
            dimensionWaterLevels[targetDimension] = waterLevels;
            // waterLevels also stores block metadata, so clear it before the
            // freshly generated End replaces the old dimension's contents.
            for (int i = 0; i < waterLevels.length; i++) waterLevels[i] = 0;
            generate();
            dimensionBlocks[targetDimension] = blocks;
            dimensionWaterLevels[targetDimension] = waterLevels;
        } else {
            dimensionBlocks[dimensionId] = blocks;
            dimensionWaterLevels[dimensionId] = waterLevels;
            if (dimensionBlocks[targetDimension] == null && saveStoreName != null)
                loadDimensionStore(saveStoreName, targetDimension, this);
            if (dimensionBlocks[targetDimension] == null ||
                    dimensionWaterLevels[targetDimension] == null) {
                dimensionBlocks[targetDimension] = new byte[BLOCK_COUNT];
                dimensionWaterLevels[targetDimension] = new byte[BLOCK_COUNT];
                blocks = dimensionBlocks[targetDimension];
                waterLevels = dimensionWaterLevels[targetDimension];
                dimensionId = targetDimension;
                nether = dimensionId == DIM_NETHER;
                generate();
                dimensionBlocks[dimensionId] = blocks;
                dimensionWaterLevels[dimensionId] = waterLevels;
            } else {
                blocks = dimensionBlocks[targetDimension];
                waterLevels = dimensionWaterLevels[targetDimension];
                dimensionId = targetDimension;
                nether = dimensionId == DIM_NETHER;
            }
        }
        if (targetDimension == DIM_END) {
            // Older builds stored End Stone with block ID -1 because atlas tile
            // 121 was missing from Block.EXTRA_TILES. Repair that saved island
            // in-place, then regenerate only if the saved End is truly empty.
            int centerX = WIDTH / 2, centerZ = DEPTH / 2;
            boolean hasEndStone = false;
            int minZ = Math.max(0, centerZ - 27);
            int maxZ = Math.min(DEPTH - 1, centerZ + 27);
            int minX = Math.max(0, centerX - 27);
            int maxX = Math.min(WIDTH - 1, centerX + 27);
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    for (int y = 24; y <= 40; y++) {
                        int at = index(x, y, z);
                        if (blocks[at] == (byte)-1) blocks[at] = Block.END_STONE;
                        if (blocks[at] == Block.END_STONE) hasEndStone = true;
                    }
                }
            }
            if (!hasEndStone) {
                // Rebuild an empty or invalid legacy End through the same chunk pipeline.
                generate();
                dimensionBlocks[DIM_END] = blocks;
                dimensionWaterLevels[DIM_END] = waterLevels;
            }
            InfdevTerrain.ensureEndIslandExpansion(this);
            // Add the new End towers to saved islands created before this layout.
            InfdevTerrain.ensureEndPillars(this);
            InfdevTerrain.ensureEndExitStructure(this);
            InfdevTerrain.ensureEndSpawnPlatform(this);
        }
        for (int i = 0; i < PROCEDURAL_CACHE_SIZE; i++) {
            proceduralChunkX[i] = Integer.MIN_VALUE;
            proceduralChunkZ[i] = Integer.MIN_VALUE;
        }
        proceduralLastCache = -1;

        fluidQueueHead = fluidQueueTail = fluidQueueCount = fluidTickDelay = fluidDirection = 0;
        lavaTickCounter = 0;
        for (int i = 0; i < fluidQueued.length; i++) fluidQueued[i] = 0;
        if (nether) convertLegacyNetherWater();
        // The End is a dry, isolated island. Do not scan the entire voxel
        // volume looking for saved fluid updates when entering that dimension.
        if (dimensionId != DIM_END) queueSavedFlowingFluids();
        fullRebuild = true; revision++;
        return true;
    }
    synchronized void setNetherDimension(boolean enabled) { setDimension(enabled ? DIM_NETHER : DIM_OVERWORLD); }
    void switchDimension() { setNetherDimension(!nether); }

    private void convertLegacyNetherWater() {
        for (int i = 0; i < blocks.length; i++)
            if (blocks[i] == Block.WATER) blocks[i] = Block.LAVA;
        for (int i = 0; i < editCount; i++)
            if (editDimension[i] == DIM_NETHER && editId[i] == Block.WATER) editId[i] = Block.LAVA;
    }

    /** Activates a black-wool 4x5 frame when the player uses a diamond sword. */
    boolean activatePortalAtWool(int x, int y, int z) {
        if (get(x, y, z) != Block.WOOL) return false;
        int[] frame = findPortalFrameForWool(x, y, z);
        if (frame == null) return false;
        for (int v = 1; v <= 3; v++) {
            for (int u = 1; u <= 2; u++) {
                int px = frame[3] == 0 ? frame[0] + u : frame[0];
                int pz = frame[3] == 0 ? frame[2] : frame[2] + u;
                if (!set(px, frame[1] + v, pz, Block.PORTAL) &&
                        get(px, frame[1] + v, pz) != Block.PORTAL) return false;
            }
        }
        // The portal interior is a compact 2x3 edit. Invalidate only resident
        // sections touching it instead of resetting the complete world renderer.
        int minX = frame[3] == 0 ? frame[0] + 1 : frame[0];
        int maxX = frame[3] == 0 ? frame[0] + 2 : frame[0];
        int minZ = frame[3] == 0 ? frame[2] : frame[2] + 1;
        int maxZ = frame[3] == 0 ? frame[2] : frame[2] + 2;
        recordBulkChangedRegion(minX, frame[1] + 1, minZ,
                maxX, frame[1] + 3, maxZ);
        return true;
    }


    /** Activates a 4x5 Glowstone frame when a water bucket is used on it. */
    boolean activateAetherPortalAtGlowstone(int x, int y, int z) {
        if (get(x, y, z) != Block.GLOWSTONE) return false;
        int[] frame = findAetherPortalFrame(x, y, z);
        if (frame == null) return false;
        for (int v = 1; v <= 3; v++) for (int u = 1; u <= 2; u++) {
            int px = frame[3] == 0 ? frame[0] + u : frame[0];
            int pz = frame[3] == 0 ? frame[2] : frame[2] + u;
            if (!set(px, frame[1] + v, pz, Block.PORTAL) &&
                    get(px, frame[1] + v, pz) != Block.PORTAL) return false;
            // Bit 4 identifies the Aether portal. Bit 2 is reserved by
            // PortalBuilder for horizontal portal surfaces, so keep it clear:
            // Aether portals use the same upright plane as Nether portals.
            setMetadata(px, frame[1] + v, pz, 4);
        }
        int minX = frame[3] == 0 ? frame[0] + 1 : frame[0];
        int maxX = frame[3] == 0 ? frame[0] + 2 : frame[0];
        int minZ = frame[3] == 0 ? frame[2] : frame[2] + 1;
        int maxZ = frame[3] == 0 ? frame[2] : frame[2] + 2;
        revision++;
        recordBulkChangedRegion(minX, frame[1] + 1, minZ, maxX, frame[1] + 3, maxZ);
        return true;
    }

    private int[] findAetherPortalFrame(int x, int y, int z) {
        for (int axis = 0; axis < 2; axis++) {
            int first = axis == 0 ? x - 3 : z - 3, last = axis == 0 ? x : z;
            for (int u0 = first; u0 <= last; u0++) for (int y0 = y - 4; y0 <= y; y0++) {
                int bx = axis == 0 ? u0 : x, bz = axis == 0 ? z : u0;
                if (y0 <= 0 || y0 + 4 >= HEIGHT) continue;
                boolean valid = true;
                for (int v = 0; v <= 4 && valid; v++) for (int u = 0; u <= 3; u++) {
                    int px = axis == 0 ? bx + u : bx, pz = axis == 0 ? bz : bz + u;
                    byte id = get(px, y0 + v, pz);
                    boolean edge = v == 0 || v == 4 || u == 0 || u == 3;
                    if (edge) {
                        boolean corner = (u == 0 || u == 3) && (v == 0 || v == 4);
                        if ((!corner && id != Block.GLOWSTONE) ||
                                (corner && id != Block.GLOWSTONE && !Block.replaceable(id))) { valid = false; break; }
                    } else if (id != Block.AIR && id != Block.PORTAL) { valid = false; break; }
                }
                if (valid) return new int[] { bx, y0, bz, axis };
            }
        }
        return null;
    }


    int[] findAetherPortalNear(int x, int z) {
        for (int radius = 0; radius <= 8; radius++) {
            for (int dz = -radius; dz <= radius; dz++) for (int dx = -radius; dx <= radius; dx++) {
                if (radius > 0 && Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
                for (int y = 1; y < HEIGHT - 1; y++) {
                    int px = x + dx, pz = z + dz;
                    if (get(px, y, pz) != Block.GLOWSTONE) continue;
                    int[] frame = findAetherPortalFrame(px, y, pz);
                    if (frame != null) return frame;
                }
            }
        }
        return null;
    }

    /** Creates a linked Glowstone portal on nearby safe ground when a saved link is unavailable. */
    int[] createAetherPortalNear(int x, int z) {
        for (int radius = 0; radius <= 4; radius++) {
            for (int dz = -radius; dz <= radius; dz++) for (int dx = -radius; dx <= radius; dx++) {
                if (radius > 0 && Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
                int bx = x + dx, bz = z + dz;
                if (bx < 2 || bz < 2 || bx > WIDTH - 6 || bz > DEPTH - 6) continue;
                int by = surfaceY(bx + 1, bz) + 1;
                if (by <= 0 || by > HEIGHT - 6) continue;
                boolean clear = true;
                for (int v = 0; v <= 4 && clear; v++) for (int u = 0; u <= 3; u++) {
                    int px = bx + u, py = by + v;
                    byte id = get(px, py, bz);
                    boolean corner = (u == 0 || u == 3) && (v == 0 || v == 4);
                    if (corner) continue;
                    if (!Block.replaceable(id)) { clear = false; break; }
                }
                if (!clear) continue;
                for (int v = 0; v <= 4 && clear; v++) for (int u = 0; u <= 3; u++) {
                    boolean edge = v == 0 || v == 4 || u == 0 || u == 3;
                    if ((u == 0 || u == 3) && (v == 0 || v == 4)) continue;
                    byte desired = edge ? Block.GLOWSTONE : Block.AIR;
                    if (get(bx + u, by + v, bz) != desired &&
                            !set(bx + u, by + v, bz, desired) &&
                            get(bx + u, by + v, bz) != desired) { clear = false; break; }
                }
                if (clear && activateAetherPortalAtGlowstone(bx + 1, by, bz))
                    return new int[] { bx, by, bz, 0 };
            }
        }
        return null;
    }

    int[] createAetherPortalAtSpawn() {
        if (dimensionId != DIM_AETHER) return null;
        int centerX = WIDTH / 2, centerZ = DEPTH / 2;
        int bx = centerX - 2, bz = centerZ - 2;
        // Keep the arrival pad at the Aether's designed central-island level.
        // Do not derive the spawn height from the player's old coordinates or
        // from a possibly damaged/empty column in a legacy Aether save.
        int floorY = 35;
        if (floorY < 2) floorY = 2;
        if (floorY > HEIGHT - 7) floorY = HEIGHT - 7;

        // The portal must stand on a dependable landing pad, not merely use
        // the height of one island column. Flatten and reinforce the complete
        // 7x7 arrival area at one shared floor level.
        for (int z = centerZ - 3; z <= centerZ + 3; z++) {
            for (int x = centerX - 3; x <= centerX + 3; x++) {
                if (!set(x, floorY, z, Block.STONE) &&
                        get(x, floorY, z) != Block.STONE) return null;
                for (int y = floorY + 1; y <= floorY + 5; y++) {
                    if (get(x, y, z) != Block.AIR &&
                            !set(x, y, z, Block.AIR) && get(x, y, z) != Block.AIR)
                        return null;
                }
            }
        }

        int by = floorY + 1;
        for (int v = 0; v <= 4; v++) for (int u = 0; u <= 3; u++) {
            boolean edge = v == 0 || v == 4 || u == 0 || u == 3;
            if ((u == 0 || u == 3) && (v == 0 || v == 4)) continue;
            byte desired = edge ? Block.GLOWSTONE : Block.AIR;
            if (get(bx + u, by + v, bz) != desired &&
                    !set(bx + u, by + v, bz, desired) &&
                    get(bx + u, by + v, bz) != desired) return null;
        }
        if (!activateAetherPortalAtGlowstone(bx + 1, by, bz)) return null;
        return new int[] { bx, by, bz, 0 };
    }

    int portalAxisAt(int x, int y, int z) {
        if (get(x - 1, y, z) == Block.PORTAL || get(x + 1, y, z) == Block.PORTAL) return 0;
        if (get(x, y, z - 1) == Block.PORTAL || get(x, y, z + 1) == Block.PORTAL) return 1;
        return 0;
    }

    int portalTypeAt(float px, float py, float pz) {
        int minX = floorBlock(px - 0.31f), maxX = floorBlock(px + 0.31f);
        int minY = floorBlock(py) - 1, maxY = floorBlock(py + 1.8f);
        int minZ = floorBlock(pz - 0.31f), maxZ = floorBlock(pz + 0.31f);
        int ordinaryType = -1;
        // An Aether portal must win even if another portal block also overlaps
        // the player's collision box. Do not return the first portal encountered.
        for (int y = minY; y <= maxY; y++)
            for (int z = minZ; z <= maxZ; z++)
                for (int x = minX; x <= maxX; x++)
                    if (get(x, y, z) == Block.PORTAL) {
                        int metadata = metadataAt(x, y, z);
                        // Portals inside the Aether are always its return portal.
                        // Do this before the lower-segment test: Aether portals
                        // must not be mistaken for ordinary Nether portals.
                        if (dimensionId == DIM_AETHER || (metadata & 4) != 0 ||
                                isAetherPortalBlock(x, y, z)) return 2;
                        if (y < floorBlock(py) && (metadata & 2) == 0) continue;
                        if (ordinaryType < 0) ordinaryType = metadata & 1;
                    }
        return ordinaryType < 0 ? 0 : ordinaryType;
    }

    /** Detects Aether portals from their Glowstone frame even if saved metadata was lost. */
    private boolean isAetherPortalBlock(int x, int y, int z) {
        for (int dy = -1; dy <= 1; dy++)
            for (int dz = -1; dz <= 1; dz++)
                for (int dx = -1; dx <= 1; dx++) {
                    int gx = x + dx, gy = y + dy, gz = z + dz;
                    if (get(gx, gy, gz) == Block.GLOWSTONE &&
                            findAetherPortalFrame(gx, gy, gz) != null) return true;
                }
        return false;
    }

    void setPortalTypeAtFrame(int[] frame, int type) {
        if (frame == null) return;
        boolean changed = false;
        for (int v = 1; v <= 3; v++) for (int u = 1; u <= 2; u++) {
            int px = frame[3] == 0 ? frame[0] + u : frame[0];
            int pz = frame[3] == 0 ? frame[2] : frame[2] + u;
            if (get(px, frame[1] + v, pz) == Block.PORTAL &&
                    metadataAt(px, frame[1] + v, pz) != type) {
                setMetadata(px, frame[1] + v, pz, type);
                changedX = px; changedY = frame[1] + v; changedZ = pz;
                changedOldId = Block.PORTAL;
                changed = true;
            }
        }
        if (changed) {
            revision++;
            int minX = frame[3] == 0 ? frame[0] + 1 : frame[0];
            int maxX = frame[3] == 0 ? frame[0] + 2 : frame[0];
            int minZ = frame[3] == 0 ? frame[2] : frame[2] + 1;
            int maxZ = frame[3] == 0 ? frame[2] : frame[2] + 2;
            recordBulkChangedRegion(minX, frame[1] + 1, minZ,
                    maxX, frame[1] + 3, maxZ);
        }
    }

    void setEndPortalFrameFacing(int x, int y, int z, int facing) {
        if (get(x, y, z) != Block.END_PORTAL_FRAME) return;
        int next = facing & 3;
        if ((metadataAt(x, y, z) & 3) == next) return;
        setMetadata(x, y, z, next);
        changedOldId = Block.END_PORTAL_FRAME;
        changedX = x; changedY = y; changedZ = z;
        revision++;
    }

    /** Adds a bounded multi-block edit to the renderer's local dirty region. */
    private void recordBulkChangedRegion(int minX, int minY, int minZ,
            int maxX, int maxY, int maxZ) {
        if (!bulkChangedPending) {
            bulkChangedMinX = minX; bulkChangedMinY = minY; bulkChangedMinZ = minZ;
            bulkChangedMaxX = maxX; bulkChangedMaxY = maxY; bulkChangedMaxZ = maxZ;
        } else {
            if (minX < bulkChangedMinX) bulkChangedMinX = minX;
            if (minY < bulkChangedMinY) bulkChangedMinY = minY;
            if (minZ < bulkChangedMinZ) bulkChangedMinZ = minZ;
            if (maxX > bulkChangedMaxX) bulkChangedMaxX = maxX;
            if (maxY > bulkChangedMaxY) bulkChangedMaxY = maxY;
            if (maxZ > bulkChangedMaxZ) bulkChangedMaxZ = maxZ;
        }
        bulkChangedPending = true;
    }

    boolean insertEndPortalEye(int x, int y, int z) {
        if (get(x, y, z) != Block.END_PORTAL_FRAME) return false;
        int meta = metadataAt(x, y, z);
        if ((meta & 4) != 0) return false;
        setMetadata(x, y, z, meta | 4);
        changedOldId = Block.END_PORTAL_FRAME;
        changedX = x; changedY = y; changedZ = z;
        revision++;
        int[] ring = findEndPortalRing(x, y, z);
        if (ring != null) {
            // Normalize every frame to face the portal. Placement yaw conventions
            // can differ between controls/camera modes, so activation is based on
            // the complete 5x5 ring and all twelve eyes, not fragile facing bits.
            for (int u = 1; u <= 3; u++) {
                normalizeEndFrameFacing(ring[0] + u, ring[1], ring[2], 3);
                normalizeEndFrameFacing(ring[0] + u, ring[1], ring[2] + 4, 1);
                normalizeEndFrameFacing(ring[0], ring[1], ring[2] + u, 2);
                normalizeEndFrameFacing(ring[0] + 4, ring[1], ring[2] + u, 0);
            }
            for (int u = 1; u <= 3; u++) for (int v = 1; v <= 3; v++) {
                int px = ring[0] + u, pz = ring[2] + v;
                set(px, ring[1], pz, Block.END_PORTAL);
                setMetadata(px, ring[1], pz, 3);
            }
            // The 5x5 bound covers the frame metadata and all nine portal cells.
            recordBulkChangedRegion(ring[0], ring[1], ring[2],
                    ring[0] + 4, ring[1], ring[2] + 4);
        }
        return true;
    }

    private int[] findEndPortalRing(int x, int y, int z) {
        for (int ox = x - 4; ox <= x; ox++) for (int oz = z - 4; oz <= z; oz++) {
            if (isEndPortalRing(ox, y, oz)) return new int[] { ox, y, oz };
        }
        return null;
    }

    private boolean isEndPortalRing(int ox, int y, int oz) {
        if (y <= 0 || y >= HEIGHT) return false;
        for (int u = 1; u <= 3; u++) {
            if (!isEyedEndFrame(ox + u, y, oz) ||
                    !isEyedEndFrame(ox + u, y, oz + 4)) return false;
            if (!isEyedEndFrame(ox, y, oz + u) ||
                    !isEyedEndFrame(ox + 4, y, oz + u)) return false;
        }
        return true;
    }

    private boolean isEyedEndFrame(int x, int y, int z) {
        return get(x, y, z) == Block.END_PORTAL_FRAME &&
                (metadataAt(x, y, z) & 4) != 0;
    }

    private void normalizeEndFrameFacing(int x, int y, int z, int facing) {
        int metadata = metadataAt(x, y, z);
        if (get(x, y, z) == Block.END_PORTAL_FRAME && (metadata & 3) != facing)
            setMetadata(x, y, z, (metadata & 4) | (facing & 3));
    }

    boolean activateEndPortalAtWool(int x, int y, int z) { return false; }

    boolean isEndExitPortalActive() {
        if (dimensionId != DIM_END) return false;
        int x0 = InfdevTerrain.endExitX() + 1;
        int z0 = InfdevTerrain.endExitZ() + 1;
        int y = InfdevTerrain.endExitBaseY(this);
        for (int z = z0; z < z0 + 3; z++)
            for (int x = x0; x < x0 + 3; x++)
                if ((x != VoxelWorld.WIDTH / 2 || z != VoxelWorld.DEPTH / 2) &&
                        get(x, y, z) == Block.END_PORTAL) return true;
        return false;
    }

    boolean activateEndExitPortal() {
        if (dimensionId != DIM_END || isEndExitPortalActive()) return false;
        int x0 = InfdevTerrain.endExitX() + 1;
        int z0 = InfdevTerrain.endExitZ() + 1;
        int y = InfdevTerrain.endExitBaseY(this);
        for (int z = z0; z < z0 + 3; z++)
            for (int x = x0; x < x0 + 3; x++)
                set(x, y, z, x == VoxelWorld.WIDTH / 2 && z == VoxelWorld.DEPTH / 2 ?
                        Block.BEDROCK : Block.END_PORTAL);
        recordBulkChangedRegion(x0, y, z0, x0 + 2, y, z0 + 2);
        return true;
    }

    boolean deactivateEndExitPortal() {
        if (dimensionId != DIM_END || !isEndExitPortalActive()) return false;
        int x0 = InfdevTerrain.endExitX() + 1;
        int z0 = InfdevTerrain.endExitZ() + 1;
        int y = InfdevTerrain.endExitBaseY(this);
        for (int z = z0; z < z0 + 3; z++)
            for (int x = x0; x < x0 + 3; x++)
                set(x, y, z, Block.BEDROCK);
        recordBulkChangedRegion(x0, y, z0, x0 + 2, y, z0 + 2);
        return true;
    }

    boolean endCrystalAlive(int crystal) {
        if (crystal < 0 || crystal >= InfdevTerrain.endPillarCount()) return false;
        // Invisible per-crystal flag in unused metadata on the End's bedrock floor.
        return (metadataAt(crystal + 1, 0, 0) & 1) == 0;
    }

    int remainingEndCrystals() {
        int remaining = 0;
        for (int i = 0; i < InfdevTerrain.endPillarCount(); i++)
            if (endCrystalAlive(i)) remaining++;
        return remaining;
    }

    boolean destroyEndCrystal(int crystal) {
        if (dimensionId != DIM_END || !endCrystalAlive(crystal)) return false;
        int x = crystal + 1;
        setMetadata(x, 0, 0, metadataAt(x, 0, 0) | 1);
        revision++;
        return true;
    }

    void igniteExplosionFire(float centerX, float centerZ, float radius) {
        if (dimensionId != DIM_END) return;
        int minX = floorBlock(centerX - radius), maxX = floorBlock(centerX + radius);
        int minZ = floorBlock(centerZ - radius), maxZ = floorBlock(centerZ + radius);
        int fires = 0;
        float radiusSquared = radius * radius;
        for (int z = minZ; z <= maxZ && fires < 7; z++) {
            for (int x = minX; x <= maxX && fires < 7; x++) {
                float dx = x + 0.5f - centerX, dz = z + 0.5f - centerZ;
                if (dx * dx + dz * dz > radiusSquared || randomFloat() > 0.62f) continue;
                int groundY = surfaceY(x, z), fireY = groundY + 1;
                if (groundY <= 0 || fireY >= HEIGHT ||
                        !Block.solid(get(x, groundY, z)) || get(x, fireY, z) != Block.AIR)
                    continue;
                if (set(x, fireY, z, Block.FIRE)) fires++;
            }
        }
    }

    boolean touchesPortal(float px, float py, float pz) {
        int minX = floorBlock(px - 0.31f), maxX = floorBlock(px + 0.31f);
        int minY = floorBlock(py) - 1, maxY = floorBlock(py + 1.8f);
        int minZ = floorBlock(pz - 0.31f), maxZ = floorBlock(pz + 0.31f);
        for (int y = minY; y <= maxY; y++)
            for (int z = minZ; z <= maxZ; z++)
                for (int x = minX; x <= maxX; x++) {
                    if (get(x, y, z) != Block.PORTAL) continue;
                    int metadata = metadataAt(x, y, z);
                    // Aether portal detection is independent of which vertical
                    // segment overlaps the player's feet, and survives lost
                    // metadata by checking the surrounding Glowstone frame.
                    if (dimensionId == DIM_AETHER || (metadata & 2) != 0 ||
                            (metadata & 4) != 0 || isAetherPortalBlock(x, y, z))
                        return true;
                    if (y >= floorBlock(py)) return true;
                }
        return false;
    }

    /** The End portal is a horizontal, dedicated block and activates on contact. */
    boolean touchesEndPortal(float px, float py, float pz) {
        int minX = floorBlock(px - 0.31f), maxX = floorBlock(px + 0.31f);
        int minY = floorBlock(py) - 1, maxY = floorBlock(py + 1.8f);
        int minZ = floorBlock(pz - 0.31f), maxZ = floorBlock(pz + 0.31f);
        for (int y = minY; y <= maxY; y++)
            for (int z = minZ; z <= maxZ; z++)
                for (int x = minX; x <= maxX; x++)
                    if (get(x, y, z) == Block.END_PORTAL) return true;
        return false;
    }

    int[] portalFrameAt(int x, int y, int z) {
        if (get(x, y, z) != Block.PORTAL) return null;
        for (int axis = 0; axis < 2; axis++) {
            for (int u = 1; u <= 2; u++) {
                int bx = axis == 0 ? x - u : x;
                int bz = axis == 0 ? z : z - u;
                for (int v = 1; v <= 3; v++) {
                    int by = y - v;
                    if (matchesPortalFrame(bx, by, bz, axis))
                        return new int[] { bx, by, bz, axis };
                }
            }
        }
        return null;
    }

    int[] findPortalNear(int x, int z) {
        for (int radius = 0; radius <= 8; radius++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    if (radius > 0 && Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
                    for (int y = 1; y < HEIGHT - 1; y++) {
                        int[] frame = portalFrameAt(x + dx, y, z + dz);
                        if (frame != null) return frame;
                    }
                }
            }
        }
        return null;
    }

    int[] createPortalAt(int baseX, int baseY, int baseZ, int axis) {
        if (axis != 0 && axis != 1) return null;
        // The terrain height can differ between the four columns of a portal.
        // A portal placed one block above only its center column can intersect
        // a neighboring hill/wall and fail halfway through construction. Try
        // the requested site first, then nearby sites using the highest ground
        // under the whole frame.
        for (int radius = 0; radius <= 4; radius++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    if (radius > 0 && Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
                    int bx = baseX + dx, bz = baseZ + dz;
                    int candidateY = radius == 0 ? baseY : -1;
                    if (candidateY <= 0) {
                        int highest = 0;
                        for (int u = 0; u < 4; u++) {
                            int x = axis == 0 ? bx + u : bx;
                            int z = axis == 0 ? bz : bz + u;
                            int ground = surfaceY(x, z);
                            if (ground > highest) highest = ground;
                        }
                        candidateY = highest + 1;
                    }
                    if (candidateY <= 0 || candidateY + 4 >= HEIGHT) continue;
                    if (!canPlacePortalFrame(bx, candidateY, bz, axis)) continue;
                    for (int v = 0; v <= 4; v++) {
                        for (int u = 0; u <= 3; u++) {
                            boolean frameBlock = v == 0 || v == 4 || u == 0 || u == 3;
                            int x = axis == 0 ? bx + u : bx;
                            int z = axis == 0 ? bz : bz + u;
                            if (frameBlock) {
                                if (get(x, candidateY + v, z) != Block.WOOL ||
                                        woolColor(x, candidateY + v, z) != WoolColors.BLACK) {
                                    if (!setWool(x, candidateY + v, z, WoolColors.BLACK)) return null;
                                }
                            } else if (!set(x, candidateY + v, z, Block.PORTAL) &&
                                    get(x, candidateY + v, z) != Block.PORTAL) return null;
                        }
                    }
                    // The generated 4x5 frame and its 2x3 portal occupy one
                    // small region; only resident sectors intersecting it need
                    // rebuilding, even when the structure crosses a chunk edge.
                    recordBulkChangedRegion(bx, candidateY, bz,
                            bx + (axis == 0 ? 3 : 0), candidateY + 4,
                            bz + (axis == 0 ? 0 : 3));
                    return new int[] { bx, candidateY, bz, axis };
                }
            }
        }
        return null;
    }

    private boolean canPlacePortalFrame(int bx, int by, int bz, int axis) {
        for (int v = 0; v <= 4; v++) {
            for (int u = 0; u <= 3; u++) {
                int x = axis == 0 ? bx + u : bx;
                int z = axis == 0 ? bz : bz + u;
                byte id = get(x, by + v, z);
                boolean frameBlock = v == 0 || v == 4 || u == 0 || u == 3;
                if (frameBlock) {
                    if (id == Block.WOOL && woolColor(x, by + v, z) == WoolColors.BLACK) continue;
                    if (!Block.replaceable(id)) return false;
                } else if (id != Block.AIR && id != Block.PORTAL) return false;
            }
        }
        return true;
    }

    private int[] findPortalFrameForWool(int x, int y, int z) {
        for (int axis = 0; axis < 2; axis++) {
            int firstU = axis == 0 ? x - 3 : z - 3;
            int lastU = axis == 0 ? x : z;
            for (int baseU = firstU; baseU <= lastU; baseU++) {
                for (int baseY = y - 4; baseY <= y; baseY++) {
                    int bx = axis == 0 ? baseU : x;
                    int bz = axis == 0 ? z : baseU;
                    if (baseY <= 0 || baseY + 4 >= HEIGHT) continue;
                    if (matchesPortalFrame(bx, baseY, bz, axis))
                        return new int[] { bx, baseY, bz, axis };
                }
            }
        }
        return null;
    }

    private boolean matchesPortalFrame(int bx, int by, int bz, int axis) {
        if (by <= 0 || by + 4 >= HEIGHT) return false;
        for (int v = 0; v <= 4; v++) {
            for (int u = 0; u <= 3; u++) {
                int x = axis == 0 ? bx + u : bx;
                int z = axis == 0 ? bz : bz + u;
                byte id = get(x, by + v, z);
                if (v == 0 || v == 4 || u == 0 || u == 3) {
                    boolean corner = (u == 0 || u == 3) && (v == 0 || v == 4);
                    if (id == Block.WOOL) {
                        if (woolColor(x, by + v, z) != WoolColors.BLACK) return false;
                    } else if (!corner || !Block.replaceable(id)) return false;
                } else if (id != Block.AIR && id != Block.PORTAL) return false;
            }
        }
        return true;
    }

    int surfaceY(int x, int z) {
        if (nether) return economicMode ? InfdevTerrain.economicNetherFloorHeight(seed, x, z) :
            InfdevTerrain.netherFloorHeight(seed, x, z);
        for (int y = HEIGHT - 1; y >= 0; y--) {
            if (get(x, y, z) != Block.AIR && !Block.isFluid(get(x, y, z))) return y;
        }
        return SEA_LEVEL;
    }

    void save() {
        RecordStore store = null;
        try {
            String storeName = saveStoreName == null ? "mecraft-save" : saveStoreName;
            store = RecordStore.openRecordStore(storeName, true);
            if (store.getNumRecords() == 0) store.addRecord(new byte[0], 0, 0);
            ByteArrayOutputStream infoBytes = new ByteArrayOutputStream(40);
            DataOutputStream info = new DataOutputStream(infoBytes);
            info.writeInt(0x4D434249); // MCBI: compact world-list metadata
            info.writeByte(mode);
            info.writeUTF(worldName == null ? "Mundo" : worldName);
            info.writeByte(difficulty);
            info.flush();
            byte[] infoData = infoBytes.toByteArray();
            if (store.getNumRecords() < 2) store.addRecord(infoData, 0, infoData.length);
            else store.setRecord(2, infoData, 0, infoData.length);

            int oldGeneration = editGeneration;
            int generation = oldGeneration + 1;
            int pageCount = (editCount + INFDEV_EDITS_PER_PAGE - 1) / INFDEV_EDITS_PER_PAGE;
            for (int page = 0; page < pageCount; page++) {
                int start = page * INFDEV_EDITS_PER_PAGE;
                int count = editCount - start;
                if (count > INFDEV_EDITS_PER_PAGE) count = INFDEV_EDITS_PER_PAGE;
                ByteArrayOutputStream pageBytes = new ByteArrayOutputStream(16 + count * 12);
                DataOutputStream pageOut = new DataOutputStream(pageBytes);
                pageOut.writeInt(INFDEV_EDIT_PAGE_MAGIC_V3);
                pageOut.writeInt(generation);
                pageOut.writeInt(page);
                pageOut.writeInt(pageCount);
                pageOut.writeShort(count);
                for (int i = start; i < start + count; i++) writeEdit(pageOut, i);
                pageOut.flush();
                byte[] pageData = pageBytes.toByteArray();
                store.addRecord(pageData, 0, pageData.length);
            }

            ByteArrayOutputStream bytes = new ByteArrayOutputStream(blocks.length * 2 + 64);
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(DIMENSION_ID_WORLD_SAVE_MAGIC);
            out.writeByte(HEIGHT);
            out.writeByte(worldSize);
            out.writeByte(worldType);
            out.writeByte(difficulty);
            out.writeByte(noiseVersion);
            out.writeInt(seed);
            out.writeByte(mode);
            out.writeUTF(worldName == null ? "Mundo" : worldName);
            out.writeByte(dimensionId);
            out.writeByte(selectedSlot);
            out.writeShort(inventory.length);
            for (int i = 0; i < inventory.length; i++) out.writeByte(inventory[i]);
            for (int i = 0; i < hotbar.length; i++) out.writeByte(hotbar[i]);
            for (int i = 0; i < itemDamage.length; i++) out.writeShort(itemDamage[i]);
            out.writeFloat(playerX);
            out.writeFloat(playerY);
            out.writeFloat(playerZ);
            out.writeFloat(yaw);
            out.writeByte(health);
            out.writeShort(dayTime);
            out.write(blocks);
            out.write(waterLevels);
            out.writeInt(INFDEV_EDIT_MAGIC);
            out.writeShort(0); // Edits live in bounded RMS pages below.
            out.writeInt(INFDEV_EDIT_POINTER_MAGIC);
            out.writeInt(generation);
            out.writeInt(pageCount);
            out.flush();
            byte[] data = bytes.toByteArray();
            store.setRecord(1, data, 0, data.length);
            editGeneration = generation;
            deleteOldEditPages(store, generation);
            saveDimensionStores(storeName);
        } catch (Exception ignored) {
            // A failed save must not terminate play on devices with tiny RMS limits.
        } catch (OutOfMemoryError ignored) {
            // Keep the game alive if RMS serialization cannot allocate its temporary buffer.
        } finally {
            if (store != null) {
                try { store.closeRecordStore(); } catch (RecordStoreException ignored) { }
            }
        }
    }

    private void saveDimensionStores(String storeName) {
        dimensionBlocks[dimensionId] = blocks; dimensionWaterLevels[dimensionId] = waterLevels;
        for (int dimension = 0; dimension < DIMENSION_COUNT; dimension++) {
            if (dimension == dimensionId || dimensionBlocks[dimension] == null || dimensionWaterLevels[dimension] == null) continue;
            saveDimensionStore(storeName, dimension, dimensionBlocks[dimension],
                    dimensionWaterLevels[dimension]);
        }
    }

    private static boolean saveDimensionStore(String storeName, int dimension,
            byte[] dimensionBlocks, byte[] dimensionWaterLevels) {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(storeName + "-d" + dimension, true);
            RecordEnumeration old = rs.enumerateRecords(null, null, false);
            int[] ids = new int[rs.getNumRecords()]; int n = 0;
            while (old.hasNextElement()) ids[n++] = old.nextRecordId();
            old.destroy(); for (int i = 0; i < n; i++) rs.deleteRecord(ids[i]);
            int total = BLOCK_COUNT * 2, pages = (total + DIMENSION_PAGE_BYTES - 1) / DIMENSION_PAGE_BYTES;
            ByteArrayOutputStream hb = new ByteArrayOutputStream(12); DataOutputStream h = new DataOutputStream(hb);
            h.writeInt(DIMENSION_SAVE_MAGIC_V2); h.writeByte(dimension); h.writeInt(total); h.writeShort(pages); h.flush();
            byte[] hd = hb.toByteArray(); rs.addRecord(hd, 0, hd.length);
            for (int page = 0; page < pages; page++) {
                int offset = page * DIMENSION_PAGE_BYTES, length = Math.min(DIMENSION_PAGE_BYTES, total - offset);
                ByteArrayOutputStream pb = new ByteArrayOutputStream(length + 8); DataOutputStream po = new DataOutputStream(pb);
                po.writeInt(DIMENSION_PAGE_MAGIC); po.writeShort(page); po.writeShort(length);
                for (int k = 0; k < length; k++) { int at = offset + k; po.writeByte(at < BLOCK_COUNT ? dimensionBlocks[at] : dimensionWaterLevels[at - BLOCK_COUNT]); }
                po.flush(); byte[] pd = pb.toByteArray(); rs.addRecord(pd, 0, pd.length);
            }
            return true;
        } catch (Exception ignored) { return false; }
        catch (OutOfMemoryError ignored) { return false; }
        finally { if (rs != null) try { rs.closeRecordStore(); } catch (RecordStoreException ignored) { } }
    }

    private static boolean loadDimensionStore(String storeName, int dimension,
            VoxelWorld world) {
        RecordStore rs = null;
        try {
            rs = RecordStore.openRecordStore(storeName + "-d" + dimension, false);
            if (rs.getNumRecords() < 2) return false;
            byte[] header = null;
            RecordEnumeration headers = rs.enumerateRecords(null, null, false);
            try {
                while (headers.hasNextElement()) {
                    byte[] candidate = rs.getRecord(headers.nextRecordId());
                    if (candidate.length >= 11 &&
                            new DataInputStream(new ByteArrayInputStream(candidate)).readInt() == DIMENSION_SAVE_MAGIC_V2) {
                        header = candidate;
                        break;
                    }
                }
            } finally { headers.destroy(); }
            if (header == null) return false;
            DataInputStream h = new DataInputStream(new ByteArrayInputStream(header));
            if (h.readInt() != DIMENSION_SAVE_MAGIC_V2 || h.readUnsignedByte() != dimension) return false;
            int total = h.readInt(), pages = h.readUnsignedShort();
            if (total != BLOCK_COUNT * 2 || pages != (total + DIMENSION_PAGE_BYTES - 1) / DIMENSION_PAGE_BYTES ||
                    rs.getNumRecords() != pages + 1) return false;
            byte[] raw = new byte[total];
            boolean[] loaded = new boolean[pages];
            RecordEnumeration records = rs.enumerateRecords(null, null, false);
            try {
                while (records.hasNextElement()) {
                    byte[] data = rs.getRecord(records.nextRecordId());
                    if (data.length < 8) continue;
                    DataInputStream page = new DataInputStream(new ByteArrayInputStream(data));
                    if (page.readInt() != DIMENSION_PAGE_MAGIC) continue;
                    int number = page.readUnsignedShort(), length = page.readUnsignedShort();
                    if (number >= pages || loaded[number] ||
                            length != Math.min(DIMENSION_PAGE_BYTES, total - number * DIMENSION_PAGE_BYTES) ||
                            page.available() != length) continue;
                    page.readFully(raw, number * DIMENSION_PAGE_BYTES, length);
                    loaded[number] = true;
                }
            } finally { records.destroy(); }
            for (int i = 0; i < pages; i++) if (!loaded[i]) return false;
            byte[] db = new byte[BLOCK_COUNT], dw = new byte[BLOCK_COUNT];
            System.arraycopy(raw, 0, db, 0, BLOCK_COUNT);
            System.arraycopy(raw, BLOCK_COUNT, dw, 0, BLOCK_COUNT);
            if (dimension == DIM_NETHER)
                for (int i = 0; i < db.length; i++)
                    if (db[i] == Block.WATER) db[i] = Block.LAVA;
            world.dimensionBlocks[dimension] = db;
            world.dimensionWaterLevels[dimension] = dw;
            return true;
        } catch (Exception ignored) { return false; }
        catch (OutOfMemoryError ignored) { return false; }
        finally { if (rs != null) try { rs.closeRecordStore(); } catch (RecordStoreException ignored) { } }
    }

    private static void loadOtherDimension(String storeName, VoxelWorld world) {
        RecordStore dimStore = null;
        try {
            dimStore = RecordStore.openRecordStore(storeName + "-dim", false);
            if (dimStore.getNumRecords() == 0) return;
            byte[] data = null;
            RecordEnumeration headers = dimStore.enumerateRecords(null, null, false);
            try {
                while (headers.hasNextElement()) {
                    byte[] candidate = dimStore.getRecord(headers.nextRecordId());
                    if (candidate.length >= 11 &&
                        new DataInputStream(new ByteArrayInputStream(candidate)).readInt() == DIMENSION_STORE_MAGIC) {
                        data = candidate;
                        break;
                    }
                }
            } finally {
                headers.destroy();
            }
            if (data == null) return;
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            if (in.readInt() != DIMENSION_STORE_MAGIC) return;
            boolean otherNether = in.readBoolean();
            int totalBytes = in.readInt();
            int pageCount = in.readUnsignedShort();
            int savedHeight = totalBytes / (WIDTH * DEPTH * 2);
            int oldBlockCount = WIDTH * DEPTH * savedHeight;
            if (otherNether == world.nether || savedHeight < 8 || savedHeight > HEIGHT ||
                totalBytes != oldBlockCount * 2 ||
                pageCount != (totalBytes + DIMENSION_PAGE_BYTES - 1) / DIMENSION_PAGE_BYTES ||
                dimStore.getNumRecords() != pageCount + 1) return;
            byte[] savedBlocks = new byte[oldBlockCount];
            byte[] savedWater = new byte[oldBlockCount];
            boolean[] loaded = new boolean[pageCount];
            RecordEnumeration pages = dimStore.enumerateRecords(null, null, false);
            try {
                while (pages.hasNextElement()) {
                    int id = pages.nextRecordId();
                    byte[] pageData = dimStore.getRecord(id);
                    DataInputStream pageIn = new DataInputStream(new ByteArrayInputStream(pageData));
                    int pageMagic = pageIn.readInt();
                    if (pageMagic != DIMENSION_PAGE_MAGIC) continue;
                    int page = pageIn.readUnsignedShort();
                    int length = pageIn.readUnsignedShort();
                    int offset = page * DIMENSION_PAGE_BYTES;
                    if (page < 0 || page >= pageCount || loaded[page] ||
                        length != Math.min(DIMENSION_PAGE_BYTES, totalBytes - offset) ||
                        pageIn.available() != length) return;
                    for (int i = 0; i < length; i++) {
                        int target = offset + i;
                        byte value = pageIn.readByte();
                        if (target < oldBlockCount) savedBlocks[target] = value;
                        else savedWater[target - oldBlockCount] = value;
                    }
                    loaded[page] = true;
                }
            } finally {
                pages.destroy();
            }
            for (int i = 0; i < loaded.length; i++) if (!loaded[i]) return;
            byte[] otherBlocks = new byte[BLOCK_COUNT];
            byte[] otherWater = new byte[BLOCK_COUNT];
            int shift = otherNether ? 0 : HEIGHT - savedHeight;
            expandSavedHeight(savedBlocks, savedWater, savedHeight, shift, otherBlocks, otherWater);
            int otherId = otherNether ? DIM_NETHER : DIM_OVERWORLD;
            world.dimensionBlocks[otherId] = otherBlocks; world.dimensionWaterLevels[otherId] = otherWater;
            world.otherDimensionIsNether = otherNether; world.otherDimensionBlocks = otherBlocks; world.otherDimensionWaterLevels = otherWater;
            if (otherNether) {
                for (int i = 0; i < otherBlocks.length; i++)
                    if (otherBlocks[i] == Block.WATER) otherBlocks[i] = Block.LAVA;
            }
        } catch (Exception ignored) {
        } finally {
            if (dimStore != null) try { dimStore.closeRecordStore(); } catch (RecordStoreException ignored) { }
        }
    }

    private static void loadDimensionStores(String storeName, VoxelWorld world) {
        for (int dimension = 0; dimension < DIMENSION_COUNT; dimension++) {
            if (dimension == world.dimensionId) continue;
            RecordStore rs = null;
            try {
                rs = RecordStore.openRecordStore(storeName + "-d" + dimension, false);
                if (rs.getNumRecords() < 2) continue;
                byte[] hd = null; RecordEnumeration headers = rs.enumerateRecords(null, null, false);
                try { while (headers.hasNextElement()) { byte[] c = rs.getRecord(headers.nextRecordId()); if (c.length >= 11 && new DataInputStream(new ByteArrayInputStream(c)).readInt() == DIMENSION_SAVE_MAGIC_V2) { hd = c; break; } } }
                finally { headers.destroy(); }
                if (hd == null) continue;
                DataInputStream h = new DataInputStream(new ByteArrayInputStream(hd));
                if (h.readInt() != DIMENSION_SAVE_MAGIC_V2 || h.readUnsignedByte() != dimension) continue;
                int total = h.readInt(), pages = h.readUnsignedShort();
                if (total != BLOCK_COUNT * 2 || pages != (total + DIMENSION_PAGE_BYTES - 1) / DIMENSION_PAGE_BYTES || rs.getNumRecords() != pages + 1) continue;
                byte[] raw = new byte[total]; boolean[] loaded = new boolean[pages];
                RecordEnumeration en = rs.enumerateRecords(null, null, false);
                try { while (en.hasNextElement()) {
                    byte[] pd = rs.getRecord(en.nextRecordId()); DataInputStream pi = new DataInputStream(new ByteArrayInputStream(pd));
                    if (pi.readInt() != DIMENSION_PAGE_MAGIC) continue;
                    int page = pi.readUnsignedShort(), len = pi.readUnsignedShort();
                    if (page >= pages || loaded[page] || len != Math.min(DIMENSION_PAGE_BYTES, total - page * DIMENSION_PAGE_BYTES) || pi.available() != len) continue;
                    pi.readFully(raw, page * DIMENSION_PAGE_BYTES, len); loaded[page] = true;
                } } finally { en.destroy(); }
                boolean complete = true; for (int n = 0; n < pages; n++) if (!loaded[n]) { complete = false; break; }
                if (!complete) continue;
                byte[] db = new byte[BLOCK_COUNT], dw = new byte[BLOCK_COUNT];
                System.arraycopy(raw, 0, db, 0, BLOCK_COUNT); System.arraycopy(raw, BLOCK_COUNT, dw, 0, BLOCK_COUNT);
                world.dimensionBlocks[dimension] = db; world.dimensionWaterLevels[dimension] = dw;
                if (dimension == DIM_NETHER) for (int n = 0; n < db.length; n++) if (db[n] == Block.WATER) db[n] = Block.LAVA;
            } catch (Exception ignored) { }
            finally { if (rs != null) try { rs.closeRecordStore(); } catch (RecordStoreException ignored) { } }
        }
    }

    private void writeEdit(DataOutputStream out, int i) throws IOException {
        out.writeInt(editX[i]); out.writeByte(editY[i]); out.writeInt(editZ[i]);
        out.writeByte(editId[i]); out.writeByte(editMeta[i]); out.writeByte(editDimension[i]);
    }

    private static void deleteOldEditPages(RecordStore store, int keepGeneration) {
        RecordEnumeration records = null;
        try {
            records = store.enumerateRecords(null, null, false);
            int[] remove = new int[store.getNumRecords()];
            int count = 0;
            while (records.hasNextElement()) {
                int recordId = records.nextRecordId();
                if (recordId <= 2) continue;
                byte[] data = store.getRecord(recordId);
                if (data.length < 8) continue;
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
                int magic = in.readInt();
                if ((magic == INFDEV_EDIT_PAGE_MAGIC || magic == INFDEV_EDIT_PAGE_MAGIC_V2 || magic == INFDEV_EDIT_PAGE_MAGIC_V3) &&
                    in.readInt() != keepGeneration)
                    remove[count++] = recordId;
            }
            records.destroy(); records = null;
            for (int i = 0; i < count; i++) store.deleteRecord(remove[i]);
        } catch (Exception ignored) {
        } finally {
            if (records != null) try { records.destroy(); } catch (Exception ignored) { }
        }
    }

    static VoxelWorld load() { return load("mecraft-save"); }

    static VoxelWorld load(String storeName) {
        RecordStore store = null;
        try {
            store = RecordStore.openRecordStore(storeName, false);
            if (store.getNumRecords() == 0) return null;
            byte[] data = store.getRecord(1);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
            int format = in.readInt();
            boolean dimensionIdFormat = format == DIMENSION_ID_WORLD_SAVE_MAGIC;
            boolean seededNoiseFormat = format == SEEDED_NOISE_WORLD_SAVE_MAGIC || dimensionIdFormat;
            boolean difficultyWorldFormat = format == DIFFICULTY_WORLD_SAVE_MAGIC || seededNoiseFormat;
            boolean configWorldFormat = format == CONFIG_WORLD_SAVE_MAGIC || difficultyWorldFormat;
            boolean deepWorldFormat = format == DEEP_WORLD_SAVE_MAGIC || configWorldFormat;
            if (format != 0x4D434631 && format != 0x4D434632 && format != 0x4D434633 &&
                format != 0x4D434634 && format != 0x4D434635 && format != 0x4D434636 &&
                format != 0x4D434637 && format != 0x4D434638 && format != 0x4D434639 &&
                format != 0x4D434641 && format != 0x4D434642 && format != 0x4D434643 &&
                format != 0x4D434644 && format != ALPHA_ITEM_SAVE_MAGIC &&
                format != DIFFICULTY_WORLD_SAVE_MAGIC && format != SEEDED_NOISE_WORLD_SAVE_MAGIC &&
                format != DIMENSION_ID_WORLD_SAVE_MAGIC && !deepWorldFormat) return null;
            int savedHeight = deepWorldFormat ? in.readUnsignedByte() : 24;
            if (savedHeight < 8 || savedHeight > HEIGHT) return null;
            int savedWorldSize = configWorldFormat ? in.readUnsignedByte() : SIZE_INFINITE;
            int savedWorldType = configWorldFormat ? in.readUnsignedByte() : TYPE_STANDARD;
            int savedDifficulty = difficultyWorldFormat ? in.readUnsignedByte() : DIFFICULTY_NORMAL;
            int savedNoiseVersion = seededNoiseFormat ? in.readUnsignedByte() : 0;
            int seed = in.readInt();
            int mode = in.readByte();
            boolean namedFormat = format == 0x4D434642 || format == 0x4D434643 ||
                                  format == 0x4D434644 || format == ALPHA_ITEM_SAVE_MAGIC || deepWorldFormat || seededNoiseFormat;
            VoxelWorld world = new VoxelWorld(seed, mode, savedWorldSize, savedWorldType, savedNoiseVersion);
            world.worldName = namedFormat ? in.readUTF() : "Mundo guardado";
            world.difficulty = savedDifficulty < DIFFICULTY_PEACEFUL || savedDifficulty > DIFFICULTY_HARD ? DIFFICULTY_NORMAL : savedDifficulty;
            boolean alphaItemFormat = format == ALPHA_ITEM_SAVE_MAGIC || deepWorldFormat;
            boolean explicitDimensionFormat = format == 0x4D434644 || alphaItemFormat || seededNoiseFormat;
            int savedDimension = dimensionIdFormat ? in.readUnsignedByte() :
                    (explicitDimensionFormat ? (in.readBoolean() ? DIM_NETHER : DIM_OVERWORLD) :
                     ("NETHER".equalsIgnoreCase(world.worldName) ? DIM_NETHER : DIM_OVERWORLD));
            if (savedDimension >= DIMENSION_COUNT) savedDimension = DIM_OVERWORLD;
            world.setDimension(savedDimension);
            world.saveStoreName = storeName;
            world.selectedSlot = in.readByte();
            boolean currentFormat = format == 0x4D434641 || format == 0x4D434642 ||
                                    format == 0x4D434643 || explicitDimensionFormat;
            boolean latestFormat = format == 0x4D434643 || format == 0x4D434644 || alphaItemFormat || seededNoiseFormat;
            if (format == 0x4D434635 || format == 0x4D434636 || format == 0x4D434637 ||
                format == 0x4D434638 || format == 0x4D434639 || currentFormat) {
                int inventoryLength;
                if (alphaItemFormat) inventoryLength = in.readUnsignedShort();
                else if (format == 0x4D434644 || format == 0x4D434643)
                    inventoryLength = ItemCatalog.ALPHA_ITEM_START - (Block.COUNT - PRE_ALPHA_BLOCK_COUNT);
                else if (currentFormat)
                    inventoryLength = ItemCatalog.ALPHA_ITEM_START -
                            (Block.COUNT - PRE_ALPHA_BLOCK_COUNT) - ItemCatalog.WOOL_COLOR_COUNT;
                else if (latestFormat) inventoryLength = world.inventory.length;
                else if (format == 0x4D434639) inventoryLength = MCF9_ITEM_COUNT;
                else if (format == 0x4D434638) inventoryLength = MCF8_ITEM_COUNT;
                else if (format == 0x4D434637) inventoryLength = MCF7_ITEM_COUNT;
                else inventoryLength = MCF6_ITEM_COUNT;
                for (int i = 0; i < inventoryLength; i++) {
                    int newId = currentFormat ? i : (format == 0x4D434639 ? i :
                                (format == 0x4D434638 ? (i < 18 ? i : i + 1) :
                                 (format == 0x4D434637 ? (i < 17 ? i : i + 2) :
                                  (i < MCF6_BLOCK_COUNT ? i : i + 4))));
                    if (!currentFormat && newId >= 19) newId += Block.COUNT - 19;
                    else if (currentFormat && !alphaItemFormat && newId >= PRE_ALPHA_BLOCK_COUNT)
                        newId += Block.COUNT - PRE_ALPHA_BLOCK_COUNT;
                    int count = in.readUnsignedByte();
                    if (newId < world.inventory.length) world.inventory[newId] = count;
                }
                for (int i = 0; i < world.hotbar.length; i++) {
                    int id = in.readUnsignedByte();
                    if (currentFormat) { }
                    else if (format == 0x4D434638 && id >= 18) id++;
                    else if (format == 0x4D434637 && id >= 17) id += 2;
                    else if (format != 0x4D434637 && format != 0x4D434638 &&
                             format != 0x4D434639 && id >= MCF6_BLOCK_COUNT) id += 4;
                    if (!currentFormat && id >= 19) id += Block.COUNT - 19;
                    else if (currentFormat && !alphaItemFormat && id >= PRE_ALPHA_BLOCK_COUNT)
                        id += Block.COUNT - PRE_ALPHA_BLOCK_COUNT;
                    world.hotbar[i] = id > Block.AIR && id < ItemCatalog.COUNT ? id : Block.DIRT;
                }
                for (int i = 0; i < inventoryLength; i++) {
                    int newId = currentFormat ? i : (format == 0x4D434639 ? i :
                                (format == 0x4D434638 ? (i < 18 ? i : i + 1) :
                                 (format == 0x4D434637 ? (i < 17 ? i : i + 2) :
                                  (i < MCF6_BLOCK_COUNT ? i : i + 4))));
                    if (!currentFormat && newId >= 19) newId += Block.COUNT - 19;
                    else if (currentFormat && !alphaItemFormat && newId >= PRE_ALPHA_BLOCK_COUNT)
                        newId += Block.COUNT - PRE_ALPHA_BLOCK_COUNT;
                    int damage = in.readUnsignedShort();
                    if (newId < world.itemDamage.length) world.itemDamage[newId] = damage;
                }
            } else if (format == 0x4D434633 || format == 0x4D434634) {
                for (int i = 0; i < Block.LEGACY_COUNT; i++) world.inventory[i] = in.readUnsignedByte();
                for (int i = 0; i < world.hotbar.length; i++) {
                    int id = in.readUnsignedByte();
                    world.hotbar[i] = id > Block.AIR && id < Block.LEGACY_COUNT ? id : Block.DIRT;
                }
            } else {
                int[] oldHotbar = new int[] { Block.DIRT, Block.STONE, Block.LOG, Block.SAND,
                    Block.PLANKS, Block.LEAVES, Block.COAL, Block.IRON, Block.GRASS };
                for (int i = 0; i < oldHotbar.length; i++) world.inventory[oldHotbar[i]] = in.readUnsignedByte();
            }
            world.playerX = in.readFloat();
            world.playerY = in.readFloat();
            world.playerZ = in.readFloat();
            world.yaw = in.readFloat();
            if (format == 0x4D434632 || format == 0x4D434633 || format == 0x4D434634 ||
                format == 0x4D434635 || format == 0x4D434636 || format == 0x4D434637 ||
                format == 0x4D434638 || format == 0x4D434639 || currentFormat)
                world.health = in.readUnsignedByte();
            if (format == 0x4D434638 || format == 0x4D434639 || currentFormat) {
                world.dayTime = in.readUnsignedShort() % DAY_LENGTH;
            }
            int oldBlockCount = WIDTH * savedHeight * DEPTH;
            byte[] savedBlocks = new byte[oldBlockCount];
            byte[] savedWater = new byte[oldBlockCount];
            in.readFully(savedBlocks);
            if (format == 0x4D434634 || format == 0x4D434635 || format == 0x4D434636 ||
                format == 0x4D434637 || format == 0x4D434638 || format == 0x4D434639 ||
                currentFormat)
                in.readFully(savedWater);
            int heightShift = world.nether ? 0 : HEIGHT - savedHeight;
            expandSavedHeight(savedBlocks, savedWater, savedHeight, heightShift,
                    world.blocks, world.waterLevels);
            if (heightShift > 0) world.playerY += heightShift;
            int editGeneration = 0, editPageCount = 0;
            if (in.available() >= 6 && in.readInt() == INFDEV_EDIT_MAGIC) {
                int count = in.readUnsignedShort();
                for (int i = 0; i < count; i++) {
                    int x = in.readInt(), y = in.readUnsignedByte(), z = in.readInt();
                    y += heightShift;
                    byte id = in.readByte(), meta = in.readByte();
                    int edit = world.ensureEdit(x, y, z);
                    if (edit >= 0) { world.editId[edit] = id; world.editMeta[edit] = meta; }
                }
                if (in.available() >= 12 && in.readInt() == INFDEV_EDIT_POINTER_MAGIC) {
                    editGeneration = in.readInt();
                    editPageCount = in.readInt();
                }
            }
            if (editPageCount > 0 && editPageCount <= store.getNumRecords())
                loadEditPages(store, world, editGeneration, editPageCount, heightShift);
            if (world.nether) world.convertLegacyNetherWater();
            if (explicitDimensionFormat) { loadOtherDimension(storeName, world); loadDimensionStores(storeName, world); }
            world.editGeneration = editGeneration;
            if (format != 0x4D434636 && format != 0x4D434637 && format != 0x4D434638 &&
                format != 0x4D434639 && !currentFormat)
                world.migrateLegacyFurnaces();
            world.queueSavedFlowingFluids();
            world.revision++;
            return world;
        } catch (Exception ignored) {
            return null;
        } finally {
            if (store != null) {
                try { store.closeRecordStore(); } catch (RecordStoreException ignored) { }
            }
        }
    }

    private static void expandSavedHeight(byte[] oldBlocks, byte[] oldWater, int oldHeight,
                                          int shift, byte[] newBlocks, byte[] newWater) {
        if (shift == 0) {
            for (int y = 0; y < oldHeight; y++) {
                int oldLayer = y * WIDTH * DEPTH;
                int newLayer = oldLayer;
                System.arraycopy(oldBlocks, oldLayer, newBlocks, newLayer, WIDTH * DEPTH);
                System.arraycopy(oldWater, oldLayer, newWater, newLayer, WIDTH * DEPTH);
            }
            return;
        }
        for (int i = 0; i < newBlocks.length; i++) {
            newBlocks[i] = Block.AIR;
            newWater[i] = 0;
        }
        for (int z = 0; z < DEPTH; z++) {
            for (int x = 0; x < WIDTH; x++) {
                newBlocks[(z * WIDTH) + x] = Block.BEDROCK;
                for (int y = 1; y < shift; y++)
                    newBlocks[(y * DEPTH + z) * WIDTH + x] = Block.STONE;
                for (int y = 1; y < oldHeight; y++) {
                    int oldIndex = (y * DEPTH + z) * WIDTH + x;
                    int newY = y + shift;
                    if (newY >= HEIGHT) continue;
                    int newIndex = (newY * DEPTH + z) * WIDTH + x;
                    newBlocks[newIndex] = oldBlocks[oldIndex];
                    newWater[newIndex] = oldWater[oldIndex];
                }
            }
        }
    }

    private static void loadEditPages(RecordStore store, VoxelWorld world,
                                      int generation, int pageCount, int heightShift) {
        RecordEnumeration records = null;
        boolean[] loaded = new boolean[pageCount];
        try {
            records = store.enumerateRecords(null, null, false);
            while (records.hasNextElement()) {
                int recordId = records.nextRecordId();
                if (recordId <= 2) continue;
                byte[] data = store.getRecord(recordId);
                if (data.length < 18) continue;
                DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
                int pageMagic = in.readInt();
                if ((pageMagic != INFDEV_EDIT_PAGE_MAGIC && pageMagic != INFDEV_EDIT_PAGE_MAGIC_V2 && pageMagic != INFDEV_EDIT_PAGE_MAGIC_V3) ||
                    in.readInt() != generation) continue;
                int page = in.readInt();
                int storedPageCount = in.readInt();
                int count = in.readUnsignedShort();
                if (page < 0 || page >= pageCount || storedPageCount != pageCount ||
                    count > INFDEV_EDITS_PER_PAGE || loaded[page] ||
                    in.available() < count * (pageMagic == INFDEV_EDIT_PAGE_MAGIC_V3 ? 12 : (pageMagic == INFDEV_EDIT_PAGE_MAGIC_V2 ? 12 : 11)))
                    continue;
                loaded[page] = true;
                for (int i = 0; i < count; i++) {
                    int x = in.readInt(), y = in.readUnsignedByte() + heightShift, z = in.readInt();
                    byte id = in.readByte(), meta = in.readByte();
                    int dimension = pageMagic == INFDEV_EDIT_PAGE_MAGIC_V3 ? in.readUnsignedByte() :
                            (pageMagic == INFDEV_EDIT_PAGE_MAGIC_V2 ? (in.readBoolean() ? DIM_NETHER : DIM_OVERWORLD) : world.dimensionId);
                    if (dimension >= DIMENSION_COUNT) dimension = DIM_OVERWORLD;
                    int edit = world.ensureEdit(x, y, z, dimension);
                    if (edit >= 0) { world.editId[edit] = id; world.editMeta[edit] = meta; }
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (records != null) try { records.destroy(); } catch (Exception ignored) { }
        }
    }

    /** MCF1?MCF5 used block/item ID 13 for the removed furnace. */
    private void migrateLegacyFurnaces() {
        inventory[13] = 0;
        for (int i = 0; i < hotbar.length; i++) {
            if (hotbar[i] == 13) hotbar[i] = Block.STONE;
        }
        for (int i = 0; i < blocks.length; i++) {
            if (blocks[i] == 13) {
                blocks[i] = Block.STONE;
                revision++;
            }
        }
    }

    static boolean hasSave() {
        return listWorlds().length > 0;
    }

    /** Deletes only a store owned by this game's named-world system. */
    static boolean deleteWorld(String storeName) {
        if (storeName == null ||
            (!"mecraft-save".equals(storeName) && !storeName.startsWith("mecraft-world-")))
            return false;
        try {
            RecordStore.deleteRecordStore(storeName);
            try { RecordStore.deleteRecordStore(storeName + "-dim"); } catch (RecordStoreException ignored) { }
            for (int d = 0; d < DIMENSION_COUNT; d++) try { RecordStore.deleteRecordStore(storeName + "-d" + d); } catch (RecordStoreException ignored) { }
            try { RecordStore.deleteRecordStore(storeName + "-chunks"); } catch (RecordStoreException ignored) { }
            return true;
        } catch (RecordStoreException ignored) {
            return false;
        }
    }

    static final class SavedWorld {
        final String storeName;
        final String name;
        final int mode;
        final int difficulty;
        SavedWorld(String storeName, String name, int mode, int difficulty) {
            this.storeName = storeName; this.name = name; this.mode = mode; this.difficulty = difficulty;
        }
    }

    /** Updates only the compact save header, without loading the terrain arrays. */
    static boolean updateWorldSettings(String storeName, String name, int mode, int difficulty) {
        if (storeName == null ||
            (!"mecraft-save".equals(storeName) && !storeName.startsWith("mecraft-world-")))
            return false;
        if (name == null || name.trim().length() == 0) return false;
        if (name.length() > 32) name = name.substring(0, 32);
        mode = mode == 1 ? 1 : 0;
        if (difficulty < DIFFICULTY_PEACEFUL || difficulty > DIFFICULTY_HARD)
            difficulty = DIFFICULTY_NORMAL;
        RecordStore store = null;
        try {
            store = RecordStore.openRecordStore(storeName, false);
            byte[] oldHeader = store.getRecord(1);
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(oldHeader));
            int format = in.readInt();
            if (format != DIMENSION_ID_WORLD_SAVE_MAGIC) return false;
            int height = in.readUnsignedByte();
            int size = in.readUnsignedByte();
            int type = in.readUnsignedByte();
            in.readUnsignedByte();
            int noise = in.readUnsignedByte();
            int seed = in.readInt();
            int previousMode = in.readByte();
            in.readUTF();
            byte[] tail = new byte[in.available()];
            in.readFully(tail);
            if (previousMode == 1 && mode == 0)
                tail = trimLegacyInventoryTailToHotbar(tail);
            ByteArrayOutputStream headerBytes = new ByteArrayOutputStream(oldHeader.length + 8);
            DataOutputStream header = new DataOutputStream(headerBytes);
            header.writeInt(format);
            header.writeByte(height);
            header.writeByte(size);
            header.writeByte(type);
            header.writeByte(difficulty);
            header.writeByte(noise);
            header.writeInt(seed);
            header.writeByte(mode);
            header.writeUTF(name);
            header.write(tail);
            header.flush();
            byte[] updatedHeader = headerBytes.toByteArray();
            // Trim first: if the sidecar cannot be updated, leave the world
            // header untouched rather than publishing a half-applied mode change.
            if (previousMode == 1 && mode == 0 &&
                    !trimSavedPlayerInventoryToHotbar(storeName)) return false;
            store.setRecord(1, updatedHeader, 0, updatedHeader.length);

            ByteArrayOutputStream infoBytes = new ByteArrayOutputStream(48);
            DataOutputStream info = new DataOutputStream(infoBytes);
            info.writeInt(0x4D434249);
            info.writeByte(mode);
            info.writeUTF(name);
            info.writeByte(difficulty);
            info.flush();
            byte[] metadata = infoBytes.toByteArray();
            if (store.getNumRecords() < 2) store.addRecord(metadata, 0, metadata.length);
            else store.setRecord(2, metadata, 0, metadata.length);
            return true;
        } catch (Exception ignored) {
            return false;
        } finally {
            if (store != null) try { store.closeRecordStore(); } catch (RecordStoreException ignored) { }
        }
    }

    /**
     * Legacy fallback for worlds that predate the inventory-slot sidecar.
     * The world header stores aggregate item counts, so keep only counts for
     * item types present in the nine saved hotbar entries.
     */
    private static byte[] trimLegacyInventoryTailToHotbar(byte[] tail) {
        try {
            DataInputStream input = new DataInputStream(new ByteArrayInputStream(tail));
            int dimension = input.readUnsignedByte();
            int selected = input.readUnsignedByte();
            int length = input.readUnsignedShort();
            if (length <= 0 || length > ItemCatalog.COUNT) return tail;
            int[] counts = new int[length];
            for (int i = 0; i < length; i++) counts[i] = input.readUnsignedByte();
            int[] quickbar = new int[9];
            for (int i = 0; i < quickbar.length; i++) quickbar[i] = input.readUnsignedByte();
            int[] allowed = new int[length];
            for (int i = 0; i < quickbar.length; i++) {
                int id = quickbar[i];
                if (id > Block.AIR && id < length)
                    allowed[id] += ItemCatalog.maxStack(id);
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(tail.length);
            DataOutputStream output = new DataOutputStream(bytes);
            output.writeByte(dimension);
            output.writeByte(selected);
            output.writeShort(length);
            for (int i = 0; i < length; i++)
                output.writeByte(allowed[i] == 0 ? 0 : Math.min(counts[i], allowed[i]));
            for (int i = 0; i < quickbar.length; i++) output.writeByte(quickbar[i]);
            byte[] remainder = new byte[input.available()];
            input.readFully(remainder);
            output.write(remainder);
            output.flush();
            input.close();
            output.close();
            return bytes.toByteArray();
        } catch (Exception ignored) {
            return tail;
        }
    }

    /**
     * Removes the 27 backpack slots from a saved Creative inventory while
     * preserving the nine hotbar slots and equipped armor in its sidecar.
     */
    private static boolean trimSavedPlayerInventoryToHotbar(String worldStoreName) {
        if (worldStoreName == null) return false;
        String sidecar = "mciv" + Integer.toHexString(worldStoreName.hashCode());
        RecordStore inventoryStore = null;
        try {
            inventoryStore = RecordStore.openRecordStore(sidecar, false);
            if (inventoryStore.getNumRecords() <= 0) return true;
            byte[] oldData = inventoryStore.getRecord(1);
            DataInputStream input = new DataInputStream(new ByteArrayInputStream(oldData));
            if (input.readInt() != 0x4D434956) return false;
            ByteArrayOutputStream bytes = new ByteArrayOutputStream(oldData.length + 4);
            DataOutputStream output = new DataOutputStream(bytes);
            output.writeInt(0x4D434956);
            for (int slot = 0; slot < 36; slot++) {
                int id = input.readInt();
                int count = input.readInt();
                if (slot < 27) { id = 0; count = 0; }
                if (id < 0 || id >= ItemCatalog.COUNT || count < 0 || count > 4096 ||
                        (id == 0 && count != 0) || (id != 0 && count == 0)) {
                    id = 0; count = 0;
                }
                output.writeInt(id);
                output.writeInt(count);
            }
            // Preserve armor data when present; old sidecars may end after slots.
            byte[] remainder = new byte[input.available()];
            if (remainder.length > 0) input.readFully(remainder);
            output.write(remainder);
            if (remainder.length < 4 ||
                    readTrailingInt(remainder) != 0x4D435356)
                output.writeInt(0x4D435356);
            output.flush();
            byte[] newData = bytes.toByteArray();
            inventoryStore.setRecord(1, newData, 0, newData.length);
            input.close();
            output.close();
            return true;
        } catch (javax.microedition.rms.RecordStoreNotFoundException missing) {
            return true;
        } catch (Exception problem) {
            return false;
        } finally {
            if (inventoryStore != null)
                try { inventoryStore.closeRecordStore(); } catch (RecordStoreException ignored) { }
        }
    }

    private static int readTrailingInt(byte[] data) {
        int n = data.length;
        if (n < 4) return 0;
        return ((data[n - 4] & 255) << 24) | ((data[n - 3] & 255) << 16) |
                ((data[n - 2] & 255) << 8) | (data[n - 1] & 255);
    }

    static String nextWorldStoreName() {
        String[] stores = RecordStore.listRecordStores();
        for (int id = 1; id < 10000; id++) {
            String candidate = "mecraft-world-" + id;
            boolean used = false;
            if (stores != null) for (int i = 0; i < stores.length; i++) {
                if (candidate.equals(stores[i])) { used = true; break; }
            }
            if (!used) return candidate;
        }
        return "mecraft-world-9999";
    }

    static SavedWorld[] listWorlds() {
        String[] stores = RecordStore.listRecordStores();
        if (stores == null) return new SavedWorld[0];
        SavedWorld[] worlds = new SavedWorld[stores.length];
        int count = 0;
        for (int i = 0; i < stores.length; i++) {
            String storeName = stores[i];
            if (storeName.endsWith("-chunks") ||
                (!"mecraft-save".equals(storeName) && !storeName.startsWith("mecraft-world-"))) continue;
            RecordStore store = null;
            try {
                store = RecordStore.openRecordStore(storeName, false);
                if (store.getNumRecords() == 0) continue;
                String name = "Mundo guardado";
                int mode = 0;
                int difficulty = DIFFICULTY_NORMAL;
                if (store.getNumRecords() >= 2) {
                    DataInputStream info = new DataInputStream(new ByteArrayInputStream(store.getRecord(2)));
                    if (info.readInt() == 0x4D434249) {
                        mode = info.readUnsignedByte();
                        name = info.readUTF();
                        if (info.available() > 0) difficulty = info.readUnsignedByte();
                    }
                }
                if ("Mundo guardado".equals(name)) {
                    DataInputStream header = new DataInputStream(new ByteArrayInputStream(store.getRecord(1)));
                    int format = header.readInt();
                    header.readInt();
                    if (format == DIMENSION_ID_WORLD_SAVE_MAGIC) {
                        header.readUnsignedByte();
                        header.readUnsignedByte();
                        difficulty = header.readUnsignedByte();
                        header.readUnsignedByte();
                        header.readInt();
                        mode = header.readUnsignedByte();
                        name = header.readUTF();
                    } else {
                        mode = header.readUnsignedByte();
                        if (format == 0x4D434642) name = header.readUTF();
                    }
                }
                if (difficulty < DIFFICULTY_PEACEFUL || difficulty > DIFFICULTY_HARD)
                    difficulty = DIFFICULTY_NORMAL;
                worlds[count++] = new SavedWorld(storeName, name, mode, difficulty);
            } catch (Exception ignored) {
                // Ignore incomplete RMS entries rather than blocking the world selector.
            } finally {
                if (store != null) try { store.closeRecordStore(); } catch (RecordStoreException ignored) { }
            }
        }
        SavedWorld[] result = new SavedWorld[count];
        System.arraycopy(worlds, 0, result, 0, count);
        for (int i = 1; i < result.length; i++) {
            SavedWorld value = result[i];
            int j = i - 1;
            while (j >= 0 && result[j].storeName.compareTo(value.storeName) > 0) {
                result[j + 1] = result[j]; j--;
            }
            result[j + 1] = value;
        }
        return result;
    }
}
