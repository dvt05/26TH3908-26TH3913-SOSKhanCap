package com.example.soskhancap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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
    public void sosSmsIncludesLinkWhenAvailableAndFallbackWhenMissing() {
        String withLink = SosDispatcher.buildSosSmsText("Cứu tôi", "https://maps.google.com/?q=12.0,109.0");
        assertTrue(withLink.contains("Cứu tôi"));
        assertTrue(withLink.contains("https://maps.google.com/?q=12.0,109.0"));

        String withoutLink = SosDispatcher.buildSosSmsText("Cứu tôi", "");
        assertTrue(withoutLink.contains("Chưa lấy được tọa độ GPS"));
    }

    @Test
    public void emergencyHotlinesAreBlockedFromAutoCall() {
        assertTrue(SosDispatcher.isBlockedEmergencyHotline("113"));
        assertTrue(SosDispatcher.isBlockedEmergencyHotline("114"));
        assertTrue(SosDispatcher.isBlockedEmergencyHotline("115"));
        assertFalse(SosDispatcher.isBlockedEmergencyHotline("0905123456"));
    }
}
