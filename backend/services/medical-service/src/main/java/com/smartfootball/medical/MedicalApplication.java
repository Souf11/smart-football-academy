package com.smartfootball.medical;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.smartfootball")
@org.springframework.boot.autoconfigure.domain.EntityScan("com.smartfootball")
public class MedicalApplication {
    public static void main(String[] args) { SpringApplication.run(MedicalApplication.class, args); }
}
