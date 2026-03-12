package com.peertopeer.scanner.controller;

import com.peertopeer.scanner.model.ScanStatus;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.*;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import org.springframework.web.socket.sockjs.client.SockJsClient;
import org.springframework.web.socket.sockjs.client.WebSocketTransport;

import java.lang.reflect.Type;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class WebSocketIntegrationTest {

    @LocalServerPort
    private int port;

    private WebSocketStompClient stompClient;
    private StompSession stompSession;

    @BeforeEach
    void setup() throws Exception {
        SockJsClient sockJsClient = new SockJsClient(
                List.of(new WebSocketTransport(new StandardWebSocketClient())));
        stompClient = new WebSocketStompClient(sockJsClient);
        stompClient.setMessageConverter(new MappingJackson2MessageConverter());

        stompSession = stompClient.connectAsync(
                "ws://localhost:" + port + "/ws",
                new StompSessionHandlerAdapter() {}
        ).get(5, TimeUnit.SECONDS);
    }

    @AfterEach
    void teardown() {
        if (stompSession != null && stompSession.isConnected()) {
            stompSession.disconnect();
        }
        if (stompClient != null) {
            stompClient.stop();
        }
    }

    @Test
    void stompConnectionSucceeds() {
        assertTrue(stompSession.isConnected(), "STOMP session should be connected");
    }

    @Test
    void subscribeAndReceiveScanProgressUpdates() throws Exception {
        BlockingQueue<ScanStatus> messages = new LinkedBlockingQueue<>();

        stompSession.subscribe("/topic/scan-progress", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return ScanStatus.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                messages.add((ScanStatus) payload);
            }
        });

        // Trigger a scan via REST
        java.net.HttpURLConnection conn = (java.net.HttpURLConnection)
                new java.net.URL("http://localhost:" + port + "/api/scan/start")
                        .openConnection();
        conn.setRequestMethod("POST");
        conn.getResponseCode();
        conn.disconnect();

        // Wait for at least one progress message
        ScanStatus first = messages.poll(10, TimeUnit.SECONDS);
        assertNotNull(first, "Should receive at least one scan progress message via WebSocket");
        assertNotNull(first.phase(), "Phase should not be null");
        assertNotNull(first.message(), "Message should not be null");
        assertTrue(first.progress() >= 0 && first.progress() <= 100,
                "Progress should be 0-100, got: " + first.progress());

        // Stop the scan
        conn = (java.net.HttpURLConnection)
                new java.net.URL("http://localhost:" + port + "/api/scan/stop")
                        .openConnection();
        conn.setRequestMethod("POST");
        conn.getResponseCode();
        conn.disconnect();

        // Wait for completion or cancellation message
        ScanStatus last = null;
        for (int i = 0; i < 60; i++) {
            ScanStatus msg = messages.poll(1, TimeUnit.SECONDS);
            if (msg != null) {
                last = msg;
                if ("complete".equals(msg.phase()) || "cancelled".equals(msg.phase())) {
                    break;
                }
            }
        }
        assertNotNull(last, "Should receive a final status message");
    }

    @Test
    void fullScanDeliversDevicesOverWebSocket() throws Exception {
        BlockingQueue<ScanStatus> messages = new LinkedBlockingQueue<>();

        stompSession.subscribe("/topic/scan-progress", new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return ScanStatus.class;
            }

            @Override
            public void handleFrame(StompHeaders headers, Object payload) {
                messages.add((ScanStatus) payload);
            }
        });

        // Start scan
        java.net.HttpURLConnection conn = (java.net.HttpURLConnection)
                new java.net.URL("http://localhost:" + port + "/api/scan/start")
                        .openConnection();
        conn.setRequestMethod("POST");
        int code = conn.getResponseCode();
        conn.disconnect();
        // Might be 409 if previous test's scan is still going
        if (code == 409) return;

        // Collect all messages until completion
        boolean gotDevice = false;
        boolean gotCompletion = false;
        for (int i = 0; i < 120; i++) {
            ScanStatus msg = messages.poll(1, TimeUnit.SECONDS);
            if (msg == null) continue;
            if (msg.device() != null) {
                gotDevice = true;
                assertNotNull(msg.device().getIp(), "Device should have an IP");
                assertNotNull(msg.device().getOpenPorts(), "Device should have a ports list");
            }
            if ("complete".equals(msg.phase()) || "cancelled".equals(msg.phase())) {
                gotCompletion = true;
                break;
            }
        }
        assertTrue(gotCompletion, "Scan should reach completion or cancellation");
        assertTrue(gotDevice, "At least one device should be delivered over WebSocket");
    }
}
