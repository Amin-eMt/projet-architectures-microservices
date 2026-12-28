package ma.enset.customerservice.controllers;


import ma.enset.customerservice.entities.Customer;
import ma.enset.customerservice.service.CustomerService;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;

@RestController
public class CustomerRestController {
    private CustomerService customerService;

    public CustomerRestController(CustomerService customerService) {
        this.customerService = customerService;
    }
    @GetMapping("/customers")
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<Customer> getAllCustomer(){
        return customerService.getAllCustomer();

    }
    @GetMapping("/customers/{id}")
    @PreAuthorize("hasRole('CONSEILLER')")
    public Customer findCustomerById(@PathVariable Long id) {
        return customerService.findCustomerById(id);
    }
    @PostMapping("/customers")
    @PreAuthorize("hasRole('ADMIN')")
    public Customer saveCustomer(@RequestBody Customer customer){
        return customerService.saveCustomer(customer);
    }
}
