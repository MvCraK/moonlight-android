package com.limelight.preferences;

import android.content.SharedPreferences;

import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static com.limelight.preferences.PreferenceConfiguration.MOUSE_SENSITIVITY_X_PREF;
import static com.limelight.preferences.PreferenceConfiguration.MOUSE_SENSITIVITY_Y_PREF;
import static com.limelight.preferences.PreferenceConfiguration.TOUCHPAD_SENSITIVITY_X_PREF;
import static com.limelight.preferences.PreferenceConfiguration.TOUCHPAD_SENSITIVITY_Y_PREF;
import static org.junit.Assert.assertEquals;

public class ExternalPointerSensitivityTest {
    private final Set<String> keys = new HashSet<>(Arrays.asList(SettingsProfileKeys.RUNTIME_KEYS));
    private Map<String, Object> values = new HashMap<>();

    // Exercise the same SharedPreferences reads and migration writes as the app.
    private SharedPreferences preferences() {
        return (SharedPreferences) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{SharedPreferences.class, SharedPreferences.Editor.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "contains": return values.containsKey(args[0]);
                        case "getInt": return values.getOrDefault(args[0], args[1]);
                        case "edit": return proxy;
                        case "putInt": values.put((String) args[0], args[1]); return proxy;
                        case "apply": return null;
                        default: throw new AssertionError(method);
                    }
                });
    }

    private void assertAxes(int mouseX, int mouseY, int touchpadX, int touchpadY) {
        PreferenceConfiguration config = new PreferenceConfiguration();
        config.readExternalPointerSensitivity(preferences());
        assertEquals(mouseX, config.externalMouseSensitivityX);
        assertEquals(mouseY, config.externalMouseSensitivityY);
        assertEquals(touchpadX, config.externalTouchpadSensitivityX);
        assertEquals(touchpadY, config.externalTouchpadSensitivityY);
    }

    @Test
    public void menuResetRestoresLiveAndSavedSensitivityAndScrollSpeed() {
        values.put(TOUCHPAD_SENSITIVITY_X_PREF, 0);
        values.put(TOUCHPAD_SENSITIVITY_Y_PREF, 450);
        values.put(MOUSE_SENSITIVITY_X_PREF, 80);
        values.put(PreferenceConfiguration.TOUCHPAD_SCROLL_PREF, 25);
        assertAxes(80, 300, 10, 300);
        PreferenceConfiguration config = new PreferenceConfiguration();
        config.readExternalPointerSensitivity(preferences());
        assertEquals(25, config.externalTouchPadScrollAmount);
        config.resetExternalPointerSensitivity(preferences());
        assertEquals(100, config.externalMouseSensitivityX);
        assertEquals(100, config.externalMouseSensitivityY);
        assertEquals(100, config.externalTouchpadSensitivityX);
        assertEquals(100, config.externalTouchpadSensitivityY);
        assertEquals(5, config.externalTouchPadScrollAmount);
        assertAxes(100, 100, 100, 100);
        assertEquals(5, values.get(PreferenceConfiguration.TOUCHPAD_SCROLL_PREF));
    }

    @Test
    public void freshProfileStaysIndependentAfterFirstTouchpadEdit() {
        assertAxes(100, 100, 100, 100);
        values.put(TOUCHPAD_SENSITIVITY_X_PREF, 70);
        values.put(TOUCHPAD_SENSITIVITY_Y_PREF, 140);
        assertAxes(100, 100, 70, 140);
    }

    @Test
    public void legacySharedAxesAreCopiedOnlyOncePerProfile() {
        values.put("touchpad_equipment_view_x", 80);
        values.put("touchpad_equipment_view_y", 160);
        assertAxes(80, 160, 80, 160);
        values.put(TOUCHPAD_SENSITIVITY_X_PREF, 110);
        values.put(MOUSE_SENSITIVITY_Y_PREF, 90);
        assertAxes(80, 90, 110, 160);
        values = SettingsProfileState.switchTo(values, keys, 1);
        assertAxes(100, 100, 100, 100);
        values.put(MOUSE_SENSITIVITY_X_PREF, 40);
        values = SettingsProfileState.switchTo(values, keys, 0);
        assertAxes(80, 90, 110, 160);
        values = SettingsProfileState.resetCurrent(values, keys);
        assertAxes(100, 100, 100, 100);
        values = SettingsProfileState.switchTo(values, keys, 1);
        assertAxes(40, 100, 100, 100);
    }
}
