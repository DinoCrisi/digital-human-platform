package com.lingying.digitalhuman.mock;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableAsync;

@EnableAsync
@ComponentScan("com.lingying.digitalhuman")
@MapperScan("com.lingying.digitalhuman.mock.mapper")
@SpringBootApplication
public class lingyingMockApplication {


    public static void main(String[] args) {
        SpringApplication.run(lingyingMockApplication.class, args);
    }

}
