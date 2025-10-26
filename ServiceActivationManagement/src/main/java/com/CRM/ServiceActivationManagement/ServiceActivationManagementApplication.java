package com.CRM.ServiceActivationManagement;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
@RestController
public class ServiceActivationManagementApplication {

	public static void main(String[] args) {
		SpringApplication.run(ServiceActivationManagementApplication.class, args);
	}
    @GetMapping("/hello")
    public String getServices(){
        return "Hello";
    }
}
