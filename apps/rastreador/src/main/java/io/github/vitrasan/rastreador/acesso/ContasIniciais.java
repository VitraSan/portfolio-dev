package io.github.vitrasan.rastreador.acesso;

import io.github.vitrasan.rastreador.RastreadorProperties;
import io.github.vitrasan.rastreador.acesso.Usuarios.Novo;
import io.github.vitrasan.rastreador.dominio.Estacao;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** Primeiras contas, só quando ainda não existe nenhuma. */
@Component
public class ContasIniciais implements ApplicationRunner {

    /** Está no README: serve para a demonstração e os testes, nunca para uso real. */
    public static final String SENHA_DEMO = "demonstracao";
    private static final String SISTEMA = "sistema";
    private static final Logger LOG = LoggerFactory.getLogger(ContasIniciais.class);

    private final Usuarios usuarios;
    private final RastreadorProperties config;

    ContasIniciais(Usuarios usuarios, RastreadorProperties config) {
        this.usuarios = usuarios;
        this.config = config;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!usuarios.vazio()) {
            return;
        }
        if (config.contasDemo()) {
            LOG.warn("contas de demonstração criadas, com senha pública: não use em produção");
            criarDemo();
        } else if (config.adminSenha() != null && !config.adminSenha().isEmpty()) {
            usuarios.criar(SISTEMA, new Novo("admin", "Administrador", config.adminSenha(), Perfil.ADMIN, null));
        } else {
            LOG.warn("nenhum usuário cadastrado: defina ADMIN_SENHA para criar o primeiro administrador");
        }
    }

    public void criarDemo() {
        usuarios.criar(SISTEMA, new Novo("operador", "Olívia (demo)", SENHA_DEMO, Perfil.OPERADOR, Estacao.SOLDA));
        usuarios.criar(SISTEMA, new Novo("lider", "Lauro (demo)", SENHA_DEMO, Perfil.LIDER, null));
        usuarios.criar(SISTEMA, new Novo("admin", "Ada (demo)", SENHA_DEMO, Perfil.ADMIN, null));
    }
}
