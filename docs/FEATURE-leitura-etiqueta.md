# Leitura de etiqueta de encomenda: o que o backend faz (Fase 1)

Guia para aprender fazendo. A parte do front (foto, OCR, casamento do nome) está em `docs/FEATURE-leitura-etiqueta.md` do repositório `haveso27/condo_mais`. Aqui está só o que o backend precisou ganhar.

## 1. A ideia em uma frase

O porteiro tira **uma foto** da etiqueta. O front lê o texto (OCR no navegador) e precisa **comparar o nome impresso com os moradores do condomínio**. Quem entrega essa lista de moradores é o backend, com o menor risco possível: só o necessário, só para a portaria, só do condomínio do token.

O backend **não lê a foto, não guarda a foto e não sabe nada de OCR**. A foto nunca chega aqui (LGPD).

## 2. Por que um endpoint novo, se já existe `/usuarios`?

`GET /usuarios` é do ADMIN e devolve CPF, e-mail e telefone. A portaria não pode chamá-lo (403) e **não deveria** receber esses dados. Então criamos uma lista própria, magra e só para quem registra encomenda.

`GET /portaria/encomendas/destinatarios`

```json
[
  { "usuarioId": "…", "nome": "Carlos Eduardo Lima",
    "apartamentoId": "…", "apartamentoNumero": "0205",
    "torreId": "…", "torreNome": "Torre Norte" }
]
```

`torreId` e `torreNome` são `null` quando a unidade não tem torre (modelo EDIFICIO). No modelo HORIZONTAL cada rua é uma `Torre` e a unidade é a casa.

## 3. Camada por camada (e o porquê)

### 3.1 Repository: `UsuarioRepository.listarDestinatariosAtivosDoCondominio`

```java
@Query("select u from Usuario u join fetch u.apartamento a left join fetch a.torre " +
       "where a.condominio.id = :condominioId and (u.status is null or u.status <> 'INATIVO') " +
       "order by u.nome")
```

- **A mesma regra de `listarMoradoresAtivosDaUnidade`**: usuário ativo (status nulo conta como ativo, como em `Usuario.isAtivo()`) e com unidade. Não filtramos por perfil: assim o ADMIN que mora no condomínio entra, como já acontece na regra de destinatário. PORTARIA e MASTER não têm unidade e ficam de fora sozinhos.
- **`join fetch` na unidade e `left join fetch` na torre**: uma consulta só traz tudo. Sem isso, cada `usuario.getApartamento().getTorre()` dispararia outra consulta (N+1): com 5.000 unidades seriam milhares de consultas. `left` na torre porque ela é opcional (um `join` simples sumiria com os moradores de edifício).
- **`a.condominio.id`**: o isolamento entre condomínios está na própria consulta. Nunca existe uma versão "global".
- **`order by u.nome`**: lista previsível para o front.

### 3.2 DTO: `DestinatarioEncomendaDTO`

Um `record` com `from(Usuario)`, como `EncomendaResponseDTO`. A segurança está em **o que não está nele**: não há CPF, senha, e-mail nem telefone, então nenhum erro de serialização consegue vazá-los. Um teste confere a lista exata de campos, para que alguém que adicione um campo sensível no futuro quebre o teste.

### 3.3 Service: `EncomendaService.listarDestinatarios`

```java
exigirPortaria(auth);
return usuarioRepository.listarDestinatariosAtivosDoCondominio(auth.getCondominioId()) ...
```

- **`exigirPortaria`**: o mesmo helper de `registrarRecebimento`. A lista só serve a quem registra, então ADMIN (que só consulta a portaria) e MORADOR recebem 403.
- **`auth.getCondominioId()`**: sai do JWT, nunca de parâmetro. Mesmo que alguém mande `?condominioId=` na URL, nada o lê.
- **`@Transactional(readOnly = true)`**: o DTO acessa a torre (lazy); como a consulta já a trouxe, nada extra roda, mas a transação mantém a sessão aberta durante o mapeamento.

### 3.4 Controller

Só repassa. Ficou na mesma classe e com o mesmo `getUsuarioLogado()`. A rota `/destinatarios` não conflita com `/{id}`: o Spring prefere o caminho literal.

`SecurityConfig` **não mudou**: qualquer autenticado que não seja MASTER já passa, e o perfil é conferido no service (padrão do projeto).

## 4. `moradorId` opcional no recebimento

Descoberta no código: `RegistroEncomendaDTO` só recebia a unidade, e o service escolhia **sozinho** o primeiro morador ativo (proprietário antes). Se a etiqueta traz o nome do **inquilino**, a encomenda ficaria com o nome do proprietário.

Solução sem mudar o modelo (`encomendas.morador_id` já existe): campo **opcional** `moradorId`.

- Ausente: comportamento de sempre.
- Presente: tem de ser um morador **ativo da própria unidade** (procurado na lista de `listarMoradoresAtivosDaUnidade`). Outro id, de outra unidade, de outro condomínio ou inativo responde **400**, nunca é ignorado em silêncio (ignorar entregaria a encomenda a outra pessoa sem avisar).
- `moradorId` sem `apartamentoId` também é 400.

Procurar o id **dentro da lista da unidade**, e não buscar o usuário pelo id, dá o isolamento entre condomínios e a checagem de "ativo" de graça.

## 5. Testes

`EncomendaServiceTest` (Mockito, sem banco):

| Teste | Garante |
|---|---|
| `portariaListaOsDestinatariosDoCondominioDoToken` | só o condomínio do token é consultado; torre nula não quebra |
| `destinatarioNaoExpoeDadosPessoais` | lista exata de campos do DTO |
| `soAPortariaListaOsDestinatarios` | ADMIN, "Administrador" (valor antigo) e MORADOR recebem 403 sem tocar no banco |
| `portariaEscolheOMoradorDaUnidadeNoRecebimento` | `moradorId` escolhe o inquilino |
| `moradorDeOutraUnidadeOuInativoNaoServeDeDestinatario` | 400 e nada é salvo |
| `moradorSemApartamentoNaoEhAceito` | 400 |

Rodar (não precisa de banco):

```powershell
.\mvnw.cmd test -Dtest=EncomendaServiceTest
```

Suíte completa: `.\mvnw.cmd test -Dspring.profiles.active=local` (precisa do Postgres local com o schema de `docs/sql/deploy/01-schema.sql`; sem ele só os testes que sobem o contexto Spring falham).

**Limite honesto:** Mockito não executa JPQL. O isolamento entre condomínios e a exclusão de inativos estão **na query** e só são exercitados de verdade com um Postgres (subir o contexto valida a sintaxe). Para validar o resultado, crie dois condomínios no banco local e chame o endpoint com o token de cada porteiro.

## 6. Deploy

- Sem mudança de modelo: **nenhum SQL** em `docs/sql/`.
- Sem variável de ambiente nova.
- Merge do backend **primeiro**; depois o front (e "Sync fork" na Vercel). O front antigo continua funcionando com o backend novo (`moradorId` é opcional).

## 7. Fase 2 (não implementada)

- Colunas opcionais `codigo_rastreio` e `transportadora` em `encomendas`, com SQL em `docs/sql/` e `docs/sql/deploy/01-schema.sql` regenerado.
- 409 (`ConflitoException`) quando o mesmo rastreio já estiver aguardando retirada no mesmo condomínio (índice parcial; decidir o que fazer com registros antigos).
- `codigo_identificacao` **não** serve de rastreio: nas encomendas sem destinatário ele é o código de retirada.
