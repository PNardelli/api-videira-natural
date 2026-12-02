package com.api.apiExterno;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.maven.doxia.site.decoration.Logo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Service
public class CloudinaryService {

    public static final String PASTA_BASE = "videira-imagens/";

    public static final String PASTA_CARROSSEL = "videira-carrossel";
    public static final String PASTA_PARCEIRO = "videira-parceiros";
    public static final String PASTA_PRODUTOS = "videira-produtos";
    public static final String PASTA_LOGO = "videira-logo";

    @Value("${cloudinary.cloud-name}")
    private String cloudName;

    @Value("${cloudinary.api-key}")
    private String apiKey;

    @Value("${cloudinary.api-secret}")
    private String apiSecret;

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public List<String> listarUrlsDaPasta(String pasta, int maxResults, int larguraOtimizada) throws Exception {
        String pastaCompleta = PASTA_BASE +  pasta;

        String folderEncoded = URLEncoder.encode(pastaCompleta, StandardCharsets.UTF_8);
        String url = "https://api.cloudinary.com/v1_1/" + cloudName
                + "/resources/by_asset_folder?asset_folder=" + folderEncoded + "&max_results=" + maxResults;

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Authorization", basicAuth())
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        List<String> urls = new ArrayList<>();

        if (response.statusCode() == 200) {
            JsonNode root = objectMapper.readTree(response.body());
            for (JsonNode item : root.path("resources")) {
                String secureUrl = item.path("secure_url").asText();
                if (!secureUrl.isBlank()) {
                    urls.add(otimizarUrl(secureUrl, larguraOtimizada));
                }
            }
        }
        return urls;
    }

    public List<String> listarPublicIdsDaPasta(String pasta, int maxResults) throws Exception {
        String pastaCompleta = PASTA_BASE + pasta;

        String folderEncoded = URLEncoder.encode(pastaCompleta, StandardCharsets.UTF_8);
        String url = "https://api.cloudinary.com/v1_1/" + cloudName
                + "/resources/by_asset_folder?asset_folder=" + folderEncoded + "&max_results=" + maxResults;

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Authorization", basicAuth())
                .GET()
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        List<String> ids = new ArrayList<>();

        if (response.statusCode() == 200) {
            JsonNode root = objectMapper.readTree(response.body());
            for (JsonNode item : root.path("resources")) {
                String publicId = item.path("public_id").asText();
                if (!publicId.isBlank()) {
                    ids.add(publicId);
                }
            }
        }
        return ids;
    }

    public void excluirPublicIds(List<String> publicIds) throws Exception {
        if (publicIds == null || publicIds.isEmpty()) return;

        StringBuilder query = new StringBuilder();
        for (int i = 0; i < publicIds.size(); i++) {
            if (i > 0) query.append("&");
            query.append("public_ids[]=")
                    .append(URLEncoder.encode(publicIds.get(i), StandardCharsets.UTF_8));
        }

        String url = "https://api.cloudinary.com/v1_1/" + cloudName
                + "/resources/image/upload?" + query;

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Authorization", basicAuth())
                .DELETE()
                .build();

        httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    public String uploadImagem(MultipartFile file, String pasta, String prefixo, int larguraOtimizada) throws Exception {
        String pastaCompleta = PASTA_BASE+pasta;

        long timestamp = System.currentTimeMillis() / 1000L;
        String publicId = prefixo + "_" + UUID.randomUUID().toString().substring(0, 6);

        String paraAssinar = "asset_folder=" + pastaCompleta
                + "&public_id=" + publicId
                + "&timestamp=" + timestamp
                + apiSecret;

        String signature = sha1Hex(paraAssinar);

        String boundary = "----VideiraBoundary" + UUID.randomUUID();
        byte[] body = montarMultipart(boundary, file, pastaCompleta, publicId, timestamp, signature);

        String url = "https://api.cloudinary.com/v1_1/" + cloudName + "/image/upload";

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() == 200) {
            JsonNode json = objectMapper.readTree(response.body());
            String secureUrl = json.path("secure_url").asText();
            return otimizarUrl(secureUrl, larguraOtimizada);
        }
        throw new RuntimeException("Upload retornou status " + response.statusCode() + ": " + response.body());
    }

