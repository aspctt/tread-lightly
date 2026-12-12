// SPDX-FileCopyrightText: 2026 ASPCT
// SPDX-License-Identifier: LGPL-3.0-or-later

package com.aspctt.treadlightly.sound.generator;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.BlockPos;
//? if >=26.4
//import net.minecraft.core.Holder;
//? if >=1.21.11
//import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
//? if >=26.1 && <26.2
//import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
//? if <1.21.11 {
import net.minecraft.world.item.ArmorItem;
//?} else
//import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.ItemStack;
//? if >=26.4
//import net.minecraft.world.level.material.Fluids;

//? if <26.1 || (>=26.2 && <26.4)
import net.neoforged.neoforge.common.NeoForgeMod;

import com.aspctt.treadlightly.config.Variator;
import com.aspctt.treadlightly.mixin.LivingEntityAccessor;
import com.aspctt.treadlightly.sound.Options;
import com.aspctt.treadlightly.sound.State;
import com.aspctt.treadlightly.util.Lerp;
import com.aspctt.treadlightly.util.PlayerUtil;
import com.aspctt.treadlightly.world.Association;
import com.aspctt.treadlightly.world.AssociationPool;
import com.aspctt.treadlightly.world.BiomeVarianceLookup.BiomeVariance;
import com.aspctt.treadlightly.world.Lookups;
import com.aspctt.treadlightly.world.Solver;
import com.aspctt.treadlightly.world.SoundsKey;
import com.aspctt.treadlightly.world.Substrates;

/**
 * Decides when an entity walking on the ground has taken a step, and plays it.
 * <p>
 * Steps come from distance travelled rather than from a timer, so an entity that speeds up
 * takes its steps closer together without anything having to track its gait. Everything else
 * here is the awkward cases: stairs and ladders need their own stride lengths, jumping and
 * landing are their own events, standing still still makes the occasional shuffle, and walking
 * through undergrowth rustles independently of the feet.
 */
public class TerrestrialStepSoundGenerator implements StepSoundGenerator {
    /** How fast the biome trim eases towards a new biome's values, per frame. */
    private static final float BIOME_EASE_RATE = 0.01F;

    /** Height change that counts as a stair rather than a fall. */
    private static final double STAIR_THRESHOLD = 0.4;

    /** Gap between checks for plants brushing the legs, in milliseconds. */
    private static final long BRUSH_INTERVAL = 100;

    /**
     * Speed in blocks per tick at which swimming is at full volume. Swimming along the surface
     * settles at about 0.08 and sprint swimming at about 0.18, so this puts surface strokes level
     * with an ordinary footstep and sprinting above it.
     */
    private static final float FULL_VOLUME_SWIM_SPEED = 0.25F;

    protected final LivingEntity entity;
    protected final StepSoundContext context;
    private final Modifier<TerrestrialStepSoundGenerator> modifier;
    protected final MotionTracker motionTracker = new MotionTracker(this);
    protected final AssociationPool associations;

    private final RandomSource random = RandomSource.create();
    private final Lerp biomePitch = new Lerp();
    private final Lerp biomeVolume = new Lerp();

    private long lastBiomePosition = Long.MIN_VALUE;
    @Nullable
    private Lookups lastBiomeLookups;
    private BiomeVariance biomeVariance = BiomeVariance.DEFAULT;

    /** Distance travelled at the last step, which the next step is measured from. */
    private float lastStepDistance;
    private double yPosition;

    private boolean isAirborne;
    private double lastFallDistance;

    private float lastReference;
    private boolean isImmobile;
    private long timeImmobile;
    private long immobilePlayback;
    private int immobileInterval;

    private boolean isRightFoot;

    /** Last frame's horizontal direction, for noticing that the entity turned on the spot. */
    private double xMovec;
    private double zMovec;
    private boolean wasTurning;

    private boolean stepThisFrame;
    private boolean isMessyFoliage;
    private long brushesTime;

    public TerrestrialStepSoundGenerator(LivingEntity entity, StepSoundContext context,
                                         Modifier<TerrestrialStepSoundGenerator> modifier) {
        this.entity = entity;
        this.context = context;
        this.modifier = modifier;
        this.associations = new AssociationPool(entity, context.lookups(), context.solver());
    }

    /**
     * The biome trim for where the entity is now.
     * <p>
     * Cached per block position. Resolving it walks the biome zoomer and allocates three
     * optionals on the way, and this runs for every tracked entity every tick, but the answer
     * cannot change without the entity crossing into another block. Also refreshed when the
     * loaded packs are replaced, since the trim they declare may have changed.
     */
    private BiomeVariance biomeVariance() {
        long position = entity.blockPosition().asLong();
        Lookups current = lookups();

        if (position != lastBiomePosition || current != lastBiomeLookups) {
            lastBiomePosition = position;
            lastBiomeLookups = current;
            biomeVariance = entity.level().getBiome(entity.blockPosition())
                    .unwrapKey()
                    .map(ResourceKey::location)
                    .map(key -> current.biomes().lookup(key))
                    .orElse(BiomeVariance.DEFAULT);
        }

        return biomeVariance;
    }

