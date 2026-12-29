package com.api.apiExterno.email;

import com.api.dto.ItemReciboDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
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

    @Async
    public void enviarReciboCompraEmail(
            String paraEmail,
            String nomeCliente,
            String numeroPedido,
            LocalDateTime dataHora,
            List<ItemReciboDTO> itens,
            BigDecimal total,
            String formaPagamento,
            BigDecimal videiraCoinsGanhos,
            BigDecimal descontoVenda) {
        if (paraEmail == null || paraEmail.isBlank()) {
            return;
        }

        try {
            String assunto = "Videira Natural - Comprovante da sua compra #" + numeroPedido;
            String htmlContent = montarHtmlRecibo(
                    nomeCliente,
                    numeroPedido,
                    dataHora,
                    itens,
                    total,
                    formaPagamento,
                    videiraCoinsGanhos,
                    descontoVenda
            );

            String accessToken = obterAccessTokenValido();

            Map<String, Object> payload = Map.of(
                    "fromAddress", fromAddress,
                    "toAddress", paraEmail.trim(),
                    "subject", assunto,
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
            System.err.println("⚠️ Falha ao enviar recibo de compra para " + paraEmail + ": " + e.getMessage());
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

    private String montarHtmlRecibo(
            String nomeCliente,
            String numeroPedido,
            LocalDateTime dataHora,
            List<ItemReciboDTO> itens,
            BigDecimal total,
            String formaPagamento,
            BigDecimal videiraCoinsGanhos,
            BigDecimal descontoVenda
    ) {
        Locale ptBr = new Locale("pt", "BR");
        NumberFormat moeda = NumberFormat.getCurrencyInstance(ptBr);
        DateTimeFormatter fmtData = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm", ptBr);

        String clienteSeguro = escaparHtml(
                (nomeCliente == null || nomeCliente.isBlank()) ? "Cliente" : nomeCliente.trim()
        );
        String pedidoSeguro = escaparHtml(numeroPedido == null ? "-" : numeroPedido);
        String dataFormatada = (dataHora != null ? dataHora : LocalDateTime.now()).format(fmtData);
        String pagamentoSeguro = escaparHtml(
                (formaPagamento == null || formaPagamento.isBlank()) ? "Não informado" : formaPagamento
        );

        StringBuilder linhasItens = new StringBuilder();
        if (itens != null) {
            for (ItemReciboDTO item : itens) {
                String nome = escaparHtml(item.nomeProduto());
                String qtdTexto = item.quantidadeFormatada() != null ? item.quantidadeFormatada() : "-";
                String qtd = escaparHtml(qtdTexto);
                BigDecimal precoUnit = item.valorUnitario() != null ? item.valorUnitario() : BigDecimal.ZERO;
                String unit = formatarValorUnitarioHtml(precoUnit, qtdTexto, moeda);
                String sub = moeda.format(item.subtotal() != null ? item.subtotal() : BigDecimal.ZERO);

                linhasItens.append("<tr>")
                        .append("  <td style='padding: 10px 8px; border-bottom: 1px solid #e6ece6; text-align: left;'>").append(nome).append("</td>")
                        .append("  <td style='padding: 10px 8px; border-bottom: 1px solid #e6ece6; text-align: center; white-space: nowrap;'>").append(qtd).append("</td>")
                        .append("  <td style='padding: 10px 8px; border-bottom: 1px solid #e6ece6; text-align: right; white-space: nowrap;'>").append(unit).append("</td>")
                        .append("  <td style='padding: 10px 8px; border-bottom: 1px solid #e6ece6; text-align: right; font-weight: bold; white-space: nowrap;'>").append(sub).append("</td>")
                        .append("</tr>");
            }
        }

        String linhaDesconto = "";
        if (descontoVenda != null && descontoVenda.compareTo(BigDecimal.ZERO) > 0) {
            linhaDesconto =
                    "        <tr>" +
                            "          <td style='padding: 6px 0; font-size: 14px; color: #2e7d32; text-align: left;'>Desconto</td>" +
                            "          <td style='padding: 6px 0; font-size: 14px; color: #2e7d32; text-align: right; white-space: nowrap;'>- " + moeda.format(descontoVenda) + "</td>" +
                            "        </tr>";
        }

        String totalFormatado = moeda.format(total != null ? total : BigDecimal.ZERO);
        String blocoCoins = "";
        if (videiraCoinsGanhos != null && videiraCoinsGanhos.compareTo(BigDecimal.ZERO) > 0) {
            blocoCoins =
                    "      <div style='margin: 20px 0 0; padding: 12px 16px; background-color: #e8f5e9; color: #0e5227; font-size: 14px; border-radius: 8px; border: 1px dashed #0e5227; text-align: center;'>" +
                            "        🪙 Você ganhou <strong>" + videiraCoinsGanhos.stripTrailingZeros().toPlainString() + " Videira Coins</strong> nesta compra!" +
                            "      </div>";
        }

        return "<html>" +
                "<body style='font-family: Arial, sans-serif; background-color: #f4f6f4; margin: 0; padding: 20px;'>" +
                "  <div style='max-width: 600px; margin: 0 auto; background: #ffffff; border-radius: 8px; overflow: hidden; box-shadow: 0 4px 10px rgba(0,0,0,0.05);'>" +
                "    " +
                "    <!-- Cabeçalho com Logo em Fundo Branco -->" +
                "    <div style='background-color: #ffffff; padding: 20px; text-align: center; border-bottom: 3px solid #0e5227;'>" +
                "      <img src='" + logoUrl + "' alt='Videira Natural' style='max-height: 70px; display: block; margin: 0 auto;' />" +
                "    </div>" +
                "    " +
                "    <!-- Conteúdo Principal -->" +
                "    <div style='padding: 30px; color: #333333;'>" +
                "      <h2 style='color: #0e5227; margin-top: 0; text-align: center;'>Comprovante de Compra #" + pedidoSeguro + "</h2>" +
                "      <p style='font-size: 14px; color: #777777; text-align: center; margin-top: -10px;'>Data: " + escaparHtml(dataFormatada) + "</p>" +
                "      <p style='font-size: 16px; line-height: 1.5; color: #555555; text-align: center;'>" +
                "        Olá, <strong>" + clienteSeguro + "</strong>! Obrigado por comprar na <strong>Videira Natural</strong>. Confira abaixo o resumo do seu pedido:" +
                "      </p>" +
                "      " +
                "      <!-- Tabela de Itens -->" +
                "      <table style='width: 100%; border-collapse: collapse; font-size: 14px; margin-top: 20px;'>" +
                "        <thead>" +
                "          <tr style='background-color: #e8f5e9; color: #0e5227;'>" +
                "            <th style='padding: 10px 8px; text-align: left;'>Item</th>" +
                "            <th style='padding: 10px 8px; text-align: center;'>Qtd</th>" +
                "            <th style='padding: 10px 8px; text-align: right;'>Unit.</th>" +
                "            <th style='padding: 10px 8px; text-align: right;'>Subtotal</th>" +
                "          </tr>" +
                "        </thead>" +
                "        <tbody>" +
                linhasItens +
                "        </tbody>" +
                "      </table>" +
                "      " +
                "      <!-- Resumo Financeiro -->" +
                "      <table style='width: 100%; border-collapse: collapse; margin-top: 16px; border-top: 2px solid #0e5227;'>" +
                linhaDesconto +
                "        <tr>" +
                "          <td style='padding: 12px 0; font-size: 14px; color: #555555; text-align: left;'>Pagamento: <strong>" + pagamentoSeguro + "</strong></td>" +
                "          <td style='padding: 12px 0; font-size: 18px; color: #0e5227; text-align: right; white-space: nowrap;'><strong>Total: " + totalFormatado + "</strong></td>" +
                "        </tr>" +
                "      </table>" +
                "      " +
                blocoCoins +
                "      " +
                "      <p style='font-size: 13px; color: #777777; text-align: center; margin-top: 25px;'>" +
                "        Este é um comprovante de compra da Videira Natural e não substitui documento fiscal." +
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
    }

    private String formatarValorUnitarioHtml(BigDecimal precoUnit, String qtdFormatada, NumberFormat moeda) {
        String qtdLower = qtdFormatada.trim().toLowerCase(Locale.ROOT);
        boolean ehGranel = qtdLower.endsWith("g") || qtdLower.endsWith("kg");
        if (ehGranel) {
            BigDecimal por100g = precoUnit.divide(BigDecimal.TEN, 2, RoundingMode.HALF_UP);
            return escaparHtml(moeda.format(por100g) + " / 100g");
        }
        return escaparHtml(moeda.format(precoUnit));
    }

    private String escaparHtml(String texto) {
        if (texto == null) return "";
        return texto
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}