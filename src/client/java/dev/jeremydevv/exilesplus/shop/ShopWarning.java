package dev.jeremydevv.exilesplus.shop;

import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

public final class ShopWarning {
    private static final SystemToast.SystemToastId CHECKOUT = new SystemToast.SystemToastId(7000);
    private static final String MODIFIER = System.getProperty("os.name", "").toLowerCase(Locale.ROOT)
            .startsWith("mac") ? "Option" : "Alt";

    private ShopWarning() {}

    public static boolean overrideHeld(Minecraft client) {
        return client.hasAltDown();
    }

    public static void show(String warning) {
        show(warning, MODIFIER + "-click again to buy");
    }

    static void show(String warning, String hint) {
        SystemToast.addOrUpdate(Minecraft.getInstance().gui.toastManager(), CHECKOUT,
                Component.literal("Review chest shop purchase").withColor(0xffb45e),
                Component.literal(warning + "\n" + hint));
    }
}