    Variator variator() {
        return context.lookups().get().variator();
    }

    private Lookups lookups() {
        return context.lookups().get();
    }

    @Override
    public float getLocalPitch(float tickDelta) {
        return biomePitch.get(tickDelta);
    }

    @Override
    public float getLocalVolume(float tickDelta) {
        return biomeVolume.get(tickDelta);
    }

    @Override
    public MotionTracker getMotionTracker() {
        return motionTracker;
    }

    @Override
    public void generateFootsteps() {
        BiomeVariance variance = biomeVariance();

        biomePitch.update(variance.pitch(), BIOME_EASE_RATE);
        biomeVolume.update(variance.volume(), BIOME_EASE_RATE);

        motionTracker.simulateMotionData(entity);
        simulateFootsteps();
        simulateAirborne();
        simulateBrushes();
        simulateStationary();
        lastFallDistance = motionTracker.getFallDistance();
    }

    /** An entity standing still still shifts its weight about now and then. */
    private void simulateStationary() {
        if (isImmobile && (entity.onGround() || !entity.isUnderWater()) && playbackImmobile()) {
            Association association = associations.findAssociation(0d, isRightFoot);

            if (association.isResult() && !association.isSilent()) {
                playStep(association, State.STAND);
            }
        }
    }

    private boolean playbackImmobile() {
        long now = System.currentTimeMillis();
        if (now - immobilePlayback <= immobileInterval) {
            return false;
        }

        Variator variator = variator();
        immobilePlayback = now;
        immobileInterval = variator.IMMOBILE_INTERVAL_MIN
                + random.nextInt(Math.max(1, variator.IMMOBILE_INTERVAL_MAX - variator.IMMOBILE_INTERVAL_MIN));
        return true;
    }

    /** @return true when the entity has just started moving again after standing long enough */
    private boolean updateImmobileState(float reference) {
        float diff = lastReference - reference;
        lastReference = reference;

        if (!isImmobile && diff == 0F) {
            timeImmobile = System.currentTimeMillis();
            isImmobile = true;
        } else if (isImmobile && diff != 0F) {
            isImmobile = false;
            return System.currentTimeMillis() - timeImmobile > variator().IMMOBILE_DURATION;
        }

        return false;
    }

    private void simulateFootsteps() {
        final float distance = motionTracker.getDistanceTraveled();
        stepThisFrame = false;

        // The counter resets when an entity is removed and re-added, so does this.
        if (lastStepDistance > distance) {
            lastStepDistance = 0;
        }

        double movX = motionTracker.getMotionX();
        double movZ = motionTracker.getMotionZ();

        // A negative dot product against last frame's direction means the entity reversed,
        // which is a scuff rather than a step.
        boolean turning = (movX * xMovec + movZ * zMovec) < 0.001F;
        if (wasTurning != turning) {
            wasTurning = turning;

            if (turning && variator().PLAY_WANDER && !hasStoppingConditions()) {
                playStep(associations.findAssociation(0, isRightFoot), State.WANDER);
            }
        }
        xMovec = movX;
        zMovec = movZ;

        float travelled = distance - lastStepDistance;
        if (updateImmobileState(distance) && !entity.onClimbable()) {
            travelled = 0;
            lastStepDistance = distance;
        }

        // In water at any depth, not only with the head under. The game's own swim sound is
        // silenced in favour of this one, so swimming along the surface was left with nothing.
        if (entity.onGround() || entity.isInWater() || entity.onClimbable()) {
            simulateStep(distance, travelled);
        }

        if (entity.onGround()) {
            // Only sampled on the ground, otherwise descending stairs is measured mid-air
            // between two steps and reads as a fall.
            yPosition = entity.getY();
        }
    }

