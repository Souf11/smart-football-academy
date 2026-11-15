package com.smartfootball.training;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.smartfootball")
public class TrainingMatchApplication {
    public static void main(String[] args) { SpringApplication.run(TrainingMatchApplication.class, args); }
}
