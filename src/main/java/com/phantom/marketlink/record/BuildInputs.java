package com.phantom.marketlink.record;

import com.google.gson.JsonArray;
import com.google.gson.JsonPrimitive;
import com.phantom.marketlink.gui.LitematicaBridge;
//? if mc26 {
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
//?} else {
/*import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.enums.ChestType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.Slot;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
*///?}

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Everything done to the build besides clicking it: steps, items, arrows, blocks, containers. Client thread.
public final class BuildInputs {

    // ticks between something touching or leaving a block and the block changing, a plate looks every 20
    private static final int WINDOW = 25;
    private static final int TELEPORT = 8;
    private static final int APPROACH = 8;
    private static final double THROW_DISTANCE = 1.5;

    //? if mc26 {
    private static final Class<?> LEVEL = Level.class;
    private static final Class<?> PLAYER = Player.class;
    private static final Class<?> PROJECTILE = Projectile.class;
    //?} else {
    /*private static final Class<?> LEVEL = World.class;
    private static final Class<?> PLAYER = PlayerEntity.class;
    private static final Class<?> PROJECTILE = ProjectileEntity.class;
    *///?}
    private static final Set<String> CONTACT_METHODS = contactMethods();

    private static final ClassValue<Boolean> REACTS = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                for (Class<?> c = type; c != null && c != Block.class; c = c.getSuperclass()) {
                    for (Method m : c.getDeclaredMethods()) {
                        if (CONTACT_METHODS.contains(m.getName())) {
                            return true;
                        }
                    }
                }
            } catch (LinkageError e) {
                return false; // modded block with an optional dependency missing
            }
            return false;
        }
    };

    private static final class Touch {
        final boolean walks;
        long since;
        long until;
        long tick;
        long movedTick;

        Touch(boolean walks, long since) {
            this.walks = walks;
            this.since = since;
        }
    }

    private record Step(JsonArray row, long since) {
        void until(long time) {
            row.set(row.size() - 1, new JsonPrimitive(Math.max(1, time - since + 1)));
        }
    }

    private static final class Seen {
        final boolean input;
        double[] box;
        double[] flight;
        long flightTime;
        boolean landed;

        Seen(boolean input) {
            this.input = input;
        }
    }

    private record Content(Object container, int size, int slot, String item, int count, boolean plain) {
    }

    private final ReplayRecorder recorder;
    private final Map<Integer, Seen> entities = new HashMap<>();
    private final Map<Integer, Entity> thrown = new HashMap<>();
    private final Map<BlockPos, Touch> touched = new HashMap<>();
    private final Map<BlockPos, Step> steps = new HashMap<>();
    private final Map<BlockPos, Long> changed = new HashMap<>();
    private final Map<BlockPos, Long> clicked = new HashMap<>();
    private final Map<BlockPos, BlockState> rest = new HashMap<>();
    private long tick;

    private BlockPos lastClick;
    private BlockPos itemClick;
    private boolean placing;
    private boolean placingPlain;
    private boolean breaking;
    private List<Content> slots = List.of();

    public BuildInputs(ReplayRecorder recorder) {
        this.recorder = recorder;
    }

    void clear() {
        entities.clear();
        thrown.clear();
        touched.clear();
        steps.clear();
        changed.clear();
        clicked.clear();
        rest.clear();
        tick = 0;
        lastClick = null;
        itemClick = null;
        placing = false;
        breaking = false;
    }

    void onClick(BlockPos pos, boolean asEmptyHand) {
        lastClick = pos;
        clicked.put(pos, tick);
        if (asEmptyHand) {
            // the replay does this click, and whatever it changes
            placing = false;
        } else {
            itemClick = pos;
        }
    }

    void onEntityClick() {
        lastClick = null;
    }

    //? if mc26 {
    public void beforePlace(Player player) {
    //?} else {
    /*public void beforePlace(PlayerEntity player) {
    *///?}
        placing = recorder.isActive();
        placingPlain = placing && isPlain(held(player));
    }

    public void afterPlace() {
        placing = false;
    }

    public void beforeBreak() {
        breaking = recorder.isActive();
    }

    //? if mc26 {
    public void afterBreak(BlockPos pos, boolean broken, Level level) {
    //?} else {
    /*public void afterBreak(BlockPos pos, boolean broken, World level) {
    *///?}
        if (breaking && broken && distance(pos) <= 1) {
            recorder.forgetHit(pos.getX(), pos.getY(), pos.getZ());
            set(pos, level.getBlockState(pos));
        }
        breaking = false;
    }

    public void onBlockChange(BlockPos at, BlockState old, BlockState state) {
        // what falls off with a broken block falls off in the replay too
        if (!recorder.isActive() || old == state || breaking) {
            return;
        }
        BlockPos pos = new BlockPos(at.getX(), at.getY(), at.getZ());
        if (placing && old.getBlock() != state.getBlock()) {
            itemClick = null;
            if (distance(pos) <= 1) {
                place(pos, old, state);
            }
            return;
        }
        Touch touch = touched.get(pos);
        if (state == rest.get(pos)) {
            boolean wasClicked = clicked.remove(pos) != null;
            boolean onIt = touch != null && tick - touch.tick <= 1;
            // an item had the plate down already, but it only went up when the player left
            if (touch != null && touch.walks && !onIt && !wasClicked && !steps.containsKey(pos)) {
                react(pos, touch);
            }
            steps.remove(pos);
            if (onIt) {
                touch.since = recorder.now() + 1;
            } else {
                touched.remove(pos);
            }
            return;
        }
        if (!REACTS.get(old.getBlock().getClass()) || old != rest.computeIfAbsent(pos, p -> old)) {
            return;
        }
        // a button reacts to entities too, but this one was clicked
        if (tick - clicked.getOrDefault(pos, -100L) <= WINDOW) {
            return;
        }
        if (touch != null && tick - touch.movedTick <= WINDOW) {
            react(pos, touch);
        } else {
            changed.put(pos, tick);
        }
    }

    // lit TNT is gone from the world too, and a filled shulker box needs what's inside
    private void place(BlockPos pos, BlockState old, BlockState state) {
        if (state.isAir() ? !old.getFluidState().isEmpty() : placingPlain || !state.hasBlockEntity()) {
            set(pos, state);
            recorder.onPlaced(pos.getX(), pos.getY(), pos.getZ());
        } else {
            recorder.onMissed("block_changed", name(state.isAir() ? old : state));
        }
        rest.remove(pos);
    }

    private void set(BlockPos pos, BlockState state) {
        LitematicaBridge.Frame frame = frame(pos);
        if (frame != null) {
            recorder.add("set", recorder.now(), block(frame, pos), frame.state(state));
        }
    }

    //? if mc26 {
    void tick(Player player, Level level, Iterable<Entity> all) {
    //?} else {
    /*void tick(PlayerEntity player, World level, Iterable<Entity> all) {
    *///?}
        placing = false;
        breaking = false;
        if (itemClick != null) {
            recorder.onUse(itemClick.getX(), itemClick.getY(), itemClick.getZ(), false, 0);
            itemClick = null;
        }
        touched.values().removeIf(touch -> tick - touch.movedTick > WINDOW && tick - touch.tick > 1);
        changed.values().removeIf(at -> tick - at > WINDOW);

        for (Entity entity : all) {
            boolean own = entity == player || entity == player.getRootVehicle();
            Seen seen = entities.get(entity.getId());
            if (seen == null) {
                seen = new Seen(isInput(entity, player));
                entities.put(entity.getId(), seen);
            }
            if (!own && !seen.input) {
                continue;
            }
            if (entity instanceof ItemEntity || (PROJECTILE.isInstance(entity) && canSummon(entity))) {
                fly(entity, seen);
                continue;
            }
            double[] box = box(entity);
            boolean moved = !Arrays.equals(box, seen.box);
            touch(level, moved && seen.box != null ? sweep(seen.box, box) : box, entity instanceof LivingEntity, moved);
            seen.box = box;
        }
        tick++;
    }

    // what the build has or spits out is in the replay too, only what comes from outside is an input
    private boolean isInput(Entity entity, Entity player) {
        if (entity instanceof ItemEntity) {
            double dx = entity.getX() - player.getX();
            double dy = entity.getY() - player.getEyeY();
            double dz = entity.getZ() - player.getZ();
            return tick > 0 && dx * dx + dy * dy + dz * dz < THROW_DISTANCE * THROW_DISTANCE;
        }
        return PLAYER.isInstance(entity) || shooter(entity) == player
                || distance(entity.getX(), entity.getY(), entity.getZ()) > 0;
    }

    // recorded once it gets to the build, from where it was coming in
    private void fly(Entity entity, Seen seen) {
        if (seen.landed || (entity instanceof ItemEntity item && stack(item).isEmpty())) {
            return;
        }
        double x = entity.getX();
        double y = entity.getY();
        double z = entity.getZ();
        double[] v = velocity(entity);
        if (seen.flight == null && distance(x, y, z) <= APPROACH) {
            seen.flight = new double[]{x, y, z, v[0], v[1], v[2]};
            seen.flightTime = recorder.now();
        }
        // a snowball is gone on the tick it hits
        if (seen.flight == null || (distance(x, y, z) > 1 && distance(x + v[0] / 2, y + v[1] / 2, z + v[2] / 2) > 1
                && distance(x + v[0], y + v[1], z + v[2]) > 1)) {
            return;
        }
        seen.landed = true;
        LitematicaBridge.Frame frame = recorder.frameAt(floor(x), floor(y), floor(z));
        if (frame == null) {
            return;
        }
        double[] from = frame.point(seen.flight[0], seen.flight[1], seen.flight[2]);
        double[] speed = frame.vector(seen.flight[3], seen.flight[4], seen.flight[5]);
        if (!(entity instanceof ItemEntity item)) {
            recorder.add("summon", seen.flightTime, from, speed[0], speed[1], speed[2], id(entity));
        } else if (isPlain(stack(item))) {
            recorder.add("drop", seen.flightTime, from, speed[0], speed[1], speed[2], id(stack(item)), stack(item).getCount());
            thrown.put(item.getId(), item);
        } else {
            recorder.onMissed("item_dropped", item.getName().getString());
        }
    }

    // picked up again, so a plate it was holding down goes up
    public void onPickup(int id) {
        Entity item = thrown.remove(id);
        LitematicaBridge.Frame frame = item == null ? null
                : recorder.frameAt(floor(item.getX()), floor(item.getY()), floor(item.getZ()));
        if (frame != null) {
            recorder.add("take", recorder.now(), frame.point(item.getX(), item.getY(), item.getZ()));
        }
    }

    //? if mc26 {
    private void touch(Level level, double[] box, boolean walks, boolean moved) {
    //?} else {
    /*private void touch(World level, double[] box, boolean walks, boolean moved) {
    *///?}
        for (int y = floor(box[1]); y <= floor(box[4]); y++) {
            for (int z = floor(box[2]); z <= floor(box[5]); z++) {
                for (int x = floor(box[0]); x <= floor(box[3]); x++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    Touch touch = touched.get(pos);
                    // mobs are drawn behind the server, the block may have changed already
                    boolean late = moved && changed.remove(pos) != null;
                    if (touch == null || tick - touch.tick > 1) {
                        // standing still on a hopper while a lever locks it is not a step
                        if (!moved || (!late && !REACTS.get(level.getBlockState(pos).getBlock().getClass()))) {
                            continue;
                        }
                        touch = new Touch(walks, recorder.now());
                        touched.put(pos, touch);
                    }
                    touch.tick = tick;
                    touch.until = recorder.now();
                    if (moved) {
                        touch.movedTick = tick;
                    }
                    if (late) {
                        react(pos, touch);
                    }
                    Step step = steps.get(pos);
                    if (step != null && walks) {
                        step.until(touch.until);
                    }
                }
            }
        }
    }

    private void react(BlockPos pos, Touch touch) {
        LitematicaBridge.Frame frame = distance(pos) == 0 ? frame(pos) : null;
        if (frame == null) {
            return;
        }
        if (!touch.walks) {
            recorder.onMissed("entity_contact", name(rest.get(pos)));
            return;
        }
        Step step = new Step(recorder.add("step", touch.since, block(frame, pos), 1), touch.since);
        step.until(touch.until);
        steps.put(pos, step);
    }

    //? if mc26 {
    public void beforeSlotClick(Player player) {
    //?} else {
    /*public void beforeSlotClick(PlayerEntity player) {
    *///?}
        slots = recorder.isActive() ? blockSlots(player) : List.of();
    }

    //? if mc26 {
    public void afterSlotClick(Player player, Level level) {
    //?} else {
    /*public void afterSlotClick(PlayerEntity player, World level) {
    *///?}
        if (slots.isEmpty() || lastClick == null || distance(lastClick) > 0) {
            return;
        }
        List<Content> now = blockSlots(player);
        for (int i = 0; i < Math.min(slots.size(), now.size()); i++) {
            if (!now.get(i).equals(slots.get(i))) {
                put(level, now.get(i));
            }
        }
    }

    //? if mc26 {
    private void put(Level level, Content content) {
    //?} else {
    /*private void put(World level, Content content) {
    *///?}
        int size = containerSize(level, lastClick);
        if (size == 0) {
            return; // an ender chest or a crafting table, nothing the build can see
        }
        BlockState state = level.getBlockState(lastClick);
        BlockPos pos = lastClick;
        if (content.size() == size * 2 && state.getBlock() instanceof ChestBlock) {
            if (content.slot() < size != isFirstHalf(state)) {
                pos = otherHalf(pos, state);
            }
        } else if (content.size() != size) {
            recorder.onMissed("container_changed", name(state));
            return;
        }
        LitematicaBridge.Frame frame = frame(pos);
        if (frame == null || !content.plain()) {
            recorder.onMissed("container_changed", name(state));
            return;
        }
        recorder.add("slot", recorder.now(), block(frame, pos), content.slot() % size, content.item(), Math.max(1, content.count()));
    }

    // stepOn, entityInside, onProjectileHit... by signature, the names are remapped before 26
    private static Set<String> contactMethods() {
        Set<String> names = new HashSet<>();
        for (Class<?> c : new Class<?>[]{Block.class, Block.class.getSuperclass()}) {
            for (Method m : c.getDeclaredMethods()) {
                List<Class<?>> params = Arrays.asList(m.getParameterTypes());
                if (m.getReturnType() == void.class && !Modifier.isStatic(m.getModifiers())
                        && params.contains(LEVEL) && params.contains(BlockState.class)
                        && (params.contains(Entity.class) || params.contains(PROJECTILE))) {
                    names.add(m.getName());
                }
            }
        }
        return names;
    }

    //? if mc26 {
    private static Entity shooter(Entity entity) {
        return entity instanceof Projectile projectile ? projectile.getOwner() : null;
    }

    private static boolean canSummon(Entity entity) {
        return entity.getType().canSummon();
    }

    private static double[] velocity(Entity entity) {
        var v = entity.getDeltaMovement();
        return new double[]{v.x, v.y, v.z};
    }

    private static String id(Entity entity) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static ItemStack stack(ItemEntity item) {
        return item.getItem();
    }

    private static ItemStack held(Player player) {
        return player.getMainHandItem().isEmpty() ? player.getOffhandItem() : player.getMainHandItem();
    }

    private static List<Content> blockSlots(Player player) {
        List<Content> items = new ArrayList<>();
        if (player.containerMenu != player.inventoryMenu) {
            for (Slot slot : player.containerMenu.slots) {
                if (slot.container != player.getInventory()) {
                    ItemStack stack = slot.getItem();
                    items.add(new Content(slot.container, slot.container.getContainerSize(), slot.getContainerSlot(),
                            id(stack), stack.getCount(), isPlain(stack)));
                }
            }
        }
        return items;
    }

    private static int containerSize(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Container container ? container.getContainerSize() : 0;
    }

    private static boolean isFirstHalf(BlockState chest) {
        return chest.getValue(ChestBlock.TYPE) == ChestType.RIGHT;
    }

    private static BlockPos otherHalf(BlockPos pos, BlockState chest) {
        return pos.relative(ChestBlock.getConnectedDirection(chest));
    }
    //?} else {
    /*private static Entity shooter(Entity entity) {
        return entity instanceof ProjectileEntity projectile ? projectile.getOwner() : null;
    }

    private static boolean canSummon(Entity entity) {
        return entity.getType().isSummonable();
    }

    private static double[] velocity(Entity entity) {
        var v = entity.getVelocity();
        return new double[]{v.x, v.y, v.z};
    }

    private static String id(Entity entity) {
        return Registries.ENTITY_TYPE.getId(entity.getType()).toString();
    }

    private static String id(ItemStack stack) {
        return Registries.ITEM.getId(stack.getItem()).toString();
    }

    private static ItemStack stack(ItemEntity item) {
        return item.getStack();
    }

    private static ItemStack held(PlayerEntity player) {
        return player.getMainHandStack().isEmpty() ? player.getOffHandStack() : player.getMainHandStack();
    }

    private static List<Content> blockSlots(PlayerEntity player) {
        List<Content> items = new ArrayList<>();
        if (player.currentScreenHandler != player.playerScreenHandler) {
            for (Slot slot : player.currentScreenHandler.slots) {
                if (slot.inventory != player.getInventory()) {
                    ItemStack stack = slot.getStack();
                    items.add(new Content(slot.inventory, slot.inventory.size(), slot.getIndex(),
                            id(stack), stack.getCount(), isPlain(stack)));
                }
            }
        }
        return items;
    }

    private static int containerSize(World level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Inventory inventory ? inventory.size() : 0;
    }

    private static boolean isFirstHalf(BlockState chest) {
        return chest.get(ChestBlock.CHEST_TYPE) == ChestType.RIGHT;
    }

    private static BlockPos otherHalf(BlockPos pos, BlockState chest) {
        return pos.offset(ChestBlock.getFacing(chest));
    }
    *///?}

    // no name, contents, damage...: just the item, which is all the replay can give
    private static boolean isPlain(ItemStack stack) {
        //? if mc26 {
        return stack.getComponentsPatch().isEmpty();
        //?} elif mc1211 {
        /*return stack.getComponentChanges().isEmpty();
        *///?} else {
        /*return !stack.hasNbt();
        *///?}
    }

    private static int[] block(LitematicaBridge.Frame frame, BlockPos pos) {
        return frame.block(pos.getX(), pos.getY(), pos.getZ());
    }

    private LitematicaBridge.Frame frame(BlockPos pos) {
        return recorder.frameAt(pos.getX(), pos.getY(), pos.getZ());
    }

    private int distance(BlockPos pos) {
        return recorder.distance(pos.getX(), pos.getY(), pos.getZ());
    }

    private int distance(double x, double y, double z) {
        return recorder.distance(floor(x), floor(y), floor(z));
    }

    private static String name(BlockState state) {
        return state.getBlock().getName().getString();
    }

    private static double[] box(Entity entity) {
        var b = entity.getBoundingBox();
        // a bit lower, so it touches the block below
        return new double[]{b.minX, b.minY - 1.0E-5, b.minZ, b.maxX, b.maxY, b.maxZ};
    }

    // covers the whole move, a fast fall would skip a tripwire
    private static double[] sweep(double[] from, double[] to) {
        double[] all = new double[6];
        for (int i = 0; i < 3; i++) {
            if (Math.abs(to[i] - from[i]) > TELEPORT) {
                return to;
            }
            all[i] = Math.min(from[i], to[i]);
            all[i + 3] = Math.max(from[i + 3], to[i + 3]);
        }
        return all;
    }

    private static int floor(double v) {
        return (int) Math.floor(v);
    }
}
