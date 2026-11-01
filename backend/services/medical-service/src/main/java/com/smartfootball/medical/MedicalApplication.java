package com.smartfootball.medical;

import com.smartfootball.common.web.EnableBackendApi;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableBackendApi
public class MedicalApplication {
    public static void main(String[] args) { SpringApplication.run(MedicalApplication.class, args); }
}
