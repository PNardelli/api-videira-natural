package com.api.controller.mobile;

import com.api.apiExterno.email.EmailService;
import com.api.business.ClienteService;
import com.api.dto.ClienteDTO;
import com.api.dto.ValidarTokenDTO;
import com.api.entity.Cliente;
import com.api.entity.Usuario;
import com.api.repository.ClienteRepository;
import com.api.repository.UsuarioRepository;
import com.api.uteis.TokenCacheService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

@RestController
@RequestMapping("/api/cliente/app")
public class ClienteAppController {

    @Autowired
    private ClienteService clienteService;

    @Autowired
    private TokenCacheService tokenCacheService;

    @Autowired
    private ClienteRepository clienteRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private EmailService emailService;

    @PostMapping("/cadastrar")
    public ResponseEntity<?> registrarClienteApp(@RequestBody ClienteDTO dto) {
        try {
            Cliente novoCliente = clienteService.cadastrarClienteViaApp(dto);
            return ResponseEntity.status(HttpStatus.CREATED).body(novoCliente);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body((e.getMessage()));
        }
    }

    @GetMapping("/verificar")
    public ResponseEntity<?> verificarCliente(@RequestParam("whatsapp") String whatsapp) {
        try {
            // Limpa a máscara caso venha com formatação
            String whatsappLimpo = whatsapp.replaceAll("\\D", "");

            Cliente cliente = clienteRepository.buscarPorWhatsapp(whatsappLimpo).orElse(null);

            if (cliente == null) {
                // Retorna 404 para o front-end saber que é um cliente novo
                return ResponseEntity.status(HttpStatus.NOT_FOUND).body("Cliente não encontrado");
            }
            // Se encontrou, retorna os dados necessários para preencher a tela
            return ResponseEntity.ok(cliente);

        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PostMapping("/verificar-e-enviar")
    public ResponseEntity<?> verificarEEnviarToken(@RequestBody ClienteDTO dto) {
        try {
            if (dto.getWhatsapp() == null || dto.getWhatsapp().isBlank()) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("WhatsApp obrigatório.");
            }
            if (dto.getEmail() == null || dto.getEmail().isBlank()) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("E-mail obrigatório.");
            }

            String whatsappLimpo = dto.getWhatsapp().replaceAll("\\D", "");
            Cliente cliente = clienteRepository.buscarPorWhatsapp(whatsappLimpo).orElse(null);

            // Se já existe e já tem conta ativa no app, bloqueia
            if (cliente != null && Boolean.TRUE.equals(cliente.getPossuiContaApp())) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                        .body("Este WhatsApp já possui uma conta ativa no aplicativo.");
            }

            // 1. Gera o token de 6 dígitos
            String token = String.format("%06d", new Random().nextInt(999999));

            // 2. Salva no cache (funciona mesmo para cliente novo sem Usuario no banco)
            tokenCacheService.salvarToken(whatsappLimpo, token);

            // 3. Dispara o token via Zoho Mail API (HTTPS)
            emailService.enviarTokenEmail(dto.getEmail().trim(), token);

            // 4. Prepara a resposta personalizada (sem expor tokenGerado)
            Map<String, Object> resposta = new HashMap<>();
            boolean clienteExisteNoPdv = (cliente != null);

            resposta.put("clienteExiste", clienteExisteNoPdv);

            if (clienteExisteNoPdv) {
                resposta.put("nome", cliente.getNome());
                resposta.put("mensagem", String.format(
                        "Olá %s, já identificamos que você é cliente da Videira Natural e isso é ótimo! " +
                                "Agora confirme o token que enviamos para o seu e-mail e crie uma senha para ganhar Videira Coins e ter acessos a preços e produtos exclusivos.",
                        cliente.getNome()
                ));
            } else {
                resposta.put("mensagem", "Enviamos um código de 6 dígitos para o seu e-mail. Confirme-o para concluir seu cadastro na Videira Natural.");
            }

            return ResponseEntity.ok(resposta);

        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PostMapping("/recuperar-senha")
    public ResponseEntity<?> recuperarSenha(@RequestBody ClienteDTO dto) {
        try {
            if (dto.getWhatsapp() == null || dto.getWhatsapp().isEmpty()) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("WhatsApp obrigatório.");
            }
            if (dto.getEmail() == null || dto.getEmail().isBlank()) {
                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("E-mail obrigatório.");
            }

            String whatsappLimpo = dto.getWhatsapp().replaceAll("\\D", "");
            Usuario response = clienteRepository.buscarPorWhatsappComCliente(whatsappLimpo).orElseThrow();

            // 1. Gera o token de 6 dígitos
            String token = String.format("%06d", new Random().nextInt(999999));
            response.setTokenAcesso(token);
            usuarioRepository.save(response);

            // 2. Salva no cache
            tokenCacheService.salvarToken(whatsappLimpo, token);
            emailService.enviarTokenEmailRecuperarSenha(dto.getEmail().trim(), token);

            // 3. Prepara a resposta personalizada
            Map<String, Object> resposta = new HashMap<>();

            resposta.put("mensagem", "Enviamos um código de 6 dígitos para o seu e-mail.");
            return ResponseEntity.ok(resposta);

        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    @PostMapping("/validar-token")
    public ResponseEntity<?> validarToken(@RequestBody ValidarTokenDTO dto) {
        String whatsappLimpo = dto.getWhatsapp().replaceAll("\\D", "");

        boolean tokenValido = tokenCacheService.validarToken(whatsappLimpo, dto.getToken());

        if (!tokenValido) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Token inválido ou expirado.");
        }

        return ResponseEntity.ok("Token validado com sucesso!");
    }


    @PostMapping("/nova-senha")
    public ResponseEntity<?> cadastrarNovaSenha(@RequestBody ClienteDTO dto) {
        try {
            Usuario usuarioExistente = usuarioRepository.findByLogin(dto.getWhatsapp()).orElseThrow();

            usuarioExistente.setAtivo(true);
            usuarioExistente.setPassword(dto.getUsuario().getPassword());
            usuarioExistente.setUltimoAcesso(LocalDateTime.now());

            usuarioRepository.save(usuarioExistente);

            return ResponseEntity.status(HttpStatus.OK).body(usuarioExistente);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body((e.getMessage()));
        }
    }
}
