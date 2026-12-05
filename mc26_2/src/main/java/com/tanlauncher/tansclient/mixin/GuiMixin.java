package com.tanlauncher.tansclient.mixin;

import com.tanlauncher.tansclient.modules.hud.ScoreboardModule;
import com.tanlauncher.tansclient.modules.hud.TitlesModule;
import com.tanlauncher.tansclient.modules.visual.CrosshairModule;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.ARGB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class GuiMixin {
    @Inject(method = "extractCrosshair", at = @At("HEAD"), cancellable = true)
    private void tansclient$renderCustomCrosshair(
            GuiGraphicsExtractor graphics,
            DeltaTracker tickCounter,
            CallbackInfo callbackInfo
    ) {
        CrosshairModule module = CrosshairModule.instance();
        if (module != null && module.isEnabled()
                && Minecraft.getInstance().player != null
                && Minecraft.getInstance().level != null
                && (!module.hideVanillaCrosshairInThirdPerson()
                || Minecraft.getInstance().options.getCameraType().isFirstPerson())) {
            callbackInfo.cancel();
            module.render(Minecraft.getInstance(), graphics);
        }
    }

    @Shadow
    private int titleTime;

    @Shadow
    private int titleFadeInTime;

    @Shadow
    private int titleStayTime;

    @Shadow
    private int titleFadeOutTime;

    @Shadow
    private Component title;

    @Shadow
    private Component subtitle;

    @Inject(method = "extractTitle", at = @At("HEAD"), cancellable = true)
    private void tansclient$renderStyledTitle(GuiGraphicsExtractor graphics, DeltaTracker tickCounter, CallbackInfo callbackInfo) {
        TitlesModule module = TitlesModule.instance();
        if (module == null || !module.isEnabled()) {
            return;
        }
        callbackInfo.cancel();
        if (module.hideTitles() || title == null || titleTime <= 0) {
            return;
        }

        int alpha = titleAlpha(tickCounter);
        if (alpha <= 0) {
            return;
        }

        Minecraft client = Minecraft.getInstance();
        Font font = client.font;
        Component styledTitle = module.styledComponent(title);
        int color = withOpacity(module.styledColor(module.titleColor()), alpha);
        graphics.nextStratum();
        graphics.pose().pushMatrix();
        try {
            graphics.pose().translate(
                    graphics.guiWidth() / 2.0f + module.titleXOffset(),
                    graphics.guiHeight() / 2.0f + module.titleYOffset()
            );
            float scale = module.titleScale();
            graphics.pose().scale(4.0f * scale, 4.0f * scale);
            int width = font.width(styledTitle);
            graphics.textWithBackdrop(font, styledTitle, -width / 2, -10, width, color);
            if (subtitle != null) {
                graphics.pose().pushMatrix();
                try {
                    graphics.pose().scale(0.5f, 0.5f);
                    Component styledSubtitle = module.styledComponent(subtitle);
                    int subtitleWidth = font.width(styledSubtitle);
                    graphics.textWithBackdrop(
                            font, styledSubtitle, -subtitleWidth / 2, 5, subtitleWidth, color);
                } finally {
                    graphics.pose().popMatrix();
                }
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    @Inject(method = "extractScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void tansclient$renderStyledScoreboard(
            GuiGraphicsExtractor graphics,
            DeltaTracker tickCounter,
            CallbackInfo callbackInfo
    ) {
        ScoreboardModule module = ScoreboardModule.instance();
        if (module != null && module.isEnabled()) {
            module.renderSidebar(Minecraft.getInstance(), graphics);
            callbackInfo.cancel();
        }
    }

    @ModifyVariable(method = "setTimes", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int tansclient$adjustTitleFadeIn(int ticks) {
        return scaleTitleDuration(ticks);
    }

    @ModifyVariable(method = "setTimes", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private int tansclient$adjustTitleStay(int ticks) {
        return scaleTitleDuration(ticks);
    }

    @ModifyVariable(method = "setTimes", at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private int tansclient$adjustTitleFadeOut(int ticks) {
        return scaleTitleDuration(ticks);
    }

    private static int scaleTitleDuration(int ticks) {
        TitlesModule module = TitlesModule.instance();
        if (module == null || !module.isEnabled()) {
            return ticks;
        }
        return Math.max(0, Math.round(ticks * (float) module.durationMultiplier()));
    }

    private int titleAlpha(DeltaTracker tickCounter) {
        float remaining = titleTime - tickCounter.getGameTimeDeltaPartialTick(false);
        int alpha = 255;
        if (titleTime > titleFadeOutTime + titleStayTime) {
            int fadeIn = titleFadeInTime;
            if (fadeIn > 0) {
                float elapsed = titleFadeInTime + titleStayTime + titleFadeOutTime - remaining;
                alpha = Math.round(elapsed * 255.0f / fadeIn);
            }
        }
        if (titleTime <= titleFadeOutTime && titleFadeOutTime > 0) {
            alpha = Math.round(remaining * 255.0f / titleFadeOutTime);
        }
        return Mth.clamp(alpha, 0, 255);
    }

    private static int withOpacity(int color, int opacity) {
        int alpha = ARGB.alpha(color) * opacity / 255;
        return ARGB.color(alpha, ARGB.red(color), ARGB.green(color), ARGB.blue(color));
    }
}
