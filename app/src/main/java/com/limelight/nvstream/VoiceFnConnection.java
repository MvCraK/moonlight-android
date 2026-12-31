// EXTENSION DEVELOPMENT [EXT-REMOTE-VOICE] [ADDED]
package com.limelight.nvstream;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.security.GeneralSecurityException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** An authenticated TCP connection owns exactly one native Fn gesture until closed. */
final class VoiceFnConnection {
    static final String UNAVAILABLE = "主机未提供 Fn 语音控制，请确认 StarCore Pro 支持远程语音";
    // EXTENSION DEVELOPMENT [EXT-SS-NETWORK] [MODIFIED] BEGIN
    private final Socket socket = com.limelight.extensions.ss.SsSocketFactory.INSTANCE.createSocket();
    // EXTENSION DEVELOPMENT [EXT-SS-NETWORK] [MODIFIED] END
    private final AtomicBoolean closing = new AtomicBoolean();
    private final CountDownLatch peerEnded = new CountDownLatch(1);
    private boolean watching;
    private volatile boolean acknowledged;
    void open(String address, int port, byte[] key, AtomicBoolean cancelled) throws IOException, GeneralSecurityException {
        if (port <= 0 || port > 65535 || key == null || key.length != 32)
            throw new IOException(UNAVAILABLE);
        socket.connect(new InetSocketAddress(address, port), 2500);
        socket.setSoTimeout(2500);
        socket.setTcpNoDelay(true);
        // Send a 1-byte wake byte (0x00) before reading the server nonce so proxies/relays
        // that defer upstream connect until the first application payload byte (e.g. Shadowsocks)
        // always open the upstream connection to Mac FnControl immediately.
        OutputStream output = socket.getOutputStream();
        output.write(0);
        output.flush();
        DataInputStream input = new DataInputStream(socket.getInputStream());
        byte[] challenge = new byte[17];
        input.readFully(challenge, 0, 16);
        challenge[16] = 2; // Toggle Fn once on open and once on finish.
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        byte[] response = new byte[33];
        response[0] = challenge[16];
        System.arraycopy(mac.doFinal(challenge), 0, response, 1, 32);
        if (cancelled.get()) throw new IOException("已取消");
        output.write(response);
        output.flush();
        int ack = input.read();
        if (ack == 2) throw new IOException("请在 Mac 系统设置的「隐私与安全性 → 辅助功能」允许 StarCore Pro");
        if (ack != 1) throw new IOException("Mac 未确认 Fn 操作");
    }
    // The host closes this socket when its audio receiver expires, even on an idle UI.
    void watch(Runnable onDisconnect) throws IOException {
        socket.setSoTimeout(0);
        Thread reader = new Thread(() -> {
            try {
                acknowledged = socket.getInputStream().read() == 1;
            } catch (IOException ignored) {
            } finally {
                peerEnded.countDown();
                if (!closing.get()) onDisconnect.run();
            }
        }, "VoiceFnStatus");
        reader.setDaemon(true);
        reader.start();
        watching = true;
    }
    void close() {
        closing.set(true);
        try { socket.close(); } catch (IOException ignored) {}
    }
    boolean finish() {
        closing.set(true);
        try {
            OutputStream output = socket.getOutputStream();
            output.write(0);
            if (watching) peerEnded.await(2500, TimeUnit.MILLISECONDS);
            else acknowledged = socket.getInputStream().read() == 1;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (IOException ignored) {
            // The host also ends the gesture on EOF or audio-session expiry.
        } finally { close(); }
        return acknowledged;
    }
}
