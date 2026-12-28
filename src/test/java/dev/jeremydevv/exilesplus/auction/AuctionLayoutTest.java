package dev.jeremydevv.exilesplus.auction;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class AuctionLayoutTest {
    @Test
    void finalListingFitsWithoutAClippedRowAtCommonSizes() {
        for (int width : new int[] {268, 348, 402, 530}) {
            for (int count : new int[] {1, 5, 6, 9, 10}) {
                for (boolean grid : new boolean[] {false, true}) {
                    int budget = count <= 5 ? 121 : 220;
                    var layout = AuctionLayout.fit(width, budget, count, grid);
                    int rows = Math.ceilDiv(count, layout.columns());
                    int bottom = rows * layout.cellHeight() + (rows - 1) * layout.gap();
                    assertTrue(bottom <= budget, "Last card extends below the viewport");
                    assertTrue(layout.cellWidth() * layout.columns()
                            + AuctionLayout.COLUMN_GAP * (layout.columns() - 1) <= width);
                }
            }
        }
    }

    @Test
    void loadingTheSecondBrowsePageKeepsTheFirstFiveInPlace() {
        for (boolean grid : new boolean[] {false, true}) {
            var before = AuctionLayout.fit(402, 260, AuctionLayout.browseCapacity(5, "1 / 440"), grid);
            var after = AuctionLayout.fit(402, 260, AuctionLayout.browseCapacity(10, "2/440"), grid);
            assertEquals(before, after);
        }
        assertEquals(3, AuctionLayout.browseCapacity(3, "1/1"));
        assertEquals(12, AuctionLayout.browseCapacity(12, "1/2"));
        assertEquals(4, AuctionLayout.browseCapacity(4, ""));
    }

    @Test
    void choosesThreeColumnsOnlyWhenCardsAreWideEnough() {
        assertEquals(2, AuctionLayout.fit(348, 210, 10, true).columns());
        assertEquals(3, AuctionLayout.fit(402, 210, 10, true).columns());
        assertEquals(1, AuctionLayout.fit(520, 210, 10, false).columns());
    }

    @Test
    void keepsTextReadableWhenTheViewportRequiresScrolling() {
        assertEquals(AuctionLayout.MIN_ROW_HEIGHT, AuctionLayout.fit(268, 90, 10, false).cellHeight());
        assertEquals(AuctionLayout.MIN_CARD_HEIGHT, AuctionLayout.fit(268, 90, 10, true).cellHeight());
        assertEquals(1, AuctionLayout.fit(80, 100, 5, true).columns());
    }
}
