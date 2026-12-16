package com.edu.enrollment.config;

import com.edu.enrollment.client.CatalogClient;
import com.edu.enrollment.client.QuizClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.codec.json.Jackson2JsonDecoder;
import org.springframework.http.codec.json.Jackson2JsonEncoder;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.support.WebClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;
import reactor.core.publisher.Mono;

@Configuration
public class ClientsConfig {

    @Bean
    public WebClient catalogWebClient(@Value("${catalog.url}") String baseUrl) {
        return WebClient.builder().baseUrl(baseUrl).build();
    }

    @Bean
    public WebClient quizWebClient(@Value("${quiz.url}") String baseUrl) {
        return WebClient.builder().baseUrl(baseUrl).build();
    }

    @Bean
    public CatalogClient catalogClient(WebClient catalogWebClient) {
        HttpServiceProxyFactory f = HttpServiceProxyFactory
                .builderFor(WebClientAdapter.create(catalogWebClient)).build();
        return f.createClient(CatalogClient.class);
    }

    @Bean
    public QuizClient quizClient(WebClient quizWebClient) {
        HttpServiceProxyFactory f = HttpServiceProxyFactory
                .builderFor(WebClientAdapter.create(quizWebClient)).build();
        return f.createClient(QuizClient.class);
    }
}
