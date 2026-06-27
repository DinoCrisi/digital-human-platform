package com.lingying.digitalhuman.schedule;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@ComponentScan("com.lingying.digitalhuman")
@MapperScan(
        basePackages = {
                "com.lingying.digitalhuman.schedule.mapper",
                "com.lingying.digitalhuman.taskqueue",
                "com.lingying.digitalhuman.tmpfeaturelimit.mapper"
        },
        annotationClass = Mapper.class
)
@EnableScheduling
@SpringBootApplication
public class lingyingScheduleApplication {

    public static void main(String[] args) {
        SpringApplication.run(lingyingScheduleApplication.class, args);
    }

}
