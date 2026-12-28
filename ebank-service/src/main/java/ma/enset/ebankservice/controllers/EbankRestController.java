package ma.enset.ebankservice.controllers;

import ma.enset.ebankservice.entities.BankAccount;
import ma.enset.ebankservice.services.EbankService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import ma.enset.ebankservice.repository.BankAccountRepository;

import java.util.List;

@RestController
public class EbankRestController {

    private final EbankService ebankService;
    private final BankAccountRepository accounts;

    public EbankRestController(EbankService ebankService, BankAccountRepository accounts) {
        this.ebankService = ebankService;
        this.accounts = accounts;
    }

    @GetMapping("/accounts/mine")
    @PreAuthorize("hasRole('CLIENT')")
    public List<BankAccount> myAccounts(@AuthenticationPrincipal Jwt jwt) {
        return accounts.findByOwnerSubjectOrderById(jwt.getSubject());
    }

    @GetMapping("/accounts")
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<BankAccount> getAllBankAccounts() {
        return ebankService.getAllBankAccounts();
    }

    @GetMapping("/accounts/{id}")
    @PreAuthorize("hasRole('CONSEILLER')")
    public BankAccount getBankAccountById(@PathVariable String id) {
        return ebankService.getBankAccountById(id);
    }

    @PostMapping("/accounts")
    @PreAuthorize("hasRole('ADMIN')")
    public BankAccount save(@RequestBody BankAccount bankAccount) {
        return ebankService.save(bankAccount);
    }
}
