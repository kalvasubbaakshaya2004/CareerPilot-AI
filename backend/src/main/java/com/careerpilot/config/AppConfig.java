package com.careerpilot.config;

import com.careerpilot.ai.AiProperties;
import com.careerpilot.jobfinder.JobFinderProperties;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.time.Clock;

@Configuration
public class AppConfig {

    @Bean
    public RestClient aiRestClient(AiProperties aiProperties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(aiProperties.getConnectTimeoutMs());
        factory.setReadTimeout(aiProperties.getReadTimeoutMs());
        return RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    @Bean
    public RestClient jobFinderRestClient(JobFinderProperties jobFinderProperties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(jobFinderProperties.getSourceTimeoutMs());
        factory.setReadTimeout(jobFinderProperties.getHttpReadTimeoutMs());
        return RestClient.builder()
                .defaultHeader("User-Agent", "CareerPilotAI/1.0 (+https://careerpilot.local)")
                .requestFactory(factory)
                .build();
    }

    @Bean
    public Clock systemClock() {
        return Clock.systemDefaultZone();
    }

    @Bean
    public OpenAPI careerPilotOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("CareerPilot AI API")
                        .version("1.0.0")
                        .description("Personal Career Manager REST API (Jobs, Resumes, JD Match, AI Interviews, Skills, Daily Planner)"));
    }
}

