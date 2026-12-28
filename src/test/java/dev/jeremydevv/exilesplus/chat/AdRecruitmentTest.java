package dev.jeremydevv.exilesplus.chat;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AdRecruitmentTest {
    @Test void recognizesExplicitInvitationsWithoutGroupNames() {
        for (String body : new String[]{
                "looking for new members, rank 8+ dm me to join",
                "seeking more members, 45+ only. pm us to join",
                "we are looking for new members, rank 8+ dm me to join",
                "need 2 more members! minimum rank 12. pm me to join",
                "accepting new members, rank minimum: 5, msg us for an invite",
                "recruiting now! lvl 10+ dm me to join",
                "pm me to join, seeking members at least rank 4",
                "wanting new members, rank 9 or higher, message me to join"
        }) assertTrue(AdDetector.isAd(body), body);
    }

    @Test void preservesQuestionsRequestsAndReportedSpeech() {
        for (String body : new String[]{
                "are you looking for new members rank 8+? dm me to join",
                "are you looking for new members rank 8+ dm me to join",
                "anyone recruiting rank 8+ dm me to join",
                "i want to join, rank 8+ dm me",
                "can i join if you need new members? rank 8+",
                "he said looking for new members rank 8+ dm me to join",
                "not recruiting rank 8+ dm me to join"
        }) assertFalse(AdDetector.isAd(body), body);
    }
}
