package com.limelight.binding.input.capture;

import com.limelight.LimeLog;

import java.lang.reflect.Method;

// The public View.requestPointerCapture(int) overload is newer than our compile SDK.
final class AbsolutePointerCapture {
    private static final int POINTER_CAPTURE_MODE_ABSOLUTE = 1; // View.POINTER_CAPTURE_MODE_ABSOLUTE
    private final Method requestWithMode;

    AbsolutePointerCapture(int sdkVersion, Class<?> viewClass) {
        Method method = null;
        if (sdkVersion >= 37) {
            try {
                method = viewClass.getMethod("requestPointerCapture", int.class);
            } catch (NoSuchMethodException | SecurityException e) {
                LimeLog.warning("Absolute pointer capture unavailable, using default capture: " + e);
            }
        }
        requestWithMode = method;
    }

    boolean tryRequest(Object view) {
        if (requestWithMode == null) {
            return false;
        }
        try {
            requestWithMode.invoke(view, POINTER_CAPTURE_MODE_ABSOLUTE);
            return true;
        } catch (ReflectiveOperationException | SecurityException e) {
            LimeLog.warning("Absolute pointer capture failed, using default capture: " + e);
            return false;
        }
    }
}
