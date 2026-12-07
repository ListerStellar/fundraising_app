package io.github.listerstellar.fundraising;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@OpenAPIDefinition(info = @Info(
        title = "Fundraising Platform REST API",
        version = "1.0.0",
        description = "RESTful service for managing charitable fundraisings, donors, and favourites."
))
public class FundraisingApplication {

	public static void main(String[] args) {
		SpringApplication.run(FundraisingApplication.class, args);
	}

}
