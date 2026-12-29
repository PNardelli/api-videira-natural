package com.api.apiExterno.email;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

@Service
public class EmailService {

    private final RestClient restClient;
    private final ReentrantLock tokenLock = new ReentrantLock();

    @Value("${zoho.mail.accounts-url:https://accounts.zoho.com}")
    private String accountsUrl;

    @Value("${zoho.mail.api-url:https://mail.zoho.com}")
    private String mailApiUrl;

    @Value("${zoho.mail.client-id}")
    private String clientId;

    @Value("${zoho.mail.client-secret}")
    private String clientSecret;

    @Value("${zoho.mail.refresh-token}")
    private String refreshToken;

    @Value("${zoho.mail.account-id}")
    private String accountId;

    @Value("${zoho.mail.from-address}")
    private String fromAddress;

    @Value("${zoho.mail.logo-url:https://res.cloudinary.com/videiracloud/image/upload/v1798556569/logo-fundo-branco.png}")
    private String logoUrl;

    private String cachedAccessToken;
    private Instant accessTokenExpiresAt = Instant.EPOCH;

    public EmailService() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    public void enviarTokenEmail(String paraEmail, String token) {
        try {
            String accessToken = obterAccessTokenValido();

            String htmlContent = "<html>" +
                    "<body style='font-family: Arial, sans-serif; background-color: #f4f6f4; margin: 0; padding: 20px;'>" +
                    "  <div style='max-width: 600px; margin: 0 auto; background: #ffffff; border-radius: 8px; overflow: hidden; box-shadow: 0 4px 10px rgba(0,0,0,0.05);'>" +
                    "    " +
                    "    <!-- Cabeçalho com Logo em Fundo Branco -->" +
                    "    <div style='background-color: #ffffff; padding: 20px; text-align: center; border-bottom: 3px solid #0e5227;'>" +
                    "      <img src='" + logoUrl + "' alt='Videira Natural' style='max-height: 70px; display: block; margin: 0 auto;' />" +
                    "    </div>" +
                    "    " +
                    "    <!-- Conteúdo Principal -->" +
                    "    <div style='padding: 30px; color: #333333; text-align: center;'>" +
                    "      <h2 style='color: #0e5227; margin-top: 0;'>Ativação de Conta</h2>" +
                    "      <p style='font-size: 16px; line-height: 1.5; color: #555555;'>" +
                    "        Olá! Seja muito bem-vindo(a) à <strong>Videira Natural</strong>. Estamos felizes em ter você com a gente!" +
                    "      </p>" +
                    "      <p style='font-size: 16px; line-height: 1.5; color: #555555;'>" +
                    "        Para concluir o seu acesso ao aplicativo, utilize o código de verificação (Videira Token) abaixo:" +
                    "      </p>" +
                    "      " +
                    "      <!-- Destaque do Token -->" +
                    "      <div style='margin: 30px 0;'>" +
                    "        <span style='display: inline-block; background-color: #e8f5e9; color: #0e5227; font-size: 32px; font-weight: bold; letter-spacing: 6px; padding: 15px 30px; border-radius: 8px; border: 1px dashed #0e5227;'>" +
                    "          " + token +
                    "        </span>" +
                    "      </div>" +
                    "      " +
                    "      <p style='font-size: 14px; color: #777777;'>" +
                    "        Este código é válido por <strong>15 minutos</strong>. Se você não solicitou este cadastro, pode ignorar esta mensagem." +
                    "      </p>" +
                    "    </div>" +
                    "    " +
                    "    <!-- Rodapé -->" +
                    "    <div style='background-color: #f1f1f1; padding: 15px; text-align: center; font-size: 12px; color: #888888;'>" +
                    "      &copy; 2026 Videira Natural. Todos os direitos reservados." +
                    "    </div>" +
                    "    " +
                    "  </div>" +
                    "</body>" +
                    "</html>";

            Map<String, Object> payload = Map.of(
                    "fromAddress", fromAddress,
                    "toAddress", paraEmail,
                    "subject", "Videira Natural - Seu Código de Ativação: " + token,
                    "content", htmlContent,
                    "mailFormat", "html"
            );

            restClient.post()
                    .uri(mailApiUrl + "/api/accounts/" + accountId + "/messages")
                    .header("Authorization", "Zoho-oauthtoken " + accessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();

        } catch (Exception e) {
            throw new RuntimeException("Erro ao enviar e-mail HTML via Zoho API: " + e.getMessage(), e);
        }
    }

    public void enviarTokenEmailRecuperarSenha(String paraEmail, String token) {
        try {
            String accessToken = obterAccessTokenValido();

            String htmlContent = "<html>" +
                    "<body style='font-family: Arial, sans-serif; background-color: #f4f6f4; margin: 0; padding: 20px;'>" +
                    "  <div style='max-width: 600px; margin: 0 auto; background: #ffffff; border-radius: 8px; overflow: hidden; box-shadow: 0 4px 10px rgba(0,0,0,0.05);'>" +
                    "    " +
                    "    <!-- Cabeçalho com Logo em Fundo Branco -->" +
                    "    <div style='background-color: #ffffff; padding: 20px; text-align: center; border-bottom: 3px solid #0e5227;'>" +
                    "      <img src='" + logoUrl + "' alt='Videira Natural' style='max-height: 70px; display: block; margin: 0 auto;' />" +
                    "    </div>" +
                    "    " +
                    "    <!-- Conteúdo Principal -->" +
                    "    <div style='padding: 30px; color: #333333; text-align: center;'>" +
                    "      <h2 style='color: #0e5227; margin-top: 0;'>Recuperar Senha</h2>" +
                    "      <p style='font-size: 16px; line-height: 1.5; color: #555555;'>" +
                    "        Olá! Vamos recuperar sua senha para o acesso à <strong>Videira Natural</strong>. Estamos felizes em ter você novamente com a gente!" +
                    "      </p>" +
                    "      <p style='font-size: 16px; line-height: 1.5; color: #555555;'>" +
                    "        Para concluir a troca da sua senha e acessar o aplicativo, utilize o código de verificação (Videira Token) abaixo:" +
                    "      </p>" +
                    "      " +
                    "      <!-- Destaque do Token -->" +
                    "      <div style='margin: 30px 0;'>" +
                    "        <span style='display: inline-block; background-color: #e8f5e9; color: #0e5227; font-size: 32px; font-weight: bold; letter-spacing: 6px; padding: 15px 30px; border-radius: 8px; border: 1px dashed #0e5227;'>" +
                    "          " + token +
                    "        </span>" +
                    "      </div>" +
                    "      " +
                    "      <p style='font-size: 14px; color: #777777;'>" +
                    "        Este código é válido por <strong>15 minutos</strong>. Se você não solicitou esta troca de senha, pode ignorar esta mensagem." +
                    "      </p>" +
                    "    </div>" +
                    "    " +
                    "    <!-- Rodapé -->" +
                    "    <div style='background-color: #f1f1f1; padding: 15px; text-align: center; font-size: 12px; color: #888888;'>" +
                    "      &copy; 2026 Videira Natural. Todos os direitos reservados." +
                    "    </div>" +
                    "    " +
                    "  </div>" +
                    "</body>" +
                    "</html>";

            Map<String, Object> payload = Map.of(
                    "fromAddress", fromAddress,
                    "toAddress", paraEmail,
                    "subject", "Videira Natural - Seu Código de Recuperação: " + token,
                    "content", htmlContent,
                    "mailFormat", "html"
            );

            restClient.post()
                    .uri(mailApiUrl + "/api/accounts/" + accountId + "/messages")
                    .header("Authorization", "Zoho-oauthtoken " + accessToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();

        } catch (Exception e) {
            throw new RuntimeException("Erro ao enviar e-mail HTML via Zoho API: " + e.getMessage(), e);
        }
    }

    private String obterAccessTokenValido() {
        Instant agora = Instant.now();
        if (cachedAccessToken != null && agora.isBefore(accessTokenExpiresAt.minusSeconds(60))) {
            return cachedAccessToken;
        }

        tokenLock.lock();
        try {
            agora = Instant.now();
            if (cachedAccessToken != null && agora.isBefore(accessTokenExpiresAt.minusSeconds(60))) {
                return cachedAccessToken;
            }

            MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
            form.add("refresh_token", refreshToken);
            form.add("client_id", clientId);
            form.add("client_secret", clientSecret);
            form.add("grant_type", "refresh_token");

            @SuppressWarnings("unchecked")
            Map<String, Object> resposta = restClient.post()
                    .uri(accountsUrl + "/oauth/v2/token")
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(Map.class);

            if (resposta == null || resposta.get("access_token") == null) {
                throw new IllegalStateException("Falha ao renovar access_token no Zoho.");
            }

            String novoToken = resposta.get("access_token").toString();
            long expiresIn = resposta.get("expires_in") instanceof Number n ? n.longValue() : 3600L;

            this.cachedAccessToken = novoToken;
            this.accessTokenExpiresAt = Instant.now().plusSeconds(expiresIn);
            return novoToken;
        } finally {
            tokenLock.unlock();
        }
    }
}