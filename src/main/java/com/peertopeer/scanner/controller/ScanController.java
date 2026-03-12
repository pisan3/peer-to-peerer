package com.peertopeer.scanner.controller;

import com.peertopeer.scanner.model.Device;
import com.peertopeer.scanner.service.ScanOrchestratorService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/scan")
public class ScanController {

    private final ScanOrchestratorService orchestratorService;

    public ScanController(ScanOrchestratorService orchestratorService) {
        this.orchestratorService = orchestratorService;
    }

    @PostMapping("/start")
    public ResponseEntity<Map<String, String>> startScan() {
        if (orchestratorService.startScan()) {
            return ResponseEntity.accepted()
                    .body(Map.of("status", "started"));
        }
        return ResponseEntity.status(409)
                .body(Map.of("status", "already_scanning"));
    }

    @PostMapping("/stop")
    public ResponseEntity<Map<String, String>> stopScan() {
        if (orchestratorService.stopScan()) {
            return ResponseEntity.ok(Map.of("status", "stopping"));
        }
        return ResponseEntity.ok(Map.of("status", "not_scanning"));
    }

    @GetMapping("/results")
    public ResponseEntity<List<Device>> getResults() {
        return ResponseEntity.ok(orchestratorService.getLastResults());
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getStatus() {
        return ResponseEntity.ok(Map.of(
                "scanning", orchestratorService.isScanning(),
                "deviceCount", orchestratorService.getLastResults().size()
        ));
    }
}
