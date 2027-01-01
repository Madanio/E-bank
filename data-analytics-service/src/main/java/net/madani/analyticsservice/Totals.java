package net.madani.analyticsservice;

import java.math.BigDecimal;

// Cumuls d'un compte sur une periode (un jour ou un mois)
public record Totals(String accountId, String period, long count, BigDecimal totalDebit, BigDecimal totalCredit) {

    static Totals empty() {
        return new Totals(null, null, 0, BigDecimal.ZERO, BigDecimal.ZERO);
    }

    Totals add(String accountId, String period, OperationEvent operation) {
        boolean debit = "DEBIT".equals(operation.type());
        return new Totals(accountId, period, count + 1,
                debit ? totalDebit.add(operation.amount()) : totalDebit,
                debit ? totalCredit : totalCredit.add(operation.amount()));
    }
}
