package com.limelight.binding.input.capture;

import android.annotation.TargetApi;
import android.app.Activity;
import android.hardware.input.InputManager;
import android.os.Build;
import android.view.Display;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;

import com.limelight.LimeLog;
import com.limelight.log.StreamSessionLogger;

// We extend AndroidPointerIconCaptureProvider because we want to also get the
// pointer icon hiding behavior over our stream view just in case pointer capture
// is unavailable on this system (ex: DeX, ChromeOS)
@TargetApi(Build.VERSION_CODES.O)
public class AndroidNativePointerCaptureProvider extends AndroidPointerIconCaptureProvider implements InputManager.InputDeviceListener {
    private static final AbsolutePointerCapture absoluteCapture =
            new AbsolutePointerCapture(Build.VERSION.SDK_INT, View.class);
    private final InputManager inputManager;
    private final View targetView;
    private final StreamSessionLogger sessionLogger;
    private final PointerCaptureRetry retry = new PointerCaptureRetry(this::requestCaptureIfReady);
    private boolean compatibleDevicePresent;

    public AndroidNativePointerCaptureProvider(Activity activity, View targetView, StreamSessionLogger sessionLogger) {
        super(activity, targetView);
        this.inputManager = activity.getSystemService(InputManager.class);
        this.targetView = targetView;
        this.sessionLogger = sessionLogger;
    }

    private void logCapture(String message) {
        Display display = targetView.getDisplay();
        String detail = "display=" + (display != null ? display.getDisplayId() : Display.INVALID_DISPLAY)
                + " " + message;
        LimeLog.info("PointerCapture: " + detail);
        if (sessionLogger != null) {
            sessionLogger.info("INPUT_CAPTURE", detail);
        }
    }

