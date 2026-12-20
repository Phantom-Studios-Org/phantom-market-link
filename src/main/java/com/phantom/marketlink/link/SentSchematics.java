package com.phantom.marketlink.link;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;
import com.phantom.marketlink.PhantomMarketLink;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

// Which post and file each schematic saved by "Send to game" is, newest first. The file name can't tell.
public final class SentSchematics {

    private static final String FILE_NAME = "phantom-market-link-sent.json";
    private static final int MAX_ENTRIES = 200;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public record Entry(String file, String slug, String fileHash, boolean owner) {
    }

    private final Path path;
    private final List<Entry> entries = new ArrayList<>();

    private SentSchematics(Path path) {
        this.path = path;
    }

    public static SentSchematics load() {
        SentSchematics sent = new SentSchematics(FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME));
        if (Files.exists(sent.path)) {
            try {
                List<Entry> stored = GSON.fromJson(Files.readString(sent.path, StandardCharsets.UTF_8),
                        new TypeToken<List<Entry>>() { }.getType());
                if (stored != null) {
                    for (Entry entry : stored) {
                        if (entry != null && entry.file() != null && sent.entries.size() < MAX_ENTRIES) {
                            sent.entries.add(entry);
                        }
                    }
                }
            } catch (IOException | JsonSyntaxException e) {
                PhantomMarketLink.LOGGER.warn("Failed to read sent schematics", e);
            }
        }
        return sent;
    }

    public synchronized void remember(Path file, String slug, String fileHash, boolean owner) {
        String key = key(file);
        entries.removeIf(entry -> entry.file().equals(key));
        entries.add(0, new Entry(key, slug, fileHash, owner));
        while (entries.size() > MAX_ENTRIES) {
            entries.remove(entries.size() - 1);
        }
        save();
    }

    public synchronized Entry lookup(Path file) {
        if (file == null) {
            return null;
        }
        String key = key(file);
        for (Entry entry : entries) {
            if (entry.file().equals(key)) {
                return entry;
            }
        }
        return null;
    }

    private void save() {
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, GSON.toJson(entries), StandardCharsets.UTF_8);
        } catch (IOException e) {
            PhantomMarketLink.LOGGER.warn("Failed to write sent schematics", e);
        }
    }

    // real path when it exists, so a symlinked schematics folder still matches
    private static String key(Path file) {
        try {
            return file.toRealPath().toString();
        } catch (IOException e) {
            return file.toAbsolutePath().normalize().toString();
        }
    }
}
