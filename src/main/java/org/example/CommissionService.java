package org.example;

import java.math.BigDecimal;

public interface CommissionService {
    BigDecimal calculateCommission(BigDecimal amount, Account sender, Account receiver);
}
