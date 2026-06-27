package com.lingying.digitalhuman.web;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableAsync
@EnableScheduling
@ComponentScan("com.lingying.digitalhuman")
@MapperScan(
        basePackages = {
                "com.lingying.digitalhuman.web.mapper",
                "com.lingying.digitalhuman.taskqueue",
                "com.lingying.digitalhuman.tmpfeaturelimit.mapper"
        },
        annotationClass = Mapper.class
)
@SpringBootApplication
public class lingyingWebApplication {


    public static void main(String[] args) {
        SpringApplication.run(lingyingWebApplication.class, args);
    }

}
