package com.openmesh.vpn;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class OpenMeshApplication {

    public static void main(String[] args) {
        SpringApplication.run(OpenMeshApplication.class, args);
    }
}