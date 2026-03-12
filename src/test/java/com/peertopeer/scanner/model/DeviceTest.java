package com.peertopeer.scanner.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DeviceTest {

    @Test
    void defaultConstructorInitializesEmptyPorts() {
        Device device = new Device();
        assertNotNull(device.getOpenPorts());
        assertTrue(device.getOpenPorts().isEmpty());
    }

    @Test
    void parameterizedConstructorSetsFields() {
        Device device = new Device("192.168.1.1", "router.local", "AA:BB:CC:DD:EE:FF", 5);

        assertEquals("192.168.1.1", device.getIp());
        assertEquals("router.local", device.getHostname());
        assertEquals("AA:BB:CC:DD:EE:FF", device.getMacAddress());
        assertEquals(5, device.getLatencyMs());
        assertTrue(device.getOpenPorts().isEmpty());
    }

    @Test
    void settersAndGettersWork() {
        Device device = new Device();
        device.setIp("10.0.0.1");
        device.setHostname("host");
        device.setMacAddress("11:22:33:44:55:66");
        device.setLatencyMs(42);
        device.setOpenPorts(List.of(new PortInfo(80, "HTTP")));

        assertEquals("10.0.0.1", device.getIp());
        assertEquals("host", device.getHostname());
        assertEquals("11:22:33:44:55:66", device.getMacAddress());
        assertEquals(42, device.getLatencyMs());
        assertEquals(1, device.getOpenPorts().size());
        assertEquals(80, device.getOpenPorts().get(0).port());
    }
}
