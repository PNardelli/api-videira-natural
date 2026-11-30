package com.api.business;

import com.api.apiExterno.CloudinaryService;
import com.api.dto.ParceirosDTO;
import com.api.entity.Parceiros;
import com.api.repository.ParceirosRepository;
import com.api.uteis.Base64MultipartFile;
import com.api.uteis.Util;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class ParceiroService {

    @Autowired
    ParceirosRepository parceirosRepository;

    @Autowired
    CloudinaryService cloudinaryService;

    @Autowired
    Util util;

    public Parceiros salvarParceiro(ParceirosDTO parceirosDTO) throws Exception {

        if (parceirosDTO.getNomeParceiro().isBlank()){
            throw new RuntimeException("NOME DO PARCEIRO É OBRIGATÓRIO!");
        }

        Parceiros parceiro = new Parceiros();
        parceiro.setNomeParceiro(parceirosDTO.getNomeParceiro().toUpperCase().trim());
        parceiro.setPercentualDesconto(parceirosDTO.getPercentualDesconto());
        parceiro.setInstagram(parceirosDTO.getInstagram().toLowerCase().trim());
        parceiro.setWhatsapp(parceirosDTO.getWhatsapp().trim());
        parceiro.setDataCadastro(LocalDate.now());
        parceiro.setRamo(parceirosDTO.getRamo().toUpperCase().trim());
        parceiro.setDescricao(parceirosDTO.getDescricao());
        parceiro.setFotoUrl(resolverFoto(parceirosDTO.getFotoUrl(), parceirosDTO.getFotoUrl()));
        parceiro.setAtivo(true);

        return parceirosRepository.save(parceiro);
    }

    public List<Parceiros> listarTodos() {
        return parceirosRepository.findAll();
    }

    public Optional<Parceiros> buscarPorId(Long id) {
        return parceirosRepository.findById(id);
    }

    public void alterarStatus(Long id) {
        Parceiros parceiros = parceirosRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Parceiro não encontrado"));

        parceiros.setAtivo(!parceiros.isAtivo());

        parceirosRepository.save(parceiros);
    }

    public Parceiros atualizarParceiros(Long id, Parceiros parceirosAtualizado) throws Exception {
        Parceiros parceirosExistente = parceirosRepository.findById(id).orElseThrow();


        parceirosExistente.setNomeParceiro(parceirosAtualizado.getNomeParceiro().trim().toUpperCase());
        parceirosExistente.setInstagram(parceirosAtualizado.getInstagram().toLowerCase());
        parceirosExistente.setWhatsapp(parceirosAtualizado.getWhatsapp().trim());
        parceirosExistente.setPercentualDesconto(parceirosAtualizado.getPercentualDesconto());
        parceirosExistente.setRamo(parceirosAtualizado.getRamo().toUpperCase());
        parceirosExistente.setDescricao(parceirosAtualizado.getDescricao());
        parceirosExistente.setFotoUrl(resolverFoto(parceirosAtualizado.getFotoUrl(), parceirosAtualizado.getFotoUrl()));

        return parceirosRepository.save(parceirosExistente);
    }


    //METODOS PRIVADOS
    private String resolverFoto(String fotoRecebida, String fotoAtual) throws Exception {
        // Se não veio nada no DTO, mantém a foto atual (útil em edição) ou null (em criação)
        if (fotoRecebida == null || fotoRecebida.isBlank()) {
            return fotoAtual;
        }

        // Se já for uma URL existente, não precisa subir de novo
        if (fotoRecebida.startsWith("http://") || fotoRecebida.startsWith("https://")) {
            return fotoRecebida;
        }

        // Se for Base64 (Data URI), converte para MultipartFile e envia para o Cloudinary
        if (fotoRecebida.startsWith("data:image")) {
            MultipartFile arquivo = Base64MultipartFile.fromDataUri(fotoRecebida, "foto_parceiro");
            return cloudinaryService.uploadImagem(arquivo, CloudinaryService.PASTA_PARCEIRO, "logo-parceiro", 300);
        }

        return fotoAtual;
    }

}
