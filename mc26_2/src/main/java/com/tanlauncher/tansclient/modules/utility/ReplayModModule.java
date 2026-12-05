package com.tanlauncher.tansclient.modules.utility;

import com.tanlauncher.tansclient.core.Module;
import com.tanlauncher.tansclient.core.ModuleCategory;

public final class ReplayModModule extends Module {
    public ReplayModModule() {
        super(
                "replay-mod",
                "ReplayMod",
                "Not available in this build.",
                ModuleCategory.UTILITY,
                false,
                false,
                true
        );
    }
}
