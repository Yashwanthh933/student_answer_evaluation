package com.answerscripts;

import com.answerscripts.admin.ModelCredentialProperties;
import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(ModelCredentialProperties.class)
@OpenAPIDefinition(info = @Info(
        title = "Answer Script App API",
        version = "1.0",
        description = "API for answer-script submission, exam management, and evaluation workflows."))
public class AnswerScriptApplication {

    public static void main(String[] args) {
        SpringApplication.run(AnswerScriptApplication.class, args);
    }
}
