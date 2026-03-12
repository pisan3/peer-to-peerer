package com.peertopeer.scanner.model;

public record ScanStatus(String phase, String message, int progress, Device device) {
}
