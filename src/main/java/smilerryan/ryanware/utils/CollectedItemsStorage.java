package smilerryan.ryanware.utils;

import net.minecraft.client.Minecraft;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import smilerryan.ryanware.RyanWare;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Saves items dropped as new ItemEntity objects into separate NBT files.
 */
public final class CollectedItemsStorage {
    private static final Logger LOG = RyanWare.LOG;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH-mm-ss");
    private static final Pattern HASH_PATTERN = Pattern.compile("^\\[[^\\]]*\\] \\[[^\\]]*\\] \\[([0-9a-fA-F]+)\\]");
    private static final int HASH_LENGTH = 12;

    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "RyanWare-Collected-Items-Writer");
        thread.setDaemon(true);
        return thread;
    });

    private CollectedItemsStorage() {
    }

    public static Path collectedItemsFolder() {
        return Minecraft.getInstance().gameDirectory.toPath()
            .resolve("meteor-client")
            .resolve("ryanware")
            .resolve("collected-items");
    }

    public static void collect(ItemStack stack, String source) {
        if (stack.isEmpty() || !hasUsefulData(stack)) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;

        LocalDateTime now = LocalDateTime.now();
        String date = now.format(DATE_FORMAT);
        String time = now.format(TIME_FORMAT);
        String name = cleanedName(stack, source);
        RegistryAccess registry = mc.level.registryAccess();
        ItemStack copy = stack.copy();

        WRITER.submit(() -> save(copy, registry, date, time, name));
    }

    private static void save(ItemStack stack, RegistryAccess registry, String date, String time, String name) {
        try {
            Path folder = collectedItemsFolder();
            Files.createDirectories(folder);

            RegistryOps<Tag> ops = registry.createSerializationContext(NbtOps.INSTANCE);
            CompoundTag root = new CompoundTag();
            Tag encoded = ItemStack.OPTIONAL_CODEC.encodeStart(ops, stack)
                .resultOrPartial(message -> LOG.warn("Failed to encode collected item: {}", message))
                .orElseGet(CompoundTag::new);
            root.put("item", encoded);

            String hash = shortHash(root);
            if (fileExistsWithHash(folder, hash)) return;

            String fileName = "[" + date + "] [" + time + "] [" + hash + "] " + name + ".nbt";
            Path file = folder.resolve(fileName);
            Path temp = Files.createTempFile(folder, "collected-", ".tmp");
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
        } catch (Exception e) {
            LOG.error("Failed to save collected item file", e);
        }
    }

    private static String shortHash(CompoundTag root) throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            NbtIo.write(root, out);
        }
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray());
        String hex = HexFormat.of().formatHex(digest);
        return hex.substring(0, Math.min(HASH_LENGTH, hex.length()));
    }

    private static boolean fileExistsWithHash(Path folder, String hash) throws IOException {
        try (var stream = Files.list(folder)) {
            for (Path path : (Iterable<Path>) stream::iterator) {
                String fileName = path.getFileName().toString();
                Matcher matcher = HASH_PATTERN.matcher(fileName);
                if (matcher.find() && matcher.group(1).equalsIgnoreCase(hash)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean hasUsefulData(ItemStack stack) {
        DataComponentPatch.SplitResult split = stack.getComponentsPatch().split();
        if (!split.removed().isEmpty()) return true;
        for (DataComponentType<?> type : split.added().keySet()) {
            if (type != DataComponents.DAMAGE && type != DataComponents.REPAIR_COST) {
                return true;
            }
        }
        return false;
    }

    private static String cleanedName(ItemStack stack, String source) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        String name = (source == null || source.isBlank() ? "floor" : source) + " " + id;
        if (customName != null) {
            name += " " + customName.getString();
        }

        name = name.replaceAll("§.", "");
        name = name.replaceAll("[\\\\/:*?\"<>|\\[\\]\\p{Cntrl}]", "_");
        name = name.replaceAll("\\s+", " ").trim();
        if (name.length() > 100) name = name.substring(0, 100).trim();
        return name.isEmpty() ? "item" : name;
    }
}
