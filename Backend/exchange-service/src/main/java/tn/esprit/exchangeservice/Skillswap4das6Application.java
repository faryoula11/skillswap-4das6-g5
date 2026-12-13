package tn.esprit.exchangeservice;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients(basePackages = "tn.esprit.exchangeservice.client")
public class Skillswap4das6Application {

    public static void main(String[] args) {
        SpringApplication.run(Skillswap4das6Application.class, args);
    }

}
