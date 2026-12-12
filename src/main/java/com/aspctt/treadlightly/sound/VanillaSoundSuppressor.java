// SPDX-FileCopyrightText: 2026 ASPCT
// SPDX-License-Identifier: LGPL-3.0-or-later

package com.aspctt.treadlightly.sound;

import java.util.List;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

import com.aspctt.treadlightly.TreadLightly;
import com.aspctt.treadlightly.compat.SubLevels;
import com.aspctt.treadlightly.sound.player.EngineSoundInstance;
import com.aspctt.treadlightly.world.StepSound;

/**
 * Silences the game's own player sounds that this mod replaces.
 * <p>
 * The entity mixin only covers steps the client works out for itself. On a server the sounds a
 * player makes arrive as messages instead, so without this you hear both: ours and the game's,
 * a fraction apart. Swimming, splashing and landing arrive the same way.
 */
public final class VanillaSoundSuppressor {
    /** Player sounds this mod produces itself, wherever they come from. */
    private static final Set<ResourceLocation> REPLACED = Set.of(
            StepSound.idOf(SoundEvents.PLAYER_SWIM),
            StepSound.idOf(SoundEvents.PLAYER_SPLASH),
            StepSound.idOf(SoundEvents.PLAYER_SPLASH_HIGH_SPEED),
            StepSound.idOf(SoundEvents.PLAYER_BIG_FALL),
            StepSound.idOf(SoundEvents.PLAYER_SMALL_FALL));

    /** How far from a sound to look for the player it belongs to. */
    private static final double PLAYER_REACH = 0.5;

    private VanillaSoundSuppressor() {
    }

    public static void onPlaySound(PlaySoundEvent event) {
        @Nullable SoundInstance sound = event.getSound();

        // Ours, and some of ours are the block's own step sound played in the player category,
        // which is what the footstep test below looks for.
        if (sound == null || sound instanceof EngineSoundInstance) {
            return;
        }

        @Nullable SoundEngine engine = TreadLightly.engine();
        if (engine == null || !engine.replacesVanillaSounds()) {
            return;
        }

        if (sound.getSource() != SoundSource.PLAYERS && !REPLACED.contains(idOf(sound))) {
            return;
        }

        @Nullable ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }

        // Only silence a sound this mod is actually standing in for. Without this the range
        // rules diverge: sound carries further than the distance we generate footsteps over, so
        // a distant player's steps would be cancelled with nothing put in their place.
        @Nullable AbstractClientPlayer player = findCoveredPlayerAt(engine, level, sound);
        if (player == null) {
            return;
        }

        if (REPLACED.contains(idOf(sound)) || isFootstepAt(level, sound, player)) {
            event.setSound(null);
        }
    }

    /** The player this mod is generating footsteps for who is standing where the sound is. */
    private static @Nullable AbstractClientPlayer findCoveredPlayerAt(SoundEngine engine, ClientLevel level, SoundInstance sound) {
        List<AbstractClientPlayer> players = level.players();

        for (int i = 0; i < players.size(); i++) {
            AbstractClientPlayer player = players.get(i);

            if (player.getBoundingBox().inflate(PLAYER_REACH)
                    .contains(sound.getX(), sound.getY(), sound.getZ())
                    && engine.isEnabledFor(player)
                    && engine.getGeneratorFor(player) != null) {
                return player;
            }
        }

        return null;
    }

    /**
     * Whether this is the sound the game would have played for a step here. On a ship the blocks
     * are in the ship's plot, which is where the game found them too.
     */
    private static boolean isFootstepAt(ClientLevel level, SoundInstance sound, AbstractClientPlayer player) {
        // The block below is not enough: the feet are inside a carpet, a snow layer or a slab.
        BlockPos feet = BlockPos.containing(SubLevels.toFrame(player, new Vec3(sound.getX(), sound.getY(), sound.getZ())));

        return isStepOf(level, feet, sound) || isStepOf(level, feet.below(), sound);
    }

    private static boolean isStepOf(ClientLevel level, BlockPos pos, SoundInstance sound) {
        return idOf(sound).equals(StepSound.at(level.getBlockState(pos), level, pos, null).id());
    }

    // SoundInstance renamed its accessor in 1.21.11.
    private static ResourceLocation idOf(SoundInstance sound) {
        //? if <1.21.11 {
        return sound.getLocation();
        //?} else
        //return sound.getIdentifier();
    }
}
