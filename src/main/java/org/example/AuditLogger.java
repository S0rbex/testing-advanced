package org.example;

import java.math.BigDecimal;

public interface AuditLogger {
    void logTransfer(String senderId, String receiverId, BigDecimal amount, BigDecimal commission, String status, String message);
    void logFailure(String senderId, String receiverId, BigDecimal amount, String reason);
}
