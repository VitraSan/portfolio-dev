package io.github.vitrasan.rastreador;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("rastreador")
public record RastreadorProperties(String topico, String topicoInvalidos, Duration limite, Duration janela,
                                   Duration transmissao, boolean simulador, Duration bloqueio, boolean contasDemo,
                                   String adminSenha) { }
