package com.banking.models.services;

import com.banking.exceptions.BusinessException;
import com.banking.models.dto.TransferRequest;
import com.banking.models.dto.UpdateLimitRequest;
import com.banking.models.entities.BankAccount;
import com.banking.models.entities.Customer;
import com.banking.models.entities.TransactionHistory;
import com.banking.models.repositories.BankAccountRepository;
import com.banking.models.repositories.CustomerRepository;
import com.banking.models.repositories.TransactionHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Service
@RequiredArgsConstructor
public class TransactionService {

    private final BankAccountRepository bankAccountRepository;
    private final CustomerRepository customerRepository;
    private final TransactionHistoryRepository transactionHistoryRepository;

    @Transactional
    public TransactionHistory transfer(TransferRequest request, String currentUserEmail) {
        Customer customer = customerRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new BusinessException(404, "Customer not found"));

        BankAccount sourceAccount = bankAccountRepository.findByAccountNumber(request.getSourceAccountNumber())
                .orElseThrow(() -> new BusinessException(404, "Source account not found"));

        if (!sourceAccount.getCustomer().getId().equals(customer.getId())) {
            throw new BusinessException(403, "Access denied: You do not own the source account");
        }

        if (sourceAccount.getStatus() != BankAccount.AccountStatus.ACTIVE) {
            throw new BusinessException(400, "Source account is not active");
        }

        BankAccount targetAccount = bankAccountRepository.findByAccountNumber(request.getTargetAccountNumber())
                .orElseThrow(() -> new BusinessException(404, "Target account not found"));

        if (targetAccount.getStatus() != BankAccount.AccountStatus.ACTIVE) {
            throw new BusinessException(400, "Target account is not active");
        }

        if (sourceAccount.getAccountNumber().equals(targetAccount.getAccountNumber())) {
            throw new BusinessException(400, "Source and target account must be different");
        }

        BigDecimal amount = request.getAmount();
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(400, "Transfer amount must be greater than zero");
        }

        if (sourceAccount.getBalance().compareTo(amount) < 0) {
            throw new BusinessException(400, "Insufficient balance");
        }

        // Logic check: Compute total money transferred today (00:00:00 to 23:59:59)
        LocalDateTime startOfDay = LocalDate.now().atStartOfDay();
        LocalDateTime endOfDay = LocalDate.now().atTime(LocalTime.MAX);
        
        BigDecimal todayTransferSum = transactionHistoryRepository.sumAmountBySourceAccountAndCreatedAtBetween(
                sourceAccount, startOfDay, endOfDay);

        BigDecimal newTotal = todayTransferSum.add(amount);
        if (newTotal.compareTo(sourceAccount.getDailyLimit()) > 0) {
            // Throw BusinessException with 429 (Too Many Requests) or 403 (Forbidden)
            throw new BusinessException(429, "Quý khách đã vượt hạn mức giao dịch trong ngày");
        }

        // Perform balance deduction and addition
        sourceAccount.setBalance(sourceAccount.getBalance().subtract(amount));
        targetAccount.setBalance(targetAccount.getBalance().add(amount));

        bankAccountRepository.save(sourceAccount);
        bankAccountRepository.save(targetAccount);

        // Save transaction history
        TransactionHistory history = TransactionHistory.builder()
                .sourceAccount(sourceAccount)
                .targetAccount(targetAccount)
                .amount(amount)
                .description(request.getDescription())
                .createdAt(LocalDateTime.now())
                .build();

        return transactionHistoryRepository.save(history);
    }

    @Transactional
    public BankAccount updateDailyLimit(String accountNumber, UpdateLimitRequest request, String currentUserEmail) {
        Customer customer = customerRepository.findByEmail(currentUserEmail)
                .orElseThrow(() -> new BusinessException(404, "Customer not found"));

        BankAccount account = bankAccountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new BusinessException(404, "Bank account not found"));

        if (!account.getCustomer().getId().equals(customer.getId())) {
            throw new BusinessException(403, "Access denied: You do not own this account");
        }

        account.setDailyLimit(request.getDailyLimit());
        return bankAccountRepository.save(account);
    }
}
