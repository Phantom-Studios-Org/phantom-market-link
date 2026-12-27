package com.phantom.marketlink.gui;

import com.phantom.marketlink.PhantomMarketLink;
import com.phantom.marketlink.link.SentSchematics;
import fi.dy.masa.litematica.data.DataManager;
import fi.dy.masa.litematica.schematic.LitematicaSchematic;
import fi.dy.masa.litematica.schematic.container.LitematicaBlockStateContainer;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacement;
import fi.dy.masa.litematica.schematic.placement.SchematicPlacementManager;
import fi.dy.masa.litematica.schematic.placement.SubRegionPlacement;
import fi.dy.masa.litematica.selection.Box;
import fi.dy.masa.litematica.util.PositionUtils;
import fi.dy.masa.litematica.util.SchematicUtils;
//? if mc26 {
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
//?} else {
/*import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.util.math.BlockPos;
*///?}

import java.io.File;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * All direct Litematica API access lives here so version drift stays confined to one file.
 * Mirrors Litematica's own {@code GuiSchematicLoad} "create placement" path.
 */
public final class LitematicaBridge {

    private LitematicaBridge() {
    }

    public enum LoadResult {
        /** Placement created in the current world. */
        LOADED,
        /** File saved, but not loaded (e.g. player not in a world). Not an error. */
        SKIPPED,
        /** Save succeeded but the auto-load itself failed. */
        FAILED
    }

    /** Litematica's schematics base directory, normalized to {@code java.io.File}.
     *  Litematica returns a {@code Path} from 1.21.11 (Litematica 0.26+) and a
     *  {@code File} before that; we convert so the rest of the mod stays on File. */
    public static File getSchematicsDirectory() {
        try {
            //? if mc12111 {
            return DataManager.getSchematicsBaseDirectory().toFile();
            //?} else {
            /*return DataManager.getSchematicsBaseDirectory();
            *///?}
        } catch (Throwable t) {
            PhantomMarketLink.LOGGER.warn("Could not resolve Litematica schematics directory", t);
            return null;
        }
    }

    /**
     * Load a {@code .litematic} as a placement. Runs on the client thread and blocks the
     * caller (a download thread) briefly for the result.
     */
    public static LoadResult tryLoadPlacement(File file) {
        //? if mc26 {
        Minecraft mc = Minecraft.getInstance();
        //?} else {
        /*MinecraftClient mc = MinecraftClient.getInstance();
        *///?}
        if (mc == null) {
            return LoadResult.SKIPPED;
        }
        CompletableFuture<LoadResult> future = new CompletableFuture<>();
        mc.execute(() -> future.complete(loadOnClientThread(mc, file)));
        try {
            return future.get(15, TimeUnit.SECONDS);
        } catch (Throwable t) {
            PhantomMarketLink.LOGGER.warn("Auto-load did not complete for {}", file.getName(), t);
            return LoadResult.FAILED;
        }
    }

    //? if mc26 {
    private static LoadResult loadOnClientThread(Minecraft mc, File file) {
    //?} else {
    /*private static LoadResult loadOnClientThread(MinecraftClient mc, File file) {
    *///?}
        try {
            //? if mc26 {
            if (mc.player == null || mc.level == null) {
            //?} else {
            /*if (mc.player == null || mc.world == null) {
            *///?}
                return LoadResult.SKIPPED; // not in a world — saving is enough
            }
            File dir = file.getParentFile();
            // createFromFile appends the .litematic extension, so pass the bare name.
            String name = stripExtension(file.getName());
            // createFromFile takes a Path from 1.21.11 (Litematica 0.26+), a File before.
            //? if mc12111 {
            LitematicaSchematic schematic = LitematicaSchematic.createFromFile(dir.toPath(), name);
            //?} else {
            /*LitematicaSchematic schematic = LitematicaSchematic.createFromFile(dir, name);
            *///?}
            if (schematic == null) {
                return LoadResult.FAILED;
            }
            // 26.x: Mojang position()/containing; 1.21.11: getEntityPos(); older: getPos().
            //? if mc26 {
            BlockPos origin = BlockPos.containing(mc.player.position());
            //?} elif mc12111 {
            /*BlockPos origin = BlockPos.ofFloored(mc.player.getEntityPos());
            *///?} else {
            /*BlockPos origin = BlockPos.ofFloored(mc.player.getPos());
            *///?}
            String placementName = name;
            if (schematic.getMetadata() != null && schematic.getMetadata().getName() != null) {
                placementName = schematic.getMetadata().getName();
            }
            SchematicPlacementManager manager = DataManager.getSchematicPlacementManager();
            SchematicPlacement placement = SchematicPlacement.createFor(schematic, origin, placementName, true, true);
            manager.addSchematicPlacement(placement, true);
            manager.setSelectedSchematicPlacement(placement);
            return LoadResult.LOADED;
        } catch (Throwable t) {
            PhantomMarketLink.LOGGER.warn("Auto-load failed for {}", file.getName(), t);
            return LoadResult.FAILED;
        }
    }

    // ---- Replay recording ----

