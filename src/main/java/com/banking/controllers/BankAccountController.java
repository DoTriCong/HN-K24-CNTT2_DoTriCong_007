package com.banking.controllers;

import com.banking.advice.ApiResponse;
import com.banking.models.dto.TransferRequest;
import com.banking.models.dto.UpdateLimitRequest;
import com.banking.models.entities.BankAccount;
import com.banking.models.entities.TransactionHistory;
import com.banking.models.repositories.BankAccountRepository;
import com.banking.models.services.TransactionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/v1/bankAccounts")
@RequiredArgsConstructor
public class BankAccountController {

    private final BankAccountRepository bankAccountRepository;
    private final TransactionService transactionService;

    @GetMapping
    public ResponseEntity<ApiResponse<List<BankAccount>>> getAllBankAccounts() {
        return ResponseEntity.ok(ApiResponse.success(bankAccountRepository.findAll(),
                "Fetched all bank account successfully"));
    }

    @PostMapping("/transfer")
    public ResponseEntity<ApiResponse<TransactionHistory>> transfer(
            @Valid @RequestBody TransferRequest request,
            Principal principal) {
        String email = principal.getName();
        TransactionHistory history = transactionService.transfer(request, email);
        return ResponseEntity.ok(ApiResponse.success(history, "Transfer completed successfully"));
    }

    @PutMapping("/{accountNumber}/limit")
    public ResponseEntity<ApiResponse<BankAccount>> updateLimit(
            @PathVariable String accountNumber,
            @Valid @RequestBody UpdateLimitRequest request,
            Principal principal) {
        String email = principal.getName();
        BankAccount account = transactionService.updateDailyLimit(accountNumber, request, email);
        return ResponseEntity.ok(ApiResponse.success(account, "Daily limit updated successfully"));
    }
}
