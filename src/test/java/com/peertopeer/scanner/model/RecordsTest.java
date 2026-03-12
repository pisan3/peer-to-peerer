package com.peertopeer.scanner.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RecordsTest {

    @Test
    void portInfoRecordFields() {
        PortInfo info = new PortInfo(443, "HTTPS");
        assertEquals(443, info.port());
        assertEquals("HTTPS", info.serviceName());
    }

    @Test
    void portInfoEquality() {
        PortInfo a = new PortInfo(22, "SSH");
        PortInfo b = new PortInfo(22, "SSH");
        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void scanStatusRecordFields() {
        Device device = new Device("1.2.3.4", "test", "", 1);
        ScanStatus status = new ScanStatus("scanning", "Scanning host", 50, device);

        assertEquals("scanning", status.phase());
        assertEquals("Scanning host", status.message());
        assertEquals(50, status.progress());
        assertSame(device, status.device());
    }

    @Test
    void scanStatusWithNullDevice() {
        ScanStatus status = new ScanStatus("discovery", "Finding hosts", 10, null);
        assertNull(status.device());
    }
}
