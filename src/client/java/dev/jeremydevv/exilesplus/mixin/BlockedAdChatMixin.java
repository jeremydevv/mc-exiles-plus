package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.chat.BlockedAdChat;
import dev.jeremydevv.exilesplus.chat.BlockedAdHistory;
import java.util.Collection;
import java.util.List;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatComponent.class)
abstract class BlockedAdChatMixin implements BlockedAdChat {
    @Shadow @Final private List<GuiMessage> allMessages;
    @Shadow private int chatScrollbarPos;
    @Shadow public abstract void addClientSystemMessage(Component message);
    @Shadow public abstract void scrollChat(int delta);
    @Shadow private void refreshTrimmedMessages() { throw new AssertionError(); }

    @Unique private final BlockedAdHistory exilesPlus$ads = new BlockedAdHistory();

    @Override public void exilesPlus$showAd(Component original) {
        exilesPlus$ads.show(original, allMessages, this::addClientSystemMessage);
    }

    @Override public boolean exilesPlus$toggleAd(ClickEvent event) {
        if (!exilesPlus$ads.toggle(event, allMessages)) return false;
        exilesPlus$rewrap();
        return true;
    }

    @Unique private void exilesPlus$rewrap() {
        // Rewrapping treats every line as a new arrival when scrolled. Restore the old offset once.
        int offset = chatScrollbarPos;
        chatScrollbarPos = 0;
        refreshTrimmedMessages();
        scrollChat(offset);
    }

    @Override public void exilesPlus$clearAds() {
        if (exilesPlus$ads.clear(allMessages)) exilesPlus$rewrap();
    }

    @Inject(method = "addMessageToQueue", at = @At("RETURN"))
    private void exilesPlus$pruneAds(CallbackInfo ci) {
        exilesPlus$ads.prune(allMessages);
    }

    @Inject(method = {"clearMessages", "restoreState"}, at = @At("HEAD"))
    private void exilesPlus$clearAdHistory(CallbackInfo ci) {
        exilesPlus$ads.clear();
    }

    @ModifyArg(method = "storeState", at = @At(value = "INVOKE",
            target = "Ljava/util/List;copyOf(Ljava/util/Collection;)Ljava/util/List;", ordinal = 0))
    private Collection<GuiMessage> exilesPlus$hideSavedAds(Collection<GuiMessage> messages) {
        return exilesPlus$ads.snapshot(allMessages);
    }
}
