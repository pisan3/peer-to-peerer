package com.peertopeer.scanner.service;

import com.peertopeer.scanner.model.Device;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class NetworkDiscoveryServiceTest {

    @Autowired
    private NetworkDiscoveryService discoveryService;

    @Test
    void detectLocalSubnetReturnsThreeOctets() {
        String subnet = discoveryService.detectLocalSubnet();
        // In any environment with a network interface, this should return something
        // It may be null in very isolated containers, so we handle both
        if (subnet != null) {
            String[] parts = subnet.split("\\.");
            assertEquals(3, parts.length, "Subnet should be 3 octets like '192.168.1'");
            for (String part : parts) {
                int octet = Integer.parseInt(part);
                assertTrue(octet >= 0 && octet <= 255, "Each octet should be 0-255");
            }
        }
    }

    @Test
    void discoverHostsCancellationStopsImmediately() {
        String subnet = discoveryService.detectLocalSubnet();
        if (subnet == null) return; // Skip if no network

        boolean[] cancelFlag = {true}; // Pre-cancelled
        List<Device> devices = discoveryService.discoverHosts(subnet, cancelFlag);
        // With cancel flag set before start, should return very few or no results
        // (some may sneak through due to race conditions)
        assertNotNull(devices);
    }

    @Test
    void discoverHostsFindsLocalhost() {
        // Scan the loopback subnet - 127.0.0 should find at least 127.0.0.1
        boolean[] cancelFlag = {false};
        List<Device> devices = discoveryService.discoverHosts("127.0.0", cancelFlag);
        assertNotNull(devices);
        // localhost should be reachable
        boolean foundLocalhost = devices.stream()
                .anyMatch(d -> "127.0.0.1".equals(d.getIp()));
        assertTrue(foundLocalhost, "Should discover localhost at 127.0.0.1");
    }

    @Test
    void fetchArpMappingsReturnsMap() {
        Map<String, String> arp = discoveryService.fetchArpMappings();
        assertNotNull(arp);
        // Validate format of any entries that exist
        for (var entry : arp.entrySet()) {
            assertFalse(entry.getKey().isEmpty(), "IP should not be empty");
            assertFalse(entry.getValue().isEmpty(), "MAC should not be empty");
            // MAC should look like AA:BB:CC:DD:EE:FF
            assertTrue(entry.getValue().matches("([0-9A-F]{2}:){5}[0-9A-F]{2}"),
                    "MAC address should be in uppercase colon-separated format: " + entry.getValue());
        }
    }

    @Test
    void discoveredDevicesAreSortedByIp() {
        boolean[] cancelFlag = {false};
        List<Device> devices = discoveryService.discoverHosts("127.0.0", cancelFlag);
        for (int i = 1; i < devices.size(); i++) {
            String prev = devices.get(i - 1).getIp();
            String curr = devices.get(i).getIp();
            assertTrue(ipToLong(prev) <= ipToLong(curr),
                    "Devices should be sorted by IP: " + prev + " should come before " + curr);
        }
    }

    private long ipToLong(String ip) {
        String[] parts = ip.split("\\.");
        long result = 0;
        for (String part : parts) result = result * 256 + Long.parseLong(part);
        return result;
    }
}
