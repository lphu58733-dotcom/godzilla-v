package com.godzillabloodbath;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Godzilla Bloodbath - 120 blocks tall. Everything is driven by this class:
 * server side = AI (walk, hunt players / villages / forests, roar, stomp, atomic breath, destroy blocks);
 * client side = synced state for the animation + beam effects.
 * Ported from the Bedrock script (main.js v13).
 */
public class GodzillaEntity extends Mob {
    // animation state (synced) - same numbering as the Bedrock addon
    public static final int S_IDLE = 0, S_ROAR = 1, S_STOMP = 2, S_WALK = 3, S_BREATH = 4;

    private static final EntityDataAccessor<Integer> DATA_STATE = SynchedEntityData.defineId(GodzillaEntity.class, EntityDataSerializers.INT);
    /** 0 = no beam, 1 = charging, 2 = firing */
    private static final EntityDataAccessor<Integer> DATA_BEAM = SynchedEntityData.defineId(GodzillaEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_IX = SynchedEntityData.defineId(GodzillaEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_IY = SynchedEntityData.defineId(GodzillaEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_IZ = SynchedEntityData.defineId(GodzillaEntity.class, EntityDataSerializers.FLOAT);

    // model geometry (blocks, relative to the entity origin; forward = facing direction)
    public static final double FOOT_FWD = 20, FOOT_SIDE = 22;
    public static final double MOUTH_FWD = 26, MOUTH_UP = 108;

    // ---- tuning (same numbers as the addon CFG) ----
    private static final int ACTIVE_RANGE = 800;
    private static final double TURN_RATE = 0.8;           // degrees per tick
    private static final double CLIMB_PER_TICK = 0.6;
    private static final double CHASE_PLAYER_RANGE = 90;
    private static final double PLAYER_AGGRO_RANGE = 280;
    private static final double STOP_DISTANCE = 26;
    private static final int BREATH_COOLDOWN_MIN = 500, BREATH_COOLDOWN_MAX = 900;
    private static final int CHARGE_TICKS = 40, FIRE_TICKS = 100, RECOVER_TICKS = 20;
    private static final double BREATH_MIN_RANGE = 35, BREATH_MAX_RANGE = 230;
    private static final int BEAM_EVERY = 3, CARVE_EVERY = 3, CARVE_RADIUS = 6;
    private static final float BEAM_DAMAGE = 14.0F;
    private static final double BEAM_WIDTH = 9;
    private static final int SCAN_EVERY = 60, SCAN_SAMPLES = 60, STRUCTURE_HITS = 2;
    private static final double SCAN_RADIUS = 75, FOREST_DENSITY = 0.30;
    private static final int RAZE_COOLDOWN = 12000;
    private static final int FOOT_STEP_EVERY = 24, FOOT_HALF = 9, FOOT_DEPTH = 3, FOOT_HEIGHT = 14;
    private static final double STOMP_RANGE = 70, STOMP_RADIUS = 45;
    private static final float STOMP_DAMAGE = 22.0F;
    private static final double CONTACT_RADIUS = 20;
    private static final float CONTACT_DAMAGE = 8.0F;
    private static final int STOMP_COOLDOWN = 100;
    private static final int ROAR_EVERY_MIN = 900, ROAR_EVERY_MAX = 1800;
    private static final double DREAD_RANGE = 180;
    private static final int ROAR_TICKS = 80, STOMP_TICKS = 34, STOMP_HIT = 17;
    private static final int BLOCKS_PER_TICK = 2500;      // block-destroy budget per tick (keeps the server smooth)

    // ---- client-side animation bookkeeping ----
    public int animStart = 0, prevAnimStart = 0, prevState = S_IDLE;
    private int clientState = S_IDLE;

    // ---- server-side brain ----
    private enum Mode { IDLE, ROAR, STOMP, BREATH }

    private static final int G_PLAYER = 0, G_STRUCT = 1, G_FOREST = 2, G_WANDER = 3;

    private static final class Goal {
        int type; Player player; double x, z; int until;
    }

    private static final class Area {
        double x, z;
    }

    private static final class Razed {
        double x, z; int until;
    }

    private static final class Breath {
        Goal goal; int charge, fire, end, nextBeam, nextCarve, nextHit;
        boolean hasAim; double ax, ay, az; double ground = Double.NaN;
    }

    private Mode mode = Mode.IDLE;
    private int until, hitAt;
    private boolean hit = true;
    private Goal goal;
    private final List<Razed> razed = new ArrayList<>();
    private Area scanStruct, scanForest;
    private Razed recent; private int recentN;
    private Breath breath;
    private int nextStomp = 80, nextBreath = 400, nextScan = 20, nextContact = 0, nextKill = 0, nextHeight = 0, nextFoot = 20;
    private int nextRoar = -1;
    private double targetY = Double.NaN;
    private int footSide = 1;
    private boolean awoke = false;
    private final ArrayDeque<Job> jobs = new ArrayDeque<>();

    private final ServerBossEvent bossEvent = new ServerBossEvent(this.getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);

    public GodzillaEntity(EntityType<? extends Mob> type, Level level) {
        super(type, level);
        this.noPhysics = true;          // it walks over everything, never collides with blocks
        this.noCulling = true;          // the model is far bigger than the hitbox - always render
        this.setNoGravity(true);
        this.xpReward = 500;
        this.setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 6000.0D)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0D)
                .add(Attributes.ARMOR, 20.0D)
                .add(Attributes.FOLLOW_RANGE, 256.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.3D);
    }

    // ------------------------------------------------------------------ synced data --
    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(DATA_STATE, S_IDLE);
        this.entityData.define(DATA_BEAM, 0);
        this.entityData.define(DATA_IX, 0.0F);
        this.entityData.define(DATA_IY, 0.0F);
        this.entityData.define(DATA_IZ, 0.0F);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_STATE.equals(key) && this.level().isClientSide) {
            int s = this.entityData.get(DATA_STATE);
            if (s != clientState) {
                prevState = clientState;
                prevAnimStart = animStart;
                clientState = s;
                animStart = this.tickCount;
            }
        }
    }

    public int getAnimState() { return this.entityData.get(DATA_STATE); }
    public int getBeamPhase() { return this.entityData.get(DATA_BEAM); }
    public Vec3 getImpact() { return new Vec3(this.entityData.get(DATA_IX), this.entityData.get(DATA_IY), this.entityData.get(DATA_IZ)); }

    private void setState(int s) {
        if (this.entityData.get(DATA_STATE) != s) this.entityData.set(DATA_STATE, s);
    }

    private void setBeam(int phase) {
        if (this.entityData.get(DATA_BEAM) != phase) this.entityData.set(DATA_BEAM, phase);
    }

    // --------------------------------------------------------------- behaviour flags --
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public boolean canBreatheUnderwater() { return true; }
    @Override public boolean fireImmune() { return true; }
    @Override public boolean removeWhenFarAway(double d) { return false; }
    @Override public boolean causeFallDamage(float f, float m, DamageSource s) { return false; }
    @Override public void move(MoverType type, Vec3 delta) { /* position is set directly by the AI / client lerp */ }

    @Override
    public boolean isInvulnerableTo(DamageSource src) {
        return super.isInvulnerableTo(src)
                || src.is(DamageTypeTags.IS_FALL) || src.is(DamageTypeTags.IS_FIRE) || src.is(DamageTypeTags.IS_DROWNING)
                || src.is(DamageTypes.IN_WALL) || src.is(DamageTypes.CRAMMING) || src.is(DamageTypes.FLY_INTO_WALL);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putBoolean("Awake", awoke);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        awoke = tag.getBoolean("Awake");
        if (this.hasCustomName()) bossEvent.setName(this.getDisplayName());
    }

    @Override
    public void setCustomName(Component name) {
        super.setCustomName(name);
        bossEvent.setName(this.getDisplayName());
    }

    @Override
    public void startSeenByPlayer(ServerPlayer p) {
        super.startSeenByPlayer(p);
        bossEvent.addPlayer(p);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer p) {
        super.stopSeenByPlayer(p);
        bossEvent.removePlayer(p);
    }

    @Override
    public void die(DamageSource src) {
        super.die(src);
        if (!this.level().isClientSide && this.level() instanceof ServerLevel sl) {
            setBeam(0);
            sl.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("godzilla_bloodbath.death"), false);
            playBig(sl, SoundEvents.WITHER_DEATH, 10.0F, 0.4F);
        }
    }

    // ------------------------------------------------------------------------- tick --
    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide) {
            clientTick();
        } else if (this.isAlive() && this.level() instanceof ServerLevel sl) {
            try {
                serverTick(sl);
            } catch (RuntimeException e) {
                // never crash the server because of an AI glitch
                if (this.tickCount % 200 == 0) GodzillaBloodbathMod.LOGGER.warn("Godzilla tick error", e);
            }
        }
    }

    // =====================================================================  CLIENT  ==
    private void clientTick() {
        int beam = getBeamPhase();
        if (beam == 0) return;
        Vec3 mouth = mouthPos();
        double rad = 6.0;
        if (beam == 1) {
            for (int i = 0; i < 4; i++) {
                double px = mouth.x + (random.nextDouble() - 0.5) * rad * 2;
                double py = mouth.y + (random.nextDouble() - 0.5) * rad * 2;
                double pz = mouth.z + (random.nextDouble() - 0.5) * rad * 2;
                this.level().addAlwaysVisibleParticle(ParticleTypes.SOUL_FIRE_FLAME, px, py, pz,
                        (mouth.x - px) * 0.12, (mouth.y - py) * 0.12, (mouth.z - pz) * 0.12);
            }
        } else {
            Vec3 imp = getImpact();
            for (int i = 0; i < 8; i++) {
                double k = random.nextDouble();
                double px = Mth.lerp(k, mouth.x, imp.x) + (random.nextDouble() - 0.5) * 6;
                double py = Mth.lerp(k, mouth.y, imp.y) + (random.nextDouble() - 0.5) * 6;
                double pz = Mth.lerp(k, mouth.z, imp.z) + (random.nextDouble() - 0.5) * 6;
                this.level().addAlwaysVisibleParticle(ParticleTypes.FLAME, px, py, pz, 0, 0.02, 0);
            }
            for (int i = 0; i < 6; i++) {
                double px = imp.x + (random.nextDouble() - 0.5) * 14;
                double py = imp.y + random.nextDouble() * 6;
                double pz = imp.z + (random.nextDouble() - 0.5) * 14;
                this.level().addAlwaysVisibleParticle(i % 2 == 0 ? ParticleTypes.LARGE_SMOKE : ParticleTypes.LAVA, px, py, pz, 0, 0.15, 0);
            }
            if (this.tickCount % 4 == 0) {
                this.level().addAlwaysVisibleParticle(ParticleTypes.EXPLOSION_EMITTER, imp.x, imp.y + 2, imp.z, 0, 0, 0);
            }
        }
    }

    public Vec3 mouthPos() {
        double rad = Math.toRadians(this.getYRot());
        double fx = -Math.sin(rad), fz = Math.cos(rad);
        return new Vec3(this.getX() + fx * MOUTH_FWD, this.getY() + MOUTH_UP, this.getZ() + fz * MOUTH_FWD);
    }

    // =====================================================================  SERVER  ==
    private void serverTick(ServerLevel level) {
        final int tick = this.tickCount;
        this.setDeltaMovement(Vec3.ZERO);
        processJobs(level);
        bossEvent.setProgress(this.getHealth() / this.getMaxHealth());
        if (nextRoar < 0) nextRoar = tick + rand(ROAR_EVERY_MIN, ROAR_EVERY_MAX);

        if (!awoke) {
            awoke = true;
            startRoar(level, tick, true);
        }
        if (tick % 20 == 0) dread(level);

        List<ServerPlayer> players = new ArrayList<>();
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && p.distanceToSqr(this) < (double) ACTIVE_RANGE * ACTIVE_RANGE) players.add(p);
        }
        if (players.isEmpty()) {            // nobody around: sleep (no lag)
            setState(S_IDLE);
            setBeam(0);
            if (mode == Mode.BREATH) { mode = Mode.IDLE; breath = null; }
            return;
        }

        if (tick >= nextScan) { nextScan = tick + SCAN_EVERY; scanArea(level, tick); }
        chooseGoal(level, tick, players);
        double[] gp = mode == Mode.BREATH && breath != null ? goalPoint(breath.goal) : (goal != null ? goalPoint(goal) : null);

        // ---- facing
        double yaw = this.getYRot();
        double diff = 0;
        double lx = this.getX(), ly = this.getY(), lz = this.getZ();
        if (gp != null) {
            double desired = Math.toDegrees(Math.atan2(-(gp[0] - lx), gp[1] - lz));
            diff = Mth.wrapDegrees(desired - yaw);
            double tr = mode == Mode.BREATH ? 1.6 : TURN_RATE;
            yaw += Mth.clamp(diff, -tr, tr);
        }
        double rad = Math.toRadians(yaw);
        double fx = -Math.sin(rad), fz = Math.cos(rad);
        double gdist = gp != null ? Math.hypot(gp[0] - lx, gp[1] - lz) : 0;

        // ---- states that stand still
        if (mode == Mode.ROAR || mode == Mode.STOMP) {
            face(yaw);
            if (mode == Mode.STOMP && !hit && tick >= hitAt) { hit = true; doStomp(level, players, fx, fz); }
            if (tick >= until) {
                if (mode == Mode.STOMP) nextStomp = tick + STOMP_COOLDOWN;
                mode = Mode.IDLE;
            } else return;
        }
        if (mode == Mode.BREATH) {
            face(yaw);
            tickBreath(level, tick, players, fx, fz);
            if (mode == Mode.BREATH) return;
        }

        // ---- choose an action
        if (tick >= nextRoar && gp != null && gdist < 300) { startRoar(level, tick, false); return; }
        if (Config.ATOMIC_BREATH.get() && tick >= nextBreath) {
            Goal c = pickBreathTarget(tick, lx, lz, yaw);
            if (c != null) { startBreath(level, tick, c); registerBreath(tick, c); return; }
        }
        double nearD = Double.MAX_VALUE;
        for (ServerPlayer p : players) nearD = Math.min(nearD, Math.hypot(p.getX() - lx, p.getZ() - lz));
        if (nearD < STOMP_RANGE && tick >= nextStomp && Math.abs(diff) < 50) {
            mode = Mode.STOMP; until = tick + STOMP_TICKS; hitAt = tick + STOMP_HIT; hit = false;
            setState(S_STOMP);
            return;
        }

        // ---- walk
        boolean walking = false;
        if (gp != null && goal != null) {
            double stop = goal.type == G_PLAYER ? STOP_DISTANCE : goal.type == G_FOREST ? 45 : goal.type == G_STRUCT ? 14 : 15;
            walking = gdist > stop;
            if (!walking && goal.type == G_WANDER) goal.until = tick;   // arrived: pick a new wander point
        }
        double speed = (Math.abs(diff) > 45 ? Config.SPEED.get() * 0.25 : Config.SPEED.get()) * (goal != null && goal.type == G_WANDER ? 1.15 : 1.0);
        double nx = lx, nz = lz;
        if (walking) { nx += fx * speed; nz += fz * speed; }

        // terrain following: stand on the ground under both feet (climbs mountains, wades through water, steps over trees)
        if (tick >= nextHeight) {
            nextHeight = tick + 4;
            double sx = fz, sz = -fx;                      // sideways vector
            double[][] pts = {
                    {nx, nz},
                    {nx + fx * FOOT_FWD + sx * FOOT_SIDE, nz + fz * FOOT_FWD + sz * FOOT_SIDE},
                    {nx + fx * FOOT_FWD - sx * FOOT_SIDE, nz + fz * FOOT_FWD - sz * FOOT_SIDE}};
            double sum = 0; int n = 0;
            for (double[] pt : pts) {
                double h = groundY(level, pt[0], pt[1]);
                if (!Double.isNaN(h)) { sum += h; n++; }
            }
            if (n > 0) targetY = sum / n;
        }
        double ny = ly;
        if (!Double.isNaN(targetY)) ny += Mth.clamp(targetY - ly, -CLIMB_PER_TICK, CLIMB_PER_TICK);
        this.setPos(nx, ny, nz);
        face(yaw);
        setState(walking ? S_WALK : S_IDLE);

        // ---- footsteps + creatures underfoot
        if (walking && tick >= nextFoot) {
            nextFoot = tick + FOOT_STEP_EVERY;
            footSide *= -1;
            double sx = fz, sz = -fx;
            int cx = Mth.floor(nx + fx * FOOT_FWD + sx * FOOT_SIDE * footSide);
            int cz = Mth.floor(nz + fz * FOOT_FWD + sz * FOOT_SIDE * footSide);
            footprint(level, players, cx, Mth.floor(ny), cz);
        }
        if (walking && Config.KILL_MOBS.get() && tick >= nextKill) {
            nextKill = tick + 12;
            killLife(level, nx + fx * FOOT_FWD, ny, nz + fz * FOOT_FWD, 30);
        }

        // ---- standing right next to its legs hurts
        if (tick >= nextContact) {
            nextContact = tick + 20;
            for (ServerPlayer p : players) {
                double d = Math.hypot(p.getX() - lx, p.getZ() - lz);
                if (d < CONTACT_RADIUS && p.getY() > ly - 5 && p.getY() < ly + 110) {
                    p.hurt(this.damageSources().mobAttack(this), CONTACT_DAMAGE);
                    knock(p, p.getX() - lx, p.getZ() - lz, 1.2, 0.5);
                }
            }
        }
    }

    private void face(double yaw) {
        float y = (float) yaw;
        this.setYRot(y);
        this.setYHeadRot(y);
        this.setYBodyRot(y);
        this.setXRot(0.0F);
    }

    private int rand(int a, int b) { return a + this.random.nextInt(b - a); }

    // ----------------------------------------------------------------- the brain --
    private void scanArea(ServerLevel level, int tick) {
        double lx = this.getX(), lz = this.getZ();
        double sx = 0, sz = 0; int sn = 0;
        double fxs = 0, fzs = 0; int fn = 0, total = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < SCAN_SAMPLES; i++) {
            double a = random.nextDouble() * Math.PI * 2, r = 22 + random.nextDouble() * (SCAN_RADIUS - 22);
            double x = lx + Math.cos(a) * r, z = lz + Math.sin(a) * r;
            int bx = Mth.floor(x), bz = Mth.floor(z);
            if (!level.hasChunk(bx >> 4, bz >> 4)) continue;
            int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
            pos.set(bx, y, bz);
            BlockState s = level.getBlockState(pos);
            total++;
            if (isBuilt(s)) { sx += x; sz += z; sn++; }
            else if (s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS)) { fxs += x; fzs += z; fn++; }
        }
        AABB box = new AABB(lx - 110, this.getY() - 60, lz - 110, lx + 110, this.getY() + 140, lz + 110);
        for (Villager v : level.getEntitiesOfClass(Villager.class, box)) { sx += v.getX() * 2; sz += v.getZ() * 2; sn += 2; }

        boolean hadS = scanStruct != null, hadF = scanForest != null;
        if (sn >= STRUCTURE_HITS) { scanStruct = new Area(); scanStruct.x = sx / sn; scanStruct.z = sz / sn; } else scanStruct = null;
        if (total >= 12 && (double) fn / total >= FOREST_DENSITY && fn > 0) { scanForest = new Area(); scanForest.x = fxs / fn; scanForest.z = fzs / fn; } else scanForest = null;
        if (scanStruct != null && !hadS) nextBreath = Math.min(nextBreath, tick + 80);
        if (scanForest != null && !hadF) nextBreath = Math.min(nextBreath, tick + 150);
    }

    private static boolean isBuilt(BlockState s) {
        return s.is(BlockTags.PLANKS) || s.is(BlockTags.WOOL) || s.is(BlockTags.DOORS) || s.is(BlockTags.SLABS)
                || s.is(BlockTags.STAIRS) || s.is(BlockTags.FENCES) || s.is(BlockTags.WALLS) || s.is(BlockTags.BEDS)
                || s.is(BlockTags.TRAPDOORS) || s.is(Blocks.COBBLESTONE) || s.is(Blocks.STONE_BRICKS) || s.is(Blocks.BRICKS)
                || s.is(Blocks.GLASS) || s.is(Blocks.GLASS_PANE) || s.is(Blocks.HAY_BLOCK) || s.is(Blocks.CHEST)
                || s.is(Blocks.CRAFTING_TABLE) || s.is(Blocks.FURNACE) || s.is(Blocks.BOOKSHELF) || s.is(Blocks.BELL)
                || s.is(Blocks.LANTERN) || s.is(Blocks.TORCH) || s.is(Blocks.CAMPFIRE) || s.is(Blocks.BARREL)
                || s.is(Blocks.SMOKER) || s.is(Blocks.COMPOSTER);
    }

    private boolean isRazed(int tick, double x, double z) {
        for (Razed r : razed) if (tick < r.until && Math.hypot(r.x - x, r.z - z) < 70) return true;
        return false;
    }

    private void chooseGoal(ServerLevel level, int tick, List<ServerPlayer> players) {
        double lx = this.getX(), lz = this.getZ();
        ServerPlayer near = null; double nd = Double.MAX_VALUE;
        for (ServerPlayer p : players) {
            double d = Math.hypot(p.getX() - lx, p.getZ() - lz);
            if (d < nd) { nd = d; near = p; }
        }
        razed.removeIf(r -> tick >= r.until);
        boolean keep = goal != null && tick < goal.until && (goal.type != G_PLAYER || (goal.player != null && !goal.player.isRemoved()));
        boolean prio = near != null && nd < CHASE_PLAYER_RANGE;
        if (keep && !prio && goal.type != G_WANDER) return;
        if (keep && !prio && goal.type == G_WANDER && !(scanStruct != null && !isRazed(tick, scanStruct.x, scanStruct.z))) return;

        if (prio) { goal = newGoal(G_PLAYER, near, 0, 0, tick + 60); return; }
        if (scanStruct != null && !isRazed(tick, scanStruct.x, scanStruct.z)) { goal = newGoal(G_STRUCT, null, scanStruct.x, scanStruct.z, tick + 400); return; }
        if (near != null && nd < PLAYER_AGGRO_RANGE) { goal = newGoal(G_PLAYER, near, 0, 0, tick + 100); return; }
        if (scanForest != null && !isRazed(tick, scanForest.x, scanForest.z)) { goal = newGoal(G_FOREST, null, scanForest.x, scanForest.z, tick + 400); return; }
        // wander: always around the players' region (that is where the villages and bases are), 100-500 blocks out
        if (goal == null || goal.type != G_WANDER || tick >= goal.until) {
            ServerPlayer p = players.get(random.nextInt(players.size()));
            double a = random.nextDouble() * Math.PI * 2, r = rand(100, 500);
            goal = newGoal(G_WANDER, null, p.getX() + Math.cos(a) * r, p.getZ() + Math.sin(a) * r, tick + 1800);
        }
    }

    private static Goal newGoal(int type, Player p, double x, double z, int until) {
        Goal g = new Goal(); g.type = type; g.player = p; g.x = x; g.z = z; g.until = until; return g;
    }

    private static double[] goalPoint(Goal g) {
        if (g == null) return null;
        if (g.type == G_PLAYER) return g.player == null ? null : new double[]{g.player.getX(), g.player.getZ()};
        return new double[]{g.x, g.z};
    }

    // ------------------------------------------------------------ roar / stomp / foot --
    private void startRoar(ServerLevel level, int tick, boolean first) {
        mode = Mode.ROAR; until = tick + ROAR_TICKS;
        nextRoar = tick + rand(ROAR_EVERY_MIN, ROAR_EVERY_MAX);
        setState(S_ROAR);
        playBig(level, SoundEvents.ENDER_DRAGON_GROWL, 14.0F, 0.4F);
        playBig(level, SoundEvents.WARDEN_ROAR, 12.0F, 0.5F);
        if (first) {
            for (ServerPlayer p : level.players()) {
                if (p.distanceToSqr(this) > 500.0 * 500.0) continue;
                p.connection.send(new ClientboundSetTitlesAnimationPacket(10, 70, 30));
                p.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("godzilla_bloodbath.subtitle").withStyle(net.minecraft.ChatFormatting.GRAY, net.minecraft.ChatFormatting.ITALIC)));
                p.connection.send(new ClientboundSetTitleTextPacket(Component.translatable("godzilla_bloodbath.title").withStyle(net.minecraft.ChatFormatting.DARK_RED, net.minecraft.ChatFormatting.BOLD)));
            }
        }
    }

    private void doStomp(ServerLevel level, List<ServerPlayer> players, double fx, double fz) {
        double cx = this.getX() + fx * 8, cz = this.getZ() + fz * 8;
        playBig(level, SoundEvents.GENERIC_EXPLODE, 10.0F, 0.45F);
        for (ServerPlayer p : players) {
            double d = Math.hypot(p.getX() - cx, p.getZ() - cz);
            if (d < STOMP_RADIUS && Math.abs(p.getY() - this.getY()) < 40) {
                p.hurt(this.damageSources().mobAttack(this), Math.round(STOMP_DAMAGE * (1 - 0.5 * d / STOMP_RADIUS)));
                knock(p, p.getX() - cx, p.getZ() - cz, 3.5, 0.9);
            }
        }
    }

    private void footprint(ServerLevel level, List<ServerPlayer> players, int cx, int y, int cz) {
        if (Config.FOOTPRINTS.get() && Config.BEAM_GRIEF.get() && griefAllowed(level) && jobs.size() < 8) {
            jobs.add(Job.box(cx - FOOT_HALF, y - FOOT_DEPTH, cz - FOOT_HALF, cx + FOOT_HALF, y + FOOT_HEIGHT, cz + FOOT_HALF));
        }
        for (ServerPlayer p : players) {
            double d = Math.hypot(p.getX() - cx, p.getZ() - cz);
            if (d < 400) level.sendParticles(p, ParticleTypes.EXPLOSION_EMITTER, true, cx + 0.5, y + 1, cz + 0.5, 1, 0, 0, 0, 0);
            if (d < 14 && Math.abs(p.getY() - y) < 12) {
                p.hurt(this.damageSources().mobAttack(this), CONTACT_DAMAGE + 6);
            }
        }
        level.playSound(null, cx, y, cz, SoundEvents.RAVAGER_STEP, SoundSource.HOSTILE, 10.0F, 0.3F);
        if (Config.KILL_MOBS.get()) killLife(level, cx, y, cz, 16);
    }

    private void dread(ServerLevel level) {
        for (ServerPlayer p : level.players()) {
            if (p.distanceToSqr(this) < DREAD_RANGE * DREAD_RANGE) {
                p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.4F, 0.85F);
            }
        }
    }

    // -------------------------------------------------------------- ATOMIC BREATH --
    private void startBreath(ServerLevel level, int tick, Goal g) {
        mode = Mode.BREATH;
        breath = new Breath();
        breath.goal = g;
        breath.charge = tick + CHARGE_TICKS;
        breath.fire = tick + CHARGE_TICKS + FIRE_TICKS;
        breath.end = tick + CHARGE_TICKS + FIRE_TICKS + RECOVER_TICKS;
        setState(S_BREATH);
        setBeam(1);
        playBig(level, SoundEvents.WARDEN_SONIC_CHARGE, 12.0F, 0.5F);
        playBig(level, SoundEvents.BEACON_ACTIVATE, 12.0F, 0.5F);
    }

    private void tickBreath(ServerLevel level, int tick, List<ServerPlayer> players, double fx, double fz) {
        Breath b = breath;
        if (b == null || tick >= b.end) {
            mode = Mode.IDLE; breath = null; setBeam(0);
            nextBreath = tick + rand(BREATH_COOLDOWN_MIN, BREATH_COOLDOWN_MAX);
            return;
        }
        double lx = this.getX(), ly = this.getY(), lz = this.getZ();
        double mx = lx + fx * MOUTH_FWD, my = ly + MOUTH_UP, mz = lz + fz * MOUTH_FWD;

        if (tick < b.charge) { setBeam(1); return; }                 // charging (client draws the glow)
        if (tick >= b.fire) { setBeam(0); return; }                  // recovering

        if (!breathAim(level, tick, b)) return;
        if (tick == b.charge) {
            playBig(level, SoundEvents.WARDEN_SONIC_BOOM, 16.0F, 0.45F);
            playBig(level, SoundEvents.ENDER_DRAGON_GROWL, 12.0F, 0.35F);
        }
        setBeam(2);
        if (tick < b.nextBeam) return;
        b.nextBeam = tick + BEAM_EVERY;

        // direction + ray march to find where the beam lands
        double dx = b.ax - mx, dy = b.ay - my, dz = b.az - mz;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6) len = 1;
        dx /= len; dy /= len; dz /= len;
        double maxLen = Math.min(BREATH_MAX_RANGE + 40, len + 60);
        double hitD = maxLen;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (double d = 10; d <= maxLen; d += 4) {
            double x = mx + dx * d, y = my + dy * d, z = mz + dz * d;
            int bx = Mth.floor(x), by = Mth.floor(y), bz = Mth.floor(z);
            if (level.isOutsideBuildHeight(by) || !level.hasChunk(bx >> 4, bz >> 4)) { hitD = d; break; }
            pos.set(bx, by, bz);
            if (!level.getBlockState(pos).isAir()) { hitD = d; break; }
        }
        double ix = mx + dx * hitD, iy = my + dy * hitD, iz = mz + dz * hitD;
        this.entityData.set(DATA_IX, (float) ix);
        this.entityData.set(DATA_IY, (float) iy);
        this.entityData.set(DATA_IZ, (float) iz);

        // destroy blocks where it lands
        if (tick >= b.nextCarve && griefAllowed(level) && Config.BEAM_GRIEF.get() && jobs.size() < 8) {
            b.nextCarve = tick + CARVE_EVERY;
            jobs.add(Job.sphere(Mth.floor(ix), Mth.floor(iy), Mth.floor(iz), CARVE_RADIUS));
        }

        // hurt / kill whatever is in the beam
        if (tick >= b.nextHit) {
            b.nextHit = tick + 4;
            double midx = (mx + ix) / 2, midy = (my + iy) / 2, midz = (mz + iz) / 2;
            double r = hitD / 2 + 14;
            AABB box = new AABB(midx - r, midy - r, midz - r, midx + r, midy + r, midz + r);
            int n = 0;
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
                if (n++ > 60) break;
                if (e == this || e instanceof GodzillaEntity || e instanceof ArmorStand) continue;
                if (segDist(e.getX(), e.getY() + 1, e.getZ(), mx, my, mz, ix, iy, iz) > BEAM_WIDTH) continue;
                if (e instanceof Player) {
                    e.hurt(this.damageSources().mobAttack(this), BEAM_DAMAGE);
                    e.setSecondsOnFire(6);
                } else if (Config.KILL_MOBS.get()) {
                    e.hurt(this.damageSources().mobAttack(this), 1.0E6F);
                }
            }
        }
        if (tick % 10 == 0) level.playSound(null, ix, iy, iz, SoundEvents.FIRE_AMBIENT, SoundSource.HOSTILE, 8.0F, 0.6F);
    }

    /** Computes/updates the world point the beam aims at. Players are tracked with a lag so you can dodge it. */
    private boolean breathAim(ServerLevel level, int tick, Breath b) {
        Goal gl = b.goal;
        if (gl.type == G_PLAYER) {
            if (gl.player == null || gl.player.isRemoved()) return b.hasAim;
            double tx = gl.player.getX(), ty = gl.player.getY() + 1, tz = gl.player.getZ();
            if (!b.hasAim) { b.ax = tx; b.ay = ty; b.az = tz; b.hasAim = true; }
            else {
                double dx = tx - b.ax, dy = ty - b.ay, dz = tz - b.az;
                double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d < 1e-6) d = 1;
                double m = Math.min(1.4, d);
                b.ax += dx / d * m; b.ay += dy / d * m; b.az += dz / d * m;
            }
            return true;
        }
        // area target (village / forest): sweep a circle around the centre
        if (Double.isNaN(b.ground)) b.ground = groundY(level, gl.x, gl.z);
        double gy = Double.isNaN(b.ground) ? this.getY() : b.ground;
        double u = Mth.clamp((double) (tick - b.charge) / FIRE_TICKS, 0, 1) * Math.PI * 2.4, R = 38;
        b.ax = gl.x + Math.cos(u) * R; b.ay = gy; b.az = gl.z + Math.sin(u) * R; b.hasAim = true;
        return true;
    }

    /** What to breathe at: a village/forest it has spotted beats the current goal. */
    private Goal pickBreathTarget(int tick, double lx, double lz, double yaw) {
        List<Goal> cands = new ArrayList<>();
        if (scanStruct != null && !isRazed(tick, scanStruct.x, scanStruct.z)) cands.add(newGoal(G_STRUCT, null, scanStruct.x, scanStruct.z, 0));
        if (scanForest != null && !isRazed(tick, scanForest.x, scanForest.z)) cands.add(newGoal(G_FOREST, null, scanForest.x, scanForest.z, 0));
        if (goal != null && goal.type == G_PLAYER) cands.add(goal);
        List<Goal> ok = new ArrayList<>();
        for (Goal c : cands) {
            double[] p = goalPoint(c);
            if (p == null) continue;
            double d = Math.hypot(p[0] - lx, p[1] - lz);
            double desired = Math.toDegrees(Math.atan2(-(p[0] - lx), p[1] - lz));
            if (d > (c.type == G_PLAYER ? BREATH_MIN_RANGE : 12) && d < BREATH_MAX_RANGE
                    && Math.abs(Mth.wrapDegrees(desired - yaw)) < (c.type == G_PLAYER ? 80 : 120)) ok.add(c);
        }
        if (ok.isEmpty()) return null;
        List<Goal> areas = new ArrayList<>();
        for (Goal c : ok) if (c.type != G_PLAYER) areas.add(c);
        if (!areas.isEmpty() && random.nextDouble() < 0.7) return areas.get(random.nextInt(areas.size()));
        return ok.get(random.nextInt(ok.size()));
    }

    private void registerBreath(int tick, Goal c) {
        if (c.type == G_PLAYER) return;
        if (recent != null && Math.hypot(recent.x - c.x, recent.z - c.z) < 60) recentN++;
        else { recent = new Razed(); recent.x = c.x; recent.z = c.z; recentN = 1; }
        if (recentN >= 2) {                                   // two breaths = razed, move on
            Razed r = new Razed(); r.x = c.x; r.z = c.z; r.until = tick + RAZE_COOLDOWN;
            razed.add(r); recent = null; recentN = 0;
            if (goal != null && goal.type != G_PLAYER) goal.until = tick;
        }
    }

    private static double segDist(double px, double py, double pz, double ax, double ay, double az, double bx, double by, double bz) {
        double abx = bx - ax, aby = by - ay, abz = bz - az, apx = px - ax, apy = py - ay, apz = pz - az;
        double t = Mth.clamp((apx * abx + apy * aby + apz * abz) / (abx * abx + aby * aby + abz * abz + 1e-9), 0, 1);
        double qx = ax + abx * t, qy = ay + aby * t, qz = az + abz * t;
        return Math.sqrt((px - qx) * (px - qx) + (py - qy) * (py - qy) + (pz - qz) * (pz - qz));
    }

    // ------------------------------------------------------------------ helpers --
    private void playBig(ServerLevel level, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, this.getX(), this.getY() + 60, this.getZ(), sound, SoundSource.HOSTILE, volume, pitch);
    }

    private void knock(Player p, double dx, double dz, double strength, double up) {
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d < 0.01) { dx = 1; dz = 0; d = 1; }
        p.setDeltaMovement(p.getDeltaMovement().add(dx / d * strength, up, dz / d * strength));
        p.hurtMarked = true;
    }

    private void killLife(ServerLevel level, double x, double y, double z, double r) {
        AABB box = new AABB(x - r, y - r, z - r, x + r, y + r, z + r);
        int n = 0;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (n++ > 40) break;
            if (e instanceof Player || e instanceof GodzillaEntity || e instanceof ArmorStand) continue;
            e.hurt(this.damageSources().mobAttack(this), 1.0E6F);
        }
    }

    private static boolean griefAllowed(ServerLevel level) {
        return level.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING);
    }

    /** Height of the walkable ground (ignores trees, plants, water). NaN if the chunk is not loaded. */
    public static double groundY(Level level, double x, double z) {
        int bx = Mth.floor(x), bz = Mth.floor(z);
        if (!level.hasChunk(bx >> 4, bz >> 4)) return Double.NaN;
        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, bx, bz) - 1;
        int min = level.getMinBuildHeight();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < 90 && y > min; i++, y--) {
            pos.set(bx, y, bz);
            BlockState s = level.getBlockState(pos);
            if (s.isAir() || !s.getFluidState().isEmpty() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS)) continue;
            if (s.getCollisionShape(level, pos).isEmpty()) continue;
            return y + 1;
        }
        return y + 1;
    }

    // --------------------------------------------------------- block destruction queue --
    private void processJobs(ServerLevel level) {
        int budget = BLOCKS_PER_TICK;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        while (budget > 0 && !jobs.isEmpty()) {
            Job j = jobs.peek();
            budget -= j.run(level, budget, pos);
            if (j.done) jobs.poll();
        }
    }

    /** A cuboid or sphere of blocks to remove, processed a few thousand blocks per tick. */
    private static final class Job {
        final int x0, y0, z0, x1, y1, z1;
        final boolean sphere;
        final double cx, cy, cz, r2;
        int x, y, z;
        boolean done;

        private Job(int x0, int y0, int z0, int x1, int y1, int z1, boolean sphere, double cx, double cy, double cz, double r) {
            this.x0 = x0; this.y0 = y0; this.z0 = z0; this.x1 = x1; this.y1 = y1; this.z1 = z1;
            this.sphere = sphere; this.cx = cx; this.cy = cy; this.cz = cz; this.r2 = r * r;
            this.x = x0; this.y = y0; this.z = z0;
        }

        static Job box(int x0, int y0, int z0, int x1, int y1, int z1) {
            return new Job(x0, y0, z0, x1, y1, z1, false, 0, 0, 0, 0);
        }

        static Job sphere(int cx, int cy, int cz, int r) {
            return new Job(cx - r, cy - r + 1, cz - r, cx + r, cy + r, cz + r, true, cx, cy, cz, r);
        }

        int run(ServerLevel level, int budget, BlockPos.MutableBlockPos pos) {
            int used = 0;
            while (!done && used < budget) {
                used++;
                boolean inside = true;
                if (sphere) {
                    double dx = x - cx, dy = y - cy, dz = z - cz;
                    inside = dx * dx + dy * dy + dz * dz <= r2;
                }
                if (inside && !level.isOutsideBuildHeight(y)) {
                    pos.set(x, y, z);
                    if (level.hasChunk(x >> 4, z >> 4)) {
                        BlockState s = level.getBlockState(pos);
                        if (!s.isAir() && !(s.getBlock() instanceof LiquidBlock) && s.getDestroySpeed(level, pos) >= 0.0F
                                && !s.is(BlockTags.NEEDS_DIAMOND_TOOL)) {
                            // flags: 2 = send to clients, 16 = no neighbour shape updates, 32 = no drops
                            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16 | 32);
                        }
                    }
                }
                if (++z > z1) { z = z0; if (++y > y1) { y = y0; if (++x > x1) done = true; } }
            }
            return used;
        }
    }
}
