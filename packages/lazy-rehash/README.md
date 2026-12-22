# lazy-rehash

Migração de senhas antigas (texto puro ou MD5) para scrypt **no próximo login**, sem reset em massa.

```java
var auth = new Autenticacao(repositorio);
switch (auth.entrar("ana", "senha-digitada")) {
    case Entrou e -> …   // e.migrado() == true → a senha já foi regravada com scrypt
    case Negado n -> …   // mesma resposta para senha errada e usuário inexistente
}
```

Regras que vieram de incidente real:
1. **A migração nunca pode impedir o login.** Se gravar o hash novo falhar, o usuário entra e o aviso volta em `avisoMigracao()`.
2. **Todo ponto que grava senha passa pelo hash** (troca, cadastro, reset). Basta um esquecido para a base voltar a ter texto puro.
3. **Senha antiga e curta também migra.** A regra de 8 caracteres vale para senha nova, não para tirar a velha do texto puro.
4. Hash com parâmetros antigos também é regravado; comparação em tempo constante; usuário inexistente passa pelo mesmo cálculo.

O scrypt vem do Bouncy Castle, porque o JDK não traz esse algoritmo.

```bash
mvn -pl packages/lazy-rehash test
```
