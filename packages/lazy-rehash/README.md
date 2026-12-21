# lazy-rehash

Migração de senhas antigas (texto puro ou MD5) para scrypt **no próximo login**, sem reset em massa.

```ts
const r = await entrar(repo, 'ana', 'senha-digitada');
// { ok: true, migrado: true } → a senha já foi regravada com scrypt
```

Regras que vieram de incidente real:
1. **A migração nunca pode impedir o login.** Se gravar o hash novo falhar, o usuário entra e o aviso vai para o log.
2. **Todo ponto que grava senha passa pelo hash** (troca, cadastro, reset). Basta um esquecido para a base voltar a ter texto puro.
3. Hash com parâmetros antigos também é regravado; comparação em tempo constante; usuário inexistente gasta o mesmo tempo.
