package ma.enset.ebankservice.controllers;

import java.time.YearMonth;
import java.util.Map;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobLauncher;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
public class StatementJobController {
    private final JobLauncher launcher;
    private final Job monthlyStatements;
    public StatementJobController(JobLauncher launcher, Job monthlyStatements) { this.launcher = launcher; this.monthlyStatements = monthlyStatements; }

    @PostMapping("/statements/jobs/{month}")
    @PreAuthorize("hasRole('CONSEILLER')")
    public Map<String, String> run(@PathVariable String month) throws Exception {
        YearMonth.parse(month);
        JobParameters params = new JobParametersBuilder().addString("month", month).addString("run", java.util.UUID.randomUUID().toString()).toJobParameters();
        JobExecution execution = launcher.run(monthlyStatements, params);
        return Map.of("status", execution.getStatus().name(), "month", month);
    }
}
