// SPDX-FileCopyrightText: 2026 ASPCT
// SPDX-License-Identifier: LGPL-3.0-or-later

package com.aspctt.treadlightly.api;

import org.jetbrains.annotations.Nullable;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import com.aspctt.treadlightly.world.StepSound;

/**
 * A block that was built from another one, and can reasonably borrow its sound.
 * <p>
 * Oak stairs are oak planks, and a modded block copying vanilla's properties usually wants
 * vanilla's sound. Resolving that means a pack does not need an entry for every stair, slab and
 * wall of every wood in every mod. {@link Block} is made to implement this by a mixin, and
 * stairs additionally expose the block they were cut from.
 */
public interface DerivedBlock {
    /**
     * The block this one was built from, or air when there is nothing sensible.
     * <p>
     * Falls back to air rather than failing when the mixin has not been applied, so the engine
     * degrades to plain block map lookups instead of refusing to make any sound at all.
     */
    static BlockState getBaseOf(BlockState state, LevelReader level) {
        return state.getBlock() instanceof DerivedBlock derived
                ? derived.getBaseBlockState(level)
                : Blocks.AIR.defaultBlockState();
    }

    /**
     * Whether a block still sounds like the one it was built from.
     * <p>
     * Mods copy a vanilla block for its hardness as often as for its sound, then set a sound of
     * their own. Deeper and Darker's sculk stone copies stone that way, and borrowing stone's
     * sound would throw the mod's away.
     *
     * @param own  the step of the block itself
     * @param base the block it was built from
     * @param from the step of that block
     */
    static boolean isSoundInherited(StepSound own, BlockState base, StepSound from) {
        return own.event().equals(from.event())
                // Grass is what plain leaves play, so it does not set a block apart from leaves
                // with a sound of their own, like cherry.
                || (own.isGrass() && base.is(BlockTags.LEAVES));
    }

    /** @param level where to read sounds from, which some blocks go by to guess what they are */
    BlockState getBaseBlockState(LevelReader level);

    /** Implemented on block properties, to remember what a copied set of properties came from. */
    interface Settings {
        @Nullable
        Block getBaseBlock();

        void setBaseBlock(Block block);
    }
}
