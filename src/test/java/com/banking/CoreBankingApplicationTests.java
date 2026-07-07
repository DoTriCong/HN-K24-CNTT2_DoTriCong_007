package com.banking;

import com.banking.exceptions.BusinessException;
import com.banking.models.constant.CustomerStatus;
import com.banking.models.dto.TransferRequest;
import com.banking.models.dto.UpdateLimitRequest;
import com.banking.models.entities.BankAccount;
import com.banking.models.entities.Customer;
import com.banking.models.entities.TransactionHistory;
import com.banking.models.repositories.BankAccountRepository;
import com.banking.models.repositories.CustomerRepository;
import com.banking.models.repositories.TransactionHistoryRepository;
import com.banking.models.services.TransactionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class CoreBankingApplicationTests {

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private BankAccountRepository bankAccountRepository;

    @Autowired
    private TransactionHistoryRepository transactionHistoryRepository;

    private Customer testCustomer;
    private BankAccount sourceAccount;
    private BankAccount targetAccount;

    @BeforeEach
    void setUp() {
        // Clean up database to avoid primary key/unique index issues in test runs
        transactionHistoryRepository.deleteAll();
        bankAccountRepository.deleteAll();
        customerRepository.deleteAll();

        // Create a test customer
        testCustomer = Customer.builder()
                .fullName("John Doe")
                .email("john.doe@example.com")
                .password("password123")
                .phoneNumber("0987654321")
                .identityNumber("123456789")
                .status(CustomerStatus.ACTIVE)
                .role("CUSTOMER")
                .build();
        testCustomer = customerRepository.save(testCustomer);

        // Create source account
        sourceAccount = BankAccount.builder()
                .accountNumber("ACC001")
                .balance(new BigDecimal("100000000.0000")) // 100M
                .dailyLimit(new BigDecimal("50000000.0000")) // 50M
                .accountType(BankAccount.AccountType.CHECKING)
                .status(BankAccount.AccountStatus.ACTIVE)
                .customer(testCustomer)
                .build();
        sourceAccount = bankAccountRepository.save(sourceAccount);

        // Create target account
        targetAccount = BankAccount.builder()
                .accountNumber("ACC002")
                .balance(new BigDecimal("10000000.0000")) // 10M
                .dailyLimit(new BigDecimal("50000000.0000")) // 50M
                .accountType(BankAccount.AccountType.CHECKING)
                .status(BankAccount.AccountStatus.ACTIVE)
                .customer(testCustomer)
                .build();
        targetAccount = bankAccountRepository.save(targetAccount);
    }

    @Test
    void contextLoads() {
        assertNotNull(transactionService);
    }

    @Test
    void testTransferSuccess() {
        TransferRequest request = TransferRequest.builder()
                .sourceAccountNumber("ACC001")
                .targetAccountNumber("ACC002")
                .amount(new BigDecimal("20000000.0000")) // 20M (within 50M limit)
                .description("Payment for services")
                .build();

        TransactionHistory history = transactionService.transfer(request, "john.doe@example.com");

        assertNotNull(history);
        assertEquals(new BigDecimal("20000000.0000"), history.getAmount());
        assertEquals("ACC001", history.getSourceAccount().getAccountNumber());
        assertEquals("ACC002", history.getTargetAccount().getAccountNumber());

        // Check updated balances in database
        BankAccount updatedSource = bankAccountRepository.findByAccountNumber("ACC001").orElseThrow();
        BankAccount updatedTarget = bankAccountRepository.findByAccountNumber("ACC002").orElseThrow();

        // 100M - 20M = 80M
        assertEquals(0, new BigDecimal("80000000.0000").compareTo(updatedSource.getBalance()));
        // 10M + 20M = 30M
        assertEquals(0, new BigDecimal("30000000.0000").compareTo(updatedTarget.getBalance()));
    }

    @Test
    void testTransferExceedsLimit() {
        // Transfer 60M (daily limit is 50M)
        TransferRequest request = TransferRequest.builder()
                .sourceAccountNumber("ACC001")
                .targetAccountNumber("ACC002")
                .amount(new BigDecimal("60000000.0000")) 
                .description("Excessive transfer")
                .build();

        BusinessException exception = assertThrows(BusinessException.class, () -> {
            transactionService.transfer(request, "john.doe@example.com");
        });

        assertEquals(429, exception.getCode());
        assertEquals("Quý khách đã vượt hạn mức giao dịch trong ngày", exception.getMessage());

        // Verify balances did not change
        BankAccount updatedSource = bankAccountRepository.findByAccountNumber("ACC001").orElseThrow();
        assertEquals(0, new BigDecimal("100000000.0000").compareTo(updatedSource.getBalance()));
    }

    @Test
    void testTransferExceedsLimitCumulative() {
        // Transfer 30M (succeeds)
        TransferRequest request1 = TransferRequest.builder()
                .sourceAccountNumber("ACC001")
                .targetAccountNumber("ACC002")
                .amount(new BigDecimal("30000000.0000")) 
                .description("First transfer")
                .build();
        transactionService.transfer(request1, "john.doe@example.com");

        // Transfer another 30M (totals 60M, should exceed 50M limit)
        TransferRequest request2 = TransferRequest.builder()
                .sourceAccountNumber("ACC001")
                .targetAccountNumber("ACC002")
                .amount(new BigDecimal("30000000.0000")) 
                .description("Second transfer")
                .build();

        BusinessException exception = assertThrows(BusinessException.class, () -> {
            transactionService.transfer(request2, "john.doe@example.com");
        });

        assertEquals(429, exception.getCode());
        assertEquals("Quý khách đã vượt hạn mức giao dịch trong ngày", exception.getMessage());
    }

    @Test
    void testUpdateDailyLimit() {
        UpdateLimitRequest request = UpdateLimitRequest.builder()
                .dailyLimit(new BigDecimal("80000000.0000")) // Increase to 80M
                .build();

        BankAccount updatedAccount = transactionService.updateDailyLimit("ACC001", request, "john.doe@example.com");
        assertEquals(0, new BigDecimal("80000000.0000").compareTo(updatedAccount.getDailyLimit()));

        // Now transfer 60M (should succeed now with the new 80M limit)
        TransferRequest transferRequest = TransferRequest.builder()
                .sourceAccountNumber("ACC001")
                .targetAccountNumber("ACC002")
                .amount(new BigDecimal("60000000.0000")) 
                .description("Transfer under new limit")
                .build();

        assertDoesNotThrow(() -> {
            transactionService.transfer(transferRequest, "john.doe@example.com");
        });
    }
}
