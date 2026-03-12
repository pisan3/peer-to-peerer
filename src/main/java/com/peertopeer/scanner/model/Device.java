package com.peertopeer.scanner.model;

import java.util.ArrayList;
import java.util.List;

public class Device {

    private String ip;
    private String hostname;
    private String macAddress;
    private List<PortInfo> openPorts = new ArrayList<>();
    private long latencyMs;

    public Device() {
    }

    public Device(String ip, String hostname, String macAddress, long latencyMs) {
        this.ip = ip;
        this.hostname = hostname;
        this.macAddress = macAddress;
        this.latencyMs = latencyMs;
    }

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }

    public String getHostname() {
        return hostname;
    }

    public void setHostname(String hostname) {
        this.hostname = hostname;
    }

    public String getMacAddress() {
        return macAddress;
    }

    public void setMacAddress(String macAddress) {
        this.macAddress = macAddress;
    }

    public List<PortInfo> getOpenPorts() {
        return openPorts;
    }

    public void setOpenPorts(List<PortInfo> openPorts) {
        this.openPorts = openPorts;
    }

    public long getLatencyMs() {
        return latencyMs;
    }

    public void setLatencyMs(long latencyMs) {
        this.latencyMs = latencyMs;
    }
}
