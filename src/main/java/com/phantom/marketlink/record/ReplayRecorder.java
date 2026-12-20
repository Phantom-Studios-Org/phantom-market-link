package com.phantom.marketlink.record;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.phantom.marketlink.PhantomMarketLink;
import com.phantom.marketlink.config.LinkConfig;
import com.phantom.marketlink.gui.LinkMessages;
import com.phantom.marketlink.gui.LitematicaBridge;
import com.phantom.marketlink.link.SentSchematics;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

// Records clicks on a sent build as a Redstone Lab replay. Client thread, except the upload.
public final class ReplayRecorder {

    private static final int STOP_DISTANCE = 16;
    private static final Gson GSON = new Gson();

    private final SentSchematics sent;
    private final RecordingUploader uploader;

    private LitematicaBridge.SentPlacement target;
    private JsonArray events = new JsonArray();
    private final Map<String, Integer> skipped = new LinkedHashMap<>();
    private long firstTick;
    private long lastTick;
    private boolean attackReleased = true;
    private boolean creativeHitTold;

    public ReplayRecorder(LinkConfig config, SentSchematics sent) {
        this.sent = sent;
        this.uploader = new RecordingUploader(config);
    }

    public boolean isActive() {
        return target != null;
    }

    public int eventCount() {
        return events.size();
    }

    public boolean canStart(int[] at) {
        return ownBuildAt(at) != null;
    }

    public void toggle(int[] at) {
        if (isActive()) {
            stop();
            return;
        }
        LitematicaBridge.SentPlacement found = ownBuildAt(at);
        if (found == null) {
            LinkMessages.info("phantom_market_link.record.no_build");
            return;
        }
        // the replay starts from the schematic, so the build has to be in the world like in it
        LitematicaBridge.Missing missing = LitematicaBridge.firstMissing(found.placement());
        if (missing != null) {
            LinkMessages.info("phantom_market_link.record.not_pasted", missing.block(), missing.x(), missing.y(), missing.z());
            return;
        }
        target = found;
        LinkMessages.info("phantom_market_link.record.armed", found.sent().slug());
    }

    public void onUse(int x, int y, int z, boolean asEmptyHand, long gameTime) {
        if (target == null) {
            return;
        }
        int[] pos = LitematicaBridge.toSchematic(target.placement(), x, y, z);
        if (!asEmptyHand) {
            // placing against the build is not an input
            if (pos != null) {
                skip("item_in_hand");
            }
            return;
        }
        if (pos == null) {
            skip("outside_build");
            return;
        }
        add("use", pos, gameTime);
    }

    public boolean onHit(int x, int y, int z, boolean creative, long gameTime) {
        if (target == null) {
            return false;
        }
        // one hit per press, creative repeats while held
        boolean fresh = attackReleased;
        attackReleased = false;
        int[] pos = LitematicaBridge.toSchematic(target.placement(), x, y, z);
        if (!fresh) {
            return pos != null;
        }
        if (pos == null) {
            skip("outside_build");
            return false;
        }
        add("hit", pos, gameTime);
        if (creative && !creativeHitTold) {
            creativeHitTold = true;
            LinkMessages.info("phantom_market_link.record.creative_hit");
        }
        return true;
    }

    public void onTick(int x, int y, int z, long gameTime, boolean attackDown) {
        if (target == null) {
            return;
        }
        if (!attackDown) {
            attackReleased = true;
        }
        if (!LitematicaBridge.isPlaced(target.placement())) {
            stop();
            return;
        }
        if (!events.isEmpty()) {
            lastTick = Math.max(lastTick, gameTime);
            if (LitematicaBridge.distanceOutside(target.placement(), x, y, z) > STOP_DISTANCE) {
                stop();
            }
        }
    }

    public void onDisconnect() {
        if (target != null) {
            stop();
        }
    }

    private LitematicaBridge.SentPlacement ownBuildAt(int[] at) {
        if (at == null) {
            return null;
        }
        LitematicaBridge.SentPlacement found = LitematicaBridge.findSentPlacement(sent, at[0], at[1], at[2], STOP_DISTANCE);
        return found != null && found.sent().owner() ? found : null;
    }

    private void add(String kind, int[] pos, long gameTime) {
        if (events.isEmpty()) {
            firstTick = gameTime;
            lastTick = gameTime;
        }
        // the server can step the client clock back under lag
        lastTick = Math.max(lastTick, gameTime);
        JsonArray row = new JsonArray();
        row.add(lastTick - firstTick);
        row.add(kind);
        for (int c : pos) {
            row.add(c);
        }
        events.add(row);
    }

    private void skip(String reason) {
        skipped.merge(reason, 1, Integer::sum);
    }

    private void stop() {
        SentSchematics.Entry build = target.sent();
        LitematicaSchematic schematic = target.placement().getSchematic();
        int count = events.size();
        int skippedTotal = skipped.values().stream().mapToInt(Integer::intValue).sum();
        long ticks = lastTick - firstTick + 1;

        JsonObject body = new JsonObject();
        body.addProperty("slug", build.slug());
        body.addProperty("fileHash", build.fileHash());
        body.addProperty("ticks", ticks);
        body.add("events", events);
        body.add("skipped", GSON.toJsonTree(skipped));

        target = null;
        events = new JsonArray();
        skipped.clear();
        attackReleased = true;
        creativeHitTold = false;

        if (count == 0) {
            LinkMessages.info("phantom_market_link.record.stopped_empty");
            return;
        }
        LinkMessages.info("phantom_market_link.record.sending", count, String.format(Locale.ROOT, "%.1f", ticks / 20.0));
        if (skippedTotal > 0) {
            LinkMessages.info("phantom_market_link.record.skipped", skippedTotal);
        }
        // placedBox scans the whole schematic
        Thread t = new Thread(() -> send(build.slug(), body, schematic), "phantom-market-link-rec");
        t.setDaemon(true);
        t.start();
    }

    private void send(String slug, JsonObject body, LitematicaSchematic schematic) {
        try {
            int[][] box = schematic != null ? LitematicaBridge.placedBox(schematic) : null;
            if (box == null) {
                LinkMessages.info("phantom_market_link.record.err.failed", "no_blocks");
                return;
            }
            JsonObject bounds = new JsonObject();
            bounds.add("min", GSON.toJsonTree(box[0]));
            bounds.add("max", GSON.toJsonTree(box[1]));
            body.add("box", bounds);
            uploader.upload(slug, body);
        } catch (Exception e) {
            PhantomMarketLink.LOGGER.warn("Recording upload failed", e);
            LinkMessages.info("phantom_market_link.record.err.failed", "send_error");
        }
    }
}
