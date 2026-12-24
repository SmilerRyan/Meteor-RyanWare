package smilerryan.ryanware.utils;

import com.mojang.datafixers.DataFixer;
import com.mojang.serialization.DataResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.inventory.Hotbar;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import smilerryan.ryanware.RyanWare;
import smilerryan.ryanware.mixins.HotbarManagerAccessor;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Stores the saved hotbar items as separate NBT files (1.nbt .. 81.nbt)
 * in the "hotbar" folder next to the vanilla hotbar.nbt file.
 * Empty slots have no file.
 */
public final class SavedHotbarsStorage {
    public static final int SLOT_COUNT = 81;
    private static final int ROWS = 9;
    private static final int DEFAULT_DATA_VERSION = 1343;
    private static final long DEBOUNCE_MILLIS = 100L;

    private static final Logger LOG = RyanWare.LOG;
    private static final Object FOLDER_LOCK = new Object();
    private static final Object WRITE_LOCK = new Object();
    private static final Object STAMP_LOCK = new Object();

    private static final AtomicInteger THREAD_ID = new AtomicInteger();
    private static final AtomicLong LOAD_GENERATION = new AtomicLong();
    private static final AtomicLongArray SLOT_VERSIONS = new AtomicLongArray(SLOT_COUNT);
    private static final AtomicLongArray SLOT_LOAD_GENERATIONS = new AtomicLongArray(SLOT_COUNT);

    private static final FileTime[] LOCAL_STAMPS = new FileTime[SLOT_COUNT];
    private static final boolean[] LOCAL_MISSING = new boolean[SLOT_COUNT];

    private static final ExecutorService LOAD_POOL = Executors.newFixedThreadPool(
        SLOT_COUNT, r -> daemonThread(r, "RyanWare-Hotbar-Load"));
    private static final ExecutorService COORDINATOR = Executors.newSingleThreadExecutor(
        r -> daemonThread(r, "RyanWare-Hotbar-Load-Coordinator"));
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(
        r -> daemonThread(r, "RyanWare-Hotbar-Writer"));

    private static volatile ChangeListener changeListener;
    private static volatile boolean watcherStarted;

    public interface ChangeListener {
        void onChanged(Set<Integer> changedSlots, boolean reloadAll);
    }

    private SavedHotbarsStorage() {
    }

    private static Thread daemonThread(Runnable runnable, String name) {
        Thread thread = new Thread(runnable, name + "-" + THREAD_ID.incrementAndGet());
        thread.setDaemon(true);
        return thread;
    }

    private static Path gameDirectory() {
        return Minecraft.getInstance().gameDirectory.toPath();
    }

    public static Path hotbarFolder() {
        return gameDirectory().resolve("meteor-client").resolve("ryanware").resolve("hotbar-items");
    }

    private static Path legacyFile() {
        return gameDirectory().resolve("hotbar.nbt");
    }

    public static void setChangeListener(ChangeListener listener) {
        changeListener = listener;
    }

