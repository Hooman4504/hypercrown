package com.hooman.hypercrown.bot;

import com.hooman.hypercrown.item.GlaciateItem;
import com.hooman.hypercrown.item.PermafrostBowItem;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.function.Predicate;

/**
 * How a sparring bot plays, tick by tick: what a person does with their keys and mouse, done through the same player
 * controls. Before the player's own tick it sets its movement keys ({@code xxa}, {@code zza}, jump, sprint), turns its
 * view, and swings or uses items; the player's tick then moves it and runs the item use, as it would for a person.
 *
 * <p>In a fight it closes in sprint-jumping, then circles at the edge of its reach; it swings when its attack is charged
 * (as charged as its {@link BotSkill} waits for), sprint hits and resets its sprint, jumps for crits, raises its shield
 * when a hit is coming and takes out its axe for yours. It clutches long falls with its water bucket and picks the water
 * back up, eats golden apples when low, swaps a totem into its off hand when about to die, pearls in from afar, launches
 * itself with a wind charge for a mace smash, and fires its crossbow or bow at range. Its crown's moves are
 * {@link BotCrown}'s to choose.</p>
 *
 * <p>Plays that take a while (eating, a mace jump, drawing a bow, holding a charged move) are an {@link Action}: one at a
 * time, each setting the keys itself until it is done.</p>
 */
final class BotBrain {
    /** A play that takes several ticks. {@link #tick} returns false once it is done. */
    interface Action {
        boolean tick(BotBrain brain, LivingEntity target);
    }

    /** A play that ends in a mace smash from a fall: its water clutch waits while it is over the target. */
    interface Smash extends Action {}

    final SparringBot bot;
    final RandomSource rng;

    // The keys, set afresh each tick.
    float forward, strafe;
    boolean jump, sprint, slow;
    /** Where it wants to look, if anywhere. */
    @Nullable Vec3 lookAt;

    /** Where the target has been, a tick apart, newest last: it acts on where they were {@link BotSkill#reaction} ago. */
    private final ArrayDeque<Vec3> seen = new ArrayDeque<>();
    private float noiseYaw, noisePitch;
    private int strafeDir = 1, strafeLeft;
    /** Ticks before it may sprint again: a sprint reset (short) or no reset at all (long). */
    private int noSprint;
    /** Ticks before it lets go of W, for a sprint reset (it stops walking forward meanwhile). */
    private int wTap;
    private boolean wantCrit;
    private boolean blocking;
    private int blockTicks, blockRollIn;
    private boolean blockRoll;
    private int thinkIn = 20;
    /** Ticks before it tries another TNT cart, or takes off on its elytra again. */
    private int cartIn, elytraIn;
    /**
     * Take-offs in a row its elytra wouldn't glide on (a server mod can forbid gliding in a fight): after two it fights
     * on foot in its chestplate for a minute rather than shed its armour for nothing every few seconds.
     */
    private int elytraFails;
    @Nullable Action action;

    // The water clutch.
    private boolean clutchRolled, clutchOk;
    private @Nullable BlockPos water;
    private int waterWait;

    BotBrain(SparringBot bot) {
        this.bot = bot;
        this.rng = bot.getRandom();
    }

    BotSkill skill() { return bot.skill; }

    String doing() { return action == null ? "fighting" : action.getClass().getSimpleName(); }

    /** Lets go of everything (it died, or was taken away). */
    void stop() {
        action = null;
        if (bot.isUsingItem()) bot.stopUsingItem();
        bot.xxa = bot.zza = 0;
        bot.setJumping(false);
        bot.setSprinting(false);
    }

    /** Ticks till it presses to catch its Star Wheel (-1: none coming in; very large: it will miss this one). */
    int starWait = -1;

    void tick() {
        forward = strafe = 0;
        jump = sprint = slow = false;
        lookAt = null;
        if (noSprint > 0) noSprint--;
        if (wTap > 0) wTap--;
        if (thinkIn > 0) thinkIn--;
        if (blockRollIn > 0) blockRollIn--;
        if (cartIn > 0) cartIn--;
        if (elytraIn > 0) elytraIn--;

        LivingEntity target = bot.target();
        if (clutch() || pickUpWater() || cutWeb(target)) {
            apply();
            return;
        }
        if (target == null) {
            seen.clear();
            if (action != null || bot.isUsingItem()) stop();
            idle();
            apply();
            return;
        }
        seen.addLast(target.position());
        while (seen.size() > 20) seen.removeFirst();
        BotCrown.catchStar(this, target);

        if (action != null && !action.tick(this, target)) {
            action = null;
            if (bot.isUsingItem()) bot.releaseUsingItem();
            selectWeapon(target);
        }
        if (action == null) fight(target);
        apply();
    }

    // ------------------------------------------------------------------ the fight

    private void fight(LivingEntity target) {
        double dist = bot.distanceTo(target);
        totem();
        // Landed in its elytra: its chestplate back on to fight on foot.
        if (action == null && bot.onGround() && bot.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(Items.ELYTRA))
            wear(Items.NETHERITE_CHESTPLATE);
        if (thinkIn == 0) {
            thinkIn = 10;
            if (startPlay(target, dist)) return;
        }
        if (action != null) return;
        melee(target, dist);
    }

