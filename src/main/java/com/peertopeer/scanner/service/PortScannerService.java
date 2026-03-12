package com.peertopeer.scanner.service;

import com.peertopeer.scanner.model.PortInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.InetSocketAddress;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.util.*;

@Service
public class PortScannerService {

    private static final Logger log = LoggerFactory.getLogger(PortScannerService.class);

    @Value("${scan.port-timeout-ms:1500}")
    private int portTimeoutMs;

    private static final Map<Integer, String> SERVICE_NAMES = Map.ofEntries(
            Map.entry(21, "FTP"),
            Map.entry(22, "SSH"),
            Map.entry(23, "Telnet"),
            Map.entry(25, "SMTP"),
            Map.entry(53, "DNS"),
            Map.entry(80, "HTTP"),
            Map.entry(110, "POP3"),
            Map.entry(111, "RPC"),
            Map.entry(135, "MSRPC"),
            Map.entry(139, "NetBIOS"),
            Map.entry(143, "IMAP"),
            Map.entry(443, "HTTPS"),
            Map.entry(445, "SMB"),
            Map.entry(993, "IMAPS"),
            Map.entry(995, "POP3S"),
            Map.entry(1080, "SOCKS"),
            Map.entry(1433, "MSSQL"),
            Map.entry(1883, "MQTT"),
            Map.entry(3306, "MySQL"),
            Map.entry(3389, "RDP"),
            Map.entry(5432, "PostgreSQL"),
            Map.entry(5672, "AMQP"),
            Map.entry(5900, "VNC"),
            Map.entry(6379, "Redis"),
            Map.entry(8080, "HTTP-Alt"),
            Map.entry(8443, "HTTPS-Alt"),
            Map.entry(8883, "MQTT-TLS"),
            Map.entry(9090, "Prometheus"),
            Map.entry(9200, "Elasticsearch"),
            Map.entry(27017, "MongoDB")
    );

    private static final int[] COMMON_PORTS = SERVICE_NAMES.keySet().stream()
            .mapToInt(Integer::intValue).sorted().toArray();

    /**
     * Scan common ports on a single host using NIO Selector for concurrency.
     */
    public List<PortInfo> scanPorts(String ip, boolean[] cancelFlag) {
        List<PortInfo> openPorts = new ArrayList<>();

        try (Selector selector = Selector.open()) {
            List<SocketChannel> channels = new ArrayList<>();

            for (int port : COMMON_PORTS) {
                if (cancelFlag[0]) break;
                try {
                    SocketChannel channel = SocketChannel.open();
                    channel.configureBlocking(false);
                    channel.connect(new InetSocketAddress(ip, port));
                    channel.register(selector, SelectionKey.OP_CONNECT, port);
                    channels.add(channel);
                } catch (Exception e) {
                    // Skip this port
                }
            }

            long deadline = System.currentTimeMillis() + portTimeoutMs;
            while (!cancelFlag[0] && System.currentTimeMillis() < deadline) {
                long remaining = deadline - System.currentTimeMillis();
                if (remaining <= 0) break;

                int ready = selector.select(Math.min(remaining, 100));
                if (ready == 0) continue;

                Iterator<SelectionKey> keyIter = selector.selectedKeys().iterator();
                while (keyIter.hasNext()) {
                    SelectionKey key = keyIter.next();
                    keyIter.remove();

                    if (key.isConnectable()) {
                        SocketChannel ch = (SocketChannel) key.channel();
                        int port = (int) key.attachment();
                        try {
                            if (ch.finishConnect()) {
                                String service = SERVICE_NAMES.getOrDefault(port, "Unknown");
                                openPorts.add(new PortInfo(port, service));
                            }
                        } catch (Exception e) {
                            // Connection refused - port closed
                        } finally {
                            key.cancel();
                            ch.close();
                        }
                    }
                }
            }

            // Clean up remaining channels
            for (SocketChannel ch : channels) {
                try {
                    ch.close();
                } catch (Exception ignored) {
                }
            }
        } catch (Exception e) {
            log.error("Error scanning ports on {}: {}", ip, e.getMessage());
        }

        openPorts.sort(Comparator.comparingInt(PortInfo::port));
        return openPorts;
    }
}
