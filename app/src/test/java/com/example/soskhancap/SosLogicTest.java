package com.example.soskhancap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.soskhancap.model.MedicalProfile;
import com.example.soskhancap.util.AlarmFlashHelper;
import com.example.soskhancap.util.LocationHelper;
import com.example.soskhancap.util.SosDispatcher;

import org.junit.Test;

public class SosLogicTest {

    @Test
    public void mapsLinkUsesDotDecimalFormat() {
        String link = LocationHelper.buildMapsLink(12.238791, 109.196749);
        assertEquals("https://maps.google.com/?q=12.238791,109.196749", link);
    }

    @Test
    public void sosSmsIncludesLinkAndMedicalSummaryWhenPresent() {
        MedicalProfile profile = new MedicalProfile("Vũ Tiến Đạt", "O+", "Hải sản", "Hen suyễn", "", true);
        String sms = SosDispatcher.buildSosSmsText(
                "Cứu tôi",
                "https://maps.google.com/?q=12.0,109.0",
                profile.toSmsSummary()
        );
        assertTrue(sms.contains("Cứu tôi"));
        assertTrue(sms.contains("https://maps.google.com/?q=12.0,109.0"));
        assertTrue(sms.contains("Nhóm máu O+"));
        assertTrue(sms.contains("Dị ứng: Hải sản"));

        String withoutLink = SosDispatcher.buildSosSmsText("Cứu tôi", "");
        assertTrue(withoutLink.contains("Chưa lấy được tọa độ GPS"));
    }

    @Test
    public void emptyMedicalProfileReturnsEmptySummary() {
        MedicalProfile empty = new MedicalProfile("", MedicalProfile.BLOOD_UNKNOWN, "", "", "", true);
        assertFalse(empty.hasAnyInfo());
        assertEquals("", empty.toSmsSummary());
    }

    @Test
    public void sosMorseFlashPatternHasNineBlinksDotDashDot() {
        long[] pattern = AlarmFlashHelper.getSosMorsePatternMs();
        // 9 lần chớp (3 ngắn + 3 dài + 3 ngắn) = 18 khoảng thời gian bật/tắt
        assertEquals(18, pattern.length);
        assertTrue(pattern[0] < pattern[6]);
        assertEquals(pattern[0], pattern[12]);
    }

    @Test
    public void emergencyHotlinesAreBlockedFromAutoCall() {
        assertTrue(SosDispatcher.isBlockedEmergencyHotline("113"));
        assertTrue(SosDispatcher.isBlockedEmergencyHotline("114"));
        assertTrue(SosDispatcher.isBlockedEmergencyHotline("115"));
        assertFalse(SosDispatcher.isBlockedEmergencyHotline("0905123456"));
    }
}
