package com.tanlauncher.tansclient.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.tanlauncher.tansclient.modules.utility.NickHiderModule;
import com.tanlauncher.tansclient.modules.utility.ChatModule;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @Shadow
    @Final
    private List<GuiMessage> allMessages;

    @Shadow
    private void refreshTrimmedMessages() {}

    private String tansclient$previousMessage;
    private Component tansclient$baseDuplicateMessage;
    private int tansclient$duplicateCount;

    @Inject(method = "getWidth", at = @At("HEAD"), cancellable = true)
    private void tansclient$adjustWidth(CallbackInfoReturnable<Integer> callback) {
        ChatModule module = ChatModule.instance();
        if (module != null && module.isEnabled()) {
            callback.setReturnValue(ChatComponent.getWidth(module.width()));
        }
    }

    @Inject(method = "getHeight", at = @At("HEAD"), cancellable = true)
    private void tansclient$adjustHeight(CallbackInfoReturnable<Integer> callback) {
        ChatModule module = ChatModule.instance();
        if (module != null && module.isEnabled()) {
            callback.setReturnValue(ChatComponent.getHeight(module.height()));
        }
    }

    @Inject(method = "getScale", at = @At("HEAD"), cancellable = true)
    private void tansclient$adjustScale(CallbackInfoReturnable<Double> callback) {
        ChatModule module = ChatModule.instance();
        if (module != null && module.isEnabled()) {
            callback.setReturnValue(module.fontScale());
        }
    }

    @ModifyExpressionValue(
            method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;"
                    + "IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/OptionInstance;get()Ljava/lang/Object;",
                    ordinal = 1
            )
    )
    private Object tansclient$adjustBackgroundOpacity(Object original) {
        ChatModule module = ChatModule.instance();
        return module != null && module.isEnabled() ? module.backgroundOpacity() : original;
    }

    @ModifyConstant(
            method = {"refreshTrimmedMessages", "addMessageToDisplayQueue", "addMessageToQueue"},
            constant = @Constant(intValue = 100)
    )
    private int tansclient$adjustHistoryLength(int vanillaLimit) {
        ChatModule module = ChatModule.instance();
        return module != null && module.isEnabled() ? module.historyLength() : vanillaLimit;
    }

    @Inject(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;"
                    + "Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;"
                    + "Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void tansclient$compactDuplicateMessages(
            Component message,
            MessageSignature signature,
            GuiMessageSource source,
            GuiMessageTag tag,
            org.spongepowered.asm.mixin.injection.callback.CallbackInfo callback
    ) {
        ChatModule module = ChatModule.instance();
        if (module == null || !module.isEnabled() || !module.compactDuplicates()) {
            tansclient$resetDuplicateTracking();
            return;
        }

        String currentMessage = message.getString();
        if (!currentMessage.equals(tansclient$previousMessage)) {
            tansclient$previousMessage = currentMessage;
            tansclient$baseDuplicateMessage = null;
            tansclient$duplicateCount = 1;
            return;
        }

        if (allMessages.isEmpty()) {
            tansclient$resetDuplicateTracking();
            return;
        }

        int lastIndex = allMessages.size() - 1;
        GuiMessage previous = allMessages.get(lastIndex);
        if (tansclient$baseDuplicateMessage == null) {
            tansclient$baseDuplicateMessage = previous.content();
        }
        tansclient$duplicateCount++;

        Component compacted = tansclient$baseDuplicateMessage.copy().append(
                Component.literal(" (" + tansclient$duplicateCount + "x)")
                        .withStyle(ChatFormatting.GRAY)
        );
        allMessages.set(lastIndex, new GuiMessage(
                previous.addedTime(),
                compacted,
                previous.signature(),
                previous.source(),
                previous.tag()
        ));
        refreshTrimmedMessages();
        callback.cancel();
    }

    @Inject(method = "clearMessages", at = @At("HEAD"))
    private void tansclient$resetDuplicateCount(boolean clearSentHistory, org.spongepowered.asm.mixin.injection.callback.CallbackInfo callback) {
        tansclient$resetDuplicateTracking();
    }

    @ModifyVariable(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;"
                    + "Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;"
                    + "Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
            at = @At("HEAD"),
            argsOnly = true,
            ordinal = 0
    )
    private Component tansclient$addTimestamp(Component message) {
        NickHiderModule nickHider = NickHiderModule.instance();
        if (nickHider != null) {
            message = nickHider.replaceOwnName(message);
        }
        ChatModule module = ChatModule.instance();
        if (module == null || !module.isEnabled()) {
            return message;
        }
        String originalText = message.getString();
        String timestamped = ChatModule.timestamp(originalText);
        Component styledMessage = message;
        if (!timestamped.equals(originalText)) {
            MutableComponent prefix = Component.literal(timestamped.substring(0, timestamped.length() - originalText.length()))
                    .withStyle(Style.EMPTY.withColor(ChatFormatting.GRAY));
            styledMessage = prefix.append(message.copy());
        }
        return styledMessage.copy().withStyle(style -> module.textShadow()
                ? style.withShadowColor(0xFF000000)
                : style.withoutShadow());
    }

    private void tansclient$resetDuplicateTracking() {
        tansclient$previousMessage = null;
        tansclient$baseDuplicateMessage = null;
        tansclient$duplicateCount = 0;
    }
}
