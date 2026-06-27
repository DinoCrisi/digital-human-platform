package com.lingying.digitalhuman.codegen;

import com.baomidou.mybatisplus.generator.FastAutoGenerator;
import com.baomidou.mybatisplus.generator.config.OutputFile;
import com.baomidou.mybatisplus.generator.engine.VelocityTemplateEngine;

import java.util.Collections;
import java.util.Scanner;

public class CodeGenerator {

    public static void main(String[] args) {
        Scanner scanner = new Scanner(System.in);

        // 1. 选择业务模块
        System.out.println("请选择目标业务模块:");
        System.out.println("1. schedule (调度中心)");
        System.out.println("2. web (业务接口)");
        System.out.print("请输入编号: ");
        String moduleChoice = scanner.nextLine();

        String moduleName;       // 对应的 Maven 子模块目录名
        String packageSuffix;    // 包路径后缀

        if ("1".equals(moduleChoice)) {
            moduleName = "lingying-schedule"; // 假设你的子模块文件夹名是这个，请根据实际修改
            packageSuffix = "schedule";
        } else if ("2".equals(moduleChoice)) {
            moduleName = "lingying-web";    // 假设你的子模块文件夹名是这个，请根据实际修改
            packageSuffix = "web";
        } else {
            System.out.println("输入非法，程序退出");
            return;
        }

        // 2. 输入表名
        System.out.print("请输入要生成的表名 (多个用逗号隔开): ");
        String tables = scanner.nextLine();

        // 3. 路径计算 (关键：解决跨模块生成问题)
        // 获取当前项目的根目录 (D:\work\project\linghuan-digital-human\linghuan-digital-human)
        String projectPath = System.getProperty("user.dir");
        // 如果是在子模块下运行，需要跳回父目录
        if (projectPath.endsWith("lingying-codegen")) {
            projectPath = projectPath.substring(0, projectPath.lastIndexOf(System.getProperty("file.separator")));
        }

        final String finalProjectPath = projectPath;
        final String finalOutputDir = projectPath + "/" + moduleName + "/src/main/java";
        final String finalXmlDir = projectPath + "/" + moduleName + "/src/main/resources/mapper";

        // 4. 数据库配置 (记得修改这里的数据库名、账号和密码)
        String url = "jdbc:mysql://192.168.10.160:3306/digital_human_platform?useUnicode=true&characterEncoding=utf-8&serverTimezone=Asia/Shanghai";
        String username = "yingran";
        String password = "yingran1024!";

        // 5. 执行生成
        FastAutoGenerator.create(url, username, password)
                .globalConfig(builder -> {
                    builder.author("codegen")
                            .enableSpringdoc()   // 关键：适配 Knife4j (OpenAPI3)
                            .outputDir(finalOutputDir)
                            .disableOpenDir();
                })
                .packageConfig(builder -> {
                    builder.parent("com.lingying.digitalhuman")
                            .moduleName(packageSuffix)
                            .pathInfo(Collections.singletonMap(OutputFile.xml, finalXmlDir));
                })
                .strategyConfig(builder -> {
                    builder.addInclude(tables.split(","))
                            .addTablePrefix("t_", "c_")
                            // 实体类配置
                            .entityBuilder()
                            .enableLombok()
                            .enableTableFieldAnnotation()
                            // Controller 配置
                            .controllerBuilder()
                            .enableRestStyle()
                            // Mapper 配置
                            .mapperBuilder()
                            .enableMapperAnnotation()
                            .formatMapperFileName("%sMapper")
                            .formatXmlFileName("%sMapper");
                })
                .templateEngine(new VelocityTemplateEngine())
                .execute();

        System.out.println("====== 模块 [" + moduleName + "] 代码生成成功 ======");
    }
}