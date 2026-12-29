package dev.jeremydevv.exilesplus.mixin;

import dev.jeremydevv.exilesplus.GuideRuntime;
import dev.jeremydevv.exilesplus.items.InventoryOverlay;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(InventoryScreen.class)
abstract class InventoryGuideMixin extends AbstractRecipeBookScreen<InventoryMenu> implements InventoryOverlay.Host {
    @Unique private InventoryOverlay exilesPlus$itemGuide;

    private InventoryGuideMixin(InventoryMenu menu, RecipeBookComponent<?> book, Inventory inventory, Component title) {
        super(menu, book, inventory, title);
    }

    @Override public void syncItemGuide() {
        if (minecraft.player == null || !GuideRuntime.onMineBounds()) {
            if (exilesPlus$itemGuide != null) exilesPlus$itemGuide.resetInput();
            exilesPlus$itemGuide = null;
            return;
        }
        if (exilesPlus$itemGuide == null) exilesPlus$itemGuide = new InventoryOverlay(this);
        boolean bookOpen = minecraft.player.getRecipeBook().isOpen(menu.getRecipeBookType());
        exilesPlus$itemGuide.layoutInventory(leftPos, topPos, bookOpen, !minecraft.player.getActiveEffects().isEmpty());
    }

    @Override public int itemGuideRightEdge() {
        syncItemGuide();
        return exilesPlus$itemGuide == null ? width : exilesPlus$itemGuide.rightEdge();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void exilesPlus$drawItems(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        syncItemGuide();
        if (exilesPlus$itemGuide != null) exilesPlus$itemGuide.render(graphics);
    }

    @Override public boolean clickItemGuide(MouseButtonEvent event, boolean twice) {
        syncItemGuide();
        return exilesPlus$itemGuide != null && (exilesPlus$itemGuide.startSlotLookup(getHoveredSlot(), event)
                || exilesPlus$itemGuide.mouseClicked(event, twice));
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private void exilesPlus$releaseItem(MouseButtonEvent event, CallbackInfoReturnable<Boolean> ci) {
        if (exilesPlus$itemGuide != null && exilesPlus$itemGuide.mouseReleased(event)) ci.setReturnValue(true);
    }

    @Override public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (exilesPlus$itemGuide != null && exilesPlus$itemGuide.mouseDragged(event, dx, dy)) return true;
        return super.mouseDragged(event, dx, dy);
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        syncItemGuide();
        if (exilesPlus$itemGuide != null && exilesPlus$itemGuide.mouseScrolled(x, y, dx, dy)) return true;
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (exilesPlus$itemGuide != null && exilesPlus$itemGuide.keyPressed(event)) return true;
        return super.keyPressed(event);
    }

    @Override public boolean charTyped(CharacterEvent event) {
        if (exilesPlus$itemGuide != null && exilesPlus$itemGuide.charTyped(event)) return true;
        return super.charTyped(event);
    }

    @Override public boolean isInputCaptured() {
        return exilesPlus$itemGuide != null && exilesPlus$itemGuide.isFocused() || super.isInputCaptured();
    }

    @Override public void removed() {
        // A child page temporarily replaces the screen. InventoryMenu.removed clears the crafting result.
        if (exilesPlus$itemGuide != null) {
            exilesPlus$itemGuide.resetInput();
            if (exilesPlus$itemGuide.isOpeningChild()) return;
        }
        super.removed();
    }
}
