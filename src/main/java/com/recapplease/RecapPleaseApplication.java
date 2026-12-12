package com.recapplease;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class RecapPleaseApplication {

	public static void main(String[] args) {
		SpringApplication.run(RecapPleaseApplication.class, args);
	}

}
