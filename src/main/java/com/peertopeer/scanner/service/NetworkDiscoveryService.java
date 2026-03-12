package com.peertopeer.scanner.service;

import com.peertopeer.scanner.model.Device;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.*;
import java.util.concurrent.*;

@Service
public class NetworkDiscoveryService {

    private static final Logger log = LoggerFactory.getLogger(NetworkDiscoveryService.class);

    @Value("${scan.ping-timeout-ms:500}")
    private int pingTimeoutMs;

    /**
     * Detect the local subnet base (e.g. "192.168.1") from the first non-loopback IPv4 interface.
     */
    public String detectLocalSubnet() {
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface ni = interfaces.nextElement();
                if (ni.isLoopback() || !ni.isUp()) continue;

                var addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof java.net.Inet4Address) {
                        String ip = addr.getHostAddress();
                        int lastDot = ip.lastIndexOf('.');
                        if (lastDot > 0) {
                            return ip.substring(0, lastDot);
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.error("Failed to detect local subnet", e);
        }
        return null;
    }

    /**
     * Discover live hosts on the /24 subnet using virtual threads.
     * Combines ICMP ping, TCP probe (ports 80/443), to maximize discovery without root.
     */
    public List<Device> discoverHosts(String subnetBase, boolean[] cancelFlag) {
        Map<String, String> arpTable = fetchArpMappings();
        List<Device> devices = new CopyOnWriteArrayList<>();

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>();

            for (int i = 1; i <= 254; i++) {
                if (cancelFlag[0]) break;
                String ip = subnetBase + "." + i;

                futures.add(executor.submit(() -> {
                    if (cancelFlag[0]) return;
                    try {
                        long start = System.currentTimeMillis();
                        InetAddress addr = InetAddress.getByName(ip);
                        boolean reachable = addr.isReachable(pingTimeoutMs);

                        // If ICMP fails (common without root), try TCP probes
                        if (!reachable) {
                            reachable = tcpProbe(ip, 80, pingTimeoutMs)
                                    || tcpProbe(ip, 443, pingTimeoutMs);
                        }

                        if (reachable) {
                            long latency = System.currentTimeMillis() - start;
                            String hostname = addr.getCanonicalHostName();
                            if (hostname.equals(ip)) hostname = "";
                            String mac = arpTable.getOrDefault(ip, "");

                            devices.add(new Device(ip, hostname, mac, latency));
                        }
                    } catch (Exception e) {
                        // Host unreachable, ignore
                    }
                }));
            }

            // Wait for all probes to complete
            for (Future<?> f : futures) {
                try {
                    f.get(pingTimeoutMs + 2000L, TimeUnit.MILLISECONDS);
                } catch (TimeoutException e) {
                    f.cancel(true);
                } catch (Exception e) {
                    // ignore
                }
            }
        }

        devices.sort(Comparator.comparing(d -> ipToLong(d.getIp())));
        return devices;
    }

    private boolean tcpProbe(String ip, int port, int timeoutMs) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(ip, port), timeoutMs);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Parse the system ARP table for IP-to-MAC mappings.
     */
    public Map<String, String> fetchArpMappings() {
        Map<String, String> arpMap = new HashMap<>();
        try {
            ProcessBuilder pb = new ProcessBuilder("ip", "neigh", "show");
            pb.redirectErrorStream(true);
            Process process = pb.start();

            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    // Format: "192.168.1.1 dev eth0 lladdr aa:bb:cc:dd:ee:ff REACHABLE"
                    String[] parts = line.split("\\s+");
                    if (parts.length >= 5) {
                        String ip = parts[0];
                        int llIdx = -1;
                        for (int i = 0; i < parts.length; i++) {
                            if ("lladdr".equals(parts[i]) && i + 1 < parts.length) {
                                llIdx = i + 1;
                                break;
                            }
                        }
                        if (llIdx > 0) {
                            arpMap.put(ip, parts[llIdx].toUpperCase());
                        }
                    }
                }
            }
            process.waitFor(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("Failed to read ARP table: {}", e.getMessage());
        }
        return arpMap;
    }

    private long ipToLong(String ip) {
        String[] parts = ip.split("\\.");
        long result = 0;
        for (String part : parts) {
            result = result * 256 + Long.parseLong(part);
        }
        return result;
    }
}
