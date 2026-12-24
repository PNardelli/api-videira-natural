package com.api.config;

import com.api.blog.repository.ArtigoBlogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;

@RestController
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class SitemapController {

    private static final String BASE_URL = "https://www.videiranatural.com.br";

    private final ArtigoBlogRepository blogArtigoRepository;

    @GetMapping(value = "/api/blog/sitemap.xml", produces = MediaType.APPLICATION_XML_VALUE)
    public ResponseEntity<String> sitemap() {
        String hoje = LocalDate.now().toString();
        StringBuilder xml = new StringBuilder();

        xml.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n");
        xml.append("<urlset xmlns=\"http://www.sitemaps.org/schemas/sitemap/0.9\">\n");

        appendUrl(xml, BASE_URL + "/", hoje, "daily", "1.0");
        appendUrl(xml, BASE_URL + "/app", hoje, "daily", "1.0");
        appendUrl(xml, BASE_URL + "/1-min-com-videira", hoje, "daily", "0.9");
        appendUrl(xml, BASE_URL + "/montar-pedido", hoje, "daily", "0.9");
        appendUrl(xml, BASE_URL + "/parceiros", hoje, "weekly", "0.7");
        appendUrl(xml, BASE_URL + "/videira-coins-info", hoje, "monthly", "0.6");

        for (var artigo : blogArtigoRepository.findAllByPublicadoTrueOrderByAtualizadoEmDesc()) {
            String slug = artigo.getSlug();
            if (slug == null || slug.isBlank()) continue;

            String slugLimpo = slug.replaceAll("^/+|/+$", "");
            String lastmod = extrairData(artigo.getAtualizadoEm(), hoje);
            appendUrl(xml, BASE_URL + "/1-min-com-videira/" + slugLimpo, lastmod, "weekly", "0.8");
        }

        xml.append("</urlset>\n");

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_XML)
                .cacheControl(CacheControl.maxAge(1, TimeUnit.HOURS).cachePublic())
                .body(xml.toString());
    }

    private String extrairData(Object valorData, String fallback) {
        if (valorData instanceof LocalDateTime dt) return dt.toLocalDate().toString();
        if (valorData instanceof LocalDate d) return d.toString();
        return fallback;
    }

    private void appendUrl(StringBuilder xml, String loc, String lastmod, String changefreq, String priority) {
        xml.append("  <url>\n");
        xml.append("    <loc>").append(escapeXml(loc)).append("</loc>\n");
        xml.append("    <lastmod>").append(lastmod).append("</lastmod>\n");
        xml.append("    <changefreq>").append(changefreq).append("</changefreq>\n");
        xml.append("    <priority>").append(priority).append("</priority>\n");
        xml.append("  </url>\n");
    }

    private String escapeXml(String s) {
        return s.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
