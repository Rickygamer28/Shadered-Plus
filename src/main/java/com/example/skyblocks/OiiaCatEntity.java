package com.example.skyblocks;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import org.jetbrains.annotations.Nullable;

/**
 * The OIIA cat as a companion (fed a fish, an OIIA cat block hops off it - OiiaCatBlock). It follows you about; it naps
 * in its cat bed (or curled up on or by anything warm: a hearth, lava lamps, a magma basin, a lit furnace or campfire, a
 * bed); it eats from its bowl when it's hungry; it scratches its post, climbs its cat tree, squeezes into boxes, plays
 * round plushies, chases yarn balls, stalks a feather wand and a laser dot, and walks through cat flaps. All that keeps
 * it happy (petting it tells you how happy), and a happy cat now and then leaves you a little gift. Pet it and it does
 * its spin. Sneak-click: sit / follow. Fish heal it; a dye colours its collar.
 * Drawn by client/OiiaCatEntityRenderer with the OIIA model.
 */
public class OiiaCatEntity extends TamableAnimal {
    public static final byte AWAKE = 0, NAPPING = 1, PLAYING = 2, SCRATCHING = 3, EATING = 4, BOXED = 5, PERCHED = 6;
    /** With another cat it knows: grooming it, being groomed (eyes half shut, leaning in), touching noses hello. */
    public static final byte GROOMING = 7, GROOMED = 8, GREETING = 9;
    /** Lying in its window perch looking out; sat by a pond or tank watching the fish. */
    public static final byte WINDOW = 10, FISHING = 11;
    /** Kneading its bed before a nap; lapping at its water; being brushed; flopped on its side after its zoomies. */
    public static final byte KNEADING = 12, DRINKING = 13, BRUSHED = 14, LOUNGING = 15;
    /** Startled by a monster close by (back arched, tail puffed, a hiss, a hop away); rolled over showing its belly; and,
     * its belly rubbed, the trap: all four paws round your hand. */
    public static final byte STARTLED = 16, BELLY = 17, GRAB = 18;
    /** Sat up posing for someone's camera (looked at through it): ears and whiskers forward, eyes on the lens. */
    public static final byte POSING = 19;
    /** (Its mouth: a meow, a hiss - for the client to open it.) */
    public static final byte MEOW_EVENT = 75, HISS_EVENT = 76;
    /** (Brushed: tufts of its fur floating off - on the client.) */
    public static final byte FUR_EVENT = 74;
    public static final byte SWAT_EVENT = 72, CHATTER_EVENT = 73;
    /** Its entity event for being petted: the spin. */
    public static final byte SPIN_EVENT = 71;
    /** How long the spin is (the OIIA animation's loop), in ticks. */
    public static final int SPIN_TICKS = 97;
    private static final EntityDataAccessor<Byte> MOOD = SynchedEntityData.defineId(OiiaCatEntity.class, EntityDataSerializers.BYTE);
    /** Its collar's dye colour (DyeColor id). */
    private static final EntityDataAccessor<Byte> COLLAR = SynchedEntityData.defineId(OiiaCatEntity.class, EntityDataSerializers.BYTE);

    /** Client: when it was last petted (its tickCount), for the spin. */
    public int spinStart = -1000;
    /** Client: its models (Shadered's renderables). */
    public Object clientModel, clientSpinModel, clientParts;
    /** (Client: the coat its models were made in.) */
    public int clientCoat = -1;
    private int spinUntil, napCooldown = 200, playCooldown = 100, sunCooldown = 600;
    private int scratchCooldown = 600, boxCooldown = 800, perchCooldown = 900, yarnCooldown, petCooldown, giftCooldown = 6000;
    /** Ticks till it seeks out another cat again (grooming, a chase). */
    private int socialCooldown = 300;
    private int windowCooldown = 1200, fishCooldown = 900;
    /** Ticks till it's thirsty again; till it'll be brushed again; till its next zoomies. */
    private int thirst = 4000, brushCooldown, zoomCooldown = 6000;
    /** A bell rung for it (by its owner): where, and till when it stays by it. */
    @Nullable
    private BlockPos bellAt;
    private int bellUntil;
    /** The cat grooming it (and till when: the groomer keeps putting that off while it grooms). */
    @Nullable
    private OiiaCatEntity groomer;
    private int groomedUntil;
    /** A chase it's in with another cat (both have it). */
    @Nullable
    private Chase chase;
    /** When a goal last held it in a pose with another cat (a pose nothing holds any more goes back to awake). */
    private int socialTick;
    /** Ticks till it's hungry again. */
    private int hunger = 6000;
    /** How happy it is, 0 .. 100. */
    private int happiness = 50;
    private int startleCooldown, startleUntil, bellyCooldown = 2400, grabUntil;
    /** Client: when it last meowed, hissed (ticks). */
    public int meowStart = -1000, hissStart = -1000;

    public OiiaCatEntity(EntityType<? extends TamableAnimal> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 12.0).add(Attributes.MOVEMENT_SPEED, 0.3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(MOOD, AWAKE);
        builder.define(COLLAR, (byte) DyeColor.RED.getId());
        builder.define(COAT, (byte) 0);
        builder.define(HAT, ItemStack.EMPTY);
    }

    public byte mood() {
        return entityData.get(MOOD);
    }

    /** Its coat (OiiaCatCoat). */
    private static final EntityDataAccessor<Byte> COAT = SynchedEntityData.defineId(OiiaCatEntity.class, EntityDataSerializers.BYTE);

    public int coat() {
        return OiiaCatCoat.clamp(entityData.get(COAT));
    }

    public void setCoat(int coat) {
        entityData.set(COAT, (byte) OiiaCatCoat.clamp(coat));
    }

    /** Its hat (an item: a dyed leather cap - a beanie in its colour; a flower - a flower crown; a carved pumpkin - a pumpkin hat). */
    private static final EntityDataAccessor<ItemStack> HAT = SynchedEntityData.defineId(OiiaCatEntity.class, EntityDataSerializers.ITEM_STACK);

    public ItemStack hat() {
        return entityData.get(HAT);
    }

    /** What an item makes, worn: 1 a beanie, 2 a flower crown, 3 a pumpkin hat; 0 nothing. */
    public static int hatKind(ItemStack stack) {
        if (stack.is(Items.LEATHER_HELMET)) return 1;
        if (stack.is(ItemTags.SMALL_FLOWERS)) return 2;
        if (stack.is(Items.CARVED_PUMPKIN)) return 3;
        return 0;
    }

    /** A new cat (a spawn egg's, say): any coat. */
    @Override
    public net.minecraft.world.entity.SpawnGroupData finalizeSpawn(net.minecraft.world.level.ServerLevelAccessor level, net.minecraft.world.DifficultyInstance difficulty,
                                                                   net.minecraft.world.entity.MobSpawnType type, @org.jetbrains.annotations.Nullable net.minecraft.world.entity.SpawnGroupData data) {
        if (type != net.minecraft.world.entity.MobSpawnType.CONVERSION) setCoat(random.nextInt(OiiaCatCoat.COUNT));
        return super.finalizeSpawn(level, difficulty, type, data);
    }

    /** The render test's: set what it's doing. */
    public void testMood(byte mood) {
        setMood(mood);
    }

    /** (The render test: a hat put straight on it.) */
    public void testHat(ItemStack hat) {
        entityData.set(HAT, hat.copyWithCount(1));
    }

    private void setMood(byte mood) {
        entityData.set(MOOD, mood);
    }

    public DyeColor collar() {
        return DyeColor.byId(entityData.get(COLLAR));
    }

    /** Happier (or less happy) by this much; a big lift shows (hearts). */
    void cheer(int by) {
        int before = happiness;
        happiness = Mth.clamp(happiness + by, 0, 100);
        if (by >= 5 && happiness > before) {
            level().broadcastEntityEvent(this, (byte) 7);
        }
    }

    public int happiness() {
        return happiness;
    }

    /** Client: spinning now (petted), and how far into it (seconds). */
    public float spinSeconds(float partialTick) {
        SpinPadBlockEntity pad = spinPad();
        return pad != null ? pad.spinSeconds(partialTick) : (tickCount - spinStart + partialTick) / 20.0F;
    }

    public boolean spinning() {
        return tickCount - spinStart < SPIN_TICKS || spinPad() != null;
    }

    /** Client: the spin pad it's spinning on, if it is (SpinPadBlockEntity). */
    @org.jetbrains.annotations.Nullable
    public SpinPadBlockEntity spinPad() {
        SpinPadBlockEntity pad = SpinPadBlockEntity.at(level(), blockPosition());
        return pad != null && pad.clientSpeed > 0.02F && pad.occupied() ? pad : null;
    }

    /** Until when it's on a spin pad (server): it doesn't go off after its owner. */
    private int padUntil;