    private void simulateStep(float distance, float travelled) {
        Variator variator = variator();
        @Nullable State event = null;
        float strideLength;

        if (entity.onClimbable() && !entity.onGround()) {
            strideLength = variator.DISTANCE_LADDER;
        } else if (!entity.isInWater() && Math.abs(yPosition - entity.getY()) > STAIR_THRESHOLD) {
            // Never in water: the height is only sampled on the ground, so a swimmer's is where
            // they left the shore, and going down from it would take a step every frame.
            if (yPosition < entity.getY()) {
                strideLength = variator.DISTANCE_STAIR;
                event = motionTracker.pickState(entity, State.UP, State.UP_RUN);
            } else if (!entity.isShiftKeyDown()) {
                // Negative, so going down stairs always steps rather than waiting for distance.
                strideLength = -1F;
                event = motionTracker.pickState(entity, State.DOWN, State.DOWN_RUN);
            } else {
                strideLength = variator.DISTANCE_HUMAN;
            }
        } else {
            strideLength = variator.DISTANCE_HUMAN;
        }

        if (event == null) {
            event = motionTracker.pickState(entity, State.WALK, State.RUN);
        }

        // A galloping horse covers ground far faster than its legs suggest.
        if (entity instanceof AbstractHorse && motionTracker.getHorizontalSpeed() > 0.1) {
            strideLength *= 3;
        }

        strideLength = modifier.reevaluateDistance(event, strideLength);

        // A larger entity takes proportionally longer strides.
        strideLength *= ((PlayerUtil.getScale(entity) - 1) * 0.6F) + 1;

        if (travelled > strideLength) {
            produceStep(event);
            modifier.stepped(this, entity, event);
            lastStepDistance = distance;
        }
    }

    public final void produceStep(@Nullable State event) {
        produceStep(event, 0d);
    }

    public final void produceStep(@Nullable State event, double verticalOffsetAsMinus) {
        if (event == null) {
            event = motionTracker.pickState(entity, State.WALK, State.RUN);
        }

        if (hasStoppingConditions()) {
            float volume = Math.min(1, (float) entity.getDeltaMovement().length() / FULL_VOLUME_SWIM_SPEED);
            // NeoForge's fluid type rather than the deprecated tag check, so a modded fluid
            // that behaves like lava is treated like it. The 26.1 jar also has to run on 26.1 and
            // 26.1.1, whose NeoForge has no fluid type check at all, so that band keeps the tag.
            // From 26.4 fluids have no types, and each one is asked about by itself.
            //? if <26.1 || (>=26.2 && <26.4) {
            boolean submerged = entity.isUnderWater() || entity.isEyeInFluidType(NeoForgeMod.LAVA_TYPE.value());
            //?} elif <26.2 {
            /*@SuppressWarnings("deprecation")
            boolean submerged = entity.isUnderWater() || entity.isEyeInFluid(FluidTags.LAVA);
            *///?} else
            //boolean submerged = entity.isUnderWater() || entity.isEyeInFluid(Fluids.LAVA);

            lookups().acoustics().playAcoustic(entity,
                    entity.isInWater() ? SoundsKey.SWIM_WATER : SoundsKey.SWIM_LAVA,
                    submerged ? State.SWIM : event,
                    Options.singular("gliding_volume", volume)
                        // Other people's splashing is much quieter than your own.
                        .and(Options.singular("volume_scale", PlayerUtil.isClientPlayer(entity) ? 1 : 0.125F))
            );
            playStep(associations.findAssociation(entity.blockPosition().below(), Solver.MESSY_FOLIAGE_STRATEGY), event);
        } else {
            if (!entity.isDiscrete() || event.isExtraLoud()) {
                playStep(associations.findAssociation(verticalOffsetAsMinus, isRightFoot), event);
            }
            isRightFoot = !isRightFoot;
        }

        stepThisFrame = true;
    }

    /** In water or lava, where the surface underfoot is not what is heard. */
    private boolean hasStoppingConditions() {
        return (entity.isInWater() || entity.isInLava()) && !isOnFluidSurface();
    }

    /**
     * Standing on top of a fluid rather than swimming in it, which the game allows striders on
     * lava and mods allow players on water.
     * <p>
     * The game's own way of doing it holds the entity half sunk, so it also reads as in the
     * fluid, and without this would splash like a swimmer instead of stepping on the surface.
     * liquid() rather than a fluid state check, since a waterlogged block on the bottom is
     * still the bottom.
     */
    @SuppressWarnings("deprecation") // BlockState.liquid(), which has no replacement.
    private boolean isOnFluidSurface() {
        return entity.onGround() && entity.getBlockStateOn().liquid();
    }

    private void simulateAirborne() {
        if ((entity.onGround() || entity.onClimbable()) == isAirborne) {
            isAirborne = !isAirborne;
            simulateJumpingLanding();
        }
    }

    /** Whether the entity meant to leave the ground, as opposed to walking off an edge. */
    private boolean isJumping() {
        return ((LivingEntityAccessor) entity).treadlightly$isJumping();
    }

    /** Remote players sit a block higher than they report, so look one lower for their feet. */
    private double getOffsetMinus() {
        return entity instanceof RemotePlayer ? 1 : 0;
    }

    private void simulateJumpingLanding() {
        if (hasStoppingConditions()) {
            return;
        }

        if (isAirborne && isJumping()) {
            simulateJumping();
        } else if (!isAirborne) {
            simulateLanding();
        }
    }