    public record SentPlacement(SchematicPlacement placement, SentSchematics.Entry sent) {
    }

    // nearest sent placement within margin (the selected one wins a tie), else the selected one if it was sent
    public static SentPlacement findSentPlacement(SentSchematics sent, int x, int y, int z, int margin) {
        SchematicPlacementManager manager = DataManager.getSchematicPlacementManager();
        SchematicPlacement selected = manager.getSelectedSchematicPlacement();
        SentPlacement nearest = null;
        SentPlacement fallback = null;
        int best = Integer.MAX_VALUE;
        for (SchematicPlacement placement : manager.getAllSchematicsPlacements()) {
            SentSchematics.Entry entry = sent.lookup(schematicFile(placement));
            if (entry == null) {
                continue;
            }
            SentPlacement found = new SentPlacement(placement, entry);
            if (placement == selected) {
                fallback = found;
            }
            int d = distanceOutside(placement, x, y, z);
            if (d <= margin && (d < best || (d == best && placement == selected))) {
                nearest = found;
                best = d;
            }
        }
        return nearest != null ? nearest : fallback;
    }

    public static boolean isPlaced(SchematicPlacement placement) {
        return DataManager.getSchematicPlacementManager().getAllSchematicsPlacements().contains(placement);
    }

    // 0 inside the placement, else blocks outside along the worst axis
    public static int distanceOutside(SchematicPlacement placement, int x, int y, int z) {
        int best = Integer.MAX_VALUE;
        for (Box box : placement.getSubRegionBoxes(SubRegionPlacement.RequiredEnabled.PLACEMENT_ENABLED).values()) {
            best = Math.min(best, boxDistance(box, x, y, z));
        }
        return best;
    }

    /**
     * World space of a sub-region -> schematic space (region position + cell from its low corner,
     * like the render reads it). Holds outside of it too, for what flies in or stands next to it.
     */
    public record Frame(SchematicPlacement placement, String region, BlockPos world, BlockPos schematic, BlockPos[] axes) {

        public double[] vector(double x, double y, double z) {
            return new double[]{
                    x * axes[0].getX() + y * axes[1].getX() + z * axes[2].getX(),
                    x * axes[0].getY() + y * axes[1].getY() + z * axes[2].getY(),
                    x * axes[0].getZ() + y * axes[1].getZ() + z * axes[2].getZ(),
            };
        }

        public double[] point(double x, double y, double z) {
            double[] v = vector(x - world.getX() - 0.5, y - world.getY() - 0.5, z - world.getZ() - 0.5);
            return new double[]{schematic.getX() + 0.5 + v[0], schematic.getY() + 0.5 + v[1], schematic.getZ() + 0.5 + v[2]};
        }

        public int[] block(int x, int y, int z) {
            double[] v = vector(x - world.getX(), y - world.getY(), z - world.getZ());
            return new int[]{schematic.getX() + (int) v[0], schematic.getY() + (int) v[1], schematic.getZ() + (int) v[2]};
        }

        public String state(BlockState state) {
            BlockState original = SchematicUtils.getUntransformedBlockState(state, placement, region);
            //? if mc26 {
            return BlockStateParser.serialize(original);
            //?} else {
            /*return BlockArgumentParser.stringifyBlockState(original);
            *///?}
        }
    }

    // of the sub-region nearest to a world position, null when the placement has none
    public static Frame frameAt(SchematicPlacement placement, int x, int y, int z) {
        LitematicaSchematic schematic = placement.getSchematic();
        if (schematic == null) {
            return null;
        }
        Frame nearest = null;
        int best = Integer.MAX_VALUE;
        for (Map.Entry<String, Box> region :
                placement.getSubRegionBoxes(SubRegionPlacement.RequiredEnabled.PLACEMENT_ENABLED).entrySet()) {
            int distance = boxDistance(region.getValue(), x, y, z);
            if (distance < best) {
                Frame frame = frame(placement, schematic, region.getKey(), region.getValue().getPos1());
                if (frame != null) {
                    nearest = frame;
                    best = distance;
                }
            }
        }
        return nearest;
    }

    private static Frame frame(SchematicPlacement placement, LitematicaSchematic schematic, String name, BlockPos corner) {
        LitematicaBlockStateContainer container = schematic.getSubRegionContainer(name);
        SubRegionPlacement region = placement.getRelativeSubRegionPlacement(name);
        BlockPos position = schematic.getSubRegionPosition(name);
        BlockPos size = schematic.getAreaSize(name);
        if (container == null || region == null || position == null || size == null) {
            return null;
        }
        // Litematica's own inverse of the placement (rotation, mirror, moved sub-regions)
        BlockPos cell = SchematicUtils.getSchematicContainerPositionFromWorldPosition(
                corner, schematic, name, placement, region, container);
        if (cell == null) {
            return null;
        }
        BlockPos[] axes = {new BlockPos(1, 0, 0), new BlockPos(0, 1, 0), new BlockPos(0, 0, 1)};
        for (int i = 0; i < axes.length; i++) {
            BlockPos axis = PositionUtils.getReverseTransformedBlockPos(axes[i], region.getMirror(), region.getRotation());
            axes[i] = PositionUtils.getReverseTransformedBlockPos(axis, placement.getMirror(), placement.getRotation());
        }
        return new Frame(placement, name, corner, new BlockPos(
                low(position.getX(), size.getX()) + cell.getX(),
                low(position.getY(), size.getY()) + cell.getY(),
                low(position.getZ(), size.getZ()) + cell.getZ()), axes);
    }

