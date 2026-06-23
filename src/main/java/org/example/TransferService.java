package org.example;

import java.math.BigDecimal;

public class TransferService {
    private final AccountRepository accountRepository;
    private final CommissionService commissionService;
    private final AuditLogger auditLogger;

    public TransferService(AccountRepository accountRepository, CommissionService commissionService, AuditLogger auditLogger) {
        this.accountRepository = accountRepository;
        this.commissionService = commissionService;
        this.auditLogger = auditLogger;
    }

    public void transfer(String senderId, String receiverId, BigDecimal amount) {
        if (senderId == null || senderId.trim().isEmpty()) {
            auditLogger.logFailure(senderId, receiverId, amount, "Sender ID is null or empty");
            throw new TransferException("Sender ID must not be empty");
        }
        if (receiverId == null || receiverId.trim().isEmpty()) {
            auditLogger.logFailure(senderId, receiverId, amount, "Receiver ID is null or empty");
            throw new TransferException("Receiver ID must not be empty");
        }
        if (senderId.equals(receiverId)) {
            auditLogger.logFailure(senderId, receiverId, amount, "Sender and receiver accounts must be different");
            throw new TransferException("Sender and receiver accounts must be different");
        }
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            auditLogger.logFailure(senderId, receiverId, amount, "Amount must be positive");
            throw new TransferException("Transfer amount must be positive");
        }

        Account sender = accountRepository.findById(senderId)
                .orElseThrow(() -> {
                    auditLogger.logFailure(senderId, receiverId, amount, "Sender account not found");
                    return new TransferException("Sender account not found");
                });

        Account receiver = accountRepository.findById(receiverId)
                .orElseThrow(() -> {
                    auditLogger.logFailure(senderId, receiverId, amount, "Receiver account not found");
                    return new TransferException("Receiver account not found");
                });

        if (!sender.isActive()) {
            auditLogger.logFailure(senderId, receiverId, amount, "Sender account is suspended");
            throw new TransferException("Sender account is inactive");
        }
        if (!receiver.isActive()) {
            auditLogger.logFailure(senderId, receiverId, amount, "Receiver account is suspended");
            throw new TransferException("Receiver account is inactive");
        }

        BigDecimal commission = commissionService.calculateCommission(amount, sender, receiver);
        if (commission == null || commission.compareTo(BigDecimal.ZERO) < 0) {
            auditLogger.logFailure(senderId, receiverId, amount, "Invalid commission calculated");
            throw new TransferException("Invalid commission calculated");
        }

        BigDecimal totalDeduction = amount.add(commission);
        if (sender.getBalance().compareTo(totalDeduction) < 0) {
            auditLogger.logFailure(senderId, receiverId, amount, "Insufficient funds including commission");
            throw new TransferException("Insufficient balance");
        }

        sender.withdraw(totalDeduction);
        receiver.deposit(amount);

        accountRepository.save(sender);
        accountRepository.save(receiver);

        auditLogger.logTransfer(senderId, receiverId, amount, commission, "SUCCESS", "Transfer completed successfully");
    }
}