    public String otimizarUrl(String secureUrl, int largura) {
        if (secureUrl == null || secureUrl.isBlank()) return secureUrl;
        return secureUrl.replace("/upload/", "/upload/f_auto,q_auto,w_" + largura + "/");
    }

    public void excluirImagemPorUrl(String url) {
        if (url == null || url.isBlank()) return;

        try {
            String semQuery = url.split("\\?")[0];
            int idxUpload = semQuery.indexOf("/upload/");
            if (idxUpload == -1) return;

            String aposUpload = semQuery.substring(idxUpload + "/upload/".length());
            String[] partes = aposUpload.split("/");
            List<String> segmentos = new ArrayList<>();

            for (String parte : partes) {
                if (parte.isBlank()) continue;
                if (parte.contains(",") || parte.startsWith("w_") || parte.matches("v\\d+")) {
                    continue;
                }
                segmentos.add(parte);
            }

            if (segmentos.isEmpty()) return;

            String caminho = String.join("/", segmentos);
            int ultimoPonto = caminho.lastIndexOf('.');
            String publicId = (ultimoPonto > 0) ? caminho.substring(0, ultimoPonto) : caminho;

            excluirPublicIds(List.of(publicId));
        } catch (Exception e) {
            System.err.println("Erro ao excluir imagem antiga do Cloudinary: " + e.getMessage());
        }
    }

    public String extrairPublicIdDaUrl(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }

        try {
            String semQuery = url.split("\\?")[0];
            int indiceUpload = semQuery.indexOf("/upload/");
            if (indiceUpload == -1) {
                return null;
            }

            String caminhoAposUpload = semQuery.substring(indiceUpload + "/upload/".length());
            String[] partes = caminhoAposUpload.split("/");

            java.util.List<String> segmentosLimpos = new java.util.ArrayList<>();
            for (String parte : partes) {
                if (parte.isBlank()) {
                    continue;
                }
                if (parte.contains(",") || parte.startsWith("w_") || parte.matches("v\\d+")) {
                    continue;
                }
                segmentosLimpos.add(parte);
            }

            if (segmentosLimpos.isEmpty()) {
                return null;
            }

            String caminhoFinal = String.join("/", segmentosLimpos);
            int ultimoPonto = caminhoFinal.lastIndexOf('.');
            return (ultimoPonto > 0) ? caminhoFinal.substring(0, ultimoPonto) : caminhoFinal;
        } catch (Exception e) {
            return null;
        }
    }


    //METODOS PRIVADOS
    private String basicAuth() {
        return "Basic " + Base64.getEncoder()
                .encodeToString((apiKey + ":" + apiSecret).getBytes(StandardCharsets.UTF_8));
    }

    private byte[] montarMultipart(
            String boundary,
            MultipartFile file,
            String pasta,
            String publicId,
            long timestamp,
            String signature
    ) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        addCampo(out, boundary, "api_key", apiKey);
        addCampo(out, boundary, "timestamp", String.valueOf(timestamp));
        addCampo(out, boundary, "signature", signature);
        addCampo(out, boundary, "asset_folder", pasta);
        addCampo(out, boundary, "public_id", publicId);

        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "imagem.webp";
        String contentType = file.getContentType() != null ? file.getContentType() : "image/webp";

        out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(file.getBytes());
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
        out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return out.toByteArray();
    }

    private void addCampo(ByteArrayOutputStream out, String boundary, String nome, String valor) throws Exception {
        out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"" + nome + "\"\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write((valor + "\r\n").getBytes(StandardCharsets.UTF_8));
    }

    private String sha1Hex(String input) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-1");
        byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        for (byte b : digest) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
