package io.github.vitrasan.rastreador.acesso;

import io.github.vitrasan.rastreador.dominio.Estacao;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;

/** Quem está usando o sistema. Só o operador tem estação. */
public class Conta extends User {

    private final String nome;
    private final Perfil perfil;
    private final Estacao estacao;
    private final int versao;

    Conta(String login, String senha, boolean ativo, boolean bloqueada, String nome, Perfil perfil, Estacao estacao, int versao) {
        super(login, senha, ativo, true, true, !bloqueada, AuthorityUtils.createAuthorityList("ROLE_" + perfil));
        this.nome = nome;
        this.perfil = perfil;
        this.estacao = estacao;
        this.versao = versao;
    }

    /** O operador só registra na própria estação; o líder, em qualquer uma. */
    public boolean podeRegistrarEm(Estacao onde) {
        return switch (perfil) {
            case OPERADOR -> onde == estacao;
            case LIDER -> true;
            case ADMIN -> false;
        };
    }

    public String nome() {
        return nome;
    }

    public Perfil perfil() {
        return perfil;
    }

    public Estacao estacao() {
        return estacao;
    }

    public int versao() {
        return versao;
    }
}
