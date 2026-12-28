package ma.enset.ebankservice.services;

import ma.enset.ebankservice.entities.BankAccount;
import ma.enset.ebankservice.feign.CustomerRestClient;
import ma.enset.ebankservice.model.Customer;
import ma.enset.ebankservice.repository.BankAccountRepository;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.Date;
import java.util.List;
import java.util.UUID;

@Service
public class EbankService {
    private BankAccountRepository accountRepository ;
    private CustomerRestClient customerRestClient ;

    public EbankService(BankAccountRepository accountRepository, CustomerRestClient customerRestClient) {
        this.accountRepository = accountRepository;
        this.customerRestClient = customerRestClient;
    }

    @McpTool(description = "Get all Bank accounts")
    @PreAuthorize("hasRole('CONSEILLER')")

    public List<BankAccount> getAllBankAccounts(){
        return accountRepository.findAll();
    }

    @McpTool(description = "Get all Bank account by id")
    @PreAuthorize("hasRole('CONSEILLER')")
    public BankAccount getBankAccountById(@McpToolParam(description = "Tha Bank account id") String id){
         BankAccount bankAccount = accountRepository.findById(id)
                .orElseThrow(()-> new RuntimeException("Account not found"));

         bankAccount.setCustomer(
                 customerRestClient.getCustomerById(bankAccount.getCustomerId()));
         return bankAccount ;
    }
    @McpTool(description = "Save a new bank Account")
    @PreAuthorize("hasRole('ADMIN')")
    public BankAccount save(@McpToolParam(description = "the bank account to save(balance , type, customerId)") BankAccount bankAccount){
        try{
            Customer customer = customerRestClient.getCustomerById(bankAccount.getCustomerId());
            bankAccount.setId(UUID.randomUUID().toString());
            bankAccount.setCreatedAt(new Date());
            return accountRepository.save(bankAccount);
        } catch (Exception e) {
            throw new RuntimeException(e.getMessage());
        }

    }
}
