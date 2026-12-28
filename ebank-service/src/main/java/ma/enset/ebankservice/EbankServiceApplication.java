package ma.enset.ebankservice;

import ma.enset.ebankservice.entities.BankAccount;
import ma.enset.ebankservice.repository.BankAccountRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
@EnableFeignClients
public class EbankServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(EbankServiceApplication.class, args);
    }

    @Bean
    CommandLineRunner commandLineRunner(BankAccountRepository accounts){
        return args -> {
            if (accounts.count() == 0) {
                accounts.save(BankAccount.builder().id("DEMO-CLIENT-1").createdAt(new java.util.Date())
                        .type("CURRENT-ACCOUNT").balance(10000).customerId(1)
                        .ownerSubject("11111111-1111-4111-8111-111111111111").build());
                accounts.save(BankAccount.builder().id("DEMO-CLIENT-2").createdAt(new java.util.Date())
                        .type("CURRENT-ACCOUNT").balance(10000).customerId(2)
                        .ownerSubject("22222222-2222-4222-8222-222222222222").build());
            }
        }  ;
    }

}
