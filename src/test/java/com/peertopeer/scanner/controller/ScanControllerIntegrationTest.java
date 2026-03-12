package com.peertopeer.scanner.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ScanControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @Order(1)
    void getStatusReturnsJsonWithScanningField() throws Exception {
        mockMvc.perform(get("/api/scan/status"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.scanning").isBoolean())
                .andExpect(jsonPath("$.deviceCount").isNumber());
    }

    @Test
    @Order(2)
    void getResultsReturnsJsonArray() throws Exception {
        mockMvc.perform(get("/api/scan/results"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$").isArray());
    }

    @Test
    @Order(3)
    void startScanReturns202() throws Exception {
        // First ensure no scan is running
        waitForScanIdle();

        mockMvc.perform(post("/api/scan/start"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.status").value("started"));

        // Stop it so it doesn't interfere with other tests
        Thread.sleep(100);
        mockMvc.perform(post("/api/scan/stop"))
                .andExpect(status().isOk());

        waitForScanIdle();
    }

    @Test
    @Order(4)
    void startScanReturns409WhenAlreadyScanning() throws Exception {
        waitForScanIdle();

        // Start a scan
        mockMvc.perform(post("/api/scan/start"))
                .andExpect(status().isAccepted());

        Thread.sleep(50);

        // Try to start another — should get 409
        mockMvc.perform(post("/api/scan/start"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("already_scanning"));

        // Cleanup
        mockMvc.perform(post("/api/scan/stop"));
        waitForScanIdle();
    }

    @Test
    @Order(5)
    void stopScanWhenNotScanningReturnsNotScanning() throws Exception {
        waitForScanIdle();

        mockMvc.perform(post("/api/scan/stop"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("not_scanning"));
    }

    @Test
    @Order(6)
    void stopScanWhileScanningReturnsStopping() throws Exception {
        waitForScanIdle();

        mockMvc.perform(post("/api/scan/start"))
                .andExpect(status().isAccepted());

        Thread.sleep(100);

        mockMvc.perform(post("/api/scan/stop"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("stopping"));

        waitForScanIdle();
    }

    @Test
    @Order(7)
    void staticIndexHtmlIsServed() throws Exception {
        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Peer-to-Peerer")));
    }

    @Test
    @Order(8)
    void staticCssIsServed() throws Exception {
        mockMvc.perform(get("/css/style.css"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(".device-card")));
    }

    @Test
    @Order(9)
    void staticJsIsServed() throws Exception {
        mockMvc.perform(get("/js/app.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("connectWebSocket")));
    }

    @Test
    @Order(10)
    void fullScanLifecycleProducesResults() throws Exception {
        waitForScanIdle();

        // Start scan
        mockMvc.perform(post("/api/scan/start"))
                .andExpect(status().isAccepted());

        // Wait for scan to complete (it scans the real local network)
        for (int i = 0; i < 120; i++) {
            MvcResult result = mockMvc.perform(get("/api/scan/status"))
                    .andReturn();
            String json = result.getResponse().getContentAsString();
            if (json.contains("\"scanning\":false")) break;
            Thread.sleep(500);
        }

        // Verify results endpoint returns devices
        mockMvc.perform(get("/api/scan/results"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(greaterThanOrEqualTo(1)));

        // Verify at least one device has an IP
        mockMvc.perform(get("/api/scan/results"))
                .andExpect(jsonPath("$[0].ip").isString())
                .andExpect(jsonPath("$[0].openPorts").isArray());
    }

    private void waitForScanIdle() throws Exception {
        for (int i = 0; i < 100; i++) {
            MvcResult result = mockMvc.perform(get("/api/scan/status")).andReturn();
            String json = result.getResponse().getContentAsString();
            if (json.contains("\"scanning\":false")) return;
            Thread.sleep(100);
        }
    }
}