    private void simulateJumping() {
        Variator variator = variator();
        if (!variator.EVENT_ON_JUMP) {
            return;
        }

        if (motionTracker.getHorizontalSpeed() < variator.SPEED_TO_JUMP_AS_MULTIFOOT) {
            // A standing jump leaves the ground on both feet.
            playMultifoot(getOffsetMinus() + 0.4d, State.WANDER);
        } else {
            // A running jump goes off one, and the same foot lands first, so it is not toggled.
            playSinglefoot(getOffsetMinus() + 0.4d, State.JUMP);
        }
    }

    private void simulateLanding() {
        if (lastFallDistance <= 0) {
            return;
        }

        if (lastFallDistance > variator().LAND_HARD_DISTANCE_MIN) {
            // Anything landing from height comes down on both feet.
            playMultifoot(getOffsetMinus(), State.LAND);
        } else if (!stepThisFrame && !entity.isShiftKeyDown()) {
            playSinglefoot(getOffsetMinus(), motionTracker.pickState(entity, State.CLIMB, State.CLIMB_RUN));
            isRightFoot = !isRightFoot;
        }
    }

    /**
     * Plants brushing against the legs, which happens on its own schedule rather than with the
     * feet, so that wading through a field rustles continuously instead of once per step.
     */
    private void simulateBrushes() {
        if (brushesTime > System.currentTimeMillis()) {
            return;
        }
        brushesTime = System.currentTimeMillis() + BRUSH_INTERVAL;

        if (motionTracker.isStationary()
                || entity.isShiftKeyDown()
                || !entity.getItemBySlot(EquipmentSlot.FEET).isEmpty()) {
            return;
        }

        Association association = associations.findAssociation(BlockPos.containing(
            entity.getX(),
            entity.getRootVehicle().getY() - 0.1D - (entity.onGround() ? 0 : 0.25D),
            entity.getZ()
        ), Solver.MESSY_FOLIAGE_STRATEGY);

        if (!association.isSilent()) {
            // Only on entering the undergrowth, not for every check while inside it.
            if (!isMessyFoliage) {
                isMessyFoliage = true;
                playStep(association, State.WALK);
            }
        } else {
            isMessyFoliage = false;
        }
    }

    protected void playStep(Association association, State eventType) {
        @Nullable SoundEvent bootEquip = context.settings().footwearEnabled() ? bootEquipSound() : null;

        if (bootEquip != null) {
            SoundsKey bootSound = lookups().primitives().getAssociation(bootEquip, Substrates.DEFAULT);

            if (bootSound.isEmitter()) {
                // The surface is still heard, but under the boot rather than instead of it.
                lookups().acoustics().playStep(association, eventType, Options.singular("volume_percentage", 0.5F));
                lookups().acoustics().playAcoustic(entity, bootSound, eventType, Options.EMPTY);
                return;
            }
        }

        lookups().acoustics().playStep(association, eventType, Options.EMPTY);
    }

    /**
     * The sound the boots make being put on, which is what packs key the boot material on. Armour
     * stopped being an item class of its own in 1.21.11; the sound now sits on its equippable data.
     */
    @Nullable
    private SoundEvent bootEquipSound() {
        ItemStack feet = entity.getItemBySlot(EquipmentSlot.FEET);
        //? if <1.21.11 {
        return feet.getItem() instanceof ArmorItem boots ? boots.getEquipSound().value() : null;
        //?} elif <26.4 {
        /*@Nullable Equippable boots = feet.get(DataComponents.EQUIPPABLE);
        return boots != null ? boots.equipSound().value() : null;
        *///?} else {
        /*@Nullable Equippable boots = feet.get(DataComponents.EQUIPPABLE);
        return boots != null ? boots.equipSound().map(Holder::value).orElse(null) : null;
        *///?}
    }

    private void playSinglefoot(double verticalOffsetAsMinus, State eventType) {
        Association association = associations.findAssociation(verticalOffsetAsMinus, isRightFoot);

        if (!association.isResult()) {
            // Nothing directly underfoot, so try a block lower before giving up.
            association = associations.findAssociation(verticalOffsetAsMinus + 1, isRightFoot);
        }

        playStep(association, eventType);
    }

    private void playMultifoot(double verticalOffsetAsMinus, State eventType) {
        Association leftFoot = associations.findAssociation(verticalOffsetAsMinus, false);
        Association rightFoot = associations.findAssociation(verticalOffsetAsMinus, true);

        if (leftFoot.isResult() && leftFoot.dataEquals(rightFoot)) {
            // Both feet on the same thing is one sound, not two on top of each other.
            if (isRightFoot) {
                leftFoot = Association.NOT_EMITTER;
            } else {
                rightFoot = Association.NOT_EMITTER;
            }
        }

        playStep(leftFoot, eventType);
        playStep(rightFoot, eventType);
    }
}
