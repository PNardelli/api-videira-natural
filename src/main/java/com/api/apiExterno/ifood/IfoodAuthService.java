package com.api.apiExterno.ifood;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.Map;

@Service
public class IfoodAuthService {

    private final RestTemplate restTemplate;

    @Value("${ifood.api.base-url:https://merchant-api.ifood.com.br}")
    private String baseUrl;

    @Value("${ifood.api.client-id:}")
    private String clientId;

    @Value("${ifood.api.client-secret:}")
    private String clientSecret;

    private String cachedToken;
    private Instant expiresAt = Instant.EPOCH;

    public IfoodAuthService() {
        this.restTemplate = new RestTemplate();
    }

    public synchronized String obterAccessToken() {
        if (cachedToken != null && Instant.now().isBefore(expiresAt.minusSeconds(30))) {
            return cachedToken;
        }

        String url = baseUrl + "/authentication/v1.0/oauth/token";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grantType", "client_credentials");
        form.add("clientId", clientId);
        form.add("clientSecret", clientSecret);

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(form, headers);
        ResponseEntity<Map> response = restTemplate.postForEntity(url, request, Map.class);

        Map<?, ?> body = response.getBody();
        if (body == null || body.get("accessToken") == null) {
            throw new IllegalStateException("Falha ao obter accessToken do iFood.");
        }

        this.cachedToken = body.get("accessToken").toString();
        long expiresIn = body.get("expiresIn") != null
                ? Long.parseLong(body.get("expiresIn").toString())
                : 3600L;

        this.expiresAt = Instant.now().plusSeconds(expiresIn);
        return this.cachedToken;
    }
}
