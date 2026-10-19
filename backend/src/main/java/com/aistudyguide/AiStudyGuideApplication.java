package com.aistudyguide;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AiStudyGuideApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiStudyGuideApplication.class, args);
    }
}
