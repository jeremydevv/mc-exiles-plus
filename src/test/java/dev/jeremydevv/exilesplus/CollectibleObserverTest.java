package dev.jeremydevv.exilesplus;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CollectibleObserverTest {
    @Test void syncExpiresEvenWhileAnUnrelatedContainerRemainsOpen() {
        assertFalse(CollectibleObserver.syncFinished(199, 200, false, true));
        assertTrue(CollectibleObserver.syncFinished(200, 200, false, true));
        assertTrue(CollectibleObserver.syncFinished(200, 200, true, true));
        assertFalse(CollectibleObserver.syncFinished(201, 0, true, false));
    }

    @Test void syncCanFinishEarlyAfterReadingTotalsAndClosingTheMenu() {
        assertFalse(CollectibleObserver.syncFinished(5, 200, false, false));
        assertFalse(CollectibleObserver.syncFinished(5, 200, true, true));
        assertTrue(CollectibleObserver.syncFinished(5, 200, true, false));
    }
}
