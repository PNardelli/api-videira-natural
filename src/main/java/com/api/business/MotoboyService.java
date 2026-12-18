package com.api.business;

import com.api.dto.MotoboyHistoricoItemDTO;
import com.api.dto.PedidoMotoboyDTO;
import com.api.eNum.StatusPedido;
import com.api.entity.Motoboy;
import com.api.entity.Pedido;
import com.api.repository.MotoboyRepository;
import com.api.repository.PedidoRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Service
public class MotoboyService {

    private final MotoboyRepository motoboyRepository;

    private final PasswordEncoder passwordEncoder; // injete no construtor

    @Autowired
    private PedidoRepository pedidoRepository;

    @Autowired
    private PushNotificationService notificationService;

    public MotoboyService(MotoboyRepository motoboyRepository, PasswordEncoder passwordEncoder) {
        this.motoboyRepository = motoboyRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<Motoboy> listarTodos() {
        return motoboyRepository.findAllByOrderByNomeAsc();
    }

    @Transactional
    public Motoboy atualizar(Long id, Motoboy dados) {
        Motoboy existente = buscarPorId(id);
        aplicarCampos(existente, dados);
        return motoboyRepository.save(existente);
    }

    @Transactional(readOnly = true)
    public List<MotoboyHistoricoItemDTO> buscarHistorico(Long motoboyId) {
        buscarPorId(motoboyId);
        return pedidoRepository.findByMotoboyIdOrderByDataHoraDesc(motoboyId).stream()
                .map(p -> new MotoboyHistoricoItemDTO(
                        p.getId(),
                        p.getId(),
                        p.getEtapa() != null ? p.getEtapa().name() : "ENTREGUE",
                        formatarEndereco(p),
                        p.getDataHora(),
                        p.getValorFrete(),
                        p.getDistanciaKm()
                ))
                .toList();
    }

    @Transactional
    public Motoboy criar(Motoboy dados) {
        Motoboy motoboy = new Motoboy();
        aplicarCampos(motoboy, dados);

        String whatsappDigitos = motoboy.getWhatsapp();
        motoboy.setLogin("videira." + whatsappDigitos);
        motoboy.setSenhaHash(passwordEncoder.encode("123"));
        motoboy.setTrocarSenha(true);
        motoboy.setAtivo(true);

        return motoboyRepository.save(motoboy);
    }

    public ResponseEntity<?> trocarSenha(Map<String, Object> body) {
        Long motoboyId = Long.valueOf(body.get("motoboyId").toString());
        String novaSenha = String.valueOf(body.get("novaSenha")).trim();

        if (novaSenha.length() < 4 || novaSenha.equals("123")) {
            return ResponseEntity.badRequest().body(Map.of("message", "Escolha uma nova senha com pelo menos 4 caracteres (diferente de 123)."));
        }

        Motoboy motoboy = motoboyRepository.findById(motoboyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Motoboy não encontrado"));

        motoboy.setSenhaHash(passwordEncoder.encode(novaSenha));
        motoboy.setTrocarSenha(false);
        motoboyRepository.save(motoboy);

        return ResponseEntity.ok(Map.of("message", "Senha atualizada com sucesso!"));
    }

    public Motoboy autenticar(String login, String senhaDigitada) {
        Motoboy motoboy = motoboyRepository.findByLoginIgnoreCase(login)
                .orElseThrow(() -> new IllegalArgumentException("Login ou senha inválidos."));

        if (Boolean.FALSE.equals(motoboy.getAtivo())) {
            throw new IllegalArgumentException("Cadastro de motoboy inativo.");
        }


        // Se usar BCrypt no banco, use algo como:
         boolean senhaValida = passwordEncoder.matches(senhaDigitada, motoboy.getSenhaHash())
                 || ("123".equals(senhaDigitada) && "123".equals(motoboy.getSenhaHash()));

        if (!senhaValida) {
            throw new IllegalArgumentException("Login ou senha inválidos.");
        }

        return motoboy;
    }

    @Transactional(readOnly = true)
    public List<PedidoMotoboyDTO> listarPedidosDoMotoboy(Long motoboyId) {
        return pedidoRepository.findByMotoboyIdOrderByDataHoraDesc(motoboyId)
                .stream()
                .map(p -> new PedidoMotoboyDTO(
                        p.getId(),
                        p.getEtapa() != null ? p.getEtapa().toString() : null,
                        p.getDataHora(),
                        p.getClienteNome(),
                        p.getValorFrete(),
                        p.getDistanciaKm(),
                        p.getTipoEntrega().toString(),
                        p.getLogradouro(),
                        p.getNumero(),
                        p.getComplemento(),
                        p.getBairro(),
                        p.getCep(),
                        p.getObservacao(),
                        p.getMotoboyId()
                ))
                .toList();
    }

    public void aceitarPedido(Long pedidoId, Long motoboyId) {
        Pedido pedido = pedidoRepository.findById(pedidoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pedido não encontrado"));

        if (motoboyId != null && pedido.getMotoboyId() == null) {
            pedido.setMotoboyId(motoboyId);
        }
        pedido.setEtapa(StatusPedido.ENVIADO);
        pedidoRepository.save(pedido);

        notificationService.notificarEtapaPedido(pedido);
    }

    public void confirmarEntrega(Long pedidoId, Long motoboyId, String codigo) {
        Pedido pedido = pedidoRepository.findById(pedidoId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pedido não encontrado"));

        String whatsapp = pedido.getWhatsapp() != null ? pedido.getWhatsapp().replaceAll("\\D", "") : "";
        String esperado = whatsapp.length() >= 4 ? whatsapp.substring(whatsapp.length() - 4) : "";

        if (!esperado.isEmpty() && !esperado.equals(codigo)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "O código não corresponde aos 4 últimos dígitos do número do cliente."
            );
        }

        if (motoboyId != null && pedido.getMotoboyId() == null) {
            pedido.setMotoboyId(motoboyId);
        }

        pedido.setEtapa(StatusPedido.FINALIZADO);
        pedidoRepository.save(pedido);

        notificationService.notificarEtapaPedido(pedido);
    }

    private String formatarEndereco(Pedido p) {
        StringBuilder sb = new StringBuilder();
        if (p.getLogradouro() != null && !p.getLogradouro().isBlank()) {
            sb.append(p.getLogradouro().trim());
        }
        if (p.getNumero() != null && !p.getNumero().isBlank()) {
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(p.getNumero().trim());
        }
        if (p.getBairro() != null && !p.getBairro().isBlank()) {
            if (!sb.isEmpty()) sb.append(" - ");
            sb.append(p.getBairro().trim());
        }
        if (p.getComplemento() != null && !p.getComplemento().isBlank()) {
            if (!sb.isEmpty()) sb.append(" (").append(p.getComplemento().trim()).append(")");
        }
        return sb.isEmpty() ? "Endereço não informado" : sb.toString();
    }

    private Motoboy buscarPorId(Long id) {
        return motoboyRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Motoboy não encontrado"));
    }

    private void aplicarCampos(Motoboy destino, Motoboy origem) {
        destino.setNome(origem.getNome() != null ? origem.getNome().trim() : null);
        destino.setWhatsapp(origem.getWhatsapp() != null ? origem.getWhatsapp().replaceAll("\\D", "") : null);
        destino.setPlacaMoto(origem.getPlacaMoto() != null ? origem.getPlacaMoto().trim().toUpperCase() : null);
        destino.setCorMoto(origem.getCorMoto() != null ? origem.getCorMoto().trim() : null);
        destino.setMarcaMoto(origem.getMarcaMoto() != null ? origem.getMarcaMoto().trim() : null);
        if (origem.getAtivo() != null) {
            destino.setAtivo(origem.getAtivo());
        }
    }
}
