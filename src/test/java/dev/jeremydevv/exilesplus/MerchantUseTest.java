package dev.jeremydevv.exilesplus;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class MerchantUseTest {
    @Test void onlyRegularSellersMatch() {
        assertTrue(MerchantUse.matches(" §6Merchant§r "));
        assertTrue(MerchantUse.matches("Travelling Banker"));
        assertTrue(MerchantUse.matches("Traveling Banker"));
        for (String name : new String[]{"Smiling Merchant", "Black Market Merchant", "Rogue Banker",
                "Merchant's Bond", "Merchant Assistant", "Banker", "Merchant\nBlack Market", ""}) {
            assertFalse(MerchantUse.matches(name), name);
        }
    }

    @Test void namesAllowSalePromptsButRejectMixedLabels() {
        assertTrue(MerchantUse.matches("§aTravelling Banker§r\n§7Right-click to sell"));
        assertTrue(MerchantUse.matches("Merchant\nSell Blocks"));
        assertFalse(MerchantUse.matches("Rogue\nTravelling Banker"));
        assertFalse(MerchantUse.matches("Merchant\nSmiling Merchant"));
        assertFalse(MerchantUse.matches("Merchant\nTravelling Banker"));
    }

    @Test void onlyKnownTravellingBankerPartsMatch() {
        assertFalse(MerchantUse.bankerModel(null));
        for (String path : new String[]{"carriage", "body2", "head", "head2", "group", "leash",
                "left_wing", "right_wing", "leg", "tail"}) {
            assertTrue(MerchantUse.bankerModel(Identifier.parse("modelengine:travelling_banker/" + path)));
        }
        for (String id : new String[]{"modelengine:rogue_banker/carriage", "modelengine:smiling_merchant/head",
                "modelengine:black_market_merchant/main", "modelengine:travelling_banker/other",
                "other:travelling_banker/head"}) {
            assertFalse(MerchantUse.bankerModel(Identifier.parse(id)));
        }
    }

    @Test void hintUsesCurrentBindingsAndHandlesUnboundKeys() {
        var sneak = new KeyMapping("test.sneak", InputConstants.KEY_LSHIFT, KeyMapping.Category.MOVEMENT);
        var use = new KeyMapping("test.use", InputConstants.Type.MOUSE, 1, KeyMapping.Category.GAMEPLAY);
        sneak.setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_G));
        use.setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_H));
        var hint = (TranslatableContents) MerchantUse.hint(sneak, use).getContents();
        assertEquals("exiles_plus.merchant.hint", hint.getKey());
        assertArrayEquals(new Object[]{sneak.getTranslatedKeyMessage(), use.getTranslatedKeyMessage()}, hint.getArgs());
        use.setKey(InputConstants.UNKNOWN);
        assertEquals("exiles_plus.merchant.unbound",
                ((TranslatableContents) MerchantUse.hint(sneak, use).getContents()).getKey());
    }
}
