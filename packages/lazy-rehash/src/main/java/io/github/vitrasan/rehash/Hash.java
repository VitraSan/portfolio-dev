package io.github.vitrasan.rehash;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bouncycastle.crypto.generators.SCrypt;

/** Gera e confere senhas armazenadas em scrypt, MD5 ou texto puro. */
public final class Hash {

    /** Custo do scrypt. O formato gravado leva os parâmetros junto, para poder subir o custo depois. */
    public record Parametros(int n, int r, int p) {
        public static final Parametros ATUAIS = new Parametros(1 << 14, 8, 1);

        boolean maisFracoQueOAtual() {
            return n < ATUAIS.n || r != ATUAIS.r || p != ATUAIS.p;
        }
    }

    public enum Formato { SCRYPT, MD5, TEXTO }

    /** @param precisaMigrar senha certa, mas guardada num formato que deve ser trocado */
    record Conferencia(boolean ok, boolean precisaMigrar) { }

    static final int TAMANHO_MINIMO = 8;
    private static final int BYTES_CHAVE = 32;
    private static final int BYTES_SAL = 16;
    private static final Pattern MD5 = Pattern.compile("[a-fA-F0-9]{32}");
    private static final Pattern SCRYPT = Pattern.compile("\\$scrypt\\$N=(\\d+),r=(\\d+),p=(\\d+)\\$([^$]+)\\$([^$]+)");
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private Hash() {
    }

    public static Formato formatoDe(String armazenado) {
        if (armazenado.startsWith("$scrypt$")) {
            return Formato.SCRYPT;
        }
        return MD5.matcher(armazenado).matches() ? Formato.MD5 : Formato.TEXTO;
    }

    public static String gerar(String senha) {
        return gerar(senha, Parametros.ATUAIS);
    }

    static String gerar(String senha, Parametros p) {
        if (senha.length() < TAMANHO_MINIMO) {
            throw new IllegalArgumentException("senha precisa ter ao menos %d caracteres".formatted(TAMANHO_MINIMO));
        }
        return codificar(senha, p);
    }

    /** Sem a regra de tamanho: senha antiga e curta também precisa sair do texto puro. */
    static String codificar(String senha, Parametros p) {
        byte[] sal = new byte[BYTES_SAL];
        ALEATORIO.nextBytes(sal);
        Base64.Encoder b64 = Base64.getEncoder();
        return "$scrypt$N=%d,r=%d,p=%d$%s$%s".formatted(p.n(), p.r(), p.p(),
                b64.encodeToString(sal), b64.encodeToString(derivar(senha, sal, p, BYTES_CHAVE)));
    }

    static Conferencia conferir(String senha, String armazenado) {
        return switch (formatoDe(armazenado)) {
            case SCRYPT -> conferirScrypt(senha, armazenado);
            case MD5 -> new Conferencia(iguais(md5(senha), HexFormat.of().parseHex(armazenado)), true);
            case TEXTO -> new Conferencia(iguais(bytes(senha), bytes(armazenado)), true);
        };
    }

    private static Conferencia conferirScrypt(String senha, String armazenado) {
        Matcher m = SCRYPT.matcher(armazenado);
        if (!m.matches()) {
            return new Conferencia(false, false);
        }
        Parametros p = new Parametros(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
        byte[] sal = Base64.getDecoder().decode(m.group(4));
        byte[] esperado = Base64.getDecoder().decode(m.group(5));
        return new Conferencia(iguais(derivar(senha, sal, p, esperado.length), esperado), p.maisFracoQueOAtual());
    }

    private static byte[] derivar(String senha, byte[] sal, Parametros p, int tamanho) {
        // NFC: "ç" digitado como uma tecla ou como c + cedilha tem de dar o mesmo hash
        byte[] normalizada = bytes(Normalizer.normalize(senha, Normalizer.Form.NFC));
        return SCrypt.generate(normalizada, sal, p.n(), p.r(), p.p(), tamanho);
    }

    /** Comparação em tempo constante. */
    private static boolean iguais(byte[] a, byte[] b) {
        return MessageDigest.isEqual(a, b);
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    /** MD5 existe aqui só para reconhecer senhas antigas; nada novo é gravado com ele. */
    static byte[] md5(String s) {
        try {
            return MessageDigest.getInstance("MD5").digest(bytes(s));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("toda JVM traz MD5", e);
        }
    }
}
