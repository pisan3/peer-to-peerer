package com.peertopeer.scanner.service;

import com.peertopeer.scanner.model.Device;
import com.peertopeer.scanner.model.PortInfo;
import com.peertopeer.scanner.model.ScanStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class ScanOrchestratorService {

    private static final Logger log = LoggerFactory.getLogger(ScanOrchestratorService.class);

    private final NetworkDiscoveryService discoveryService;
    private final PortScannerService portScannerService;
    private final SimpMessagingTemplate messagingTemplate;

    @Value("${scan.max-concurrent-hosts:10}")
    private int maxConcurrentHosts;

    private final AtomicBoolean scanning = new AtomicBoolean(false);
    private volatile boolean[] cancelFlag = {false};
    private final List<Device> lastResults = new CopyOnWriteArrayList<>();

    public ScanOrchestratorService(NetworkDiscoveryService discoveryService,
                                   PortScannerService portScannerService,
                                   SimpMessagingTemplate messagingTemplate) {
        this.discoveryService = discoveryService;
        this.portScannerService = portScannerService;
        this.messagingTemplate = messagingTemplate;
    }

    public boolean startScan() {
        if (!scanning.compareAndSet(false, true)) {
            return false; // Already scanning
        }

        cancelFlag = new boolean[]{false};
        lastResults.clear();

        Thread.startVirtualThread(() -> {
            try {
                runScan();
            } catch (Exception e) {
                log.error("Scan failed", e);
                sendStatus("error", "Scan failed: " + e.getMessage(), 0, null);
            } finally {
                scanning.set(false);
            }
        });

        return true;
    }

    public boolean stopScan() {
        if (!scanning.get()) return false;
        cancelFlag[0] = true;
        return true;
    }

    public boolean isScanning() {
        return scanning.get();
    }

    public List<Device> getLastResults() {
        return new ArrayList<>(lastResults);
    }

    private void runScan() {
        // Phase 1: Detect subnet
        sendStatus("discovery", "Detecting local subnet...", 5, null);
        String subnet = discoveryService.detectLocalSubnet();
        if (subnet == null) {
            sendStatus("error", "Could not detect local subnet. No suitable network interface found.", 0, null);
            return;
        }

        if (cancelFlag[0]) {
            sendStatus("cancelled", "Scan cancelled", 0, null);
            return;
        }

        // Phase 2: Discover hosts
        sendStatus("discovery", "Scanning subnet " + subnet + ".0/24 for live hosts...", 10, null);
        List<Device> hosts = discoveryService.discoverHosts(subnet, cancelFlag);

        if (cancelFlag[0]) {
            sendStatus("cancelled", "Scan cancelled", 0, null);
            return;
        }

        // Enrich with ARP data
        Map<String, String> arpMap = discoveryService.fetchArpMappings();
        for (Device d : hosts) {
            if (d.getMacAddress() == null || d.getMacAddress().isEmpty()) {
                d.setMacAddress(arpMap.getOrDefault(d.getIp(), ""));
            }
        }

        sendStatus("discovery",
                "Found " + hosts.size() + " live host(s). Starting port scan...",
                30, null);

        if (hosts.isEmpty()) {
            sendStatus("complete", "Scan complete. No hosts found on " + subnet + ".0/24", 100, null);
            return;
        }

        // Phase 3: Port scan with bounded concurrency
        Semaphore semaphore = new Semaphore(maxConcurrentHosts);
        int totalHosts = hosts.size();
        int[] scannedCount = {0};

        try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<?>> futures = new ArrayList<>();

            for (Device device : hosts) {
                if (cancelFlag[0]) break;

                futures.add(executor.submit(() -> {
                    try {
                        semaphore.acquire();
                        if (cancelFlag[0]) return;

                        List<PortInfo> ports = portScannerService.scanPorts(device.getIp(), cancelFlag);
                        device.setOpenPorts(ports);
                        lastResults.add(device);

                        synchronized (scannedCount) {
                            scannedCount[0]++;
                            int progress = 30 + (int) (65.0 * scannedCount[0] / totalHosts);
                            sendStatus("scanning",
                                    "Scanned " + device.getIp() + " — " +
                                            ports.size() + " open port(s) [" +
                                            scannedCount[0] + "/" + totalHosts + "]",
                                    progress, device);
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        semaphore.release();
                    }
                }));
            }

            for (Future<?> f : futures) {
                try {
                    f.get(30, TimeUnit.SECONDS);
                } catch (Exception e) {
                    // ignore
                }
            }
        }

        if (cancelFlag[0]) {
            sendStatus("cancelled", "Scan cancelled. Found " + lastResults.size() + " device(s).", 0, null);
        } else {
            sendStatus("complete",
                    "Scan complete. Found " + lastResults.size() + " device(s).",
                    100, null);
        }
    }

    private void sendStatus(String phase, String message, int progress, Device device) {
        ScanStatus status = new ScanStatus(phase, message, progress, device);
        messagingTemplate.convertAndSend("/topic/scan-progress", status);
    }
}
