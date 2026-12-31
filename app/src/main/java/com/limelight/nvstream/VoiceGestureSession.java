// EXTENSION DEVELOPMENT [EXT-REMOTE-VOICE] [ADDED]
package com.limelight.nvstream;

import com.limelight.nvstream.http.HostHttpResponseException;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Fn and the voice microphone session. All operations run under the owning NvConnection lock.
 * The game-menu microphone is a separate host session, so it pauses while voice input records.
 */
final class VoiceGestureSession {
    private VoiceFnConnection fn;
    private boolean resumeMic;

    boolean begin(NvConnection stream, ConnectionContext context, AtomicBoolean cancelled, Runnable onDisconnect)
            throws IOException, GeneralSecurityException {
        if (cancelled.get()) return false;
        boolean menuMic = stream.isMicUplinkActive();
        if (menuMic) stream.stopMicUplink();
        VoiceFnConnection candidate = new VoiceFnConnection();
        try {
            if (!stream.startMicUplink(cancelled, true)) {
                throw new IOException(stream.isMicUplinkUnsupported()
                        ? VoiceFnConnection.UNAVAILABLE : stream.getLastMicUplinkMessage());
            }
            candidate.open(context.serverAddress.address, context.fnPort, context.fnKey, cancelled);
            candidate.watch(onDisconnect);
            fn = candidate;
            resumeMic = menuMic;
            return true;
        } catch (IOException | GeneralSecurityException | RuntimeException e) {
            candidate.close();
            stream.stopMicUplink();
            if (menuMic) stream.startMicUplink();
            throw e;
        }
    }

    boolean end(NvConnection stream) {
        // Already closed by stopMicUplink(); a microphone running now belongs to the game menu.
        if (fn == null) return false;
        boolean acknowledged = fn.finish();
        boolean menuMic = resumeMic;
        stream.stopMicUplink();
        if (menuMic) stream.startMicUplink();
        return acknowledged;
    }

    void close() {
        if (fn != null) fn.close();
        fn = null;
        resumeMic = false;
    }

    static String uplinkError(Exception error) {
        if (error instanceof FileNotFoundException || (error instanceof HostHttpResponseException &&
                ((HostHttpResponseException) error).getErrorCode() == 404)) {
            return "主机未提供麦克风上行接口（/mic-uplink，404）";
        }
        return "mic-uplink unavailable: " + error.getMessage();
    }
}