    public static void loadEachAsync(RegistryAccess registry, BiConsumer<Integer, ItemStack> callback) {
        long generation = LOAD_GENERATION.incrementAndGet();
        COORDINATOR.submit(() -> {
            if (generation != LOAD_GENERATION.get()) return;

            awaitPendingWrites();
            if (generation != LOAD_GENERATION.get()) return;

            long[] slotVersions = new long[SLOT_COUNT];
            long[] slotLoadGens = new long[SLOT_COUNT];
            synchronized (WRITE_LOCK) {
                for (int i = 0; i < SLOT_COUNT; i++) {
                    slotVersions[i] = SLOT_VERSIONS.get(i);
                    slotLoadGens[i] = SLOT_LOAD_GENERATIONS.get(i);
                }
            }

            Path folder;
            RegistryOps<Tag> ops;
            try {
                folder = prepareFolder(registry);
                ops = registry.createSerializationContext(NbtOps.INSTANCE);
            } catch (Exception e) {
                LOG.error("Failed to load saved hotbar items", e);
                Minecraft mc = Minecraft.getInstance();
                if (mc != null) {
                    mc.execute(() -> {
                        if (generation != LOAD_GENERATION.get()) return;
                        for (int slot = 0; slot < SLOT_COUNT; slot++) {
                            if (SLOT_VERSIONS.get(slot) != slotVersions[slot]) continue;
                            if (SLOT_LOAD_GENERATIONS.get(slot) != slotLoadGens[slot]) continue;
                            callback.accept(slot, ItemStack.EMPTY);
                        }
                    });
                }
                return;
            }

            Minecraft mc = Minecraft.getInstance();
            if (mc == null) return;

            for (int i = 0; i < SLOT_COUNT; i++) {
                int slot = i;
                Path file = folder.resolve((i + 1) + ".nbt");
                CompletableFuture.supplyAsync(() -> readItem(file, ops), LOAD_POOL)
                    .thenAccept(stack -> {
                        if (generation != LOAD_GENERATION.get()) return;
                        if (SLOT_VERSIONS.get(slot) != slotVersions[slot]) return;
                        if (SLOT_LOAD_GENERATIONS.get(slot) != slotLoadGens[slot]) return;
                        mc.execute(() -> {
                            if (generation != LOAD_GENERATION.get()) return;
                            if (SLOT_VERSIONS.get(slot) != slotVersions[slot]) return;
                            if (SLOT_LOAD_GENERATIONS.get(slot) != slotLoadGens[slot]) return;
                            callback.accept(slot, stack);
                        });
                    });
            }
        });
    }

