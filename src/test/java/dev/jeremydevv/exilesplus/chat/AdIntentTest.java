package dev.jeremydevv.exilesplus.chat;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AdIntentTest {
    // Synthetic paraphrases and conversation controls held out from training.
    @Test void recognizesIntentInUnseenWording() throws Exception {
        int ads = 0, chat = 0, missed = 0, falselyHidden = 0;
        var input = AdIntentTest.class.getResourceAsStream("ad-intent.tsv");
        assertNotNull(input);
        try (var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            for (String row; (row = reader.readLine()) != null;) {
                String[] parts = row.split("\t", 2);
                boolean blocked = AdDetector.isAd(parts[1]);
                switch (parts[0]) {
                    case "1" -> { ads++; if (!blocked) missed++; }
                    case "0" -> { chat++; if (blocked) falselyHidden++; }
                    default -> fail("Invalid fixture label");
                }
            }
        }
        assertEquals(20, ads);
        assertEquals(20, chat);
        assertTrue(missed <= 1, "Missed " + missed + " promotions");
        assertTrue(falselyHidden <= 1, "Hid " + falselyHidden + " conversations");
    }
}
