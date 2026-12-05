package com.tanlauncher.tansclient.modules.utility;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;
import com.tanlauncher.tansclient.ui.UiTheme;
import com.tanlauncher.tansclient.util.MinecraftScreenAdapter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.CompletionException;

public final class ResourcePackQuickSwitcherModule extends Module {
    private static final Logger LOGGER = LoggerFactory.getLogger("tansclient");

    public ResourcePackQuickSwitcherModule() {
        super(
                "resource-pack-quick-switcher",
                "Resource Pack Quick Switcher",
                "Search, reorder, and apply resource packs without opening the vanilla options screen.",
                ModuleCategory.UTILITY,
                false,
                true,
                false
        );
    }

    public static void open(Screen parent) {
        Minecraft client = Minecraft.getInstance();
        PackRepository repository = client.getResourcePackRepository();
        List<String> previousSelection = List.copyOf(repository.getSelectedIds());
        List<String> previousSavedPacks = List.copyOf(client.options.resourcePacks);
        List<String> previousIncompatiblePacks = List.copyOf(client.options.incompatibleResourcePacks);
        List<String> missingPacks = client.options.resourcePacks.stream()
                .filter(id -> !repository.isAvailable(id))
                .toList();
        String title = missingPacks.isEmpty()
                ? "Resource Pack Quick Switcher"
                : "Resource Pack Quick Switcher - " + missingPacks.size() + " missing pack(s)";

        PackSelectionScreen screen = new PackSelectionScreen(
                repository,
                changedRepository -> applySelection(
                        client, parent, changedRepository, previousSelection,
                        previousSavedPacks, previousIncompatiblePacks),
                client.getResourcePackDirectory(),
                UiTheme.text(title)
        );
        MinecraftScreenAdapter.setScreen(client, screen);
        if (!missingPacks.isEmpty()) {
            showToast(client, "Missing saved resource packs", missingSummary(missingPacks));
        }
    }

    private static void applySelection(
            Minecraft client,
            Screen parent,
            PackRepository repository,
            List<String> previousSelection,
            List<String> previousSavedPacks,
            List<String> previousIncompatiblePacks
    ) {
        MinecraftScreenAdapter.setScreen(client, parent);
        if (previousSelection.equals(List.copyOf(repository.getSelectedIds()))) {
            return;
        }
        showToast(client, "Resource packs", "Reloading...");
        client.reloadResourcePacks().whenComplete((ignored, error) -> client.execute(() -> {
            if (error == null) {
                savePackOptions(client, repository);
                return;
            }

            Throwable cause = rootCause(error);
            LOGGER.error("Could not reload resource packs; restoring the previous selection.", cause);
            repository.setSelected(previousSelection);
            client.options.resourcePacks.clear();
            client.options.resourcePacks.addAll(previousSavedPacks);
            client.options.incompatibleResourcePacks.clear();
            client.options.incompatibleResourcePacks.addAll(previousIncompatiblePacks);
            client.options.save();
            showToast(client, "Resource pack reload failed", message(cause));
            client.reloadResourcePacks().whenComplete((rollbackResult, rollbackError) -> {
                if (rollbackError != null) {
                    client.execute(() -> {
                        Throwable rollbackCause = rootCause(rollbackError);
                        LOGGER.error("Could not reload the previous resource pack selection.", rollbackCause);
                        showToast(client, "Resource pack rollback failed", message(rollbackCause));
                    });
                }
            });
        }));
    }

    private static void savePackOptions(Minecraft client, PackRepository repository) {
        client.options.resourcePacks.clear();
        client.options.incompatibleResourcePacks.clear();
        for (Pack pack : repository.getSelectedPacks()) {
            if (!pack.isFixedPosition()) {
                client.options.resourcePacks.add(pack.getId());
                if (!pack.getCompatibility().isCompatible()) {
                    client.options.incompatibleResourcePacks.add(pack.getId());
                }
            }
        }
        client.options.save();
    }

    private static String missingSummary(List<String> missingPacks) {
        int shown = Math.min(3, missingPacks.size());
        String summary = String.join(", ", missingPacks.subList(0, shown));
        return shown == missingPacks.size() ? summary : summary + " +" + (missingPacks.size() - shown) + " more";
    }

    private static void showToast(Minecraft client, String title, String message) {
        SystemToast.add(
                client.gui.toastManager(),
                SystemToast.SystemToastId.PACK_LOAD_FAILURE,
                Component.literal(title),
                Component.literal(message)
        );
    }

    private static Throwable rootCause(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause;
    }

    private static String message(Throwable error) {
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage();
    }
}