    /** The plays it may start, in the order it thinks of them. */
    private boolean startPlay(LivingEntity target, double dist) {
        BotSkill skill = skill();
        // A golden apple when low, unless it is already healing from one.
        float health = bot.getHealth() + bot.getAbsorptionAmount();
        if (health <= 11 && bot.getAbsorptionAmount() <= 0 && !bot.hasEffect(MobEffects.REGENERATION) && roll(skill.items)) {
            int apple = find(s -> s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE));
            if (apple >= 0) return start(new Eat(apple));
        }
        // An ender pearl: in from afar, or out when about to lose.
        int pearl = find(s -> s.is(Items.ENDER_PEARL));
        if (pearl >= 0 && !bot.getCooldowns().isOnCooldown(Items.ENDER_PEARL) && sees(target)) {
            if (dist > 16 && dist < 45 && roll(skill.items * 0.6)) return start(new Throw(pearl, true));
            if (health <= 6 && dist < 5 && roll(skill.items * 0.4)) return start(new Throw(pearl, false));
        }
        if (BotCrown.think(this, target, dist)) return true;
        // A TNT cart at their feet, then a flaming arrow into it.
        if (cartIn == 0 && dist > 2.5 && dist < 4.6 && target.onGround() && sees(target) && find(s -> s.is(Items.RAIL)) >= 0
                && find(s -> s.is(Items.TNT_MINECART)) >= 0 && find(s -> s.getItem() instanceof BowItem) >= 0 && hasArrows() && roll(skill.items * 0.7)) {
            cartIn = 140;
            return start(new Cart());
        }
        // Up on its elytra, and down onto them with the mace.
        // (Not while Winter SMP locks elytras in a fight, which it does as soon as it has hit you or been hit.)
        if (elytraIn == 0 && (dist > 6 || bot.kit == BotKit.ELYTRA) && bot.onGround() && canSmash() && !bot.isInWater() && openAbove(12)
                && !com.hooman.hypercrown.compat.WinterSmpCompat.glideLocked(bot)
                && (bot.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).is(Items.ELYTRA) || find(s -> s.is(Items.ELYTRA)) >= 0)
                && find(s -> s.is(Items.FIREWORK_ROCKET)) >= 0 && find(s -> s.getItem() instanceof MaceItem) >= 0 && roll(skill.items * 0.6)) {
            elytraIn = 100;
            return start(new ElytraDive());
        }
        // A wind charge under itself, then down onto them with the mace.
        int mace = find(s -> s.getItem() instanceof MaceItem), wind = find(s -> s.is(Items.WIND_CHARGE));
        double flat = Math.hypot(target.getX() - bot.getX(), target.getZ() - bot.getZ());
        if (mace >= 0 && wind >= 0 && bot.onGround() && canSmash() && !bot.getCooldowns().isOnCooldown(Items.WIND_CHARGE)
                && flat > 2 && flat < 7 && Math.abs(target.getY() - bot.getY()) < 3 && roll(skill.items * 0.45))
            return start(new MaceJump(wind, mace));
        // A shot from range.
        int ranged = find(s -> s.getItem() instanceof CrossbowItem || s.getItem() instanceof BowItem || s.getItem() instanceof PermafrostBowItem);
        if (ranged >= 0 && dist > 9 && dist < 50 && sees(target) && (!(bot.getInventory().getItem(ranged).getItem() instanceof BowItem) || hasArrows())
                && roll(0.5 + skill.items * 0.4))
            return start(new Shoot(ranged));
        return false;
    }

    private void melee(LivingEntity target, double dist) {
        BotSkill skill = skill();
        selectWeapon(target);
        Vec3 aim = perceived(target).add(0, target.getBbHeight() * 0.65, 0);
        lookAt = aim;
        float charge = bot.getAttackStrengthScale(0.5f);
        boolean inReach = canHit(target, bot.entityInteractionRange());

        // The shield: up when a hit is coming and its own swing isn't ready; down to swing.
        boolean shield = bot.getOffhandItem().getItem() instanceof ShieldItem && !bot.getCooldowns().isOnCooldown(bot.getOffhandItem().getItem());
        boolean threat = dist < 4.2 && facing(target, bot, 50) && (!(target instanceof Player p) || p.getAttackStrengthScale(0.5f) > 0.8);
        if (blockRollIn == 0) {
            blockRollIn = 10;
            blockRoll = roll(skill.block);
        }
        if (blocking) {
            blockTicks++;
            if (!shield || !threat || charge >= skill.charge || blockTicks > 30 || !bot.isUsingItem()) {
                blocking = false;
                if (bot.isUsingItem()) bot.releaseUsingItem();
            }
        } else if (shield && threat && blockRoll && charge < 0.6 && !bot.isUsingItem()) {
            blocking = bot.gameMode.useItem(bot, bot.level(), bot.getOffhandItem(), InteractionHand.OFF_HAND).consumesAction();
            blockTicks = 0;
        }
        if (blocking) slow = true;

        // Keep at the edge of its reach, circling.
        if (--strafeLeft <= 0 || bot.horizontalCollision) {
            strafeDir = rng.nextBoolean() ? 1 : -1;
            strafeLeft = 10 + rng.nextInt(25);
        }
        if (dist > 3.4) {
            forward = 1;
            sprint = true;
            if (dist < 8) strafe = strafeDir * (float) skill.strafe * 0.4f;
            // Sprint-jump in from afar (faster than running).
            if (dist > 6 && bot.onGround() && roll(skill.strafe * 0.5)) jump = true;
        } else if (dist < 2.0) {
            forward = -1;
            strafe = strafeDir * (float) skill.strafe;
        } else {
            forward = charge >= skill.charge - 0.1 ? 1 : -0.2f;
            sprint = forward > 0;
            strafe = strafeDir * (float) skill.strafe;
        }
        if (wTap > 0 && forward > 0) forward = 0;
        if (noSprint > 0) sprint = false;
        if (bot.horizontalCollision && bot.onGround()) jump = true;

        // The swing.
        if (blocking || bot.isUsingItem() || !inReach) return;
        if (wantCrit && !bot.isInWater() && !bot.onClimbable() && !bot.hasEffect(MobEffects.BLINDNESS)) {
            if (bot.onGround()) {
                if (charge >= skill.charge - 0.2) jump = true;
                return;
            }
            if (bot.fallDistance <= 0 || charge < skill.charge) return;
            sprint = false;
            bot.setSprinting(false); // a crit needs it not sprinting
        } else if (charge < skill.charge) {
            return;
        }
        hit(target);
    }

    void hit(LivingEntity target) {
        // The attribute swap: the hit keeps the sword's speed and damage (its attributes change only next tick) but is
        // the mace's (a smash if falling, and Breach); against a raised shield, the axe's, which disables it. With Breach
        // only on smashes, a mace that wouldn't smash is worth less than the sword, so it keeps the sword.
        if (bot.kit.swaps() && bot.getMainHandItem().getItem() instanceof SwordItem) {
            int other = target.isBlocking() ? hotbar(s -> s.getItem() instanceof AxeItem) 
                    : !com.hooman.hypercrown.config.HypercrownConfig.BREACH_ONLY_ON_SMASH.get() || MaceItem.canSmashAttack(bot) ? hotbar(s -> s.getItem() instanceof MaceItem) : -1;
            if (other >= 0) select(other);
        }
        boolean wasSprinting = bot.isSprinting();
        if (bot.isUsingItem()) bot.releaseUsingItem();
        bot.attack(target);
        bot.swing(InteractionHand.MAIN_HAND);
        bot.resetAttackStrengthTicker();
        wantCrit = roll(skill().crits);
        if (wasSprinting) {
            if (roll(skill().sprintReset)) {
                wTap = skill() == BotSkill.PRO ? 1 : 2 + rng.nextInt(3);
                noSprint = wTap;
            } else {
                noSprint = 20 + rng.nextInt(30);
            }
        }
    }

    /** With a totem about it and little health left, the totem goes into its off hand. */
    private void totem() {
        if (bot.getHealth() > 8 || bot.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) return;
        int slot = -1;
        for (int i = 0; i < bot.getInventory().items.size(); i++) if (bot.getInventory().items.get(i).is(Items.TOTEM_OF_UNDYING)) slot = i;
        if (slot < 0 || !roll(skill().items)) return;
        if (bot.isUsingItem()) bot.stopUsingItem();
        blocking = false;
        ItemStack off = bot.getOffhandItem();
        bot.setItemInHand(InteractionHand.OFF_HAND, bot.getInventory().items.get(slot));
        bot.getInventory().items.set(slot, off);
    }

    private void idle() {
        if (bot.tickCount % 60 == 0) noiseYaw = (rng.nextFloat() - 0.5f) * 120;
        lookAt = bot.getEyePosition().add(Vec3.directionFromRotation(0, bot.getYRot() + noiseYaw * 0.05f).scale(5));
    }

    // ------------------------------------------------------------------ the water clutch

    /** Falling far with a water bucket: water onto the ground just before it lands. */
    private boolean clutch() {
        if (bot.onGround() || bot.isInWater() || bot.isFallFlying() || bot.getAbilities().flying || bot.isPassenger()) {
            clutchRolled = false;
            return false;
        }
        if (bot.getDeltaMovement().y > -0.45 || bot.fallDistance < 4 || bot.level().dimensionType().ultraWarm()) return false;
        int bucket = find(s -> s.is(Items.WATER_BUCKET));
        if (bucket < 0) return false;
        LivingEntity over = bot.target();
        if (action instanceof Smash && over != null && Math.hypot(over.getX() - bot.getX(), over.getZ() - bot.getZ()) < 6) return false;
        Vec3 feet = bot.position();
        BlockHitResult ground = bot.level().clip(new ClipContext(feet, feet.add(0, -48, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, bot));
        if (ground.getType() == HitResult.Type.MISS) return false;
        if (!bot.level().getFluidState(ground.getBlockPos()).isEmpty()) return false; // landing in water anyway
        double height = feet.y - ground.getLocation().y;
        if (bot.fallDistance + height < 5) return false; // a fall it barely feels
        if (!clutchRolled) {
            clutchRolled = true;
            clutchOk = roll(skill().items);
        }
        if (!clutchOk) return false;
        if (action != null) {
            action = null;
            if (bot.isUsingItem()) bot.stopUsingItem();
        }
        blocking = false;
        select(bucket);
        snap(bot.getYRot(), 90);
        double reach = bot.blockInteractionRange() - 0.2;
        if (bot.getEyePosition().y - ground.getLocation().y <= reach) {
            ItemStack stack = bot.getMainHandItem();
            if (bot.gameMode.useItem(bot, bot.level(), stack, InteractionHand.MAIN_HAND).consumesAction()) {
                water = ground.getBlockPos().above();
                waterWait = 0;
            }
        }
        return true;
    }

    /**
     * Down in its clutch water: the water goes back in the bucket. Knocked out of reach of it first, it walks back to it
     * (unless it has been more than {@link #WATER_GIVE_UP} ticks, or the water is far off by then).
     */
    private boolean pickUpWater() {
        if (water == null) return false;
        if (++waterWait > WATER_GIVE_UP || !bot.level().getFluidState(water).is(FluidTags.WATER) || !bot.level().getFluidState(water).isSource()
                || bot.position().distanceToSqr(Vec3.atCenterOf(water)) > 12 * 12) {
            water = null;
            return false;
        }
        if (!bot.onGround() && !bot.isInWater()) return true;
        int bucket = find(s -> s.is(Items.BUCKET));
        if (bucket < 0) {
            water = null;
            return false;
        }
        select(bucket);
        Vec3 at = Vec3.atCenterOf(water);
        Vec3 d = at.subtract(bot.getEyePosition());
        snap((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, Mth.clamp((float) (-Mth.atan2(d.y, Math.hypot(d.x, d.z)) * Mth.RAD_TO_DEG), 0, 90));
        if (d.length() > bot.blockInteractionRange() - 0.6) {
            // Out of reach: back toward it.
            forward = 1;
            jump = bot.horizontalCollision;
            return true;
        }
        if (bot.gameMode.useItem(bot, bot.level(), bot.getMainHandItem(), InteractionHand.MAIN_HAND).consumesAction()
                && !bot.level().getFluidState(water).isSource()) {
            water = null;
            LivingEntity target = bot.target();
            if (target != null) selectWeapon(target);
            return false;
        }
        return true;
    }

    private static final int WATER_GIVE_UP = 100;

    // ------------------------------------------------------------------ cobwebs

    private @Nullable BlockPos web;
    private float webProgress;
    /** How long webs have stood in its way (it steps round them; past {@link #WEB_PATIENCE} it cuts through). */
    private int webBlocked, webSide = 1;
    private static final int WEB_PATIENCE = 60;

    /** The first cobweb {@code box} touches, or null. */
    private @Nullable BlockPos webIn(AABB box) {
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ)))
            if (bot.level().getBlockState(pos).is(net.minecraft.world.level.block.Blocks.COBWEB)) return pos.immutable();
        return null;
    }

    /**
     * Whether moving {@code forward} and {@code strafe} (its own frame) would take it into a cobweb before it could stop:
     * it looks further ahead the faster it is going (further still in the air, where it slides on).
     */
    private boolean webAhead(float forward, float strafe) {
        Vec3 move = new Vec3(strafe, 0, forward).yRot(-bot.getYRot() * Mth.DEG_TO_RAD);
        if (move.lengthSqr() < 1e-4) return false;
        double speed = bot.getDeltaMovement().horizontalDistance();
        double reach = 0.5 + speed * (bot.onGround() ? 3 : 7);
        Vec3 step = move.normalize();
        for (double d = 0.3; d < reach + 0.3; d += 0.3)
            if (webIn(bot.getBoundingBox().move(step.scale(Math.min(d, reach)))) != null) return true;
        return false;
    }

    /**
     * Steps round cobwebs rather than walking into them: sideways (the same way each time, so it doesn't dither), or, if
     * both sides are webbed too, it stops; the time it is kept back counts toward cutting through. No jumping or
     * sprinting toward one, and if it is still sliding toward one it brakes.
     */
    private void avoidWebs() {
        Vec3 sliding = bot.getDeltaMovement().multiply(1, 0, 1);
        if (sliding.lengthSqr() > 0.01 && webIn(bot.getBoundingBox().move(sliding.scale(bot.onGround() ? 3 : 7))) != null) {
            jump = false;
            sprint = false;
            Vec3 back = sliding.normalize().yRot(bot.getYRot() * Mth.DEG_TO_RAD); // into its own frame
            forward = (float) -back.z;
            strafe = (float) -back.x;
            webBlocked++;
            return;
        }
        if (forward == 0 && strafe == 0) return;
        if (!webAhead(forward, strafe)) {
            if (webBlocked > 0) webBlocked--;
            return;
        }
        webBlocked += 2;
        sprint = false;
        jump = false;
        if (strafe != 0) webSide = strafe > 0 ? 1 : -1;
        for (int side : new int[]{webSide, -webSide}) {
            if (!webAhead(0, side)) {
                webSide = side;
                forward = 0;
                strafe = side;
                return;
            }
        }
        forward = Math.min(forward, 0);
        strafe = 0;
    }

    /**
     * Caught in a cobweb: cuts it with its sword, as a player would. It steps round webs in its way ({@link #avoidWebs});
     * only when they have kept it from its target a while does it cut the one ahead (a wall of them, or a target behind one).
     */
    private boolean cutWeb(@Nullable LivingEntity target) {
        BlockPos found = null;
        AABB box = bot.getBoundingBox().inflate(0.05);
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ)))
            if (bot.level().getBlockState(pos).is(net.minecraft.world.level.block.Blocks.COBWEB)) { found = pos.immutable(); break; }
        if (found == null && webBlocked > WEB_PATIENCE && target != null && bot.distanceTo(target) > 1.5) {
            // Hemmed in: the web just ahead, toward the target, at its feet or head.
            Vec3 to = target.position().subtract(bot.position()).multiply(1, 0, 1);
            if (to.lengthSqr() > 1e-4) found = webIn(bot.getBoundingBox().move(to.normalize().scale(0.6)));
        }
        if (found == null) {
            if (web != null) bot.level().destroyBlockProgress(bot.getId(), web, -1);
            web = null;
            return false;
        }
        if (!found.equals(web)) {
            web = found;
            webProgress = 0;
        }
        if (action != null) {
            action = null;
            if (bot.isUsingItem()) bot.stopUsingItem();
        }
        blocking = false;
        int sword = hotbar(s -> s.getItem() instanceof SwordItem || s.is(Items.SHEARS));
        if (sword >= 0) select(sword);
        snapAt(Vec3.atCenterOf(web));
        BlockState state = bot.level().getBlockState(web);
        webProgress += state.getDestroyProgress(bot, bot.level(), web);
        if (bot.tickCount % 4 == 0) bot.swing(InteractionHand.MAIN_HAND);
        bot.level().destroyBlockProgress(bot.getId(), web, (int) Math.min(9, webProgress * 10));
        if (webProgress >= 1) {
            webBlocked = 0;
            bot.gameMode.destroyBlock(web);
            bot.level().destroyBlockProgress(bot.getId(), web, -1);
            web = null;
        }
        return true;
    }

    // ------------------------------------------------------------------ the plays that take a while

    boolean start(Action next) {
        if (bot.isUsingItem()) bot.stopUsingItem();
        blocking = false;
        action = next;
        return true;
    }

    /** Eats a golden apple, backing off and circling while it does. */
    private static final class Eat implements Action {
        private final int slot;
        private int ticks;
        Eat(int slot) { this.slot = slot; }

        @Override
        public boolean tick(BotBrain b, LivingEntity target) {
            if (ticks++ == 0) {
                b.select(slot);
                if (!b.bot.gameMode.useItem(b.bot, b.bot.level(), b.bot.getMainHandItem(), InteractionHand.MAIN_HAND).consumesAction()) return false;
            }
            if (!b.bot.isUsingItem() && ticks > 2) return false;
            b.lookAt = target.getEyePosition();
            b.forward = -1;
            b.strafe = b.strafeDir;
            b.slow = true;
            return ticks < 45;
        }
    }

    /** Throws an ender pearl onto the target (or away from them, to get out). */
    private static final class Throw implements Action {
        private final int slot;
        private final boolean toward;
        private int ticks;
        Throw(int slot, boolean toward) { this.slot = slot; this.toward = toward; }

        @Override
        public boolean tick(BotBrain b, LivingEntity target) {
            b.select(slot);
            float yaw, pitch;
            if (toward) {
                float[] aim = b.ballistic(target.position().add(0, 0.5, 0), 1.5, 0.03);
                if (aim == null) return false;
                yaw = aim[0];
                pitch = aim[1];
            } else {
                Vec3 away = b.bot.position().subtract(target.position());
                yaw = (float) (Mth.atan2(away.z, away.x) * Mth.RAD_TO_DEG) - 90;
                pitch = -30;
            }
            b.snap(yaw, pitch);
            if (++ticks < 3) return true;
            b.bot.gameMode.useItem(b.bot, b.bot.level(), b.bot.getMainHandItem(), InteractionHand.MAIN_HAND);
            return false;
        }
    }

    /** Jumps, fires a wind charge at its feet to go up high, and comes down on the target with the mace. */
    private static final class MaceJump implements Smash {
        private final int wind, mace;
        private int ticks;
        private boolean launched;
        MaceJump(int wind, int mace) { this.wind = wind; this.mace = mace; }

        @Override
        public boolean tick(BotBrain b, LivingEntity target) {
            SparringBot bot = b.bot;
            ticks++;
            if (!launched) {
                if (ticks == 1) {
                    b.jump = true;
                    b.lookAt = target.getEyePosition();
                    return true;
                }
                b.select(wind);
                b.snap(bot.getYRot(), 89);
                bot.gameMode.useItem(bot, bot.level(), bot.getMainHandItem(), InteractionHand.MAIN_HAND);
                launched = true;
                return true;
            }
            if (!b.canSmash()) return false; // slowed in the air: no smash to be had, so back to the sword
            b.select(mace);
            b.lookAt = target.position().add(0, target.getBbHeight() * 0.5, 0);
            double flat = Math.hypot(target.getX() - bot.getX(), target.getZ() - bot.getZ());
            b.forward = flat > 0.8 ? 1 : 0;
            if (bot.getDeltaMovement().y < 0 && bot.fallDistance > 1.5 && b.canHit(target, bot.entityInteractionRange())) {
                b.hit(target);
                return false;
            }
            return ticks < 70 && !(bot.onGround() && ticks > 6);
        }
    }

    /**
     * TNT carting: a rail at (or next to) the target's feet, a TNT minecart on it, a few steps back, and a flaming arrow
     * into the cart. The rail is taken up again afterwards ({@link BotCarts}).
     */
    private static final class Cart implements Action {
        private int ticks;
        private @Nullable BlockPos rail;
        private @Nullable net.minecraft.world.entity.vehicle.MinecartTNT cart;
        private int drawn;

        @Override
        public boolean tick(BotBrain b, LivingEntity target) {
            SparringBot bot = b.bot;
            ticks++;
            if (ticks == 1) {
                rail = b.railSpot(target);
                if (rail == null) return false;
                b.select(b.find(s -> s.is(Items.RAIL)));
                b.snapAt(Vec3.atBottomCenterOf(rail));
                BlockPos below = rail.below();
                bot.gameMode.useItemOn(bot, bot.level(), bot.getMainHandItem(), InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(below).add(0, 0.5, 0), net.minecraft.core.Direction.UP, below, false));
                if (!(bot.level().getBlockState(rail).getBlock() instanceof net.minecraft.world.level.block.BaseRailBlock)) return false;
                BotCarts.placedRail(bot, rail);
                return true;
            }
            if (ticks == 2) {
                b.select(b.find(s -> s.is(Items.TNT_MINECART)));
                bot.gameMode.useItemOn(bot, bot.level(), bot.getMainHandItem(), InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atBottomCenterOf(rail).add(0, 0.1, 0), net.minecraft.core.Direction.UP, rail, false));
                var carts = bot.level().getEntitiesOfClass(net.minecraft.world.entity.vehicle.MinecartTNT.class, new AABB(rail).inflate(0.5));
                if (carts.isEmpty()) return false;
                cart = carts.get(carts.size() - 1);
                BotCarts.placedCart(bot, cart);
                return true;
            }
            if (cart == null || cart.isRemoved() || ticks > 90) return false;
            // Back out of the blast, then turn and shoot it.
            if (ticks < 18) {
                Vec3 from = bot.position().subtract(cart.position()).multiply(1, 0, 1);
                if (from.lengthSqr() < 1e-4) from = new Vec3(1, 0, 0);
                b.lookAt = bot.getEyePosition().add(from.normalize().scale(5));
                b.forward = 1;
                b.sprint = true;
                return true;
            }
            b.select(b.find(s -> s.getItem() instanceof BowItem));
            float[] aim = b.ballistic(cart.position().add(0, 0.4, 0), 2.2, 0.05);
            if (aim != null) b.snapToward(aim[0], aim[1]);
            if (!bot.isUsingItem()) {
                drawn = 0;
                if (!bot.gameMode.useItem(bot, bot.level(), bot.getMainHandItem(), InteractionHand.MAIN_HAND).consumesAction()) return false;
            }
            b.slow = true;
            if (++drawn >= 10 && b.facingAim(aim)) bot.releaseUsingItem();
            return true;
        }
    }

    /** Where a rail can go under the target, or between them and it, within its reach; null if nowhere. */
    @Nullable BlockPos railSpot(LivingEntity target) {
        BlockPos feet = target.blockPosition();
        Vec3 toward = bot.position().subtract(target.position()).multiply(1, 0, 1);
        BlockPos[] tries = {feet, toward.lengthSqr() > 1e-4 ? BlockPos.containing(target.position().add(toward.normalize())) : feet};
        BlockState rail = net.minecraft.world.level.block.Blocks.RAIL.defaultBlockState();
        for (BlockPos pos : tries) {
            BlockState here = bot.level().getBlockState(pos);
            if (!here.canBeReplaced() || !rail.canSurvive(bot.level(), pos)) continue;
            if (bot.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) > bot.blockInteractionRange()) continue;
            return pos;
        }
        return null;
    }

    /**
     * Elytra macing: takes off (its elytra on), climbs on rockets, circling, to well above the target, dives at them,
     * and close in swaps its elytra for its chestplate, so it stops gliding but keeps its fall, for a mace smash. It
     * lands in its chestplate; the next take-off puts the elytra back on.
     */
    private static final class ElytraDive implements Smash {
        private int ticks, rocketIn, phase, flying;
        private boolean diving;

        @Override
        public boolean tick(BotBrain b, LivingEntity target) {
            SparringBot bot = b.bot;
            ticks++;
            if (ticks > 500) return false;
            Vec3 to = target.position().subtract(bot.position());
            double flat = Math.hypot(to.x, to.z), above = bot.getY() - target.getY();
            if (phase == 0) { // on the ground: elytra on, jump
                if (!b.wear(Items.ELYTRA)) return false;
                b.jump = true;
                b.lookAt = target.getEyePosition();
                phase = 1;
                return true;
            }
            if (phase == 1) { // in the air: open the elytra near the top of the jump, and a rocket
                if (bot.onGround() && ticks > 4) return b.landedBack(); // came down before it could open (a jump cut short)
                if (bot.getDeltaMovement().y > 0.05) return true;
                if (!bot.isFallFlying() && !bot.tryToStartFallFlying()) return ticks < 20 || b.elytraFailed();
                b.snap(b.yawTo(target) + 90, -45);
                b.rocket();
                rocketIn = 22;
                phase = 2;
                return true;
            }
            if (phase == 2) { // flying
                flying++;
                if (!bot.isFallFlying()) {
                    if (flying < 10) return b.elytraFailed(); // stopped as soon as it started: not let glide
                    return !bot.onGround() && ticks < 300;
                }
                if (flying == 20) b.elytraFails = 0;
                if (--rocketIn < 0 && !diving) {
                    b.rocket();
                    rocketIn = 22;
                }
                if (!diving) {
                    // Climbing, round the target (straight at them while far).
                    float yaw = b.yawTo(target) + (flat < 24 ? 75 : 0);
                    b.snapToward(yaw, above < 14 ? -40 : -5);
                    if (above >= 16 && flat < above * 1.3 && flat > 3) diving = true;
                    return true;
                }
                b.lookAt = target.position().add(0, target.getBbHeight() * 0.5, 0);
                if (above < 2) diving = false; // missed under it: up again
                // Close: elytra off (chestplate on), so it falls rather than glides, keeping its speed and its fall.
                if (bot.distanceTo(target) < 7 && above > 2.5) {
                    b.wear(Items.NETHERITE_CHESTPLATE);
                    phase = 3;
                }
                return true;
            }
            // Falling onto them.
            if (!b.canSmash()) return false;
            b.select(b.find(s -> s.getItem() instanceof MaceItem));
            b.lookAt = target.position().add(0, target.getBbHeight() * 0.5, 0);
            b.forward = flat > 0.6 ? 1 : 0;
            if (bot.fallDistance > 1.5 && b.canHit(target, bot.entityInteractionRange())) {
                b.hit(target);
                return false;
            }
            return !bot.onGround();
        }
    }

    /** A take-off that didn't glide: its chestplate back on, and after two in a row, a minute before it tries again. False (the dive is over). */
    boolean elytraFailed() {
        elytraFails++;
        elytraIn = elytraFails >= 2 ? 1200 : 100;
        wear(Items.NETHERITE_CHESTPLATE);
        return false;
    }

    /** A take-off that came down before the elytra could be tried: no fault of the elytra; it tries again as usual. */
    boolean landedBack() {
        wear(Items.NETHERITE_CHESTPLATE);
        return false;
    }

    /** Puts on its elytra or its chestplate (whichever {@code item} names) from its inventory; whether it is now worn. */
    boolean wear(net.minecraft.world.item.Item item) {
        var chest = net.minecraft.world.entity.EquipmentSlot.CHEST;
        if (bot.getItemBySlot(chest).is(item)) return true;
        var items = bot.getInventory().items;
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).is(item) && !(item == Items.NETHERITE_CHESTPLATE && items.get(i).getItem() instanceof net.minecraft.world.item.ArmorItem armour
                    && armour.getEquipmentSlot() == chest)) continue;
            ItemStack worn = bot.getItemBySlot(chest);
            bot.setItemSlot(chest, items.get(i));
            items.set(i, worn);
            return true;
        }
        return false;
    }

    /** Whether there is open air for {@code blocks} above it, to take off into. */
    boolean openAbove(int blocks) {
        BlockPos head = bot.blockPosition().above(2);
        for (int i = 0; i < blocks; i++) if (!bot.level().getBlockState(head.above(i)).getCollisionShape(bot.level(), head.above(i)).isEmpty()) return false;
        return true;
    }

    /** A rocket, while gliding. */
    void rocket() {
        int slot = find(s -> s.is(Items.FIREWORK_ROCKET));
        if (slot < 0) return;
        int was = bot.getInventory().selected;
        select(slot);
        bot.gameMode.useItem(bot, bot.level(), bot.getMainHandItem(), InteractionHand.MAIN_HAND);
        select(was);
    }

    float yawTo(LivingEntity target) {
        return (float) (Mth.atan2(target.getZ() - bot.getZ(), target.getX() - bot.getX()) * Mth.RAD_TO_DEG) - 90;
    }

    /** Draws its bow (or charges its crossbow) and shoots, leading the target. */
    private static final class Shoot implements Action {
        private final int slot;
        private int ticks, drawn;
        Shoot(int slot) { this.slot = slot; }

        @Override
        public boolean tick(BotBrain b, LivingEntity target) {
            SparringBot bot = b.bot;
            b.select(slot);
            ItemStack weapon = bot.getMainHandItem();
            double dist = bot.distanceTo(target);
            if (dist < 4.5 || ++ticks > 80) return false;
            boolean crossbow = weapon.getItem() instanceof CrossbowItem;
            double speed = crossbow ? 3.15 : weapon.getItem() instanceof PermafrostBowItem ? 4.0 : 3.0;
            double gravity = weapon.getItem() instanceof PermafrostBowItem ? 0.02 : 0.05;
            float[] aim = b.ballistic(b.lead(target, dist / speed).add(0, target.getBbHeight() * 0.6, 0), speed, gravity);
            if (aim != null) b.snapToward(aim[0], aim[1]);
            b.strafe = b.strafeDir * 0.6f;
            if (crossbow && CrossbowItem.isCharged(weapon)) {
                if (b.facingAim(aim)) {
                    bot.gameMode.useItem(bot, bot.level(), weapon, InteractionHand.MAIN_HAND);
                    return false;
                }
                return true;
            }
            if (!bot.isUsingItem()) {
                if (drawn > 0) return false; // let go: shot, or charged (a crossbow's turn to fire next tick)
                if (!bot.gameMode.useItem(bot, bot.level(), weapon, InteractionHand.MAIN_HAND).consumesAction()) return false;
            }
            b.slow = true;
            drawn++;
            int need = crossbow ? CrossbowItem.getChargeDuration(weapon, bot) + 1 : weapon.getItem() instanceof PermafrostBowItem ? 11 : 21;
            if (drawn >= need && (crossbow || b.facingAim(aim))) {
                bot.releaseUsingItem();
                if (crossbow) {
                    drawn = 0;
                    return true;
                }
                return false;
            }
            return true;
        }
    }

    /** Holds one of the crown's moves for a while, looking at the target (or away from them), then lets go. */
    static final class Hold implements Action {
        private final Runnable press, release;
        private final int ticks;
        private final boolean away, still;
        private int held;
        Hold(Runnable press, Runnable release, int ticks, boolean away, boolean still) {
            this.press = press;
            this.release = release;
            this.ticks = ticks;
            this.away = away;
            this.still = still;
        }

        @Override
        public boolean tick(BotBrain b, LivingEntity target) {
            if (held++ == 0) press.run();
            Vec3 at = target.position().add(0, target.getBbHeight() * 0.6, 0);
            if (away) {
                Vec3 from = b.bot.position().subtract(target.position()).multiply(1, 0, 1);
                if (from.lengthSqr() < 1e-4) from = new Vec3(1, 0, 0);
                at = b.bot.getEyePosition().add(from.normalize().scale(6));
                b.forward = 1; // running from them, the jet at them
            }
            b.lookAt = at;
            if (!still && !away) {
                b.forward = 1;
                b.sprint = true;
            }
            if (held >= ticks) {
                if (!away) b.snapAt(at);
                else b.snap(b.bot.getYRot(), 0);
                release.run();
                return false;
            }
            return true;
        }
    }

    // ------------------------------------------------------------------ looking

    /** Where it sees the target: where they were its reaction time ago. */
    Vec3 perceived(LivingEntity target) {
        int back = Math.min(skill().reaction, seen.size() - 1);
        if (back <= 0) return target.position();
        return seen.stream().skip(seen.size() - 1 - back).findFirst().orElse(target.position());
    }

    /** Where the target will be in {@code ticks}, by how it has been moving. */
    Vec3 lead(LivingEntity target, double ticks) {
        Vec3 now = perceived(target);
        if (seen.size() < 3) return now;
        Vec3 velocity = target.position().subtract(seen.stream().skip(seen.size() - 3).findFirst().orElse(target.position())).scale(0.5);
        return now.add(velocity.x * ticks, 0, velocity.z * ticks);
    }

    /** The yaw and pitch to throw or shoot something at {@code speed} (with {@code gravity}) onto {@code at}, or null if it can't reach. */
    @Nullable float[] ballistic(Vec3 at, double speed, double gravity) {
        Vec3 d = at.subtract(bot.getEyePosition());
        double flat = Math.hypot(d.x, d.z);
        double v2 = speed * speed;
        double root = v2 * v2 - gravity * (gravity * flat * flat + 2 * d.y * v2);
        if (root < 0) return null;
        double angle = Math.atan((v2 - Math.sqrt(root)) / (gravity * flat));
        float yaw = (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90;
        return new float[]{yaw, (float) (-angle * Mth.RAD_TO_DEG)};
    }

    boolean facingAim(@Nullable float[] aim) {
        if (aim == null) return false;
        return Math.abs(Mth.wrapDegrees(aim[0] - bot.getYRot())) < 3 + skill().aimNoise && Math.abs(aim[1] - bot.getXRot()) < 3 + skill().aimNoise;
    }

    /** Turns at once (a flick), off by its aim's wander. */
    void snap(float yaw, float pitch) {
        setLook(yaw + noiseYaw * 0.5f, pitch + noisePitch * 0.5f);
    }

    void snapAt(Vec3 at) {
        Vec3 d = at.subtract(bot.getEyePosition());
        snap((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, (float) (-Mth.atan2(d.y, Math.hypot(d.x, d.z)) * Mth.RAD_TO_DEG));
    }

    /** Turns toward a yaw and pitch at its turning speed. */
    void snapToward(float yaw, float pitch) {
        float turn = skill().turn;
        setLook(bot.getYRot() + Mth.clamp(Mth.wrapDegrees(yaw + noiseYaw - bot.getYRot()), -turn, turn),
                bot.getXRot() + Mth.clamp(pitch + noisePitch - bot.getXRot(), -turn, turn));
        lookAt = null;
    }

    private void setLook(float yaw, float pitch) {
        bot.setYRot(yaw);
        bot.setXRot(Mth.clamp(pitch, -90, 90));
        bot.setYHeadRot(yaw);
    }

    /** Sets its keys and turns toward where it wants to look. */
    private void apply() {
        float aimNoise = skill().aimNoise;
        noiseYaw = Mth.clamp(noiseYaw + (float) rng.nextGaussian() * aimNoise * 0.25f, -aimNoise, aimNoise);
        noisePitch = Mth.clamp(noisePitch + (float) rng.nextGaussian() * aimNoise * 0.15f, -aimNoise * 0.6f, aimNoise * 0.6f);
        if (lookAt != null) {
            Vec3 d = lookAt.subtract(bot.getEyePosition());
            snapToward((float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, (float) (-Mth.atan2(d.y, Math.hypot(d.x, d.z)) * Mth.RAD_TO_DEG));
        }
        avoidWebs();
        if (dangerAhead()) {
            forward = Math.min(forward, 0);
            strafe = 0;
            sprint = false;
        }
        // A person's own game slows them while they use an item or sneak; there is no game here, so it slows itself.
        float scale = slow || bot.isUsingItem() ? 0.2f : 1f;
        bot.zza = Mth.clamp(forward, -1, 1) * 0.98f * scale;
        bot.xxa = Mth.clamp(strafe, -1, 1) * 0.98f * scale;
        bot.setJumping(jump);
        boolean canSprint = sprint && forward > 0 && scale == 1 && !bot.isUsingItem() && bot.getFoodData().getFoodLevel() > 6 && !bot.horizontalCollision;
        if (bot.isSprinting() != canSprint) bot.setSprinting(canSprint);
    }

    /** A drop of more than a few blocks, or lava or fire, just ahead of where it is going (it won't walk into those). */
    private boolean dangerAhead() {
        if (!bot.onGround() || (forward <= 0 && strafe == 0)) return false;
        Vec3 move = new Vec3(strafe, 0, Math.max(forward, 0)).yRot(-bot.getYRot() * Mth.DEG_TO_RAD);
        if (move.lengthSqr() < 1e-4) return false;
        Vec3 probe = bot.position().add(move.normalize().scale(0.9));
        BlockPos at = BlockPos.containing(probe);
        for (int down = 0; down <= 4; down++) {
            BlockPos pos = at.below(down);
            BlockState state = bot.level().getBlockState(pos);
            if (state.getFluidState().is(FluidTags.LAVA) || state.is(net.minecraft.tags.BlockTags.FIRE)) return true;
            if (!state.getCollisionShape(bot.level(), pos).isEmpty() || state.getFluidState().is(FluidTags.WATER)) return false;
        }
        return find(s -> s.is(Items.WATER_BUCKET)) < 0; // a long drop, unless it can clutch it
    }

    // ------------------------------------------------------------------ hitting

    /** Whether its crosshair is on the target within {@code reach}, with nothing in the way. */
    boolean canHit(LivingEntity target, double reach) {
        Vec3 eye = bot.getEyePosition();
        Vec3 end = eye.add(bot.getViewVector(1f).scale(reach));
        AABB box = target.getBoundingBox().inflate(target.getPickRadius() + 0.05);
        Vec3 hit = box.contains(eye) ? eye : box.clip(eye, end).orElse(null);
        if (hit == null) return false;
        BlockHitResult blocks = bot.level().clip(new ClipContext(eye, hit, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, bot));
        return blocks.getType() == HitResult.Type.MISS;
    }

    boolean sees(LivingEntity target) {
        return bot.hasLineOfSight(target);
    }

    /** Whether {@code who} faces {@code at}, within {@code degrees} either way. */
    static boolean facing(LivingEntity who, LivingEntity at, double degrees) {
        Vec3 to = at.position().subtract(who.position()).multiply(1, 0, 1);
        if (to.lengthSqr() < 1e-4) return true;
        Vec3 look = who.getViewVector(1f).multiply(1, 0, 1);
        if (look.lengthSqr() < 1e-4) return true;
        return look.normalize().dot(to.normalize()) > Math.cos(Math.toRadians(degrees));
    }

    // ------------------------------------------------------------------ items

    /**
     * Takes out its weapon: its axe against a raised shield (and only then), else ice from Glaciate, else its sword (a
     * sword's speed wins a fight over an axe's heavier, slower hits), else whatever hits hardest.
     */
    void selectWeapon(LivingEntity target) {
        if (target.isBlocking()) {
            int axe = hotbar(s -> s.getItem() instanceof AxeItem);
            if (axe >= 0) {
                select(axe);
                return;
            }
        }
        if (bot.getMainHandItem().getItem() instanceof GlaciateItem && !bot.getMainHandItem().is(com.hooman.hypercrown.registry.ModRegistries.ICE_SHIELD.get())) return;
        int best = -1;
        double bestDamage = 0;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = bot.getInventory().getItem(i);
            double damage = damageOf(stack);
            if (stack.getItem() instanceof GlaciateItem && !stack.is(com.hooman.hypercrown.registry.ModRegistries.ICE_SHIELD.get())) damage += 100;
            else if (stack.getItem() instanceof SwordItem) damage += 50;
            else if (stack.getItem() instanceof AxeItem || stack.getItem() instanceof MaceItem) damage -= 20; // only for shields, smashes and swaps
            if (damage > bestDamage) {
                bestDamage = damage;
                best = i;
            }
        }
        if (best >= 0) select(best);
    }

    private double damageOf(ItemStack stack) {
        final double[] damage = {0};
        stack.forEachModifier(net.minecraft.world.entity.EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.is(Attributes.ATTACK_DAMAGE)) damage[0] += modifier.amount();
        });
        return damage[0];
    }

    private boolean hasArrows() {
        return find(s -> s.is(net.minecraft.tags.ItemTags.ARROWS)) >= 0 || !bot.getProjectile(new ItemStack(Items.BOW)).isEmpty();
    }

    /** A hotbar slot holding such an item, or -1. */
    int hotbar(Predicate<ItemStack> what) {
        for (int i = 0; i < 9; i++) if (what.test(bot.getInventory().getItem(i))) return i;
        return -1;
    }

    /** A hotbar slot holding such an item, bringing it to the hotbar from the rest of the inventory if need be; -1 if none. */
    int find(Predicate<ItemStack> what) {
        int slot = hotbar(what);
        if (slot >= 0) return slot;
        var items = bot.getInventory().items;
        for (int i = 9; i < items.size(); i++) {
            if (!what.test(items.get(i))) continue;
            int free = hotbar(ItemStack::isEmpty);
            int to = free >= 0 ? free : 7;
            ItemStack moved = items.get(to);
            items.set(to, items.get(i));
            items.set(i, moved);
            return to;
        }
        return -1;
    }

    void select(int slot) {
        if (slot < 0 || slot > 8 || bot.getInventory().selected == slot) return;
        if (bot.isUsingItem() && bot.getUsedItemHand() == InteractionHand.MAIN_HAND) bot.stopUsingItem();
        bot.getInventory().selected = slot;
    }

    /** Whether a mace smash could work now: not with Slow Falling or Levitation, which take away the fall it needs. */
    boolean canSmash() {
        return !bot.hasEffect(MobEffects.SLOW_FALLING) && !bot.hasEffect(MobEffects.LEVITATION);
    }

    boolean roll(double chance) {
        return rng.nextDouble() < chance;
    }
}
