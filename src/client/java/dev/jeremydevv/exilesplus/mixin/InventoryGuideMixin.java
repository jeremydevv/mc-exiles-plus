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
abstract class InventoryGuideMixin extends AbstractRecipeBookScreen<InventoryMenu> {
    @Unique private InventoryOverlay exilesPlus$itemGuide;

    private InventoryGuideMixin(InventoryMenu menu, RecipeBookComponent<?> book, Inventory inventory, Component title) {
        super(menu, book, inventory, title);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void exilesPlus$drawItems(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (minecraft.player == null || !GuideRuntime.onMineBounds()) return;
        if (exilesPlus$itemGuide == null) exilesPlus$itemGuide = new InventoryOverlay();
        boolean bookOpen = minecraft.player.getRecipeBook().isOpen(menu.getRecipeBookType());
        exilesPlus$itemGuide.render((InventoryScreen) (Object) this, graphics, leftPos, topPos, bookOpen);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean twice) {
        if (exilesPlus$itemGuide != null) {
            if (event.hasAltDown() && exilesPlus$itemGuide.startSlotLookup(getHoveredSlot(), event)) return true;
            if (exilesPlus$itemGuide.mouseClicked(event, twice)) return true;
        }
        return super.mouseClicked(event, twice);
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
        if (exilesPlus$itemGuide == null || !exilesPlus$itemGuide.isOpeningChild()) super.removed();
    }
}
