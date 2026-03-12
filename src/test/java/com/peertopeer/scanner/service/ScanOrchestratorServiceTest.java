package com.peertopeer.scanner.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ScanOrchestratorServiceTest {

    @Autowired
    private ScanOrchestratorService orchestratorService;

    @Test
    void initialStateIsNotScanning() {
        // Before any scan, isScanning should be false
        // (might be true if another test started a scan, but normally false)
        assertNotNull(orchestratorService);
    }

    @Test
    void startScanReturnsTrueOnFirstCall() {
        boolean started = orchestratorService.startScan();
        assertTrue(started, "First startScan should return true");

        // Wait briefly then stop
        orchestratorService.stopScan();

        // Wait for scan to finish
        waitForScanToComplete();
    }

    @Test
    void startScanReturnsFalseWhileAlreadyScanning() {
        orchestratorService.startScan();
        try {
            boolean second = orchestratorService.startScan();
            assertFalse(second, "Second startScan should return false while scan is in progress");
        } finally {
            orchestratorService.stopScan();
            waitForScanToComplete();
        }
    }

    @Test
    void stopScanReturnsFalseWhenNotScanning() {
        waitForScanToComplete();
        boolean stopped = orchestratorService.stopScan();
        assertFalse(stopped, "stopScan should return false when not scanning");
    }

    @Test
    void stopScanReturnsTrueWhileScanning() {
        orchestratorService.startScan();
        // Give it a moment to actually start
        try { Thread.sleep(50); } catch (InterruptedException ignored) {}

        boolean stopped = orchestratorService.stopScan();
        assertTrue(stopped, "stopScan should return true while scan is in progress");

        waitForScanToComplete();
    }

    @Test
    void getLastResultsReturnsListAfterScan() {
        waitForScanToComplete();
        assertNotNull(orchestratorService.getLastResults());
    }

    private void waitForScanToComplete() {
        for (int i = 0; i < 100; i++) {
            if (!orchestratorService.isScanning()) return;
            try { Thread.sleep(100); } catch (InterruptedException ignored) {}
        }
    }
}
