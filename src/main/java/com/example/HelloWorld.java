package com.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class HelloWorld {

    public static void main(String[] args) {
        System.out.print("lv yi chen");
        SpringApplication.run(HelloWorld.class, args);
    }

}