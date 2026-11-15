package com.smartfootball.video;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication(scanBasePackages = "com.smartfootball")
public class VideoApplication {
    public static void main(String[] args) { SpringApplication.run(VideoApplication.class, args); }
}
