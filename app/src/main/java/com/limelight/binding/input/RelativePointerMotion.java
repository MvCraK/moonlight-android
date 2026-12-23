package com.limelight.binding.input;

import com.limelight.preferences.PreferenceConfiguration;

/** Relative cursor motion for one input source. Scroll and absolute coordinates bypass this. */
public final class RelativePointerMotion {
    private final Axis x = new Axis();
    private final Axis y = new Axis();
    private int deviceId;
    private int rotation;

    public void update(PreferenceConfiguration prefs, boolean touchpad, int id, float dx, float dy) {
        int direction = touchpad ? prefs.touchpadRotation : prefs.mouseRotation;
        if (deviceId != id || rotation != direction) {
            reset();
            deviceId = id;
            rotation = direction;
        }
        x.update(TouchpadRotation.x(dx, dy, direction),
                touchpad ? prefs.externalTouchpadSensitivityX : prefs.externalMouseSensitivityX);
        y.update(TouchpadRotation.y(dx, dy, direction),
                touchpad ? prefs.externalTouchpadSensitivityY : prefs.externalMouseSensitivityY);
    }

    public short deltaX() { return x.delta; }
    public short deltaY() { return y.delta; }

    public void reset() {
        x.delta = y.delta = 0;
        x.remainder = y.remainder = 0;
    }

    private static final class Axis {
        private int sensitivity;
        private float remainder;
        private short delta;

        void update(float movement, int percent) {
            if (sensitivity != percent) {
                sensitivity = percent;
                remainder = 0;
            }
            // Keep hundredths so repeated one-unit reports still move the cursor below 100%.
            float scaled = movement * percent + remainder;
            int whole = (int) (scaled / 100f);
            remainder = scaled - whole * 100f;
            delta = (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, whole));
        }
    }
}