    public static void loadSlotAsync(int index, RegistryAccess registry, Consumer<ItemStack> callback) {
        if (index < 0 || index >= SLOT_COUNT) return;
        long generation = SLOT_LOAD_GENERATIONS.incrementAndGet(index);
        COORDINATOR.submit(() -> {
            if (generation != SLOT_LOAD_GENERATIONS.get(index)) return;

            long version;
            synchronized (WRITE_LOCK) {
                version = SLOT_VERSIONS.get(index);
            }

            awaitPendingWrites();

            if (generation != SLOT_LOAD_GENERATIONS.get(index)) return;
            if (SLOT_VERSIONS.get(index) != version) return;

            ItemStack item = ItemStack.EMPTY;
            try {
                Path folder = prepareFolder(registry);
                RegistryOps<Tag> ops = registry.createSerializationContext(NbtOps.INSTANCE);
                Path file = folder.resolve((index + 1) + ".nbt");
                item = CompletableFuture.supplyAsync(() -> readItem(file, ops), LOAD_POOL).join();
            } catch (Exception e) {
                LOG.error("Failed to load saved hotbar item {}", index + 1, e);
            }

            if (generation != SLOT_LOAD_GENERATIONS.get(index)) return;
            if (SLOT_VERSIONS.get(index) != version) return;

            ItemStack result = item;
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                mc.execute(() -> {
                    if (generation != SLOT_LOAD_GENERATIONS.get(index)) return;
                    if (SLOT_VERSIONS.get(index) != version) return;
                    callback.accept(result);
                });
            }
        });
    }

    public static void saveItemAsync(int index, ItemStack stack, RegistryAccess registry) {
        if (index < 0 || index >= SLOT_COUNT) return;
        ItemStack copy = stack.copy();
        String fileName = (index + 1) + ".nbt";

        synchronized (WRITE_LOCK) {
            SLOT_VERSIONS.incrementAndGet(index);
            SLOT_LOAD_GENERATIONS.incrementAndGet(index);
            WRITER.submit(() -> {
                try {
                    Path folder = prepareFolder(registry);
                    Path file = folder.resolve(fileName);
                    if (copy.isEmpty()) {
                        try {
                            Files.deleteIfExists(file);
                            recordLocalMissing(index);
                        } catch (IOException e) {
                            LOG.error("Failed to delete saved hotbar file {}", file, e);
                        }
                    } else {
                        RegistryOps<Tag> ops = registry.createSerializationContext(NbtOps.INSTANCE);
                        if (writeItem(file, copy, ops)) {
                            recordLocalStamp(index, file);
                        }
                    }
                } catch (Exception e) {
                    LOG.error("Failed to save saved hotbar item {}", fileName, e);
                }
            });
        }
    }

    public static boolean isLocalWriteCurrent(int index) {
        if (index < 0 || index >= SLOT_COUNT) return false;
        Path file = hotbarFolder().resolve((index + 1) + ".nbt");
        synchronized (STAMP_LOCK) {
            try {
                if (!Files.exists(file)) return LOCAL_MISSING[index];
                FileTime stamp = LOCAL_STAMPS[index];
                return stamp != null && stamp.equals(Files.getLastModifiedTime(file));
            } catch (IOException e) {
                return false;
            }
        }
    }

    private static void recordLocalStamp(int index, Path file) {
        synchronized (STAMP_LOCK) {
            try {
                LOCAL_STAMPS[index] = Files.getLastModifiedTime(file);
                LOCAL_MISSING[index] = false;
            } catch (IOException e) {
                LOCAL_STAMPS[index] = null;
                LOCAL_MISSING[index] = false;
            }
        }
    }

    private static void recordLocalMissing(int index) {
        synchronized (STAMP_LOCK) {
            LOCAL_STAMPS[index] = null;
            LOCAL_MISSING[index] = true;
        }
    }

    private static void awaitPendingWrites() {
        try {
            CompletableFuture.runAsync(() -> {}, WRITER).join();
        } catch (Exception e) {
            LOG.error("Failed waiting for saved hotbar writes", e);
        }
    }

    private static Path prepareFolder(RegistryAccess registry) throws IOException {
        Path folder = hotbarFolder();
        synchronized (FOLDER_LOCK) {
            if (!Files.isDirectory(folder)) {
                Files.createDirectories(folder);
                List<ItemStack> legacy = readLegacy(registry);
                RegistryOps<Tag> ops = registry.createSerializationContext(NbtOps.INSTANCE);
                for (int i = 0; i < SLOT_COUNT; i++) {
                    ItemStack stack = legacy != null && i < legacy.size() ? legacy.get(i) : ItemStack.EMPTY;
                    Path file = folder.resolve((i + 1) + ".nbt");
                    if (stack.isEmpty()) {
                        Files.deleteIfExists(file);
                    } else {
                        writeItem(file, stack, ops);
                    }
                }
            }
            startWatcher(folder);
        }
        return folder;
    }

    private static List<ItemStack> readLegacy(RegistryAccess registry) {
        Path legacy = legacyFile();
        if (!Files.isRegularFile(legacy)) return null;
        try {
            CompoundTag root = NbtIo.read(legacy);
            if (root == null) return null;

            DataFixer fixer = ((HotbarManagerAccessor) Minecraft.getInstance().getHotbarManager()).ryanware$getFixerUpper();
            int dataVersion = NbtUtils.getDataVersion(root, DEFAULT_DATA_VERSION);
            root = DataFixTypes.HOTBAR.updateToCurrentVersion(fixer, root, dataVersion);

            RegistryOps<Tag> ops = registry.createSerializationContext(NbtOps.INSTANCE);
            List<ItemStack> items = new ArrayList<>(SLOT_COUNT);
            for (int row = 0; row < ROWS; row++) {
                int rowIndex = row;
                DataResult<Hotbar> result = Hotbar.CODEC.parse(ops, root.get(String.valueOf(row)));
                Hotbar hotbar = result
                    .resultOrPartial(message -> LOG.warn("Failed to read saved hotbar row {}: {}", rowIndex, message))
                    .orElseGet(Hotbar::new);
                items.addAll(hotbar.load(registry));
            }
            return items;
        } catch (Exception e) {
            LOG.error("Failed to convert saved hotbar file {}", legacy, e);
            return null;
        }
    }

    private static boolean writeItem(Path file, ItemStack stack, RegistryOps<Tag> ops) {
        try {
            CompoundTag root = new CompoundTag();
            Tag encoded = ItemStack.OPTIONAL_CODEC.encodeStart(ops, stack.copy())
                .resultOrPartial(message -> LOG.warn("Failed to encode saved hotbar item: {}", message))
                .orElseGet(CompoundTag::new);
            root.put("item", encoded);

            Path parent = file.getParent();
            Files.createDirectories(parent);
            Path temp = Files.createTempFile(parent, file.getFileName().toString(), ".tmp");
            try {
                NbtIo.write(root, temp);
                try {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temp);
            }
            return true;
        } catch (Exception e) {
            LOG.error("Failed to write saved hotbar file {}", file, e);
            return false;
        }
    }

    private static ItemStack readItem(Path file, RegistryOps<Tag> ops) {
        if (!Files.isRegularFile(file)) return ItemStack.EMPTY;
        try {
            CompoundTag root = NbtIo.read(file);
            if (root == null) return ItemStack.EMPTY;
            Tag tag = root.get("item");
            if (tag == null) return ItemStack.EMPTY;
            ItemStack stack = ItemStack.OPTIONAL_CODEC.parse(ops, tag).result().orElse(ItemStack.EMPTY);
            if (stack.isEmpty()) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException ignored) {
                }
            }
            return stack;
        } catch (Exception e) {
            LOG.error("Failed to read saved hotbar file {}", file, e);
            return ItemStack.EMPTY;
        }
    }

    private static void startWatcher(Path folder) {
        if (watcherStarted) return;
        watcherStarted = true;
        Thread watcher = new Thread(() -> watchFolder(folder), "RyanWare-Hotbar-Watcher");
        watcher.setDaemon(true);
        watcher.start();
    }

    private static void watchFolder(Path folder) {
        try (WatchService watchService = FileSystems.getDefault().newWatchService()) {
            folder.register(
                watchService,
                StandardWatchEventKinds.ENTRY_CREATE,
                StandardWatchEventKinds.ENTRY_MODIFY,
                StandardWatchEventKinds.ENTRY_DELETE
            );
            while (true) {
                WatchKey key = watchService.take();
                Set<Integer> changedSlots = new HashSet<>();
                boolean reloadAll = collectEvents(key, changedSlots);
                if (changedSlots.isEmpty() && !reloadAll) continue;

                long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(DEBOUNCE_MILLIS);
                while (true) {
                    long remaining = deadline - System.nanoTime();
                    if (remaining <= 0) break;
                    WatchKey next = watchService.poll(remaining, TimeUnit.NANOSECONDS);
                    if (next == null) break;
                    reloadAll |= collectEvents(next, changedSlots);
                    deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(DEBOUNCE_MILLIS);
                }

                Set<Integer> slots = Set.copyOf(changedSlots);
                boolean all = reloadAll;
                ChangeListener listener = changeListener;
                if (listener != null) {
                    Minecraft mc = Minecraft.getInstance();
                    if (mc != null) mc.execute(() -> listener.onChanged(slots, all));
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            LOG.error("Saved hotbar folder watcher stopped", e);
        }
    }

    private static boolean collectEvents(WatchKey key, Set<Integer> changedSlots) {
        boolean reloadAll = false;
        for (WatchEvent<?> event : key.pollEvents()) {
            if (event.kind() == StandardWatchEventKinds.OVERFLOW) {
                reloadAll = true;
                continue;
            }
            Object context = event.context();
            if (context instanceof Path path) {
                String name = path.getFileName().toString();
                if (name.endsWith(".tmp")) continue;
                int slot = slotFromFileName(name);
                if (slot >= 0) {
                    changedSlots.add(slot);
                } else {
                    reloadAll = true;
                }
            } else {
                reloadAll = true;
            }
        }
        key.reset();
        return reloadAll;
    }

    private static int slotFromFileName(String name) {
        if (!name.endsWith(".nbt")) return -1;
        String number = name.substring(0, name.length() - 4);
        if (number.isEmpty() || number.length() > 2) return -1;
        if (number.charAt(0) == '0') return -1;
        for (int i = 0; i < number.length(); i++) {
            if (!Character.isDigit(number.charAt(i))) return -1;
        }
        int value = Integer.parseInt(number);
        if (value < 1 || value > SLOT_COUNT) return -1;
        return value - 1;
    }
}
