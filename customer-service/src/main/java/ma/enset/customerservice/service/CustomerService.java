package ma.enset.customerservice.service;

import ma.enset.customerservice.entities.Customer;
import ma.enset.customerservice.repository.CustomerRepository;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ai.mcp.annotation.McpTool;

import java.util.List;

@Service
public class CustomerService {
    private CustomerRepository customerRepository ;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @McpTool(description = "Get All Customers")
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<Customer> getAllCustomer(){
        return customerRepository.findAll();

    }
    @McpTool(description = "Find a customer by id")
    @PreAuthorize("hasRole('CONSEILLER')")
    public Customer findCustomerById(@McpToolParam(description = "The customer id") Long id){
        return customerRepository.findById(id)
                .orElseThrow(()-> new RuntimeException("Customer Not found"));
    }

    @McpTool(description = "Save a new customer")
    @PreAuthorize("hasRole('ADMIN')")
    public Customer saveCustomer(@McpToolParam(description = "The Customer to save (name, email) ") Customer customer){
        return customerRepository.save(customer);
    }
}
