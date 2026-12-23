package com.limelight.binding.input;

import com.limelight.preferences.PreferenceConfiguration;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class RelativePointerMotionTest {
    private final PreferenceConfiguration prefs = new PreferenceConfiguration();
    private final RelativePointerMotion mouse = new RelativePointerMotion();
    private final RelativePointerMotion pad = new RelativePointerMotion();

    @Test
    public void independentAxesApplyAfterEachSourceRotation() {
        prefs.mouseRotation = 1;
        prefs.externalMouseSensitivityX = 50;
        prefs.externalMouseSensitivityY = 200;
        prefs.externalTouchpadSensitivityX = 150;
        prefs.externalTouchpadSensitivityY = 25;
        mouse.update(prefs, false, 4, 6, 8);
        pad.update(prefs, true, 5, 6, 8);
        assertEquals(4, mouse.deltaX());
        assertEquals(-12, mouse.deltaY());
        assertEquals(9, pad.deltaX());
        assertEquals(2, pad.deltaY());
    }

    @Test
    public void slowMovementAccumulatesSeparatelyAcrossInterleavedEvents() {
        prefs.externalMouseSensitivityX = 50;
        prefs.externalTouchpadSensitivityX = 50;
        mouse.update(prefs, false, 1, 1, 0);
        pad.update(prefs, true, 2, -1, 0);
        assertEquals(0, mouse.deltaX());
        assertEquals(0, pad.deltaX());
        mouse.update(prefs, false, 1, 1, 0);
        pad.update(prefs, true, 2, -1, 0);
        assertEquals(1, mouse.deltaX());
        assertEquals(-1, pad.deltaX());
    }

    @Test
    public void remainderDoesNotSurviveDeviceOrSettingChangesOrRelease() {
        prefs.externalMouseSensitivityX = 50;
        mouse.update(prefs, false, 1, 1, 0);
        mouse.update(prefs, false, 2, 1, 0);
        assertEquals(0, mouse.deltaX());
        prefs.externalMouseSensitivityX = 75;
        mouse.update(prefs, false, 2, 1, 0);
        assertEquals(0, mouse.deltaX());
        mouse.reset();
        mouse.update(prefs, false, 2, 1, 0);
        assertEquals(0, mouse.deltaX());
    }
}
