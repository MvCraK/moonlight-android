// EXTENSION DEVELOPMENT [EXT-REMOTE-VOICE] [ADDED]
package com.limelight.nvstream.http;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/** The voice endpoint falls back to /mic-uplink only when the host does not know the path at all. */
public class MicUplinkResponseTest {
    private static final String HEADER = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n";

    @Test
    public void unknownPathIsReportedAsUnavailable() {
        assertThrows(HostMicUplinkUnavailableException.class, () -> NvHTTP.parseMicUplinkEnabled(
                HEADER + "<root status_code=\"404\" status_message=\"NOT FOUND\"></root>"));
    }

    @Test
    public void refusalFromKnownEndpointKeepsTheHostReason() {
        HostHttpResponseException session = assertThrows(HostHttpResponseException.class,
                () -> NvHTTP.parseMicUplinkEnabled(HEADER + "<root status_code=\"404\" "
                        + "status_message=\"需要已配对的活跃串流会话。\"><axiMicEnabled>0</axiMicEnabled></root>"));
        assertEquals("需要已配对的活跃串流会话。", session.getErrorMessage());

        HostHttpResponseException device = assertThrows(HostHttpResponseException.class,
                () -> NvHTTP.parseMicUplinkEnabled(
                        "<root status_code=\"503\" status_message=\"Unable to open UDP audio port\"/>"));
        assertEquals(503, device.getErrorCode());
    }

    @Test
    public void readsEnabledState() throws Exception {
        assertTrue(NvHTTP.parseMicUplinkEnabled(
                "<root status_code=\"200\"><axiMicEnabled>1</axiMicEnabled></root>"));
        assertFalse(NvHTTP.parseMicUplinkEnabled(
                "<root status_code=\"200\"><axiMicEnabled>0</axiMicEnabled></root>"));
    }
}
