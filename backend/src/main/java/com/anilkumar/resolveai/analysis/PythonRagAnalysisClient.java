package com.anilkumar.resolveai.analysis;

import java.net.http.HttpClient;
import java.time.Duration;

import jakarta.validation.Validator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.type.LogicalType;

@Component
public class PythonRagAnalysisClient implements IncidentAnalysisClient {
    private static final int MAX_RESPONSE_BYTES = 64 * 1024;
    private final RestClient client;
    private final Validator validator;
    private final JsonMapper mapper;

    public PythonRagAnalysisClient(
            Validator validator,
            @Value("${resolveai.ai.base-url}") String baseUrl,
            @Value("${resolveai.ai.connect-timeout}") Duration connectTimeout,
            @Value("${resolveai.ai.read-timeout}") Duration readTimeout
    ) {
        if (connectTimeout.isZero() || connectTimeout.isNegative()
                || readTimeout.isZero() || readTimeout.isNegative()) {
            throw new IllegalArgumentException("AI service timeouts must be positive");
        }

        var http = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(readTimeout);
        this.mapper = JsonMapper.builder()
                .disable(MapperFeature.ALLOW_COERCION_OF_SCALARS)
                .withCoercionConfig(LogicalType.Textual, config -> config
                        .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                        .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail))
                .build();
        this.client = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .messageConverters(converters -> {
                    converters.removeIf(JacksonJsonHttpMessageConverter.class::isInstance);
                    converters.addFirst(new JacksonJsonHttpMessageConverter(mapper));
                })
                .build();
        this.validator = validator;
    }

    @Override
    public IncidentAnalysis analyse(String description) {
        if (description == null || description.isBlank()
                || description.length() < 5 || description.length() > 2000) {
            throw new IllegalArgumentException("Invalid incident description");
        }

        IncidentAnalysis.Response response;
        try {
            response = client.post()
                    .uri("/incidents/analyse/rag")
                    .body(new Request(description))
                    .exchange((request, result) -> {
                        if (!result.getStatusCode().is2xxSuccessful()
                                || result.getHeaders().getContentLength() > MAX_RESPONSE_BYTES) {
                            throw new AiServiceException();
                        }
                        byte[] body = result.getBody().readNBytes(MAX_RESPONSE_BYTES + 1);
                        if (body.length > MAX_RESPONSE_BYTES) {
                            throw new AiServiceException();
                        }
                        return mapper.readValue(body, IncidentAnalysis.Response.class);
                    });
        } catch (RestClientException | JacksonException ex) {
            throw new AiServiceException();
        }

        if (response == null
                || !validator.validate(response).isEmpty()
                || !description.equals(response.description())) {
            throw new AiServiceException();
        }
        return response.analysis();
    }

    private record Request(String description) {}
}
