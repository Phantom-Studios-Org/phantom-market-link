package com.phantom.marketlink.record;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.phantom.marketlink.PhantomMarketLink;
import com.phantom.marketlink.config.LinkConfig;
import com.phantom.marketlink.gui.LinkMessages;
import com.phantom.marketlink.gui.LitematicaBridge;
import com.phantom.marketlink.link.SentSchematics;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

// Records what the player does to a sent build as a Redstone Lab replay. Client thread, except the upload.
public final class ReplayRecorder {

    private static final int STOP_DISTANCE = 16;
    private static final Gson GSON = new Gson();

    private record Event(long time, JsonArray row) {
    }

    private record Cell(int x, int y, int z) {
    }

    private final SentSchematics sent;
    private final RecordingUploader uploader;

    private LitematicaBridge.SentPlacement target;
    private final List<Event> events = new ArrayList<>();
    private final Map<String, Integer> skipped = new LinkedHashMap<>();
    private final Map<String, Integer> missed = new LinkedHashMap<>();
    private final Set<Cell> placed = new HashSet<>();
    private long now;
    private Cell hitAt;
    private JsonArray hitRow;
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
        now = Math.max(now, gameTime);
        int[] pos = inside(x, y, z);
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
        add("use", now, pos);
    }

    public boolean onHit(int x, int y, int z, boolean creative, long gameTime) {
        if (target == null) {
            return false;
        }
        // one hit per press, creative repeats while held
        boolean fresh = attackReleased;
        attackReleased = false;
        Cell cell = new Cell(x, y, z);
        if (creative && placed.contains(cell)) {
            return false;
        }
        now = Math.max(now, gameTime);
        int[] pos = inside(x, y, z);
        if (!fresh) {
            return pos != null;
        }
        hitAt = cell;
        hitRow = pos != null ? add("hit", now, pos) : null;
        if (pos == null) {
            skip("outside_build");
            return false;
        }
        if (creative && !creativeHitTold) {
            creativeHitTold = true;
            LinkMessages.info("phantom_market_link.record.creative_hit");
        }
        return true;
    }

    // the click that broke a block isn't an input of its own
    void forgetHit(int x, int y, int z) {
        if (!new Cell(x, y, z).equals(hitAt)) {
            return;
        }
        if (hitRow != null) {
            events.removeIf(event -> event.row() == hitRow);
        } else {
            skipped.computeIfPresent("outside_build", (reason, count) -> count > 1 ? count - 1 : null);
        }
        hitAt = null;
    }

    // creative can take these away again, they aren't part of the build
    void onPlaced(int x, int y, int z) {
        placed.add(new Cell(x, y, z));
    }

    long now() {
        return now;
    }

    LitematicaBridge.Frame frameAt(int x, int y, int z) {
        return target != null ? LitematicaBridge.frameAt(target.placement(), x, y, z) : null;
    }

    private int[] inside(int x, int y, int z) {
        LitematicaBridge.Frame frame = distance(x, y, z) == 0 ? frameAt(x, y, z) : null;
        return frame != null ? frame.block(x, y, z) : null;
    }

    // blocks from the build, 0 inside
    int distance(int x, int y, int z) {
        return target != null ? LitematicaBridge.distanceOutside(target.placement(), x, y, z) : Integer.MAX_VALUE;
    }

    void onMissed(String reason, String name) {
        if (target == null) {
            return;
        }
        if (missed.merge(reason, 1, Integer::sum) == 1) {
            LinkMessages.info("phantom_market_link.record.cant_replay", name);
        }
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
        // the server can step the client clock back under lag
        now = Math.max(now, gameTime);
        if (!events.isEmpty() && distance(x, y, z) > STOP_DISTANCE) {
            stop();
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

    JsonArray add(String kind, long time, int[] pos, Object... rest) {
        return add(kind, time, Arrays.stream(pos).boxed().toArray(), rest);
    }

    JsonArray add(String kind, long time, double[] pos, Object... rest) {
        return add(kind, time, Arrays.stream(pos).boxed().toArray(), rest);
    }

    // the tick is filled in on stop, something thrown is only known once it lands
    private JsonArray add(String kind, long time, Object[] pos, Object[] rest) {
        JsonArray row = new JsonArray();
        row.add(0);
        row.add(kind);
        for (Object[] values : new Object[][]{pos, rest}) {
            for (Object value : values) {
                row.add(GSON.toJsonTree(value));
            }
        }
        events.add(new Event(time, row));
        return row;
    }

    private void skip(String reason) {
        skipped.merge(reason, 1, Integer::sum);
    }

    private static int total(Map<String, Integer> counts) {
        return counts.values().stream().mapToInt(Integer::intValue).sum();
    }

    private void stop() {
        SentSchematics.Entry build = target.sent();
        LitematicaSchematic schematic = target.placement().getSchematic();
        int count = events.size();
        int skippedTotal = total(skipped);
        int missedTotal = total(missed);
        skipped.putAll(missed);
        events.sort(Comparator.comparingLong(Event::time));
        long first = count > 0 ? events.get(0).time() : now;
        long ticks = now - first + 1;
        JsonArray rows = new JsonArray();
        for (Event event : events) {
            event.row().set(0, new JsonPrimitive(event.time() - first));
            rows.add(event.row());
        }

        JsonObject body = new JsonObject();
        body.addProperty("slug", build.slug());
        body.addProperty("fileHash", build.fileHash());
        body.addProperty("ticks", ticks);
        body.add("events", rows);
        body.add("skipped", GSON.toJsonTree(skipped));

        target = null;
        events.clear();
        skipped.clear();
        missed.clear();
        placed.clear();
        now = 0;
        hitAt = null;
        hitRow = null;
        attackReleased = true;
        creativeHitTold = false;

        if (count == 0) {
            LinkMessages.info("phantom_market_link.record.stopped_empty");
        } else {
            LinkMessages.info("phantom_market_link.record.sending", count, String.format(Locale.ROOT, "%.1f", ticks / 20.0));
        }
        if (skippedTotal > 0) {
            LinkMessages.info("phantom_market_link.record.skipped", skippedTotal);
        }
        if (missedTotal > 0) {
            LinkMessages.info("phantom_market_link.record.missed", missedTotal);
        }
        if (count == 0) {
            return;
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
