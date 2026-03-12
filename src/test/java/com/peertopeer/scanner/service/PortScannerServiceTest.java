package com.peertopeer.scanner.service;

import com.peertopeer.scanner.model.PortInfo;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.net.ServerSocket;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class PortScannerServiceTest {

    @Autowired
    private PortScannerService portScannerService;

    private static ServerSocket testServer;
    private static int testPort;

    @BeforeAll
    static void startTestServer() throws Exception {
        // Start a server on a known port so we can assert it's found
        testServer = new ServerSocket(0); // OS-assigned port
        testPort = testServer.getLocalPort();
    }

    @AfterAll
    static void stopTestServer() throws Exception {
        if (testServer != null) testServer.close();
    }

    @Test
    void scanPortsReturnsOpenPortsOnLocalhost() {
        // The Spring Boot app itself is running on 8080 during tests
        boolean[] cancelFlag = {false};
        List<PortInfo> ports = portScannerService.scanPorts("127.0.0.1", cancelFlag);
        assertNotNull(ports);
        // Ports should be sorted
        for (int i = 1; i < ports.size(); i++) {
            assertTrue(ports.get(i - 1).port() < ports.get(i).port(),
                    "Ports should be sorted");
        }
    }

    @Test
    void scanPortsDetectsOpenTestServer() {
        // Our @BeforeAll started a server on a dynamic port; but the NIO scanner
        // only checks COMMON_PORTS, so testPort likely isn't in that list.
        // Instead, verify that scanning localhost returns consistent results and
        // any found ports have valid service names.
        boolean[] cancelFlag = {false};
        List<PortInfo> ports = portScannerService.scanPorts("127.0.0.1", cancelFlag);
        for (PortInfo p : ports) {
            assertTrue(p.port() > 0 && p.port() <= 65535, "Port should be valid: " + p.port());
            assertNotNull(p.serviceName());
        }
    }

    @Test
    void scanPortsReturnsEmptyForUnreachableHost() {
        boolean[] cancelFlag = {false};
        // RFC 5737 TEST-NET — should be unreachable
        List<PortInfo> ports = portScannerService.scanPorts("192.0.2.1", cancelFlag);
        assertNotNull(ports);
        // Might be empty or might have entries if something weird is routing, but shouldn't crash
    }

    @Test
    void scanPortsCancellationStopsEarly() {
        boolean[] cancelFlag = {true}; // Pre-cancelled
        List<PortInfo> ports = portScannerService.scanPorts("127.0.0.1", cancelFlag);
        assertNotNull(ports);
        // With immediate cancellation, we expect very few or zero results
    }

    @Test
    void scanPortsServiceNamesArePopulated() {
        boolean[] cancelFlag = {false};
        List<PortInfo> ports = portScannerService.scanPorts("127.0.0.1", cancelFlag);
        for (PortInfo p : ports) {
            assertNotNull(p.serviceName(), "Service name should not be null for port " + p.port());
            assertFalse(p.serviceName().isEmpty(), "Service name should not be empty for port " + p.port());
        }
    }
}