    /** On a spin pad (server, each tick it's there): it stays put in the middle, awake, spinning. */
    public void holdOnPad(net.minecraft.core.BlockPos pad) {
        spinUntil = Math.max(spinUntil, tickCount + 5);
        padUntil = tickCount + 5;
        if (mood() != AWAKE) {
            setMood(AWAKE);
        }
        double x = pad.getX() + 0.5, z = pad.getZ() + 0.5;
        if ((getX() - x) * (getX() - x) + (getZ() - z) * (getZ() - z) > 0.01) {
            moveTo(x, getY(), z, getYRot(), getXRot());
        }
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new SitWhenOrderedToGoal(this));
        goalSelector.addGoal(2, new BeGroomedGoal());
        goalSelector.addGoal(2, new BellGoal());
        goalSelector.addGoal(2, new BedtimeGoal());
        goalSelector.addGoal(4, new DrinkGoal());
        goalSelector.addGoal(5, new ZoomiesGoal());
        goalSelector.addGoal(5, new BellyGoal());
        goalSelector.addGoal(3, new ChaseGoal());
        goalSelector.addGoal(3, new LaserGoal());
        goalSelector.addGoal(3, new WandGoal());
        goalSelector.addGoal(4, new EatGoal());
        goalSelector.addGoal(4, new YarnGoal());
        goalSelector.addGoal(2, new PoseGoal());
        goalSelector.addGoal(5, new NapGoal());
        goalSelector.addGoal(5, new SunGoal());
        goalSelector.addGoal(5, new ScratchGoal());
        goalSelector.addGoal(5, new BoxGoal());
        goalSelector.addGoal(5, new PerchGoal());
        goalSelector.addGoal(5, new PlayGoal());
        goalSelector.addGoal(5, new GroomGoal());
        goalSelector.addGoal(5, new WindowGoal());
        goalSelector.addGoal(5, new FishGoal());
        goalSelector.addGoal(5, new SpinPadGoal());
        goalSelector.addGoal(6, new FollowOwnerGoal(this, 1.0, 10.0F, 3.0F) {
            @Override
            public boolean canUse() {
                return !wandering && tickCount >= padUntil && super.canUse();
            }

            @Override
            public boolean canContinueToUse() {
                return !wandering && tickCount >= padUntil && super.canContinueToUse();
            }
        });
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 0.8) {
            @Override
            public boolean canUse() {
                // (wandering, it potters about a bit more)
                if (wandering && !isOrderedToSit()) {
                    setInterval(60);
                } else {
                    setInterval(120);
                }
                return super.canUse();
            }
        });
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (napCooldown > 0) napCooldown--;
        if (sunCooldown > 0) sunCooldown--;
        if (playCooldown > 0) playCooldown--;
        if (scratchCooldown > 0) scratchCooldown--;
        if (boxCooldown > 0) boxCooldown--;
        if (perchCooldown > 0) perchCooldown--;
        if (yarnCooldown > 0) yarnCooldown--;
        if (petCooldown > 0) petCooldown--;
        if (giftCooldown > 0) giftCooldown--;
        if (socialCooldown > 0) socialCooldown--;
        if (windowCooldown > 0) windowCooldown--;
        if (fishCooldown > 0) fishCooldown--;
        byte m = mood();
        if ((m == GROOMING || m == GROOMED || m == GREETING) && tickCount - socialTick > 10 && !isNoAi()) {
            setMood(AWAKE); // (left in a pose with another cat that nothing's holding it in)
        }
        if (hunger > 0) hunger--;
        if (thirst > 0) thirst--;
        if (brushCooldown > 0) brushCooldown--;
        if (zoomCooldown > 0) zoomCooldown--;
        if (m == BRUSHED && tickCount - socialTick > 60) setMood(AWAKE); // (brushed long enough: back to itself)
        if (startleCooldown > 0) startleCooldown--;
        if (bellyCooldown > 0) bellyCooldown--;
        if (m == STARTLED) {
            getNavigation().stop();
            if (tickCount > startleUntil && !isNoAi()) setMood(AWAKE); // (a test cat, held: stays startled)
        } else if (startleCooldown == 0 && tickCount % 5 == 0 && !isNoAi() && calm(m)) {
            net.minecraft.world.entity.monster.Monster near = level().getNearestEntity(net.minecraft.world.entity.monster.Monster.class,
                    net.minecraft.world.entity.ai.targeting.TargetingConditions.forNonCombat().range(5.5), this, getX(), getY(), getZ(),
                    getBoundingBox().inflate(5.5, 2.5, 5.5));
            if (near != null) startle(near);
        }
        if (isTame() && tickCount % 1200 == 0) {
            happiness = Math.max(0, happiness - 1); // (it wants things to do)
        }
        if (happiness >= 70 && tickCount % 600 == 0 && getHealth() < getMaxHealth()) {
            heal(1.0F);
        }
        if (happiness >= 85 && mood() == AWAKE && tickCount >= spinUntil && random.nextInt(2400) == 0) {
            spinUntil = tickCount + SPIN_TICKS;
            level().broadcastEntityEvent(this, SPIN_EVENT); // (a happy spin, all by itself)
        }
        if (tickCount < spinUntil) {
            getNavigation().stop(); // (it stays put for its spin)
        }
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isTame() && isOwnedBy(player)) {
            if (isFood(stack)) {
                if (!level().isClientSide) {
                    heal(4.0F);
                    stack.consume(1, player);
                    level().broadcastEntityEvent(this, (byte) 7);
                    playSound(SoundEvents.CAT_EAT, 1.0F, 1.0F);
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            // a brush: tufts of fur floating off, it leaning into it, purring - and happier for it (once in a while)
            if (stack.is(Items.BRUSH)) {
                if (!level().isClientSide) {
                    brushed(player, stack, hand);
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            // a hat put on (a dyed leather cap, a flower, a carved pumpkin) - shears take it off
            if (hatKind(stack) != 0 && !ItemStack.isSameItemSameComponents(stack, hat())) {
                if (!level().isClientSide) {
                    if (!hat().isEmpty()) spawnAtLocation(hat().copy());
                    entityData.set(HAT, stack.copyWithCount(1));
                    stack.consume(1, player);
                    playSound(SoundEvents.ARMOR_EQUIP_LEATHER.value(), 0.8F, 1.3F);
                    level().broadcastEntityEvent(this, (byte) 7);
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            if (stack.is(Items.SHEARS) && !hat().isEmpty()) {
                if (!level().isClientSide) {
                    spawnAtLocation(hat().copy());
                    entityData.set(HAT, ItemStack.EMPTY);
                    playSound(SoundEvents.SHEEP_SHEAR, 0.6F, 1.4F);
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            if (stack.getItem() instanceof DyeItem dye && dye.getDyeColor() != collar()) {
                if (!level().isClientSide) {
                    entityData.set(COLLAR, (byte) dye.getDyeColor().getId());
                    stack.consume(1, player);
                    playSound(SoundEvents.DYE_USE, 1.0F, 1.0F);
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
            if (stack.isEmpty()) {
                if (!level().isClientSide) {
                    if (player.isShiftKeyDown()) {
                        // follow -> sit -> wander -> follow
                        String said;
                        if (isOrderedToSit()) {
                            setOrderedToSit(false);
                            setInSittingPose(false);
                            setWandering(true);
                            said = "message.skyblocks.oiia_cat.wander";
                        } else if (wandering) {
                            setWandering(false);
                            said = "message.skyblocks.oiia_cat.follow";
                        } else {
                            setOrderedToSit(true);
                            setInSittingPose(true);
                            said = "message.skyblocks.oiia_cat.sit";
                        }
                        setMood(AWAKE);
                        jumping = false;
                        getNavigation().stop();
                        player.displayClientMessage(Component.translatable(said), true);
                    } else {
                        pet(player);
                    }
                }
                return InteractionResult.sidedSuccess(level().isClientSide);
            }
        }
        return super.mobInteract(player, hand);
    }

    /** Brushed: fur floats off, it purrs and leans into it; a happiness boost once a minute; the brush wears a little. */
    private void brushed(Player player, ItemStack brush, InteractionHand hand) {
        if (mood() == NAPPING || isOrderedToSit() && mood() != AWAKE) return;
        getNavigation().stop();
        setMood(BRUSHED);
        socialTick = tickCount;
        getLookControl().setLookAt(player, 30.0F, 30.0F);
        level().broadcastEntityEvent(this, FUR_EVENT);
        playSound(SoundEvents.BRUSH_GENERIC, 0.6F, 1.2F);
        if (random.nextInt(3) == 0) playSound(SoundEvents.CAT_PURR, 1.0F, 1.0F);
        if (brushCooldown == 0) {
            brushCooldown = 1200;
            cheer(10);
            level().broadcastEntityEvent(this, (byte) 7);
        }
        brush.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(hand));
    }

    /** A bell rung by its owner within 48 blocks: a cat that isn't sat on its orders comes trotting over and sits by it a while. */
    public static void bellRung(Level level, BlockPos bell, Player by) {
        for (OiiaCatEntity cat : level.getEntitiesOfClass(OiiaCatEntity.class, new AABB(bell).inflate(48), c -> c.isTame() && c.isOwnedBy(by))) {
            if (cat.isOrderedToSit() || cat.tickCount < cat.spinUntil) continue;
            cat.bellAt = bell.immutable();
            cat.bellUntil = cat.tickCount + 900; // (45 s: there, and sat by it a while)
        }
    }

    /** Moods a monster close by startles it out of (not while it's busy somewhere it's stuck, nor already wary). */
    private static boolean calm(byte m) {
        return m == AWAKE || m == POSING || m == NAPPING || m == KNEADING || m == EATING || m == DRINKING || m == LOUNGING || m == PLAYING || m == BELLY
                || m == GRAB || m == GROOMING || m == GROOMED || m == GREETING || m == BRUSHED;
    }

    /** Startled: back arched, fur up, a hiss, and a hop away from it. */
    private void startle(LivingEntity from) {
        setMood(STARTLED);
        startleUntil = tickCount + 46;
        startleCooldown = 300;
        getNavigation().stop();
        getLookControl().setLookAt(from, 60.0F, 60.0F);
        playSound(SoundEvents.CAT_HISS, 1.0F, 0.95F + random.nextFloat() * 0.1F);
        level().broadcastEntityEvent(this, HISS_EVENT);
        if (onGround()) {
            Vec3 away = position().subtract(from.position()).multiply(1, 0, 1);
            away = away.lengthSqr() < 1e-4 ? new Vec3(random.nextGaussian(), 0, random.nextGaussian()) : away;
            away = away.normalize().scale(0.3);
            setDeltaMovement(away.x, 0.38, away.z);
        }
    }

    @Override
    public void playAmbientSound() {
        SoundEvent s = getAmbientSound();
        if (s != null) {
            playSound(s, getSoundVolume(), getVoicePitch());
            if (s != SoundEvents.CAT_PURR) level().broadcastEntityEvent(this, MEOW_EVENT); // (its mouth opening with it)
        }
    }

    /** Petted: it wakes, purrs, and does its spin (grumpy, it may just hiss); you see how happy it is. */
    private void pet(Player player) {
        if (petCooldown == 0) {
            cheer(3);
            petCooldown = 400;
        }
        String how = happiness < 20 ? "grumpy" : happiness < 45 ? "okay" : happiness < 70 ? "happy" : happiness < 90 ? "very_happy" : "overjoyed";
        player.displayClientMessage(Component.translatable("message.skyblocks.oiia_cat.mood", getDisplayName(),
                Component.translatable("message.skyblocks.oiia_cat.mood." + how)), true);
        if (happiness < 20 && random.nextBoolean()) {
            playSound(SoundEvents.CAT_HISS, 0.8F, 1.0F);
            level().broadcastEntityEvent(this, HISS_EVENT);
            return;
        }
        if (mood() == BELLY) {
            // its belly rubbed: mostly it purrs and stays rolled over - but now and then, the trap
            if (random.nextFloat() < 0.35F) {
                setMood(GRAB);
                grabUntil = tickCount + 34;
                playSound(SoundEvents.CAT_HISS, 0.35F, 1.5F);
                level().broadcastEntityEvent(this, HISS_EVENT);
            } else {
                playSound(SoundEvents.CAT_PURR, 1.0F, 1.0F);
                level().broadcastEntityEvent(this, (byte) 7);
                cheer(2);
            }
            return;
        }
        if (mood() == GRAB || mood() == STARTLED) return;
        if (mood() == NAPPING || mood() == BOXED || mood() == PERCHED) {
            playSound(SoundEvents.CAT_PURR, 1.0F, 1.0F); // (stays put, purring)
            level().broadcastEntityEvent(this, (byte) 7);
            return;
        }
        SpinPadBlockEntity pad = SpinPadBlockEntity.at(level(), blockPosition());
        if (pad != null && pad.occupied()) {
            pad.boost(); // (on a spin pad: it spins faster)
            level().broadcastEntityEvent(this, (byte) 7);
            playSound(SoundEvents.CAT_PURREOW, 1.0F, 1.2F);
            return;
        }
        setMood(AWAKE);
        spinUntil = tickCount + SPIN_TICKS;
        level().broadcastEntityEvent(this, SPIN_EVENT);
        level().broadcastEntityEvent(this, (byte) 7);
        playSound(SoundEvents.CAT_PURREOW, 1.0F, 1.0F + (random.nextFloat() - 0.5F) * 0.2F);
        level().broadcastEntityEvent(this, MEOW_EVENT);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == SPIN_EVENT) {
            spinStart = tickCount;
        } else if (id == SWAT_EVENT) {
            swatStart = tickCount;
        } else if (id == CHATTER_EVENT) {
            chatterStart = tickCount;
        } else if (id == MEOW_EVENT) {
            meowStart = tickCount;
        } else if (id == HISS_EVENT) {
            hissStart = tickCount;
        } else if (id == FUR_EVENT) {
            // (brushed: tufts of fur in its coat's colour, floating off)
            for (int i = 0; i < 6; i++) {
                level().addParticle(ModParticles.FUR.get(), getX() + (random.nextDouble() - 0.5) * 0.5, getY() + 0.35 + random.nextDouble() * 0.3,
                        getZ() + (random.nextDouble() - 0.5) * 0.5, coat(), 0, 0);
            }
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide && mood() == NAPPING && tickCount % 40 == 0 && random.nextInt(2) == 0) {
            // (a little "z" drifting up: a note particle, white)
            level().addParticle(ParticleTypes.WHITE_ASH, getX(), getY() + 0.5, getZ(), 0, 0.02, 0);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, net.minecraft.world.damagesource.DamageSource source, boolean hit) {
        super.dropCustomDeathLoot(level, source, hit);
        if (!hat().isEmpty()) spawnAtLocation(hat().copy()); // (its hat)
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return stack.is(ItemTags.CAT_FOOD);
    }

    @Override
    public boolean canFallInLove() {
        return false;
    }

    @Nullable
    @Override
    public AgeableMob getBreedOffspring(ServerLevel level, AgeableMob other) {
        return null;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false; // (it lands on its feet)
    }

    @Nullable
    @Override
    protected SoundEvent getAmbientSound() {
        if (mood() == NAPPING) {
            return SoundEvents.CAT_PURR;
        }
        return random.nextInt(4) == 0 ? SoundEvents.CAT_AMBIENT : null;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 160;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.CAT_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.CAT_DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 0.6F;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (!level().isClientSide) {
            setMood(AWAKE);
        }
        return super.hurt(source, amount);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("NapCooldown", napCooldown);
        tag.putInt("Happiness", happiness);
        tag.putBoolean("Wander", wandering);
        if (wandering) {
            tag.putLong("WanderHome", getRestrictCenter().asLong());
        }
        tag.putInt("Hunger", hunger);
        tag.putInt("GiftCooldown", giftCooldown);
        tag.putByte("CollarColor", entityData.get(COLLAR));
        tag.putInt("Thirst", thirst);
        if (!hat().isEmpty()) tag.put("Hat", hat().save(registryAccess()));
        if (coat() != 0) tag.putByte("Coat", (byte) coat());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        napCooldown = tag.getInt("NapCooldown");
        if (tag.contains("Happiness")) {
            happiness = tag.getInt("Happiness");
            hunger = tag.getInt("Hunger");
            giftCooldown = tag.getInt("GiftCooldown");
        }
        if (tag.getBoolean("Wander")) {
            wandering = true;
            restrictTo(tag.contains("WanderHome") ? BlockPos.of(tag.getLong("WanderHome")) : blockPosition(), WANDER_RANGE);
        }
        setCoat(tag.getByte("Coat"));
        if (tag.contains("Thirst")) thirst = tag.getInt("Thirst");
        entityData.set(HAT, tag.contains("Hat") ? ItemStack.parseOptional(registryAccess(), tag.getCompound("Hat")) : ItemStack.EMPTY);
        if (tag.contains("CollarColor")) {
            entityData.set(COLLAR, tag.getByte("CollarColor"));
        }
        if (tag.contains("Mood")) {
            setMood(tag.getByte("Mood")); // (a pose to start in: the render test's cats)
        }
    }

    // ---- what it likes ----

    /** Somewhere warm to curl up: our lamps, hearth, magma basin; a lit furnace, smoker or campfire; magma; a bed. */
    static boolean warm(BlockState state) {
        Block b = state.getBlock();
        if (b instanceof BrickHearthBlock || b instanceof LavaLampBlock || b instanceof BigLavaLampBlock || b instanceof MagmaBasinBlock
                || b instanceof BedBlock || b == Blocks.MAGMA_BLOCK) {
            return true;
        }
        if (b == Blocks.FURNACE || b == Blocks.SMOKER || b == Blocks.BLAST_FURNACE || b == Blocks.CAMPFIRE) {
            return state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT);
        }
        return false;
    }

    static boolean bed(BlockState state) {
        return state.getBlock() instanceof CatBedBlock;
    }

    static boolean cozy(BlockState state) {
        return bed(state) || warm(state);
    }

    static boolean plushie(BlockState state) {
        return state.getBlock() instanceof PlushieBlock;
    }

    /** Where it can stand by (or on) the block at pos: its top if there's room, else a free spot beside it. */
    @Nullable
    private BlockPos spotBy(BlockPos pos, boolean onTop) {
        Level level = level();
        if (onTop && level.getBlockState(pos.above()).isAir() && level.getBlockState(pos.above(2)).isAir()
                && level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP)) {
            return pos.above();
        }
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos at = pos.relative(d);
            if (level.getBlockState(at).getCollisionShape(level, at).isEmpty() && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) {
                return at;
            }
        }
        return null;
    }

    /** Anything a cat might go to (one look round finds them all, for every goal). */
    static boolean catThing(BlockState st) {
        Block b = st.getBlock();
        return cozy(st) || plushie(st) || fishy(st) || b instanceof CatWindowPerchBlock || b instanceof CatBowlBlock || b instanceof SpinPadBlock
                || b instanceof ScratchingPostBlock || b instanceof CatTreeBlock || b instanceof CardboardBoxBlock;
    }

    /** Where it last looked round from, when, and the cat things it found there (reused by every goal a while). */
    @Nullable private BlockPos thingsFrom;
    private int thingsAt = -1000;
    private final java.util.List<BlockPos> things = new java.util.ArrayList<>();
    private static final int LOOK = 18, LOOK_Y = 3;

    private void lookRound(BlockPos me) {
        thingsFrom = me;
        thingsAt = tickCount;
        things.clear();
        Level level = level();
        int x0 = me.getX() - LOOK, x1 = me.getX() + LOOK, y0 = me.getY() - LOOK_Y, y1 = me.getY() + LOOK_Y, z0 = me.getZ() - LOOK, z1 = me.getZ() + LOOK;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                if (!(level.getChunk(cx, cz, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) instanceof net.minecraft.world.level.chunk.LevelChunk chunk)) continue;
                for (int sy = y0 >> 4; sy <= y1 >> 4; sy++) {
                    int index = chunk.getSectionIndexFromSectionY(sy);
                    if (index < 0 || index >= chunk.getSectionsCount()) continue;
                    net.minecraft.world.level.chunk.LevelChunkSection section = chunk.getSection(index);
                    if (section.hasOnlyAir() || !section.maybeHas(OiiaCatEntity::catThing)) continue; // (none in this 16-block cube: skipped whole)
                    int ax = Math.max(x0, cx << 4), bx = Math.min(x1, (cx << 4) + 15), ay = Math.max(y0, sy << 4), by = Math.min(y1, (sy << 4) + 15);
                    int az = Math.max(z0, cz << 4), bz = Math.min(z1, (cz << 4) + 15);
                    for (int y = ay; y <= by; y++) for (int x = ax; x <= bx; x++) for (int z = az; z <= bz; z++) {
                        if (catThing(section.getBlockState(x & 15, y & 15, z & 15))) things.add(p.set(x, y, z).immutable());
                    }
                }
            }
        }
    }

    @Nullable
    private BlockPos find(java.util.function.Predicate<BlockState> what, int range) {
        BlockPos me = blockPosition(), best = null;
        // the last look round, if it's recent and from near here (what it asks for lies inside what was looked over)
        if (thingsFrom == null || tickCount - thingsAt >= 40 || tickCount < thingsAt || Math.abs(me.getX() - thingsFrom.getX()) > LOOK - 16
                || Math.abs(me.getZ() - thingsFrom.getZ()) > LOOK - 16 || Math.abs(me.getY() - thingsFrom.getY()) > LOOK_Y - 2) {
            lookRound(me);
        }
        double bestD = Double.MAX_VALUE;
        for (BlockPos p : things) {
            if (Math.abs(p.getX() - me.getX()) > range || Math.abs(p.getZ() - me.getZ()) > range || Math.abs(p.getY() - me.getY()) > 2) continue;
            if (what.test(level().getBlockState(p))) { // (as it is now: a bowl emptied meanwhile doesn't count)
                double d = p.distSqr(me);
                if (d < bestD) {
                    bestD = d;
                    best = p;
                }
            }
        }
        return best;
    }

    /**
     * Wandering: it keeps to round where it was told to (WANDER_RANGE blocks), going off to its bed, bowl, post, tree,
     * boxes and toys there by itself, whether you're about or not; it doesn't follow you.
     */
    private boolean wandering;
    public static final int WANDER_RANGE = 16;

    public boolean wandering() {
        return wandering;
    }

    private void setWandering(boolean on) {
        wandering = on;
        if (on) {
            restrictTo(blockPosition(), WANDER_RANGE);
        } else {
            clearRestriction();
        }
    }

    private boolean ownerNear(double range) {
        if (wandering) {
            return true;
        }
        LivingEntity owner = getOwner();
        return owner == null || owner.distanceToSqr(this) < range * range;
    }

    /** Off to something warm, and a nap there, curled up (until its owner wanders off, or it's disturbed). */
    final class NapGoal extends Goal {
        private BlockPos warmAt, spot;
        private int napped, length, kneaded;
        private boolean inBed;
        /** A cat it knows already asleep in the bed: it curls up beside it. */
        @Nullable
        private OiiaCatEntity beside;

        NapGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (isOrderedToSit() || napCooldown > 0 || tickCount < spinUntil || random.nextInt(60) != 0 || !ownerNear(10)) {
                return false;
            }
            warmAt = find(OiiaCatEntity::bed, 12);
            beside = null;
            inBed = warmAt != null && free(warmAt);
            if (!inBed && warmAt != null) {
                // (a bed with a friend asleep in it: room for two)
                java.util.List<OiiaCatEntity> in = level().getEntitiesOfClass(OiiaCatEntity.class, new AABB(warmAt).inflate(0.1, 1.5, 0.1), c -> c != OiiaCatEntity.this);
                if (in.size() == 1 && friend(in.get(0)) && in.get(0).mood() == NAPPING) {
                    beside = in.get(0);
                    inBed = true;
                }
            }
            if (inBed) {
                spot = warmAt;
                return true;
            }
            warmAt = find(OiiaCatEntity::warm, 8);
            spot = warmAt == null ? null : spotBy(warmAt, !(level().getBlockState(warmAt).getBlock() instanceof LavaLampBlock));
            return spot != null;
        }

        @Override
        public void start() {
            napped = 0;
            kneaded = 0;
            length = inBed ? 1200 + random.nextInt(1800) : 600 + random.nextInt(1200);
            getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.0);
        }

        @Override
        public boolean canContinueToUse() {
            return napped < length && !isOrderedToSit() && tickCount >= spinUntil && ownerNear(14) && cozy(level().getBlockState(warmAt))
                    && (mood() == NAPPING || mood() == KNEADING || !getNavigation().isDone() || closeTo(spot));
        }

        private boolean closeTo(BlockPos p) {
            return distanceToSqr(p.getX() + 0.5, p.getY(), p.getZ() + 0.5) < 0.8;
        }

        @Override
        public void tick() {
            if (mood() == KNEADING) { // (in its bed: kneading it a few seconds first, purring)
                getNavigation().stop();
                if (++kneaded % 30 == 0) playSound(SoundEvents.CAT_PURR, 0.8F, 1.0F);
                if (kneaded >= 90) setMood(NAPPING);
                return;
            }
            if (mood() != NAPPING) {
                if (closeTo(spot)) {
                    getNavigation().stop();
                    if (inBed && beside == null && kneaded == 0) {
                        setMood(KNEADING);
                        kneaded = 1;
                        Vec3 to = Vec3.atCenterOf(warmAt);
                        getLookControl().setLookAt(to.x, to.y, to.z);
                        return;
                    }
                    setMood(NAPPING);
                    if (beside != null && beside.isAlive() && beside.mood() == NAPPING) {
                        snuggle(warmAt, beside);
                        return;
                    }
                    Vec3 to = Vec3.atCenterOf(warmAt);
                    getLookControl().setLookAt(to.x, to.y, to.z);
                } else if (getNavigation().isDone()) {
                    getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.0);
                }
                return;
            }
            napped++;
        }

        @Override
        public void stop() {
            setMood(AWAKE);
            napCooldown = 1200 + random.nextInt(1200);
            if (napped > 400) {
                cheer(inBed ? 10 : 4);
                if (inBed && happiness >= 60 && giftCooldown == 0 && random.nextBoolean()) {
                    gift(warmAt);
                }
            }
        }
    }

    /**
     * A sunbeam nap: on a sunny day it finds a patch of sunlight (out in the open, or better, the sun coming in through a
     * window) and flops down in it on its side, stretched out, rolling onto its back now and then to warm its belly.
     */
    final class SunGoal extends Goal {
        private BlockPos spot;
        private int basked, length, rollAt;

        SunGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        private boolean sunny() {
            return level().isDay() && !level().isRaining() && !level().dimensionType().hasFixedTime();
        }

        /** Sunlit: the sky's full light on it (through glass too). */
        private boolean sunlit(BlockPos p) {
            return level().getBrightness(net.minecraft.world.level.LightLayer.SKY, p) >= 15;
        }

        @Override
        public boolean canUse() {
            if (sunCooldown > 0 || !idle() || !onGround() || random.nextInt(80) != 0 || !ownerNear(12) || !sunny()) {
                return false;
            }
            BlockPos me = blockPosition(), best = null;
            int bestScore = Integer.MIN_VALUE;
            for (int i = 0; i < 28; i++) {
                BlockPos p = me.offset(random.nextInt(15) - 7, random.nextInt(3) - 1, random.nextInt(15) - 7);
                Level level = level();
                if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty() || !level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                        || !level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP) || !sunlit(p) || !level.getFluidState(p).isEmpty()) {
                    continue;
                }
                // a sunbeam indoors (the sky's light, under a roof of glass) beats the open; nearer beats farther
                int score = (level.canSeeSky(p) ? 0 : 40) - (int) p.distSqr(me);
                if (score > bestScore) {
                    bestScore = score;
                    best = p.immutable();
                }
            }
            spot = best;
            return spot != null;
        }

        @Override
        public void start() {
            basked = 0;
            length = 700 + random.nextInt(900);
            rollAt = 160 + random.nextInt(240);
            getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0.9);
        }

        @Override
        public boolean canContinueToUse() {
            byte m = mood();
            boolean lying = m == LOUNGING || m == BELLY || m == GRAB;
            return basked < length && !isOrderedToSit() && tickCount >= spinUntil && ownerNear(16) && sunny() && sunlit(spot)
                    && (lying || m == AWAKE && (!getNavigation().isDone() || closeTo()));
        }

        private boolean closeTo() {
            return distanceToSqr(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5) < 0.6;
        }

        @Override
        public void tick() {
            byte m = mood();
            if (m == AWAKE) {
                if (closeTo()) {
                    getNavigation().stop();
                    setMood(LOUNGING); // (flopped down on its side in the sun)
                    playSound(SoundEvents.CAT_PURR, 0.6F, 1.0F);
                } else if (getNavigation().isDone()) {
                    getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0.9);
                }
                return;
            }
            getNavigation().stop();
            basked++;
            if (m == GRAB && tickCount > grabUntil) setMood(BELLY); // (let go of your hand: still on its back)
            if (basked == rollAt) { // (rolling over: onto its back, or back onto its side)
                setMood(m == LOUNGING ? BELLY : LOUNGING);
                rollAt = basked + (m == LOUNGING ? 80 + random.nextInt(80) : 200 + random.nextInt(260));
            }
            if (basked % 140 == 0 && random.nextBoolean()) playSound(SoundEvents.CAT_PURR, 0.5F, 1.0F);
        }

        @Override
        public void stop() {
            byte m = mood();
            if (m == LOUNGING || m == BELLY || m == GRAB) setMood(AWAKE);
            sunCooldown = 2400 + random.nextInt(2400);
            if (basked > 300) cheer(4);
        }
    }

    /** Someone looking at it through a camera (PhotoPayloads.CatPose): who, and until when. */
    @Nullable private java.util.UUID posingFor;
    private int posingUntil;

    /** Seen through this player's camera (sent while they keep it in view). */
    public void seenThroughCamera(Player player) {
        posingFor = player.getUUID();
        posingUntil = tickCount + 20;
    }

    /**
     * Posing for a photo: looked at through a camera, it sits up, turns to the lens and holds still (ears and whiskers
     * forward - the client's part) as long as it's kept in view.
     */
    final class PoseGoal extends Goal {
        PoseGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Nullable
        private Player poser() {
            return posingFor == null || tickCount > posingUntil ? null : level().getPlayerByUUID(posingFor);
        }

        @Override
        public boolean canUse() {
            return mood() == AWAKE && onGround() && tickCount >= spinUntil && groomer == null && chase == null && poser() != null;
        }

        @Override
        public boolean canContinueToUse() {
            return mood() == POSING && poser() != null;
        }

        @Override
        public void start() {
            getNavigation().stop();
            setMood(POSING);
            if (random.nextInt(3) == 0) { // (a little chirp for the camera)
                playSound(SoundEvents.CAT_AMBIENT, 0.7F, 1.2F);
                level().broadcastEntityEvent(OiiaCatEntity.this, MEOW_EVENT);
            }
        }

        @Override
        public void tick() {
            getNavigation().stop();
            Player p = poser();
            if (p != null) getLookControl().setLookAt(p.getX(), p.getEyeY(), p.getZ(), 30.0F, 30.0F);
        }

        @Override
        public void stop() {
            if (mood() == POSING) setMood(AWAKE);
            posingFor = null;
        }
    }

    // ---- with other cats ----

    /** A cat it knows: the same owner's (or, wild, another wild one). */
    boolean friend(@Nullable OiiaCatEntity other) {
        if (other == null || other == this || !other.isAlive() || isTame() != other.isTame()) {
            return false;
        }
        return !isTame() || java.util.Objects.equals(getOwnerUUID(), other.getOwnerUUID());
    }

    /** Free for another cat: awake, up and about, not busy with anything (nor sat where it was told). */
    private boolean idle() {
        return mood() == AWAKE && !isOrderedToSit() && tickCount >= spinUntil && groomer == null && chase == null && isAlive();
    }

    @Nullable
    private OiiaCatEntity nearestFriend(double range, java.util.function.Predicate<OiiaCatEntity> also) {
        OiiaCatEntity best = null;
        double bestD = range * range;
        for (OiiaCatEntity c : level().getEntitiesOfClass(OiiaCatEntity.class, getBoundingBox().inflate(range), c -> friend(c) && also.test(c))) {
            double d = c.distanceToSqr(this);
            if (d < bestD) {
                bestD = d;
                best = c;
            }
        }
        return best;
    }

    /** Two in a bed: side by side across it, curled up head to tail. */
    private void snuggle(BlockPos bed, OiiaCatEntity other) {
        Vec3 c = new Vec3(bed.getX() + 0.5, other.getY(), bed.getZ() + 0.5);
        boolean alongX = random.nextBoolean();
        Vec3 side = alongX ? new Vec3(0.19, 0, 0) : new Vec3(0, 0, 0.19);
        other.teleportTo(c.x + side.x, other.getY(), c.z + side.z);
        hop(new Vec3(c.x - side.x, other.getY(), c.z - side.z));
        float yaw = alongX ? 0.0F : 90.0F; // (lying along the gap between them, facing opposite ways)
        other.setYRot(yaw);
        other.setYBodyRot(yaw);
        other.setYHeadRot(yaw);
        setYRot(yaw + 180.0F);
        setYBodyRot(yaw + 180.0F);
        setYHeadRot(yaw + 180.0F);
        playSound(SoundEvents.CAT_PURR, 0.8F, 1.0F);
    }

    /** Off to a cat it knows: noses touched hello, then it grooms it a while (the other leaning in; or sleeping on). */
    final class GroomGoal extends Goal {
        private OiiaCatEntity other;
        private int ticks, walked, length;

        GroomGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (socialCooldown > 0 || !idle() || random.nextInt(70) != 0 || !ownerNear(10)) {
                return false;
            }
            other = nearestFriend(8.0, c -> (c.idle() || c.mood() == NAPPING) && c.groomer == null && c.chase == null);
            return other != null;
        }

        @Override
        public void start() {
            ticks = walked = 0;
            length = 90 + random.nextInt(110);
            getNavigation().moveTo(other, 1.0);
        }

        @Override
        public boolean canContinueToUse() {
            byte m = other.mood();
            return other.isAlive() && ticks < length && walked < 240 && !isOrderedToSit() && ownerNear(14) && other.distanceToSqr(OiiaCatEntity.this) < 100
                    && (m == AWAKE || m == GROOMED || m == GREETING || m == NAPPING) && (other.groomer == null || other.groomer == OiiaCatEntity.this);
        }

        @Override
        public void tick() {
            getLookControl().setLookAt(other.getX(), other.getEyeY() - 0.1, other.getZ());
            double d = distanceTo(other);
            if (mood() == AWAKE) {
                // (going over to it)
                walked++;
                if (d > 0.85) {
                    if (getNavigation().isDone() || tickCount % 20 == 0) {
                        getNavigation().moveTo(other, 1.0);
                    }
                    return;
                }
                getNavigation().stop();
                setMood(other.mood() == NAPPING ? GROOMING : GREETING);
                ticks = 0;
            }
            socialTick = tickCount;
            other.groomer = OiiaCatEntity.this;
            other.groomedUntil = tickCount + 15;
            ticks++;
            if (mood() == GREETING && ticks > 26) {
                setMood(GROOMING);
                playSound(SoundEvents.CAT_PURR, 0.7F, 1.0F);
            }
            if (mood() == GROOMING && ticks % 70 == 0) {
                playSound(SoundEvents.CAT_PURR, 0.6F, 1.05F);
            }
            if (d > 1.3) {
                setMood(AWAKE); // (it moved off: after it)
                getNavigation().moveTo(other, 1.0);
            }
        }

        @Override
        public void stop() {
            if (mood() == GROOMING || mood() == GREETING) {
                setMood(AWAKE);
            }
            if (other != null && other.groomer == OiiaCatEntity.this) {
                other.groomer = null;
            }
            socialCooldown = 1200 + random.nextInt(1600);
            if (ticks > 60 && other != null) {
                cheer(6);
                other.cheer(8);
                level().broadcastEntityEvent(OiiaCatEntity.this, (byte) 7);
                level().broadcastEntityEvent(other, (byte) 7);
            }
            other = null;
        }
    }

    /** Being groomed (or greeted): it stays put, facing the other, and leans into it. */
    final class BeGroomedGoal extends Goal {
        BeGroomedGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return groomer != null && tickCount < groomedUntil && mood() != NAPPING && !isOrderedToSit() && chase == null;
        }

        @Override
        public boolean canContinueToUse() {
            return groomer != null && groomer.isAlive() && tickCount < groomedUntil && mood() != NAPPING;
        }

        @Override
        public void start() {
            getNavigation().stop();
        }

        @Override
        public void tick() {
            // (goals tick on between their checks: the groomer may have gone since)
            OiiaCatEntity groomer = OiiaCatEntity.this.groomer;
            if (groomer == null) return;
            getNavigation().stop();
            getLookControl().setLookAt(groomer.getX(), groomer.getEyeY() - 0.1, groomer.getZ());
            setMood(groomer.mood() == GREETING ? GREETING : GROOMED);
            socialTick = tickCount;
        }

        @Override
        public void stop() {
            if (mood() == GROOMED || mood() == GREETING) {
                setMood(AWAKE);
            }
            groomer = null;
        }
    }

    /** A game of chase between two cats: one's "it" and runs the other down; caught, the other's "it". */
    static final class Chase {
        final OiiaCatEntity a, b;
        OiiaCatEntity it;
        int ticks, length, pause, swaps;
        boolean over;

        Chase(OiiaCatEntity a, OiiaCatEntity b, int length) {
            this.a = a;
            this.b = b;
            this.it = a;
            this.length = length;
        }

        OiiaCatEntity other(OiiaCatEntity c) {
            return c == a ? b : a;
        }
    }

    /** Chasing round with another cat (both of them run this): the one that's "it" chases, the other runs off. */
    final class ChaseGoal extends Goal {
        ChaseGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (chase != null && chase.over) {
                chase = null; // (a game it never joined in, over)
            }
            if (chase != null) {
                return true; // (the other cat started it)
            }
            if (socialCooldown > 0 || !idle() || happiness < 35 || random.nextInt(110) != 0 || !ownerNear(10)) {
                return false;
            }
            OiiaCatEntity other = nearestFriend(9.0, c -> c.idle() && c.socialCooldown < 200);
            if (other == null) {
                return false;
            }
            Chase c = new Chase(OiiaCatEntity.this, other, 220 + random.nextInt(220));
            chase = c;
            other.chase = c;
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            if (chase == null || chase.over) {
                return false;
            }
            OiiaCatEntity other = chase.other(OiiaCatEntity.this);
            return chase.ticks < chase.length && other.isAlive() && other.chase == chase && other.distanceToSqr(OiiaCatEntity.this) < 18 * 18
                    && !isOrderedToSit() && !other.isOrderedToSit() && ownerNear(18);
        }

        @Override
        public void tick() {
            Chase c = chase;
            if (c == null) return; // (goals tick on between their checks: the chase may have ended since)
            OiiaCatEntity other = c.other(OiiaCatEntity.this);
            if (c.a == OiiaCatEntity.this) {
                c.ticks++;
                if (c.pause > 0) {
                    c.pause--;
                }
            }
            setMood(PLAYING);
            getLookControl().setLookAt(other, 30.0F, 30.0F);
            if (c.pause > 0) {
                getNavigation().stop(); // (a breather after a catch: crouched, eyeing each other)
                return;
            }
            double d = distanceTo(other);
            if (c.it == OiiaCatEntity.this) {
                if (getNavigation().isDone() || tickCount % 8 == 0) {
                    getNavigation().moveTo(other, 1.35);
                }
                if (d < 1.0 && onGround()) {
                    // caught: a pounce onto it, and now the other's it
                    Vec3 to = other.position().subtract(position()).normalize();
                    setDeltaMovement(to.x * 0.3, 0.32, to.z * 0.3);
                    c.it = other;
                    c.pause = 16;
                    c.swaps++;
                    playSound(SoundEvents.CAT_AMBIENT, 0.6F, 1.45F);
                }
            } else if (getNavigation().isDone() || tickCount % 20 == 0 && d < 3.5) {
                Vec3 away = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPosAway(OiiaCatEntity.this, 7, 3, other.position());
                if (away != null) {
                    getNavigation().moveTo(away.x, away.y, away.z, 1.3);
                }
            }
        }

        @Override
        public void stop() {
            Chase c = chase;
            if (c != null) {
                c.over = true;
                if (c.swaps > 0) {
                    cheer(5);
                }
            }
            chase = null;
            if (mood() == PLAYING) {
                setMood(AWAKE);
            }
            getNavigation().stop();
            socialCooldown = 1000 + random.nextInt(1400);
        }
    }

    // ---- the window perch and the fish ----

    static boolean fishy(BlockState state) {
        net.minecraft.world.level.block.Block b = state.getBlock();
        return b instanceof KoiPondBlock || b instanceof AquariumBlock || b instanceof VanillaAquariumBlock || b instanceof SmallTankBlock
                || b instanceof JellyfishTankBlock;
    }

    /** Client: when it last swatted at a fish, and last chattered at something outside (in ticks, -1000: not lately). */
    private int swatStart = -1000, chatterStart = -1000;

    /** How far (0 .. 1) through a swat at a fish it is; -1 if it isn't swatting. */
    public float swat(float age) {
        float t = (age - swatStart) / 9.0F;
        return t >= 0 && t <= 1 ? t : -1;
    }

    /** Whether it's chattering at something outside (a quick run of little chirps). */
    public boolean chattering(float age) {
        return age - chatterStart >= 0 && age - chatterStart < 26;
    }

    /** Up in its window perch, lying looking out: following the butterflies and birds, chattering at them now and then. */
    final class WindowGoal extends Goal {
        private BlockPos perch;
        private Vec3 watching;
        private int lay, length, walking, nextLook;

        WindowGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (isOrderedToSit() || windowCooldown > 0 || tickCount < spinUntil || groomer != null || chase != null || random.nextInt(60) != 0
                    || !ownerNear(12)) {
                return false;
            }
            perch = find(st -> st.getBlock() instanceof CatWindowPerchBlock, 10);
            return perch != null && free(perch);
        }

        @Override
        public void start() {
            lay = walking = 0;
            length = 500 + random.nextInt(900);
            getNavigation().moveTo(perch.getX() + 0.5, perch.getY(), perch.getZ() + 0.5, 1.0);
        }

        @Override
        public boolean canContinueToUse() {
            return lay < length && !isOrderedToSit() && ownerNear(18) && level().getBlockState(perch).getBlock() instanceof CatWindowPerchBlock;
        }

        @Override
        public void tick() {
            BlockState state = level().getBlockState(perch);
            Direction out = state.getValue(CatWindowPerchBlock.FACING);
            if (mood() != WINDOW) {
                if (!by(perch, 1.8)) {
                    if (++walking > 240) {
                        lay = length; // (can't get there: gives up)
                        return;
                    }
                    walkTo(centre(perch), 1.0, 20);
                    return;
                }
                hop(CatWindowPerchBlock.perch(perch, state));
                // (lying along the window, facing it: looking out)
                float yaw = out.getOpposite().toYRot();
                setYRot(yaw);
                setYBodyRot(yaw);
                setYHeadRot(yaw);
                setMood(WINDOW);
                nextLook = 0;
            }
            getNavigation().stop();
            lay++;
            Direction in = out.getOpposite();
            if (--nextLook <= 0 || watching == null) {
                // (something outside to follow: out past the glass, here and there)
                Vec3 c = Vec3.atCenterOf(perch.relative(in, 2 + random.nextInt(3)));
                Direction side = in.getClockWise();
                double across = (random.nextDouble() - 0.5) * 3.0;
                watching = c.add(side.getStepX() * across, (random.nextDouble() - 0.3) * 1.6, side.getStepZ() * across);
                nextLook = 25 + random.nextInt(40);
            }
            getLookControl().setLookAt(watching.x, watching.y, watching.z, 10.0F, 30.0F);
            if (random.nextInt(140) == 0) {
                level().broadcastEntityEvent(OiiaCatEntity.this, CHATTER_EVENT);
                playSound(SoundEvents.CAT_AMBIENT, 0.35F, 1.75F);
            }
        }

        @Override
        public void stop() {
            if (mood() == WINDOW) {
                hopOff(perch);
                if (lay > 200) {
                    cheer(4);
                }
            }
            setMood(AWAKE);
            windowCooldown = 2400 + random.nextInt(3600);
        }
    }

    /** Off to a pond or a tank: sat by it, eyes on the fish, swatting at them now and then. */
    final class FishGoal extends Goal {
        private BlockPos tank, spot;
        private Vec3 fish;
        private int sat, length, walking, nextLook;

        FishGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (isOrderedToSit() || fishCooldown > 0 || tickCount < spinUntil || groomer != null || chase != null || random.nextInt(70) != 0
                    || !ownerNear(12)) {
                return false;
            }
            tank = find(OiiaCatEntity::fishy, 10);
            if (tank == null) {
                return false;
            }
            // (beside it; or, a pond sunk in the ground, on the ground beside it)
            spot = spotBy(tank, false);
            if (spot == null) {
                spot = spotBy(tank.above(), false);
            }
            return spot != null && free(spot);
        }

        @Override
        public void start() {
            sat = walking = 0;
            length = 300 + random.nextInt(500);
            getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.0);
        }

        @Override
        public boolean canContinueToUse() {
            return sat < length && !isOrderedToSit() && ownerNear(18) && fishy(level().getBlockState(tank));
        }

        @Override
        public void tick() {
            if (mood() != FISHING) {
                if (!near(centre(spot), 0.6)) {
                    if (++walking > 240) {
                        sat = length;
                        return;
                    }
                    walkTo(centre(spot), 1.0, 20);
                    return;
                }
                getNavigation().stop();
                setMood(FISHING);
                nextLook = 0;
            }
            getNavigation().stop();
            sat++;
            if (--nextLook <= 0 || fish == null) {
                // (a fish swimming by: somewhere in the water)
                fish = Vec3.atCenterOf(tank).add((random.nextDouble() - 0.5) * 0.8, (random.nextDouble() - 0.5) * 0.6, (random.nextDouble() - 0.5) * 0.8);
                nextLook = 12 + random.nextInt(30);
            }
            getLookControl().setLookAt(fish.x, fish.y, fish.z, 30.0F, 40.0F);
            if (random.nextInt(55) == 0) {
                level().broadcastEntityEvent(OiiaCatEntity.this, SWAT_EVENT);
                if (level().getBlockState(tank).getBlock() instanceof KoiPondBlock) {
                    playSound(SoundEvents.GENERIC_SPLASH, 0.15F, 1.6F);
                } else {
                    playSound(SoundEvents.GLASS_HIT, 0.25F, 1.5F); // (a paw on the glass)
                }
            }
        }

        @Override
        public void stop() {
            setMood(AWAKE);
            fishCooldown = 2000 + random.nextInt(3000);
            if (sat > 150) {
                cheer(3);
            }
        }
    }

    /** Off to a plushie, pouncing round it a while. */
    final class PlayGoal extends Goal {
        private BlockPos toy;
        private int played, length;

        PlayGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (isOrderedToSit() || playCooldown > 0 || tickCount < spinUntil || random.nextInt(50) != 0 || !ownerNear(10)) {
                return false;
            }
            toy = find(OiiaCatEntity::plushie, 7);
            return toy != null;
        }

        @Override
        public void start() {
            played = 0;
            length = 120 + random.nextInt(140);
            getNavigation().moveTo(toy.getX() + 0.5, toy.getY(), toy.getZ() + 0.5, 1.15);
        }

        @Override
        public boolean canContinueToUse() {
            return played < length && !isOrderedToSit() && ownerNear(14) && plushie(level().getBlockState(toy));
        }

        @Override
        public void tick() {
            getLookControl().setLookAt(toy.getX() + 0.5, toy.getY() + 0.3, toy.getZ() + 0.5);
            double d = distanceToSqr(toy.getX() + 0.5, toy.getY(), toy.getZ() + 0.5);
            if (d > 2.6 * 2.6) {
                if (getNavigation().isDone()) {
                    getNavigation().moveTo(toy.getX() + 0.5, toy.getY(), toy.getZ() + 0.5, 1.15);
                }
                return;
            }
            setMood(PLAYING);
            played++;
            if (played % 14 == 0 && onGround()) {
                // (a pounce: a hop to a spot round the toy)
                double a = random.nextDouble() * Math.PI * 2;
                getMoveControl().setWantedPosition(toy.getX() + 0.5 + Math.cos(a) * 1.1, toy.getY(), toy.getZ() + 0.5 + Math.sin(a) * 1.1, 1.3);
                getJumpControl().jump();
            }
            if (random.nextInt(70) == 0) {
                playSound(SoundEvents.CAT_AMBIENT, 0.5F, 1.3F);
            }
            if (random.nextInt(160) == 0) {
                spinUntil = tickCount + SPIN_TICKS / 3;
                level().broadcastEntityEvent(OiiaCatEntity.this, SPIN_EVENT); // (a happy little spin)
            }
        }

        @Override
        public void stop() {
            setMood(AWAKE);
            playCooldown = 600 + random.nextInt(900);
            if (played > 80) {
                cheer(4);
            }
        }
    }

    // ---- getting about: cat flaps; hopping into boxes and up trees ----

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new GroundPathNavigation(this, level) {
            @Override
            protected PathFinder createPathFinder(int maxVisitedNodes) {
                nodeEvaluator = new FlapWalker();
                nodeEvaluator.setCanPassDoors(true);
                return new PathFinder(nodeEvaluator, maxVisitedNodes);
            }
        };
    }

    /** Finds its way as any mob walking, but through cat flaps. */
    static final class FlapWalker extends WalkNodeEvaluator {
        @Override
        public PathType getPathType(PathfindingContext context, int x, int y, int z) {
            BlockState bs = context.getBlockState(new BlockPos(x, y, z));
            Block b = bs.getBlock();
            if (b instanceof CatFlapBlock) {
                return bs.getValue(CatFlapBlock.LOCKED) ? PathType.BLOCKED : PathType.OPEN; // (locked: round it)
            }
            if (b instanceof CatTreeBlock || b instanceof ScratchingPostBlock || b instanceof CardboardBoxBlock) {
                return PathType.BLOCKED; // (round them, not over them: it hops up and in by itself)
            }
            return super.getPathType(context, x, y, z);
        }
    }

    /** No other cat's on (or in) the block at pos. */
    private boolean free(BlockPos pos) {
        return level().getEntitiesOfClass(OiiaCatEntity.class, new AABB(pos).inflate(0.1, 1.5, 0.1), c -> c != this).isEmpty();
    }

    /** A quick hop to there. */
    private void hop(Vec3 to) {
        getNavigation().stop();
        setDeltaMovement(Vec3.ZERO);
        teleportTo(to.x, to.y, to.z);
    }

    /** Hops down from (or out of) the block at pos, to a free spot beside it. */
    private void hopOff(BlockPos pos) {
        BlockPos out = spotBy(pos, false);
        if (out != null) {
            hop(new Vec3(out.getX() + 0.5, out.getY(), out.getZ() + 0.5));
        }
    }

    /** Close enough (on the level, give or take a step) to a point. */
    private boolean near(Vec3 p, double d) {
        return distanceToSqr(p.x, getY(), p.z) < d * d && Math.abs(getY() - p.y) < 1.2;
    }

    /** Near enough the block at pos (any side of it, on its level) to hop on, in or up. */
    private boolean by(BlockPos pos, double d) {
        return distanceToSqr(pos.getX() + 0.5, getY(), pos.getZ() + 0.5) < d * d && Math.abs(getY() - pos.getY()) < 1.2;
    }

    private void walkTo(Vec3 p, double speed, int every) {
        if (getNavigation().isDone() || tickCount % every == 0) {
            getNavigation().moveTo(p.x, p.y, p.z, speed);
        }
    }

    private static Vec3 centre(BlockPos p) {
        return new Vec3(p.getX() + 0.5, p.getY(), p.getZ() + 0.5);
    }

    /** A little present by its bed: what a cat might bring in. */
    private void gift(BlockPos bed) {
        giftCooldown = 12000 + random.nextInt(12000);
        net.minecraft.world.item.Item[] gifts = {Items.FEATHER, Items.STRING, Items.STRING, Items.COD, Items.RABBIT_HIDE, Items.KELP,
                Items.POPPY, Items.DANDELION, Items.BONE, Items.PHANTOM_MEMBRANE};
        ItemStack gift = new ItemStack(gifts[random.nextInt(random.nextInt(20) == 0 ? gifts.length : gifts.length - 1)]);
        BlockPos at = spotBy(bed, false);
        Vec3 drop = at != null ? centre(at).add(0, 0.2, 0) : position().add(0, 0.3, 0);
        level().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level(), drop.x, drop.y, drop.z, gift, 0, 0.1, 0));
        playSound(SoundEvents.CAT_PURREOW, 0.8F, 1.2F);
        if (getOwner() instanceof Player owner && owner.distanceToSqr(this) < 24 * 24) {
            owner.displayClientMessage(Component.translatable("message.skyblocks.oiia_cat.gift", getDisplayName()), true);
        }
    }

    /** Hungry or hurt: off to a bowl with food in it, and eats a serving. */
    final class EatGoal extends Goal {
        private BlockPos bowl, spot;
        private int eaten, walking;
        private boolean gaveUp;

        EatGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        private boolean full(BlockPos p) {
            BlockState st = level().getBlockState(p);
            return st.getBlock() instanceof CatBowlBlock && st.getValue(CatBowlBlock.FOOD) > 0;
        }

        @Override
        public boolean canUse() {
            if (isOrderedToSit() || tickCount < spinUntil || (hunger > 0 && getHealth() >= getMaxHealth() - 1) || random.nextInt(20) != 0) {
                return false;
            }
            bowl = find(st -> st.getBlock() instanceof CatBowlBlock && st.getValue(CatBowlBlock.FOOD) > 0, 12);
            spot = bowl == null ? null : spotBy(bowl, false);
            return spot != null;
        }

        @Override
        public void start() {
            eaten = 0;
            walking = 0;
            gaveUp = false;
            getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.1);
        }

        @Override
        public boolean canContinueToUse() {
            return eaten < 70 && !isOrderedToSit() && full(bowl);
        }

        @Override
        public void tick() {
            getLookControl().setLookAt(bowl.getX() + 0.5, bowl.getY(), bowl.getZ() + 0.5);
            if (!near(centre(spot), 0.6) && !by(bowl, 1.1)) {
                if (++walking > 240) {
                    eaten = 70; // (can't get there: gives up)
                    gaveUp = true;
                    return;
                }
                walkTo(centre(spot), 1.1, 20);
                return;
            }
            getNavigation().stop();
            setMood(EATING);
            eaten++;
            if (eaten % 12 == 0 && level() instanceof ServerLevel server) {
                playSound(SoundEvents.CAT_EAT, 0.7F, 1.0F + (random.nextFloat() - 0.5F) * 0.2F);
                CatBowlBlock.crumbs(server, bowl);
            }
            if (eaten == 70 && !gaveUp && level() instanceof ServerLevel server) {
                CatBowlBlock.eaten(server, bowl);
                heal(4.0F);
                hunger = 6000 + random.nextInt(6000);
                cheer(8);
            }
        }

        @Override
        public void stop() {
            setMood(AWAKE);
        }
    }

    /** Over to a scratching post (or a cat tree's post): up on its back legs, a good scratch. */
    /**
     * A spin pad near by, with nobody on it and no redstone stopping it: up it hops, to spin (SpinPadBlockEntity holds
     * it there, spinning, until a redstone signal stops the pad).
     */
    final class SpinPadGoal extends Goal {
        private BlockPos pad;
        private int walking;

        SpinPadGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (!isTame() || isOrderedToSit() || tickCount < spinUntil || random.nextInt(80) != 0 || mood() != AWAKE) {
                return false;
            }
            pad = find(st -> st.getBlock() instanceof SpinPadBlock, 10);
            return pad != null && free(pad) && !level().hasNeighborSignal(pad);
        }

        private boolean free(BlockPos p) {
            SpinPadBlockEntity be = SpinPadBlockEntity.at(level(), p);
            return be != null && level().getEntitiesOfClass(OiiaCatEntity.class, be.top(), c -> c != OiiaCatEntity.this).isEmpty();
        }

        @Override
        public void start() {
            walking = 0;
            getNavigation().moveTo(pad.getX() + 0.5, pad.getY() + 0.25, pad.getZ() + 0.5, 1.0);
        }

        @Override
        public boolean canContinueToUse() {
            return pad != null && walking >= 0 && walking < 240 && !isOrderedToSit() && level().getBlockState(pad).getBlock() instanceof SpinPadBlock;
        }

        @Override
        public void tick() {
            Vec3 c = centre(pad).add(0, 0.25, 0);
            getLookControl().setLookAt(c.x, c.y, c.z);
            if (!by(pad, 1.6)) {
                walking++;
                walkTo(c, 1.0, 20);
                return;
            }
            // (up onto the plate, in the middle: the pad does the rest)
            hop(c);
            playSound(SoundEvents.CAT_AMBIENT, 0.6F, 1.3F);
            walking = -1;
        }
    }

    final class ScratchGoal extends Goal {
        private BlockPos post, spot;
        private int scratched, length;
        private float scratchYaw;
        private boolean gaveUp;
        private int walking;

        ScratchGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (isOrderedToSit() || scratchCooldown > 0 || tickCount < spinUntil || random.nextInt(60) != 0 || !ownerNear(12)) {
                return false;
            }
            post = find(st -> st.getBlock() instanceof ScratchingPostBlock
                    || st.getBlock() instanceof CatTreeBlock && st.getValue(CatTreeBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER, 10);
            spot = post == null ? null : spotBy(post, false);
            return spot != null;
        }

        @Override
        public void start() {
            scratched = 0;
            walking = 0;
            gaveUp = false;
            length = 60 + random.nextInt(60);
            getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.0);
        }

        @Override
        public boolean canContinueToUse() {
            Block b = level().getBlockState(post).getBlock();
            return scratched < length && !gaveUp && !isOrderedToSit() && (b instanceof ScratchingPostBlock || b instanceof CatTreeBlock);
        }

        @Override
        public void tick() {
            Vec3 c = centre(post);
            if (mood() != SCRATCHING) {
                getLookControl().setLookAt(c.x, c.y + 0.6, c.z);
            }
            if (mood() != SCRATCHING) {
                if (!near(centre(spot), 0.6) && !by(post, 1.5)) {
                    if (++walking > 240) {
                        gaveUp = true;
                        return;
                    }
                    walkTo(centre(spot), 1.0, 20);
                    return;
                }
                getNavigation().stop();
                // (a step up close to the post - onto its base if need be - facing it; then it stays put. No room
                // right up against it: no scratch)
                Vec3 to = position().subtract(c).multiply(1, 0, 1);
                boolean close = false;
                if (to.lengthSqr() > 1.0E-4) {
                    search:
                    for (double d : new double[] {0.46, 0.52, 0.6, 0.7}) {
                        for (double up : new double[] {0.0, 0.125, 0.1875}) {
                            Vec3 at = c.add(to.normalize().scale(d)).add(0, getY() - c.y + up, 0);
                            if (level().noCollision(OiiaCatEntity.this, getBoundingBox().move(at.x - getX(), at.y - getY(), at.z - getZ()))) {
                                hop(at);
                                close = true;
                                break search;
                            }
                        }
                    }
                }
                if (!close) {
                    gaveUp = true; // (can't get to it: off it goes)
                    return;
                }
                scratchYaw = (float) (Mth.atan2(c.z - getZ(), c.x - getX()) * Mth.RAD_TO_DEG) - 90.0F;
                setMood(SCRATCHING);
            }
            getNavigation().stop();
            setDeltaMovement(0, getDeltaMovement().y, 0);
            setYRot(scratchYaw);
            yBodyRot = scratchYaw;
            yHeadRot = scratchYaw;
            scratched++;
            if (scratched % 8 == 0) {
                playSound(SoundEvents.WOOL_HIT, 0.5F, 0.8F + random.nextFloat() * 0.4F);
            }
        }

        @Override
        public void stop() {
            setMood(AWAKE);
            scratchCooldown = 2400 + random.nextInt(2400);
            if (scratched > 40 && !gaveUp) {
                ScratchingPostBlock.scratched(level(), post);
                cheer(6);
            }
        }
    }

    /** If it fits, it sits: into a cardboard box, a while, only its head showing. */
    final class BoxGoal extends Goal {
        private BlockPos box, spot;
        private int sat, length, walking;

        BoxGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (isOrderedToSit() || boxCooldown > 0 || tickCount < spinUntil || random.nextInt(60) != 0 || !ownerNear(10)) {
                return false;
            }
            box = find(st -> st.getBlock() instanceof CardboardBoxBlock, 10);
            if (box == null || !free(box)) {
                return false;
            }
            spot = spotBy(box, false);
            return spot != null;
        }

        @Override
        public void start() {
            sat = 0;
            walking = 0;
            length = 600 + random.nextInt(1200);
            getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.0);
        }

        @Override
        public boolean canContinueToUse() {
            return sat < length && !isOrderedToSit() && ownerNear(16) && level().getBlockState(box).getBlock() instanceof CardboardBoxBlock;
        }

        @Override
        public void tick() {
            if (mood() != BOXED) {
                if (!near(centre(spot), 0.7) && !by(box, 1.6)) {
                    if (++walking > 240) {
                        sat = length; // (can't get there: gives up)
                        return;
                    }
                    walkTo(centre(spot), 1.0, 20);
                    return;
                }
                hop(CardboardBoxBlock.inside(box));
                setMood(BOXED);
                playSound(SoundEvents.SCAFFOLDING_PLACE, 0.5F, 1.2F);
            }
            getNavigation().stop();
            sat++;
            Direction peep = CardboardBoxBlock.hole(level().getBlockState(box));
            if (peep != null) { // (a peephole: crouched low, peeking out through it)
                float yaw = peep.toYRot();
                setYRot(yaw);
                setYBodyRot(yaw);
                setYHeadRot(yaw);
            } else if (getOwner() instanceof LivingEntity owner) {
                getLookControl().setLookAt(owner, 20.0F, 20.0F);
            }
        }

        @Override
        public void stop() {
            if (mood() == BOXED) {
                hopOff(box);
                if (sat > 200) {
                    cheer(5);
                }
            }
            setMood(AWAKE);
            boxCooldown = 2400 + random.nextInt(3600);
        }
    }

    /** Up a cat tree, to sit on top and keep an eye on you. */
    final class PerchGoal extends Goal {
        private BlockPos tree, spot;
        private int sat, length, walking;

        PerchGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (isOrderedToSit() || perchCooldown > 0 || tickCount < spinUntil || random.nextInt(60) != 0 || !ownerNear(12)) {
                return false;
            }
            tree = find(st -> st.getBlock() instanceof CatTreeBlock
                    && st.getValue(CatTreeBlock.HALF) == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER, 10);
            if (tree == null || !free(tree.above()) || !level().getBlockState(tree.above(2)).getCollisionShape(level(), tree.above(2)).isEmpty()) {
                return false;
            }
            spot = spotBy(tree, false);
            return spot != null;
        }

        @Override
        public void start() {
            sat = 0;
            walking = 0;
            length = 600 + random.nextInt(1000);
            getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.0);
        }

        @Override
        public boolean canContinueToUse() {
            return sat < length && !isOrderedToSit() && ownerNear(18) && level().getBlockState(tree).getBlock() instanceof CatTreeBlock;
        }

        @Override
        public void tick() {
            if (mood() != PERCHED) {
                if (!near(centre(spot), 0.7) && !by(tree, 1.8)) {
                    if (++walking > 240) {
                        sat = length; // (can't get there: gives up)
                        return;
                    }
                    walkTo(centre(spot), 1.0, 20);
                    return;
                }
                hop(CatTreeBlock.perch(tree));
                setMood(PERCHED);
            }
            getNavigation().stop();
            sat++;
            if (getOwner() instanceof LivingEntity owner) {
                getLookControl().setLookAt(owner, 20.0F, 20.0F);
            }
        }

        @Override
        public void stop() {
            if (mood() == PERCHED) {
                hopOff(tree);
                if (sat > 200) {
                    cheer(4);
                }
            }
            setMood(AWAKE);
            perchCooldown = 2400 + random.nextInt(3600);
        }
    }

    /** (How many times cats have batted a yarn ball across to each other - the render test looks.) */
    public static int passes;

    /** A yarn ball nearby: after it, and batting it about. */
    final class YarnGoal extends Goal {
        private net.minecraft.world.entity.Entity ball;
        private BattableToy toy;
        private int played, length, batWait;
        /** Passed to another cat: which, and how long it's been (waiting for it to come back, not chasing it meanwhile). */
        private OiiaCatEntity passTo;
        private int passWait;

        YarnGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (isOrderedToSit() || tickCount < spinUntil || !ownerNear(14)) {
                return false;
            }
            // (a yarn ball, a rubber duck or a beach ball - one on the ground, not out on the water)
            var toys = level().getEntities((net.minecraft.world.entity.Entity) null, getBoundingBox().inflate(12, 4, 12),
                    e -> e instanceof BattableToy t && t.playable());
            ball = null;
            for (var b : toys) {
                if (ball == null || b.distanceToSqr(OiiaCatEntity.this) < ball.distanceToSqr(OiiaCatEntity.this)) {
                    ball = b;
                }
            }
            toy = (BattableToy) ball;
            // (one just thrown: straight after it; one lying about: now and then)
            return ball != null && (!toy.still() || yarnCooldown == 0 && random.nextInt(80) == 0);
        }

        @Override
        public void start() {
            played = 0;
            length = 240 + random.nextInt(240);
        }

        @Override
        public boolean canContinueToUse() {
            return played < length && ball.isAlive() && toy.playable() && !isOrderedToSit() && ownerNear(16) && ball.distanceToSqr(OiiaCatEntity.this) < 20 * 20;
        }

        @Override
        public void tick() {
            played++;
            setMood(PLAYING);
            getLookControl().setLookAt(ball, 30.0F, 30.0F);
            if (batWait > 0) batWait--;
            if (passTo != null) {
                // (passed to the other cat: waiting, watching, till it comes back - or it's stopped away from them both)
                // (over: the other cat gone, a long wait, or it's stopped nearer here than there - then it's this cat's to fetch)
                boolean over = !passTo.isAlive() || ++passWait > 200 || toy.still() && ball.distanceToSqr(OiiaCatEntity.this) < ball.distanceToSqr(passTo);
                if (!over && distanceToSqr(ball) > 1.8 * 1.8) {
                    getNavigation().stop();
                    return;
                }
                passTo = null;
            }
            if (distanceToSqr(ball) > 0.9 * 0.9) {
                walkTo(ball.position(), 1.3, 5);
                return;
            }
            getNavigation().stop();
            if (batWait == 0 && onGround()) {
                // (another cat playing near: mostly batted across to it, to bat back)
                OiiaCatEntity mate = playmate();
                if (mate != null && random.nextInt(10) < 7) {
                    Vec3 to = mate.position().subtract(ball.position()).multiply(1, 0, 1);
                    double d = to.length();
                    if (d > 2.0) {
                        Vec3 dir = to.scale(1.0 / d);
                        // (hard enough to roll about that far: on the ground it keeps some 84% of its speed a tick - it goes about 6 times it)
                        double p = Math.min(0.8, d / 6.0), wob = (random.nextDouble() - 0.5) * 0.05;
                        toy.bat(dir.x * p - dir.z * wob, 0.02, dir.z * p + dir.x * wob);
                        passTo = mate;
                        passWait = 0;
                        passes++;
                        batWait = 16 + random.nextInt(12);
                        return;
                    }
                }
                // (a swipe: away from it, a bit to one side)
                Vec3 away = ball.position().subtract(position()).multiply(1, 0, 1);
                away = away.lengthSqr() < 1.0E-4 ? new Vec3(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5) : away.normalize();
                double side = (random.nextDouble() - 0.5) * 0.8, power = 0.22 + random.nextDouble() * 0.2;
                toy.bat((away.x - away.z * side) * power, 0.02 + random.nextDouble() * 0.04, (away.z + away.x * side) * power);
                batWait = 12 + random.nextInt(20);
                if (random.nextInt(3) == 0) {
                    getJumpControl().jump();
                }
            }
        }

        /** Another cat near, free to play (not told to sit), to bat the ball across to - the nearest. */
        private OiiaCatEntity playmate() {
            OiiaCatEntity best = null;
            for (OiiaCatEntity c : level().getEntitiesOfClass(OiiaCatEntity.class, getBoundingBox().inflate(9, 3, 9),
                    c -> c != OiiaCatEntity.this && c.isAlive() && !c.isOrderedToSit())) {
                if (best == null || c.distanceToSqr(OiiaCatEntity.this) < best.distanceToSqr(OiiaCatEntity.this)) best = c;
            }
            return best;
        }

        @Override
        public void stop() {
            passTo = null;
            setMood(AWAKE);
            yarnCooldown = 400 + random.nextInt(800);
            if (played > 100) {
                cheer(5);
            }
        }
    }

    /** Its owner's holding a feather wand: it stalks the feather, and pounces when it's flicked. */
    final class WandGoal extends Goal {
        private Player owner;
        private int played;
        private long lastFlick;

        WandGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (isOrderedToSit() || !(getOwner() instanceof Player p) || !CatToyItems.holdingWand(p) || p.distanceToSqr(OiiaCatEntity.this) > 12 * 12) {
                return false;
            }
            owner = p;
            return true;
        }

        @Override
        public void start() {
            played = 0;
            lastFlick = CatToyItems.FLICKS.getOrDefault(owner.getUUID(), 0L);
        }

        @Override
        public boolean canContinueToUse() {
            return !isOrderedToSit() && owner.isAlive() && CatToyItems.holdingWand(owner) && owner.distanceToSqr(OiiaCatEntity.this) < 16 * 16;
        }

        @Override
        public void tick() {
            played++;
            setMood(PLAYING);
            Vec3 feather = CatToyItems.feather(owner, 1.0F);
            getLookControl().setLookAt(feather.x, feather.y + 0.1, feather.z);
            long flick = CatToyItems.FLICKS.getOrDefault(owner.getUUID(), 0L);
            if (flick != lastFlick) {
                lastFlick = flick;
                if (onGround() && distanceToSqr(feather) < 4.0 * 4.0) {
                    Vec3 to = feather.subtract(position());
                    setDeltaMovement(to.x * 0.2, 0.42, to.z * 0.2); // (pounce!)
                    getNavigation().stop();
                    return;
                }
            }
            Vec3 me = position().subtract(feather).multiply(1, 0, 1);
            Vec3 crouch = feather.add(me.lengthSqr() < 1.0E-4 ? Vec3.ZERO : me.normalize().scale(1.0));
            if (distanceToSqr(crouch) > 0.5) {
                walkTo(crouch, 0.75, 10); // (a slow stalk)
            } else {
                getNavigation().stop();
            }
            if (played % 200 == 0 && played <= 1000) {
                cheer(1);
            }
        }

        @Override
        public void stop() {
            setMood(AWAKE);
        }
    }

    /** A laser dot about: after it, as fast as it can go, pouncing when it's close. */
    /** A bell rung by its owner: it trots over and sits by it a while. */
    final class BellGoal extends Goal {
        private BlockPos spot;

        BellGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (bellAt == null) return false;
            if (tickCount > bellUntil || isOrderedToSit()) {
                bellAt = null;
                return false;
            }
            spot = spotBy(bellAt, false);
            if (spot == null) spot = bellAt; // (as near as it gets)
            return true;
        }

        @Override
        public void start() {
            setMood(AWAKE);
            getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.3);
            playSound(SoundEvents.CAT_AMBIENT, 1.0F, 1.2F);
        }

        @Override
        public boolean canContinueToUse() {
            return bellAt != null && tickCount <= bellUntil && !isOrderedToSit();
        }

        @Override
        public void tick() {
            getLookControl().setLookAt(bellAt.getX() + 0.5, bellAt.getY() + 0.5, bellAt.getZ() + 0.5);
            if (near(centre(spot), 1.2)) {
                getNavigation().stop();
                setInSittingPose(true); // (sat by it, waiting)
            } else {
                setInSittingPose(false);
                walkTo(centre(spot), 1.3, 20);
            }
        }

        @Override
        public void stop() {
            setInSittingPose(false);
            bellAt = null;
        }
    }

    /** Its owner gone to bed: up it jumps, curling up at the bed's foot; awake with them, a stretch and a hello. */
    final class BedtimeGoal extends Goal {
        private BlockPos foot;
        private Player owner;

        BedtimeGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (isOrderedToSit() || wandering || !(getOwner() instanceof Player p) || !p.isSleeping() || p.distanceToSqr(OiiaCatEntity.this) > 24 * 24) {
                return false;
            }
            BlockPos head = p.getSleepingPos().orElse(null);
            if (head == null) return false;
            BlockState bed = level().getBlockState(head);
            if (!(bed.getBlock() instanceof BedBlock)) return false;
            foot = head.relative(BedBlock.getConnectedDirection(bed));
            owner = p;
            return true;
        }

        @Override
        public void start() {
            setMood(AWAKE);
            getNavigation().moveTo(foot.getX() + 0.5, foot.getY(), foot.getZ() + 0.5, 1.1);
        }

        @Override
        public boolean canContinueToUse() {
            return owner != null && owner.isSleeping() && !isOrderedToSit();
        }

        @Override
        public void tick() {
            if (mood() == NAPPING) {
                getNavigation().stop();
                return;
            }
            if (by(foot, 1.6)) { // (a hop up onto the bed's foot, and curled up there)
                hop(new Vec3(foot.getX() + 0.5, foot.getY() + 0.5625, foot.getZ() + 0.5));
                setMood(NAPPING);
            } else {
                walkTo(centre(foot), 1.1, 20);
            }
        }

        @Override
        public void stop() {
            if (mood() == NAPPING) {
                setMood(AWAKE); // (woken with them: a stretch - the renderer's - and a hello)
                if (owner != null) {
                    getLookControl().setLookAt(owner, 30.0F, 30.0F);
                    playSound(SoundEvents.CAT_PURREOW, 1.0F, 1.0F);
                    level().broadcastEntityEvent(OiiaCatEntity.this, (byte) 7);
                    cheer(6);
                }
            }
            owner = null;
        }
    }

    /** Thirsty, and a bowl with water near: over to it, a good long drink, lapping. */
    final class DrinkGoal extends Goal {
        private BlockPos bowl, spot;
        private int drunk, walking;

        DrinkGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            if (isOrderedToSit() || thirst > 0 || tickCount < spinUntil || random.nextInt(20) != 0) return false;
            bowl = find(st -> st.getBlock() instanceof CatBowlBlock && st.getValue(CatBowlBlock.WATER) > 0, 12);
            if (bowl == null) {
                thirst = 600; // (none near: not thirsty for a while)
                return false;
            }
            // (beside its water dish: the bowl's east side)
            BlockPos east = bowl.east();
            spot = level().getBlockState(east).getCollisionShape(level(), east).isEmpty() ? east : spotBy(bowl, false);
            return spot != null;
        }

        @Override
        public void start() {
            drunk = 0;
            walking = 0;
            getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 1.0);
        }

        @Override
        public boolean canContinueToUse() {
            BlockState st = level().getBlockState(bowl);
            return drunk < 80 && walking < 240 && !isOrderedToSit() && st.getBlock() instanceof CatBowlBlock && st.getValue(CatBowlBlock.WATER) > 0;
        }

        @Override
        public void tick() {
            Vec3 w = CatBowlBlock.water(bowl);
            getLookControl().setLookAt(w.x, w.y, w.z);
            if (!near(centre(spot), 0.6) && !by(bowl, 1.1)) {
                walking++;
                walkTo(centre(spot), 1.0, 20);
                return;
            }
            getNavigation().stop();
            setMood(DRINKING);
            drunk++;
            if (drunk % 8 == 0 && level() instanceof ServerLevel server) {
                CatBowlBlock.lapping(server, bowl);
                if (drunk % 16 == 0) playSound(SoundEvents.GENERIC_DRINK, 0.25F, 1.6F + random.nextFloat() * 0.3F);
            }
            if (drunk == 80 && level() instanceof ServerLevel server) {
                CatBowlBlock.drank(server, bowl);
                thirst = 4800 + random.nextInt(3600);
                cheer(5);
            }
        }

        @Override
        public void stop() {
            if (mood() == DRINKING) setMood(AWAKE);
        }
    }

    /** Very happy, now and then: the zoomies - a few mad laps round the room, then a flop down on its side. */
    final class ZoomiesGoal extends Goal {
        private int laps, flopped;
        private Vec3 to;

        ZoomiesGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return happiness >= 70 && zoomCooldown == 0 && mood() == AWAKE && !isOrderedToSit() && tickCount >= spinUntil && onGround()
                    && random.nextInt(1200) == 0 && ownerNear(12);
        }

        @Override
        public void start() {
            laps = 4 + random.nextInt(3);
            flopped = 0;
            to = null;
            playSound(SoundEvents.CAT_AMBIENT, 1.0F, 1.5F);
            level().broadcastEntityEvent(OiiaCatEntity.this, MEOW_EVENT);
        }

        @Override
        public boolean canContinueToUse() {
            return (laps > 0 || flopped < 70) && !isOrderedToSit();
        }

        @Override
        public void tick() {
            if (laps > 0) {
                if (to == null || near(to, 0.9) || getNavigation().isDone()) {
                    var r = net.minecraft.world.entity.ai.util.DefaultRandomPos.getPos(OiiaCatEntity.this, 6, 2);
                    if (r == null && --laps <= 0) return;
                    if (r != null) {
                        to = r;
                        laps--;
                        getNavigation().moveTo(to.x, to.y, to.z, 1.9);
                    }
                }
                return;
            }
            if (flopped++ == 0) { // (done: flopped down on its side, panting a little)
                getNavigation().stop();
                setMood(LOUNGING);
            }
        }

        @Override
        public void stop() {
            if (mood() == LOUNGING) setMood(AWAKE);
            zoomCooldown = 6000 + random.nextInt(6000);
            cheer(4);
        }
    }

    /** Very happy, with its person about: it rolls over showing its belly a while (a belly rub: purrs - or the trap). */
    final class BellyGoal extends Goal {
        private int left;

        BellyGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        @Override
        public boolean canUse() {
            return happiness >= 80 && bellyCooldown == 0 && idle() && onGround() && !wandering && ownerNear(6) && random.nextInt(2400) == 0;
        }

        @Override
        public void start() {
            left = 240 + random.nextInt(200);
            getNavigation().stop();
            setMood(BELLY);
            playSound(SoundEvents.CAT_PURR, 0.8F, 1.0F);
        }

        @Override
        public boolean canContinueToUse() {
            byte m = mood();
            return left > 0 && (m == BELLY || m == GRAB && tickCount <= grabUntil) && !isOrderedToSit();
        }

        @Override
        public void tick() {
            left--;
            getNavigation().stop();
            LivingEntity owner = getOwner();
            if (owner != null) getLookControl().setLookAt(owner, 20.0F, 20.0F);
        }

        @Override
        public void stop() {
            if (mood() == BELLY || mood() == GRAB) setMood(AWAKE); // (rolled back up)
            bellyCooldown = 6000 + random.nextInt(6000);
        }
    }

    final class LaserGoal extends Goal {
        private Player pointer;
        private Vec3 dot, going;
        private int played, lost;

        LaserGoal() {
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        private boolean findDot() {
            for (Player p : level().players()) {
                Vec3 d = CatToyItems.dotOf(p);
                if (d != null && d.distanceToSqr(position()) < 16 * 16) {
                    pointer = p;
                    dot = d;
                    return true;
                }
            }
            return false;
        }

        @Override
        public boolean canUse() {
            return !isOrderedToSit() && findDot();
        }

        @Override
        public void start() {
            played = 0;
            lost = 0;
            going = null;
        }

        @Override
        public boolean canContinueToUse() {
            return !isOrderedToSit() && lost < 40;
        }

        @Override
        public void tick() {
            Vec3 d = CatToyItems.dotOf(pointer);
            if (d == null && !findDot()) {
                lost++;
                return;
            }
            if (d != null) {
                dot = d;
            }
            lost = 0;
            played++;
            setMood(PLAYING);
            getLookControl().setLookAt(dot.x, dot.y, dot.z);
            if (going == null || going.distanceToSqr(dot) > 0.6 || getNavigation().isDone()) {
                going = dot;
                getNavigation().moveTo(dot.x, dot.y, dot.z, 1.45);
            }
            if (onGround() && near(dot, 1.4) && random.nextInt(6) == 0) {
                Vec3 to = dot.subtract(position());
                setDeltaMovement(to.x * 0.25, 0.36, to.z * 0.25);
            }
            if (played % 100 == 0 && played <= 600) {
                cheer(1);
            }
        }

        @Override
        public void stop() {
            setMood(AWAKE);
        }
    }
}
