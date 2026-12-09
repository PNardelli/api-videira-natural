package com.api.controller.mobile;

import com.api.apiExterno.CloudinaryService;
import com.google.common.graph.Network;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/cloudinary")
public class CarrosselMobileController {

    private static final int LIMITE_FOTOS = 10;

    @Autowired
    private CloudinaryService cloudinaryService;

    @GetMapping("/carrossel")
    public ResponseEntity<List<String>> listarFotosCarrossel() {
        try {
            List<String> urls = cloudinaryService.listarUrlsDaPasta(
                    CloudinaryService.PASTA_CARROSSEL, 10, 900
            );
            return ResponseEntity.ok(urls.stream().limit(10).toList());
        } catch (Exception e) {
            return ResponseEntity.ok(List.of());
        }
    }

    @PostMapping(value = "/atualizar-carrossel", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> atualizarCarrossel(
            @RequestParam(value = "urlsMantidas", required = false) List<String> urlsMantidas,
            @RequestParam(value = "arquivos", required = false) List<MultipartFile> arquivos
    ) {
        List<String> mantidasLimpa = (urlsMantidas == null) ? List.of() : urlsMantidas.stream()
                .filter(u -> u != null && !u.isBlank())
                .map(String::trim)
                .toList();

        List<MultipartFile> novosArquivos = (arquivos == null) ? List.of() : arquivos.stream()
                .filter(f -> f != null && !f.isEmpty())
                .toList();

        int totalFinal = mantidasLimpa.size() + novosArquivos.size();
        if (totalFinal == 0) {
            return ResponseEntity.badRequest().body(Map.of("erro", "Mantenha ou envie pelo menos 1 foto."));
        }
        if (totalFinal > LIMITE_FOTOS) {
            return ResponseEntity.badRequest().body(Map.of("erro", "São permitidas no máximo " + LIMITE_FOTOS + " fotos no carrossel."));
        }

        try {
            // 1. Primeiro descobre quais public_ids antigos não estão nas URLs mantidas (ANTES de subir as novas!)
            List<String> publicIdsExistentes = cloudinaryService.listarPublicIdsDaPasta(
                    CloudinaryService.PASTA_CARROSSEL, 50
            );

            java.util.Set<String> publicIdsMantidos = mantidasLimpa.stream()
                    .map(cloudinaryService::extrairPublicIdDaUrl)
                    .filter(java.util.Objects::nonNull)
                    .collect(java.util.stream.Collectors.toSet());

            List<String> paraExcluir = publicIdsExistentes.stream()
                    .filter(id -> !publicIdsMantidos.contains(id))
                    .toList();

            if (!paraExcluir.isEmpty()) {
                cloudinaryService.excluirPublicIds(paraExcluir);
            }

            // 2. Agora sim sobe apenas as fotos novas (sem risco de serem apagadas)
            List<String> urlsNovas = new ArrayList<>();
            for (int i = 0; i < novosArquivos.size(); i++) {
                String urlOtimizada = cloudinaryService.uploadImagem(
                        novosArquivos.get(i),
                        CloudinaryService.PASTA_CARROSSEL,
                        "banner_" + (mantidasLimpa.size() + i + 1),
                        900
                );
                if (urlOtimizada != null && !urlOtimizada.isBlank()) {
                    urlsNovas.add(urlOtimizada);
                }
            }

            // 3. Monta a lista final
            List<String> imagensFinais = new ArrayList<>();
            imagensFinais.addAll(mantidasLimpa);
            imagensFinais.addAll(urlsNovas);

            return ResponseEntity.ok(Map.of(
                    "mensagem", "Carrossel atualizado com sucesso!",
                    "adicionadas", urlsNovas.size(),
                    "removidas", paraExcluir.size(),
                    "imagens", imagensFinais
            ));
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("erro", "Falha ao atualizar carrossel no Cloudinary: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/substituir", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> substituirFotosCarrossel(@RequestParam("arquivos") List<MultipartFile> arquivos) {
        if (arquivos == null || arquivos.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("erro", "Selecione pelo menos 1 foto."));
        }
        if (arquivos.size() > LIMITE_FOTOS) {
            return ResponseEntity.badRequest().body(Map.of("erro", "São permitidas no máximo 4 fotos por vez."));
        }

        try {
            List<String> publicIdsAntigos = cloudinaryService.listarPublicIdsDaPasta(
                    CloudinaryService.PASTA_CARROSSEL, 50
            );

            if (!publicIdsAntigos.isEmpty()) {
                cloudinaryService.excluirPublicIds(publicIdsAntigos);
            }

            List<String> urlsNovas = new ArrayList<>();
            for (int i = 0; i < arquivos.size(); i++) {
                MultipartFile file = arquivos.get(i);
                if (file == null || file.isEmpty()) continue;

                String urlOtimizada = cloudinaryService.uploadImagem(
                        file,
                        CloudinaryService.PASTA_CARROSSEL,
                        "banner_0" + (i + 1),
                        900
                );
                if (urlOtimizada != null) {
                    urlsNovas.add(urlOtimizada);
                }
            }

            return ResponseEntity.ok(Map.of(
                    "mensagem", "Carrossel atualizado com sucesso!",
                    "removidas", publicIdsAntigos.size(),
                    "imagens", urlsNovas
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("erro", "Falha ao atualizar carrossel no Cloudinary: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/parceiro", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadLogoParceiro(@RequestParam("arquivo") MultipartFile arquivo) {
        if (arquivo == null || arquivo.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("erro", "Selecione uma imagem para o parceiro."));
        }

        try {
            String urlOtimizada = cloudinaryService.uploadImagem(
                    arquivo,
                    CloudinaryService.PASTA_PARCEIRO,
                    "parceiro",
                    400
            );
            return ResponseEntity.ok(Map.of(
                    "url", urlOtimizada,
                    "secure_url", urlOtimizada
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("erro", "Falha ao enviar imagem do parceiro para o Cloudinary: " + e.getMessage()));
        }
    }

    @PostMapping(value = "/produto", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadImagemProduto(@RequestParam("arquivo") MultipartFile arquivo) {
        if (arquivo == null || arquivo.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("erro", "Selecione uma imagem para o produto."));
        }

        try {
            String urlOtimizada = cloudinaryService.uploadImagem(
                    arquivo,
                    CloudinaryService.PASTA_PRODUTOS,
                    "produto",
                    800
            );
            return ResponseEntity.ok(Map.of(
                    "url", urlOtimizada,
                    "secure_url", urlOtimizada
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("erro", "Falha ao enviar imagem do produto para o Cloudinary: " + e.getMessage()));
        }
    }

}
