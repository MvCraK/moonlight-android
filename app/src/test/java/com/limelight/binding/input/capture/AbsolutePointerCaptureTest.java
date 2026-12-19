package com.limelight.binding.input.capture;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AbsolutePointerCaptureTest {
    public static class CaptureView {
        int mode;

        public void requestPointerCapture(int mode) {
            this.mode = mode;
        }
    }

    @Test
    public void android17RequestsAbsoluteCaptureOnEveryAcquisition() {
        AbsolutePointerCapture capture = new AbsolutePointerCapture(37, CaptureView.class);
        CaptureView view = new CaptureView();
        assertTrue(capture.tryRequest(view));
        assertEquals(1, view.mode);
        view.mode = 0;
        assertTrue(capture.tryRequest(view));
        assertEquals(1, view.mode);
    }

    @Test
    public void android16UsesDefaultCaptureEvenIfOverloadExists() {
        CaptureView view = new CaptureView();
        assertFalse(new AbsolutePointerCapture(36, CaptureView.class).tryRequest(view));
        assertEquals(0, view.mode);
    }

    @Test
    public void missingOrFailingOverloadAllowsDefaultCapture() {
        assertFalse(new AbsolutePointerCapture(37, Object.class).tryRequest(new Object()));
        CaptureView failingView = new CaptureView() {
            @Override
            public void requestPointerCapture(int mode) {
                throw new IllegalStateException("Unavailable");
            }
        };
        assertFalse(new AbsolutePointerCapture(37, CaptureView.class).tryRequest(failingView));
    }
}
