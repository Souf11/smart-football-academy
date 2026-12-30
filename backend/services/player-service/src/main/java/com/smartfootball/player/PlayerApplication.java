package com.smartfootball.player;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.smartfootball")
@org.springframework.boot.persistence.autoconfigure.EntityScan("com.smartfootball")
public class PlayerApplication {
    public static void main(String[] args) { SpringApplication.run(PlayerApplication.class, args); }
}