    public record Missing(int x, int y, int z, String block) {
    }

    // first block of the schematic that isn't in the world (not pasted, or changed since), null when it all is
    public static Missing firstMissing(SchematicPlacement placement) {
        LitematicaSchematic schematic = placement.getSchematic();
        //? if mc26 {
        var level = Minecraft.getInstance().level;
        //?} else {
        /*var level = MinecraftClient.getInstance().world;
        *///?}
        if (schematic == null || level == null) {
            return null;
        }
        for (Map.Entry<String, Box> region :
                placement.getSubRegionBoxes(SubRegionPlacement.RequiredEnabled.PLACEMENT_ENABLED).entrySet()) {
            String name = region.getKey();
            LitematicaBlockStateContainer container = schematic.getSubRegionContainer(name);
            SubRegionPlacement regionPlacement = placement.getRelativeSubRegionPlacement(name);
            BlockPos a = region.getValue().getPos1();
            BlockPos b = region.getValue().getPos2();
            if (container == null || regionPlacement == null || a == null || b == null) {
                continue;
            }
            for (int y = Math.min(a.getY(), b.getY()); y <= Math.max(a.getY(), b.getY()); y++) {
                for (int z = Math.min(a.getZ(), b.getZ()); z <= Math.max(a.getZ(), b.getZ()); z++) {
                    for (int x = Math.min(a.getX(), b.getX()); x <= Math.max(a.getX(), b.getX()); x++) {
                        BlockPos world = new BlockPos(x, y, z);
                        BlockPos cell = SchematicUtils.getSchematicContainerPositionFromWorldPosition(
                                world, schematic, name, placement, regionPlacement, container);
                        if (cell == null) {
                            continue;
                        }
                        var expected = container.get(cell.getX(), cell.getY(), cell.getZ());
                        // the block only: rotation changes the state, and levers or doors may be toggled
                        if (!expected.isAir() && level.getBlockState(world).getBlock() != expected.getBlock()) {
                            return new Missing(x, y, z, expected.getBlock().getName().getString());
                        }
                    }
                }
            }
        }
        return null;
    }

    // {min, max} of the non-air blocks in schematic coords, null if none. Scans everything, not on the client thread
    public static int[][] placedBox(LitematicaSchematic schematic) {
        int[] min = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE};
        int[] max = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        for (String name : schematic.getAreas().keySet()) {
            LitematicaBlockStateContainer container = schematic.getSubRegionContainer(name);
            BlockPos position = schematic.getSubRegionPosition(name);
            BlockPos size = schematic.getAreaSize(name);
            if (container == null || position == null || size == null) {
                continue;
            }
            int lx = low(position.getX(), size.getX());
            int ly = low(position.getY(), size.getY());
            int lz = low(position.getZ(), size.getZ());
            var extent = container.getSize();
            for (int cy = 0; cy < extent.getY(); cy++) {
                for (int cz = 0; cz < extent.getZ(); cz++) {
                    for (int cx = 0; cx < extent.getX(); cx++) {
                        if (container.get(cx, cy, cz).isAir()) {
                            continue;
                        }
                        min[0] = Math.min(min[0], lx + cx);
                        min[1] = Math.min(min[1], ly + cy);
                        min[2] = Math.min(min[2], lz + cz);
                        max[0] = Math.max(max[0], lx + cx);
                        max[1] = Math.max(max[1], ly + cy);
                        max[2] = Math.max(max[2], lz + cz);
                    }
                }
            }
        }
        return min[0] != Integer.MAX_VALUE ? new int[][]{min, max} : null;
    }

    private static Path schematicFile(SchematicPlacement placement) {
        //? if mc12111 {
        return placement.getSchematicFile();
        //?} else {
        /*File file = placement.getSchematicFile();
        return file != null ? file.toPath() : null;
        *///?}
    }

    // a negative size grows away from the region's position
    private static int low(int position, int size) {
        return position + Math.min(size + 1, 0);
    }

    private static int boxDistance(Box box, int x, int y, int z) {
        BlockPos a = box.getPos1();
        BlockPos b = box.getPos2();
        if (a == null || b == null) {
            return Integer.MAX_VALUE;
        }
        return Math.max(axisOutside(x, a.getX(), b.getX()),
                Math.max(axisOutside(y, a.getY(), b.getY()), axisOutside(z, a.getZ(), b.getZ())));
    }

    private static int axisOutside(int v, int a, int b) {
        int lo = Math.min(a, b);
        int hi = Math.max(a, b);
        return v < lo ? lo - v : (v > hi ? v - hi : 0);
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
