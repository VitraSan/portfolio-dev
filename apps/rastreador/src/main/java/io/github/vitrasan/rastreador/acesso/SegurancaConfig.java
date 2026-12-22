package io.github.vitrasan.rastreador.acesso;

import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AccountStatusUserDetailsChecker;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.security.config.annotation.web.configurers.CsrfConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

@Configuration
class SegurancaConfig {

    private static final String CONTEUDO = "default-src 'self'; img-src 'self' data:; object-src 'none'; "
            + "base-uri 'none'; form-action 'self'; frame-ancestors 'none'";

    /** O que não estiver nesta lista é negado: rota nova nasce fechada. */
    private static void regras(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry r) {
        r.dispatcherTypeMatchers(DispatcherType.FORWARD, DispatcherType.ERROR, DispatcherType.ASYNC).permitAll()
                .requestMatchers(GET, "/entrar.html", "/entrar.js", "/sessao.js", "/style.css", "/actuator/health").permitAll()
                .requestMatchers(GET, "/", "/index.html", "/app.js", "/api/eu", "/api/linha", "/api/linha/ao-vivo",
                        "/api/carros/*").authenticated()
                .requestMatchers(POST, "/api/eu/senha").authenticated()
                .requestMatchers(POST, "/api/eventos").hasAnyRole("OPERADOR", "LIDER")
                .requestMatchers(GET, "/api/invalidos").hasAnyRole("LIDER", "ADMIN")
                .requestMatchers(GET, "/usuarios.html", "/usuarios.js", "/api/usuarios", "/api/auditoria").hasRole("ADMIN")
                .requestMatchers(POST, "/api/usuarios").hasRole("ADMIN")
                .requestMatchers(PUT, "/api/usuarios/*").hasRole("ADMIN")
                .anyRequest().denyAll();
    }

    /**
     * Programas mandam usuário e senha em cada chamada, sem sessão. Aqui não há risco de CSRF: nenhum outro site
     * consegue fazer o navegador mandar esse cabeçalho, e o cookie de sessão é ignorado.
     */
    @Bean
    @Order(1)
    SecurityFilterChain programas(HttpSecurity http) throws Exception {
        return http.securityMatcher(SegurancaConfig::temSenhaNoCabecalho)
                .authorizeHttpRequests(SegurancaConfig::regras)
                .httpBasic(b -> b.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(CsrfConfigurer::disable)
                .build();
    }

    @Bean
    @Order(2)
    SecurityFilterChain navegador(HttpSecurity http, Usuarios usuarios) throws Exception {
        return http.authorizeHttpRequests(SegurancaConfig::regras)
                .formLogin(f -> f.loginPage("/entrar.html").loginProcessingUrl("/api/entrar")
                        .successHandler((pedido, resposta, quem) -> resposta.setStatus(HttpStatus.NO_CONTENT.value()))
                        .failureHandler((pedido, resposta, erro) -> resposta.setStatus(HttpStatus.UNAUTHORIZED.value())))
                .logout(l -> l.logoutUrl("/api/sair")
                        .logoutSuccessHandler(new HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT)))
                .exceptionHandling(e -> e.defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED),
                        PathPatternRequestMatcher.withDefaults().matcher("/api/**")))
                .csrf(CsrfConfigurer::spa)
                .headers(h -> h.contentSecurityPolicy(c -> c.policyDirectives(CONTEUDO)))
                .addFilterBefore(new SessaoAtualizada(usuarios), AuthorizationFilter.class)
                .build();
    }

    private static boolean temSenhaNoCabecalho(HttpServletRequest pedido) {
        String cabecalho = pedido.getHeader(HttpHeaders.AUTHORIZATION);
        return cabecalho != null && cabecalho.regionMatches(true, 0, "Basic ", 0, 6);
    }

    /** Confere a senha antes de olhar bloqueio e desativação, para a resposta não revelar quais logins existem. */
    @Bean
    DaoAuthenticationProvider conferencia(Usuarios usuarios, PasswordEncoder senhas) {
        DaoAuthenticationProvider p = new DaoAuthenticationProvider(usuarios);
        p.setPasswordEncoder(senhas);
        p.setPreAuthenticationChecks(conta -> { });
        p.setPostAuthenticationChecks(new AccountStatusUserDetailsChecker());
        return p;
    }

    @Bean
    AuthenticationManager autenticacao(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    PasswordEncoder senhas() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }
}
