package com.smartfootball.training;

import com.smartfootball.common.web.EnableBackendApi;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableBackendApi
public class TrainingMatchApplication {
    public static void main(String[] args) {
        SpringApplication.run(TrainingMatchApplication.class, args);
    }
}
