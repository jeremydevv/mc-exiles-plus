package dev.jeremydevv.exilesplus.guide.combat;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AttackWarningTest {
    @Test void recognizesTheGroundMarkersAndIgnoresAirborneProjectiles() {
        assertEquals(AreaIndicator.Kind.BASE, AttackWarning.kind(Identifier.parse("shaderfx:area_indicator")));
        assertEquals(AreaIndicator.Kind.STEP, AttackWarning.kind(Identifier.parse("shaderfx:area_indicator_step")));
        assertEquals(AreaIndicator.Kind.WALL, AttackWarning.kind(Identifier.parse("shaderfx:area_indicator_wall")));
        assertNull(AttackWarning.kind(Identifier.parse("shaderfx:orb_head_glimmer")));
        assertNull(AttackWarning.kind(Identifier.parse("shaderfx:arrow_trail_hunter")));
        assertNull(AttackWarning.kind(Identifier.parse("other:area_indicator")));
        assertNull(AttackWarning.kind(null));
    }
}
