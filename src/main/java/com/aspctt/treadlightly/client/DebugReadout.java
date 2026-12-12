// SPDX-FileCopyrightText: 2026 ASPCT
// SPDX-License-Identifier: LGPL-3.0-or-later

package com.aspctt.treadlightly.client;

//? if >=1.21.11
//import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.jetbrains.annotations.Nullable;

import net.minecraft.client.Minecraft;
//? if >=26.4
//import net.minecraft.client.gui.components.debug.DebugGroup;
//? if >=1.21.11 {
/*import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
*///?}
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
//? if >=1.21.11
//import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
//? if >=1.21.11
//import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.11
//import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
//? if <1.21.11
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

import com.aspctt.treadlightly.TreadLightly;
import com.aspctt.treadlightly.api.DerivedBlock;
import com.aspctt.treadlightly.compat.SubLevels;
import com.aspctt.treadlightly.sound.SoundEngine;
import com.aspctt.treadlightly.world.Lookups;
import com.aspctt.treadlightly.world.PrimitiveLookup;
import com.aspctt.treadlightly.world.SoundsKey;
import com.aspctt.treadlightly.world.StepSound;
import com.aspctt.treadlightly.world.Substrates;

/**
 * Adds a few lines to the F3 screen saying what the block underfoot and the block being looked
 * at resolve to. Answers "why does this sound wrong" without writing a whole report.
 */
public final class DebugReadout {
    private DebugReadout() {
    }

    // From 26.4 a group is more than a name, and draws its own title.
    //? if >=26.4 {
    /*private static final DebugGroup GROUP = DebugGroup.Builder.titled("Tread Lightly").build();
    *///?} elif >=1.21.11
    //private static final ResourceLocation GROUP = TreadLightly.id("footsteps");

    //? if <1.21.11 {
    public static void onDebugText(CustomizeGuiOverlayEvent.DebugText event) {
        if (Minecraft.getInstance().getDebugOverlay().showDebugScreen()) {
            List<String> right = event.getRight();
            int start = right.size();
            appendTo(right);

            if (right.size() > start) {
                right.add(start, "");
            }
        }
    }
    //?} else {
    /*public static final ResourceLocation ID = TreadLightly.id("footsteps");

    // From 1.21.11 the F3 screen is a list of entries, each switchable in its options. A group keeps
    // these lines together in one column; plain lines are shared out between the two.
    public static final class Entry implements DebugScreenEntry {
        @Override
        public void display(DebugScreenDisplayer displayer, @Nullable Level level,
                            @Nullable LevelChunk clientChunk, @Nullable LevelChunk serverChunk) {
            List<String> lines = new ArrayList<>(3);
            appendTo(lines);
            displayer.addToGroup(GROUP, lines);
        }
    }
    *///?}

    /** Separate from the event so the content can be exercised without a render pass. */
    public static void appendTo(List<String> lines) {
        Minecraft client = Minecraft.getInstance();
        @Nullable SoundEngine engine = TreadLightly.engine();
        @Nullable Player player = client.player;

        if (engine == null || player == null) {
            return;
        }

        if (!engine.getLookups().hasData()) {
            lines.add("[Tread Lightly] no pack loaded");
            return;
        }

        //? if <26.4
        lines.add("[Tread Lightly]");

        // On a ship, the deck rather than the air it is drawn in.
        BlockPos underfoot = BlockPos.containing(SubLevels.toFrame(player, player.position())).below();
        lines.add("underfoot: " + describe(engine.getLookups(), player, underfoot));

        if (client.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            lines.add("looking at: " + describe(engine.getLookups(), player, hit.getBlockPos()));
        }
    }

    /** What the block at this position resolves to, and how it got there. */
    private static String describe(Lookups lookups, Player player, BlockPos pos) {
        BlockState state = player.level().getBlockState(pos);
        Map<String, SoundsKey> mapped = lookups.globalBlocks().getAssociations(state);

        if (Substrates.includesStep(mapped.keySet())) {
            return join(mapped);
        }

        StepSound step = StepSound.at(state, player.level(), pos, player);

        BlockState base = DerivedBlock.getBaseOf(state, player.level());
        boolean isBorrowing = !base.isAir()
                && DerivedBlock.isSoundInherited(step, base, StepSound.at(base, player.level(), pos, player));
        Map<String, SoundsKey> viaBase = isBorrowing ? lookups.globalBlocks().getAssociations(base) : Map.of();
        if (Substrates.includesStep(viaBase.keySet())) {
            return "via " + BuiltInRegistries.BLOCK.getKey(base.getBlock()) + ": " + join(viaBase);
        }

        SoundsKey fallback = lookups.primitives()
                .getAssociation(step.event(), PrimitiveLookup.getSubstrate(step));

        return fallback.isResult()
                ? "sound type " + step.id() + " -> " + fallback.raw()
                : "nothing mapped, using the game's own sound";
    }

    /**
     * Entries are separated with a pipe, not a comma: a single entry can already name several
     * acoustics comma separated, and mixing the two makes the line impossible to read. The
     * unqualified entry comes first, the rest in a fixed order, so the same block always reads
     * the same way.
     */
    private static String join(Map<String, SoundsKey> mapped) {
        return mapped.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey().isEmpty()
                        ? entry.getValue().raw()
                        : entry.getKey() + "=" + entry.getValue().raw())
                .collect(Collectors.joining(" | "));
    }
}
