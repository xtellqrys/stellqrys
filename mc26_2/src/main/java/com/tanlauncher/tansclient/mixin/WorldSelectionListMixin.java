package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.ui.HtrWorldSelectScreen;
import net.minecraft.client.gui.screens.worldselection.WorldSelectionList;
import net.minecraft.world.level.storage.LevelSummary;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;

@Mixin(WorldSelectionList.class)
public abstract class WorldSelectionListMixin {
    @ModifyVariable(
            method = "fillLevels",
            at = @At("HEAD"),
            argsOnly = true,
            index = 2
    )
    private List<LevelSummary> htr$sortWorlds(List<LevelSummary> levels) {
        return HtrWorldSelectScreen.sortSummaries(levels);
    }
}
