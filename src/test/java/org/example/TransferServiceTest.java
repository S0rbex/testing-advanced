package org.example;

import org.assertj.core.api.SoftAssertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private CommissionService commissionService;

    @Mock
    private AuditLogger auditLogger;

    @InjectMocks
    private TransferService transferService;

    @Test
    @DisplayName("Scenario 1: Successful transfer with commission applied")
    void transfer_successfulTransfer_shouldDeductFromSenderAndDepositToReceiver() {
        Account sender = new Account("acc-1", BigDecimal.valueOf(100.00), "Alice", true);
        Account receiver = new Account("acc-2", BigDecimal.valueOf(50.00), "Bob", true);
        BigDecimal amount = BigDecimal.valueOf(40.00);
        BigDecimal commission = BigDecimal.valueOf(2.00);

        when(accountRepository.findById("acc-1")).thenReturn(Optional.of(sender));
        when(accountRepository.findById("acc-2")).thenReturn(Optional.of(receiver));
        when(commissionService.calculateCommission(amount, sender, receiver)).thenReturn(commission);

        transferService.transfer("acc-1", "acc-2", amount);

        SoftAssertions.assertSoftly(softly -> {
            softly.assertThat(sender.getBalance())
                    .as("Sender balance after deduction")
                    .isEqualByComparingTo(BigDecimal.valueOf(58.00));
            softly.assertThat(receiver.getBalance())
                    .as("Receiver balance after deposit")
                    .isEqualByComparingTo(BigDecimal.valueOf(90.00));
            softly.assertThat(sender.isActive()).isTrue();
            softly.assertThat(receiver.isActive()).isTrue();
        });

        verify(auditLogger).logTransfer("acc-1", "acc-2", amount, commission, "SUCCESS", "Transfer completed successfully");
        verify(accountRepository, times(2)).save(any(Account.class));
    }

    @Test
    @DisplayName("Scenario 2: Transfer fails because sender account is inactive")
    void transfer_inactiveSender_shouldThrowExceptionAndLogFailure() {
        Account sender = new Account("acc-1", BigDecimal.valueOf(100.00), "Alice", false);
        Account receiver = new Account("acc-2", BigDecimal.valueOf(50.00), "Bob", true);
        BigDecimal amount = BigDecimal.valueOf(40.00);

        when(accountRepository.findById("acc-1")).thenReturn(Optional.of(sender));
        when(accountRepository.findById("acc-2")).thenReturn(Optional.of(receiver));

        assertThatThrownBy(() -> transferService.transfer("acc-1", "acc-2", amount))
                .isInstanceOf(TransferException.class)
                .hasMessageContaining("Sender account is inactive");

        verify(accountRepository, never()).save(any(Account.class));
        verify(auditLogger).logFailure("acc-1", "acc-2", amount, "Sender account is suspended");
    }

    @Test
    @DisplayName("Scenario 3: Transfer fails because receiver account is not found")
    void transfer_receiverNotFound_shouldThrowExceptionAndLogFailure() {
        Account sender = new Account("acc-1", BigDecimal.valueOf(100.00), "Alice", true);
        BigDecimal amount = BigDecimal.valueOf(40.00);

        when(accountRepository.findById("acc-1")).thenReturn(Optional.of(sender));
        when(accountRepository.findById("acc-2")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transferService.transfer("acc-1", "acc-2", amount))
                .isInstanceOf(TransferException.class)
                .hasMessageContaining("Receiver account not found");

        verify(accountRepository, never()).save(any(Account.class));
        verify(auditLogger).logFailure("acc-1", "acc-2", amount, "Receiver account not found");
    }

    @Test
    @DisplayName("Scenario 4: Transfer fails due to insufficient balance")
    void transfer_insufficientBalance_shouldThrowExceptionAndLogFailure() {
        Account sender = new Account("acc-1", BigDecimal.valueOf(30.00), "Alice", true);
        Account receiver = new Account("acc-2", BigDecimal.valueOf(50.00), "Bob", true);
        BigDecimal amount = BigDecimal.valueOf(40.00);
        BigDecimal commission = BigDecimal.valueOf(2.00);

        when(accountRepository.findById("acc-1")).thenReturn(Optional.of(sender));
        when(accountRepository.findById("acc-2")).thenReturn(Optional.of(receiver));
        when(commissionService.calculateCommission(amount, sender, receiver)).thenReturn(commission);

        assertThatThrownBy(() -> transferService.transfer("acc-1", "acc-2", amount))
                .isInstanceOf(TransferException.class)
                .hasMessageContaining("Insufficient balance");

        verify(accountRepository, never()).save(any(Account.class));
        verify(auditLogger).logFailure("acc-1", "acc-2", amount, "Insufficient funds including commission");
    }

    @Test
    @DisplayName("Check saved accounts using at least 3 types of AssertJ list assertions")
    void transfer_listAssertionsOnSavedAccounts_shouldMatchExpectedProperties() {
        Account sender = new Account("acc-1", BigDecimal.valueOf(100.00), "Alice", true);
        Account receiver = new Account("acc-2", BigDecimal.valueOf(50.00), "Bob", true);
        BigDecimal amount = BigDecimal.valueOf(40.00);
        BigDecimal commission = BigDecimal.valueOf(2.00);

        when(accountRepository.findById("acc-1")).thenReturn(Optional.of(sender));
        when(accountRepository.findById("acc-2")).thenReturn(Optional.of(receiver));
        when(commissionService.calculateCommission(amount, sender, receiver)).thenReturn(commission);

        transferService.transfer("acc-1", "acc-2", amount);

        ArgumentCaptor<Account> accountCaptor = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository, times(2)).save(accountCaptor.capture());
        List<Account> savedAccounts = accountCaptor.getAllValues();

        assertThat(savedAccounts).hasSize(2);
        assertThat(savedAccounts).containsExactly(sender, receiver);
        assertThat(savedAccounts).extracting(Account::getOwner).containsExactly("Alice", "Bob");
        assertThat(savedAccounts).allSatisfy(account -> assertThat(account.isActive()).isTrue());
    }

    @Test
    @DisplayName("Boundary: Sender balance exactly equal to total deduction (succeeds)")
    void transfer_senderBalanceExactlyEqualToTotalDeduction_shouldSucceed() {
        Account sender = new Account("acc-1", BigDecimal.valueOf(102.00), "Alice", true);
        Account receiver = new Account("acc-2", BigDecimal.valueOf(50.00), "Bob", true);
        BigDecimal amount = BigDecimal.valueOf(100.00);
        BigDecimal commission = BigDecimal.valueOf(2.00);

        when(accountRepository.findById("acc-1")).thenReturn(Optional.of(sender));
        when(accountRepository.findById("acc-2")).thenReturn(Optional.of(receiver));
        when(commissionService.calculateCommission(amount, sender, receiver)).thenReturn(commission);

        transferService.transfer("acc-1", "acc-2", amount);

        assertThat(sender.getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(receiver.getBalance()).isEqualByComparingTo(BigDecimal.valueOf(150.00));
        verify(accountRepository, times(2)).save(any(Account.class));
    }

    @Test
    @DisplayName("Boundary: Commission exactly zero (succeeds)")
    void transfer_commissionExactlyZero_shouldSucceed() {
        Account sender = new Account("acc-1", BigDecimal.valueOf(100.00), "Alice", true);
        Account receiver = new Account("acc-2", BigDecimal.valueOf(50.00), "Bob", true);
        BigDecimal amount = BigDecimal.valueOf(40.00);
        BigDecimal commission = BigDecimal.ZERO;

        when(accountRepository.findById("acc-1")).thenReturn(Optional.of(sender));
        when(accountRepository.findById("acc-2")).thenReturn(Optional.of(receiver));
        when(commissionService.calculateCommission(amount, sender, receiver)).thenReturn(commission);

        transferService.transfer("acc-1", "acc-2", amount);

        assertThat(sender.getBalance()).isEqualByComparingTo(BigDecimal.valueOf(60.00));
        verify(accountRepository, times(2)).save(any(Account.class));
    }

    @Test
    @DisplayName("Branch: Null Sender ID throws Exception")
    void transfer_nullSenderId_shouldThrowException() {
        assertThatThrownBy(() -> transferService.transfer(null, "acc-2", BigDecimal.TEN))
                .isInstanceOf(TransferException.class)
                .hasMessageContaining("Sender ID must not be empty");
        verify(auditLogger).logFailure(null, "acc-2", BigDecimal.TEN, "Sender ID is null or empty");
    }

    @Test
    @DisplayName("Branch: Empty Sender ID throws Exception")
    void transfer_emptySenderId_shouldThrowException() {
        assertThatThrownBy(() -> transferService.transfer("   ", "acc-2", BigDecimal.TEN))
                .isInstanceOf(TransferException.class)
                .hasMessageContaining("Sender ID must not be empty");
        verify(auditLogger).logFailure("   ", "acc-2", BigDecimal.TEN, "Sender ID is null or empty");
    }

    @Test
    @DisplayName("Branch: Null Receiver ID throws Exception")
    void transfer_nullReceiverId_shouldThrowException() {
        assertThatThrownBy(() -> transferService.transfer("acc-1", null, BigDecimal.TEN))
                .isInstanceOf(TransferException.class)
                .hasMessageContaining("Receiver ID must not be empty");
        verify(auditLogger).logFailure("acc-1", null, BigDecimal.TEN, "Receiver ID is null or empty");
    }

    @Test
    @DisplayName("Branch: Empty Receiver ID throws Exception")
    void transfer_emptyReceiverId_shouldThrowException() {
        assertThatThrownBy(() -> transferService.transfer("acc-1", "", BigDecimal.TEN))
                .isInstanceOf(TransferException.class)
                .hasMessageContaining("Receiver ID must not be empty");
        verify(auditLogger).logFailure("acc-1", "", BigDecimal.TEN, "Receiver ID is null or empty");
    }

    @Test
    @DisplayName("Branch: Same Sender and Receiver ID throws Exception")
    void transfer_sameSenderAndReceiverId_shouldThrowException() {
        assertThatThrownBy(() -> transferService.transfer("acc-1", "acc-1", BigDecimal.TEN))
                .isInstanceOf(TransferException.class)
                .hasMessageContaining("Sender and receiver accounts must be different");
        verify(auditLogger).logFailure("acc-1", "acc-1", BigDecimal.TEN, "Sender and receiver accounts must be different");
    }

    @Test
    @DisplayName("Branch: Null Amount throws Exception")
    void transfer_nullAmount_shouldThrowException() {
        assertThatThrownBy(() -> transferService.transfer("acc-1", "acc-2", null))
                .isInstanceOf(TransferException.class)
                .hasMessageContaining("Transfer amount must be positive");
        verify(auditLogger).logFailure("acc-1", "acc-2", null, "Amount must be positive");
    }

    @Test
    @DisplayName("Branch: Receiver Account Inactive throws Exception")
    void transfer_inactiveReceiver_shouldThrowException() {
        Account sender = new Account("acc-1", BigDecimal.valueOf(100.00), "Alice", true);
        Account receiver = new Account("acc-2", BigDecimal.valueOf(50.00), "Bob", false);
        BigDecimal amount = BigDecimal.valueOf(40.00);

        when(accountRepository.findById("acc-1")).thenReturn(Optional.of(sender));
        when(accountRepository.findById("acc-2")).thenReturn(Optional.of(receiver));

        assertThatThrownBy(() -> transferService.transfer("acc-1", "acc-2", amount))
                .isInstanceOf(TransferException.class)
                .hasMessageContaining("Receiver account is inactive");

        verify(accountRepository, never()).save(any(Account.class));
        verify(auditLogger).logFailure("acc-1", "acc-2", amount, "Receiver account is suspended");
    }

    @Test
    @DisplayName("Branch: Invalid negative commission calculated throws Exception")
    void transfer_invalidNegativeCommission_shouldThrowException() {
        Account sender = new Account("acc-1", BigDecimal.valueOf(100.00), "Alice", true);
        Account receiver = new Account("acc-2", BigDecimal.valueOf(50.00), "Bob", true);
        BigDecimal amount = BigDecimal.valueOf(40.00);
        BigDecimal invalidCommission = BigDecimal.valueOf(-1.00);

        when(accountRepository.findById("acc-1")).thenReturn(Optional.of(sender));
        when(accountRepository.findById("acc-2")).thenReturn(Optional.of(receiver));
        when(commissionService.calculateCommission(amount, sender, receiver)).thenReturn(invalidCommission);

        assertThatThrownBy(() -> transferService.transfer("acc-1", "acc-2", amount))
                .isInstanceOf(TransferException.class)
                .hasMessageContaining("Invalid commission calculated");

        verify(accountRepository, never()).save(any(Account.class));
        verify(auditLogger).logFailure("acc-1", "acc-2", amount, "Invalid commission calculated");
    }

    @Test
    @DisplayName("Branch: Null commission calculated throws Exception")
    void transfer_nullCommission_shouldThrowException() {
        Account sender = new Account("acc-1", BigDecimal.valueOf(100.00), "Alice", true);
        Account receiver = new Account("acc-2", BigDecimal.valueOf(50.00), "Bob", true);
        BigDecimal amount = BigDecimal.valueOf(40.00);

        when(accountRepository.findById("acc-1")).thenReturn(Optional.of(sender));
        when(accountRepository.findById("acc-2")).thenReturn(Optional.of(receiver));
        when(commissionService.calculateCommission(amount, sender, receiver)).thenReturn(null);

        assertThatThrownBy(() -> transferService.transfer("acc-1", "acc-2", amount))
                .isInstanceOf(TransferException.class)
                .hasMessageContaining("Invalid commission calculated");

        verify(accountRepository, never()).save(any(Account.class));
        verify(auditLogger).logFailure("acc-1", "acc-2", amount, "Invalid commission calculated");
    }
    @Test
    @DisplayName("Branch: Zero amount throws Exception (kills <= 0 -> < 0 boundary mutation)")
    void transfer_zeroAmount_shouldThrowException() {
        assertThatThrownBy(() -> transferService.transfer("acc-1", "acc-2", BigDecimal.ZERO))
                .isInstanceOf(TransferException.class)
                .hasMessageContaining("Transfer amount must be positive");
        verify(auditLogger).logFailure("acc-1", "acc-2", BigDecimal.ZERO, "Amount must be positive");
    }
}
