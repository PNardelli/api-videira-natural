package com.api.uteis;

import com.api.dto.MovimentacaoDTO;
import com.api.entity.Endereco;
import com.api.entity.ProdutoFornecedor;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

@Service
public class Util {

    private final RestTemplate restTemplate;

    public Util() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000); // 3s para conectar
        factory.setReadTimeout(4000);    // 4s para aguardar resposta
        this.restTemplate = new RestTemplate(factory);
    }

    public RestTemplate restTemplate() {
        return this.restTemplate;
    }

    public Endereco formatarEndereco(Endereco endereco) {
        endereco.setLocalidade(endereco.getLocalidade().trim().toUpperCase());
        endereco.setLogradouro(endereco.getLogradouro().trim().toUpperCase());
        endereco.setEstado(endereco.getEstado().trim().toUpperCase());
        endereco.setBairro(endereco.getBairro().trim().toUpperCase());
        endereco.setComplemento(endereco.getComplemento().trim().toUpperCase());

        return endereco;
    }

    public MovimentacaoDTO montarRegistroHistorico(ProdutoFornecedor registro) {
        MovimentacaoDTO movimentacaoEstoque = new MovimentacaoDTO();

        movimentacaoEstoque.setFornecedorId(registro.getFornecedor().getId());
        movimentacaoEstoque.setIdVinculo(registro.getId());
        movimentacaoEstoque.setProdutoId(registro.getProduto().getId());
        movimentacaoEstoque.setCodigoProdutoFornecedor(registro.getId().toString());
        movimentacaoEstoque.setNotaFiscal(null);
        movimentacaoEstoque.setPrecoVenda(registro.getPrecoVenda());
        movimentacaoEstoque.setDataValidade(registro.getDataValidade());
        movimentacaoEstoque.setPrecoCompra(registro.getPrecoCompra());
        movimentacaoEstoque.setUnidadeMedida(registro.getUnidadeMedida());
        movimentacaoEstoque.setQuantidade(registro.getQuantidade());

        return movimentacaoEstoque;
    }
}