// SPDX-FileCopyrightText: 2026 ASPCT
// SPDX-License-Identifier: LGPL-3.0-or-later

package com.aspctt.treadlightly.world;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
//? if >=26.4
//import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
//? if <26.4 {
import net.minecraft.world.level.block.SoundType;
//?} else
//import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What the game itself plays for a step on a block.
 * <p>
 * Up to 26.3 that is part of the block. From 26.4 it comes from the world's datapacks, so it takes
 * a level to read and can be missing altogether. Everything else goes through here and sees no
 * difference.
 */
public record StepSound(SoundEvent event, float volume, float pitch) {
    /**
     * Stands in for a step that makes no sound. 26.4 dropped the game's own event for it, but packs
     * still map it by this name.
     */
    //? if <26.4 {
    private static final SoundEvent SILENCE = SoundEvents.EMPTY;
    //?} else
    //private static final SoundEvent SILENCE = SoundEvent.createVariableRangeEvent(ResourceLocation.withDefaultNamespace("intentionally_empty"));

    //? if <26.4 {
    private static final SoundEvent GRASS = SoundEvents.GRASS_STEP;
    //?} else
    //private static final SoundEvent GRASS = SoundEvents.GRASS.stepSound().orElseThrow().value();

    /** The step of a block where it is, since a block may vary its sound by place or by who steps on it. */
    public static StepSound at(BlockState state, LevelReader level, BlockPos pos, @Nullable Entity entity) {
        return of(
                //? if <26.4 {
                state.getSoundType(level, pos, entity)
                //?} else
                //state.getSounds(level, pos, entity)
        );
    }

    /** The step of a block in general, for a question that has no position to offer. */
    @SuppressWarnings("deprecation") // The overloads to prefer all need a position.
    public static StepSound ofDefault(BlockState state, LevelReader level) {
        return of(
                //? if <26.4 {
                state.getSoundType()
                //?} else
                //state.getSounds(level)
        );
    }

    //? if <26.4 {
    private static StepSound of(SoundType sounds) {
        return new StepSound(sounds.getStepSound(), sounds.getVolume(), sounds.getPitch());
    }
    //?} else {
    /*private static StepSound of(BlockSoundSet sounds) {
        return new StepSound(sounds.stepSound().map(Holder::value).orElse(SILENCE), sounds.volume(), sounds.pitch());
    }
    *///?}

    public ResourceLocation id() {
        return idOf(event);
    }

    /** SoundEvent became a record in 1.21.11, which renamed its accessor. */
    public static ResourceLocation idOf(SoundEvent event) {
        //? if <1.21.11 {
        return event.getLocation();
        //?} else
        //return event.location();
    }

    public boolean isSilent() {
        return event.equals(SILENCE);
    }

    /** The step plain leaves, saplings and crops share with actual grass. */
    public boolean isGrass() {
        return event.equals(GRASS);
    }
}
