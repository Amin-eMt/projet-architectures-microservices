package ma.enset.ebankservice.services;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import ma.enset.ebankservice.entities.*;
import ma.enset.ebankservice.repository.*;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.*;
import org.springframework.batch.infrastructure.item.support.ListItemReader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
public class StatementBatch {
    @Bean
    @org.springframework.batch.core.configuration.annotation.StepScope
    ItemReader<BankAccount> accountReader(BankAccountRepository accounts, BankOperationRepository operations,
            @Value("#{jobParameters['month']}") String month) {
        YearMonth period = YearMonth.parse(month);
        Instant from = period.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = period.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        return new ListItemReader<>(accounts.findAll().stream()
                .filter(a -> !operations.findByAccountIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByOccurredAtAsc(a.getId(), from, to).isEmpty())
                .toList());
    }

    @Bean
    @org.springframework.batch.core.configuration.annotation.StepScope
    ItemProcessor<BankAccount, MonthlyStatement> statementProcessor(BankOperationRepository operations,
            @Value("#{jobParameters['month']}") String month) {
        YearMonth period = YearMonth.parse(month);
        Instant from = period.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = period.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        return account -> {
            Instant generatedAt = Instant.now();
            Instant cutoff = generatedAt.isBefore(to) ? generatedAt : to;
            List<BankOperation> items = operations.findByAccountIdAndOccurredAtGreaterThanEqualAndOccurredAtLessThanOrderByOccurredAtAsc(account.getId(), from, cutoff);
            if (items.isEmpty()) return null;
            MonthlyStatement s = new MonthlyStatement();
            s.accountId = account.getId(); s.month = month; s.operationCount = items.size();
            s.totalDebits = items.stream().filter(o -> o.type == BankOperation.Type.DEBIT).map(o -> o.amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            s.totalCredits = items.stream().filter(o -> o.type == BankOperation.Type.CREDIT).map(o -> o.amount).reduce(BigDecimal.ZERO, BigDecimal::add);
            BankOperation first = items.getFirst();
            s.openingBalance = first.type == BankOperation.Type.DEBIT ? first.balanceAfter.add(first.amount) : first.balanceAfter.subtract(first.amount);
            s.closingBalance = items.getLast().balanceAfter;
            s.generatedAt = generatedAt;
            return s;
        };
    }

    @Bean
    ItemWriter<MonthlyStatement> statementWriter(StatementRepository statements) {
        return chunk -> {
            for (MonthlyStatement s : chunk) {
                MonthlyStatement saved = statements.findByAccountIdAndMonth(s.accountId, s.month).orElse(null);
                if (saved != null) {
                    saved.openingBalance = s.openingBalance;
                    saved.closingBalance = s.closingBalance;
                    saved.totalDebits = s.totalDebits;
                    saved.totalCredits = s.totalCredits;
                    saved.operationCount = s.operationCount;
                    saved.generatedAt = s.generatedAt;
                    statements.save(saved);
                } else {
                    statements.save(s);
                }
            }
        };
    }

    @Bean
    Step statementStep(JobRepository repository, PlatformTransactionManager transactionManager,
            ItemReader<BankAccount> accountReader, ItemProcessor<BankAccount, MonthlyStatement> statementProcessor,
            ItemWriter<MonthlyStatement> statementWriter) {
        return new StepBuilder("statementStep", repository).<BankAccount, MonthlyStatement>chunk(20)
                .transactionManager(transactionManager).reader(accountReader).processor(statementProcessor).writer(statementWriter).build();
    }

    @Bean Job monthlyStatements(JobRepository repository, Step statementStep) {
        return new JobBuilder("monthlyStatements", repository).start(statementStep).build();
    }
}