    public static boolean isCaptureProviderSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.O;
    }

    // We only capture the pointer if we have a compatible InputDevice
    // present. This is a workaround for an Android 12 regression causing
    // incorrect mouse input when using the SPen.
    // https://github.com/moonlight-stream/moonlight-android/issues/1030
    private boolean isCaptureCompatibleInputDevice(int id) {
        InputDevice device = InputDevice.getDevice(id);
        if (device == null) {
            return false;
        }

        // Samsung's sec_touchpad advertises both TOUCHSCREEN and MOUSE.
        // ChromeOS needs these hybrid devices for relative pointer input.
        if (device.supportsSource(InputDevice.SOURCE_TOUCHSCREEN) &&
                !targetView.getContext().getPackageManager().hasSystemFeature("org.chromium.arc.device_management")) {
            return false;
        }
        return device.supportsSource(InputDevice.SOURCE_MOUSE) ||
                device.supportsSource(InputDevice.SOURCE_MOUSE_RELATIVE) ||
                device.supportsSource(InputDevice.SOURCE_TOUCHPAD);
    }

    private boolean hasCaptureCompatibleInputDevice() {
        for (int id : InputDevice.getDeviceIds()) {
            if (isCaptureCompatibleInputDevice(id)) {
                return true;
            }
        }

        return false;
    }

    @Override
    public void showCursor() {
        super.showCursor();
        retry.cancel();

        // It is important to unregister the listener *before* releasing pointer capture,
        // because releasing pointer capture can cause an onInputDeviceChanged() callback
        // for devices with a touchpad (like a DS4 controller).
        inputManager.unregisterInputDeviceListener(this);
        targetView.releasePointerCapture();
    }

    @Override
    public void hideCursor() {
        super.hideCursor();

        // Listen for device events to enable/disable capture
        inputManager.registerInputDeviceListener(this, null);

        retry.start(false);
    }

    private void requestCaptureIfReady(int attempt) {
        if (!isCapturing || isCursorVisible) {
            retry.cancel();
            return;
        }
        boolean attached = targetView.isAttachedToWindow();
        if (!attached || !targetView.hasWindowFocus()) {
            logCapture("attempt=" + attempt + " skipped=" + (attached ? "no-focus" : "detached"));
            return;
        }
        if (targetView.hasPointerCapture()) {
            retry.onCaptureChanged(true);
            return;
        }
        compatibleDevicePresent = hasCaptureCompatibleInputDevice();
        if (!compatibleDevicePresent) {
            // Enumeration can briefly lag behind display routing. Check again
            // in the remaining slots, without logging every check on touch-only devices.
            if (attempt == 0) {
                logCapture("skipped=no-compatible-device");
            }
            return;
        }

        // Android 17 defaults to mouse gestures. Keep individual contacts and relative
        // axes for both gamepad touchpads and our external trackpad gestures.
        boolean absolute = absoluteCapture.tryRequest(targetView);
        if (!absolute) {
            targetView.requestPointerCapture();
        }
        logCapture("attempt=" + attempt + " requested=" + (absolute ? "ABSOLUTE" : "DEFAULT"));
    }

    @Override
    public void onPointerCaptureChanged(boolean hasCapture) {
        logCapture(hasCapture ? "acquired" : "released");
        retry.onCaptureChanged(hasCapture);
    }

    @Override
    public void onWindowFocusChanged(boolean focusActive) {
        // NB: We have to check cursor visibility here because Android pointer capture
        // doesn't support capturing the cursor while it's visible. Enabling pointer
        // capture implicitly hides the cursor.
        if (!focusActive || !isCapturing || isCursorVisible) {
            retry.cancel();
            return;
        }

        // Recapture the pointer if focus was regained. On Android Q,
        // we have to delay a bit before requesting capture because otherwise
        // we'll hit the "requestPointerCapture called for a window that has no focus"
        // error and it will not actually capture the cursor.
        retry.start(true);
    }

    @Override
    public void destroy() {
        disableCapture();
    }

    @Override
    public boolean eventHasRelativeMouseAxes(MotionEvent event) {
        // SOURCE_MOUSE_RELATIVE is how SOURCE_MOUSE appears when our view has pointer capture.
        // SOURCE_TOUCHPAD will have relative axes populated iff our view has pointer capture.
        // See https://developer.android.com/reference/android/view/View#requestPointerCapture()
        int eventSource = event.getSource();
        return (eventSource == InputDevice.SOURCE_MOUSE_RELATIVE && event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE) ||
                (eventSource == InputDevice.SOURCE_TOUCHPAD && targetView.hasPointerCapture());
    }

    @Override
    public float getRelativeAxisX(MotionEvent event) {
        int axis = (event.getSource() == InputDevice.SOURCE_MOUSE_RELATIVE) ?
                MotionEvent.AXIS_X : MotionEvent.AXIS_RELATIVE_X;
        float x = event.getAxisValue(axis);
        for (int i = 0; i < event.getHistorySize(); i++) {
            x += event.getHistoricalAxisValue(axis, i);
        }
        return x;
    }

    @Override
    public float getRelativeAxisY(MotionEvent event) {
        int axis = (event.getSource() == InputDevice.SOURCE_MOUSE_RELATIVE) ?
                MotionEvent.AXIS_Y : MotionEvent.AXIS_RELATIVE_Y;
        float y = event.getAxisValue(axis);
        for (int i = 0; i < event.getHistorySize(); i++) {
            y += event.getHistoricalAxisValue(axis, i);
        }
        return y;
    }

    @Override
    public void onInputDeviceAdded(int deviceId) {
        if (isCaptureCompatibleInputDevice(deviceId)) {
            updateCaptureDevices(true);
        }
    }

    @Override
    public void onInputDeviceRemoved(int deviceId) {
        updateCaptureDevices(false);
    }

    @Override
    public void onInputDeviceChanged(int deviceId) {
        // Capture itself can change MOUSE to MOUSE_RELATIVE. Don't restart the
        // retry window for every such configuration change.
        updateCaptureDevices(false);
    }

    private void updateCaptureDevices(boolean added) {
        if (!isCapturing || isCursorVisible) {
            return;
        }
        boolean previouslyPresent = compatibleDevicePresent;
        compatibleDevicePresent = added || hasCaptureCompatibleInputDevice();
        if (!compatibleDevicePresent) {
            if (previouslyPresent) {
                retry.cancel();
            }
            if (targetView.hasPointerCapture()) {
                targetView.releasePointerCapture();
            }
        } else if ((added || !previouslyPresent) && !targetView.hasPointerCapture() &&
                targetView.hasWindowFocus()) {
            retry.start(false);
        }
    }
}
