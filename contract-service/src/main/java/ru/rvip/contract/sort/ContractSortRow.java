package ru.rvip.contract.sort;

import java.time.LocalDate;

public record ContractSortRow(
        Long id,
        String contractNumber,
        String counterpartyName,
        String counterpartyInn,
        String managerName,
        String status,
        LocalDate openedAt,
        LocalDate closedAt
) {
}
