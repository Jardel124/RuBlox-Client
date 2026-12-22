# RuBlox — v0.0.1.2

Cliente independente do Roblox para Android, focado em experiência fiel ao aplicativo oficial, identidade visual própria em **laranja** (`#FF5500`), integração com APIs públicas/oficiais da Roblox, avatar **3D real** em OpenGL ES 2.0 e armazenamento local seguro.

> **Aviso:** O RuBlox é um projeto independente e não possui afiliação, patrocínio ou endosso oficial da Roblox Corporation. Não utiliza servidor próprio nem banco de dados remoto próprio.

---

## Como baixar e instalar o APK

1. Nesta Release, role até a seção **Assets** e baixe o arquivo **`RuBlox-v0.0.1.2-debug.apk`**.
2. No celular Android, abra o arquivo baixado.
3. Se solicitado, autorize **Instalar apps desconhecidos** para o navegador/gerenciador de arquivos.
4. Conclua a instalação e abra o **RuBlox**.

> **Requisito mínimo:** Android 7.0 (API 24) ou superior.

---

## Tudo o que está incluído nesta versão

### 1. Identidade Visual e Tema
- **Nome:** RuBlox (`v0.0.1.2`).
- **Logo oficial:** Imagem original preservada na tela de inicialização (splash), autenticação, barra superior e ícone adaptativo do Android (fundo `#000000` com zona segura para ícone circular/quadrado).
- **Cores:** Laranja (`#FF5500`) no lugar dos destaques azuis, combinado com preto, branco e cinza.
- **Tema dinâmico:** Alterna automaticamente entre **modo claro e escuro** seguindo a configuração do sistema.
- **Layout adaptativo:** Barra de navegação inferior em celulares e `NavigationRail` lateral em telas largas/tablets (`>= 600.dp`).
- **Tipografia local:** Fontes empacotadas no app (`Space Grotesk`, `Plus Jakarta Sans` e `JetBrains Mono`).

### 2. Autenticação (2 fluxos separados + modo público)
- **Login com Cookies (tela independente):**
  - Campo mascarado para `.ROBLOSECURITY`.
  - Explicação transparente sobre as limitações do método.
  - Indicador de carregamento e mensagens claras de sucesso/erro.
  - Sem envio para terceiros, sem registro em logs e sem extração de cookies de outros apps.
- **Login com Roblox (WebView integrada isolada):**
  - Abre diretamente `https://www.roblox.com/login` em HTTPS.
  - Lista de domínios permitidos (`roblox.com`, `rbxcdn.com` e provedores de CAPTCHA).
  - Zero injeção de JavaScript e zero interceptação de senhas, códigos 2FA ou CAPTCHA.
  - Lê o cookie de sessão pelo `CookieManager` somente após o login ser concluído e retorna para o perfil autenticado.
- **Explorar catálogo público sem login:** Permite navegar pelas experiências e buscas reais sem simular autenticação.

### 3. Navegação Principal em 5 Seções
1. **Início (`HomeCatalogScreen`)**
   - Saudação com nome e avatar do usuário autenticado.
   - Faixa horizontal de amigos com indicador de presença em tempo real.
   - Seções de experiências reais: **Continuar jogando** e **Patrocinados** (exibidos quando retornados pela API), **Em Destaque**, **Recomendados para você**, **Populares** e ranking de **Mais Jogados**.
   - Cada card mostra thumbnail real, nome, criador (com selo verificado quando aplicável), jogadores ativos, avaliação (%) e botão para abrir a experiência (`roblox://experiences/start?placeId=...` com fallback web).
2. **Descobrir e Pesquisar (`DiscoverScreen`)**
   - 3 abas: **Experiências**, **Pessoas** e **Itens de Avatar**.
   - Pesquisa com debounce, histórico local de buscas, filtros por categoria e paginação (*Carregar mais*).
3. **Avatar 3D e Editor (`AvatarEditorScreen`)**
   - Renderização **3D real** via OpenGL ES 2.0 (`GLSurfaceView`), sem usar imagem 2D estática para fingir 3D.
   - Suporte a malhas Wavefront **`.obj` + `.mtl` + texturas PNG** obtidas da API `thumbnails/v1/users/avatar-3d` e CDNs `*.rbxcdn.com`.
   - Rig articulado **R6 / R15** em tempo real colorido com a paleta oficial `BrickColor` para visualização instantânea no editor e quando a malha externa estiver restrita.
   - Gestos: arrastar para girar 360°, pinça para zoom e toque duplo para centralizar.
   - **12 categorias** do editor (`Personagens`, `Cabeça`, `Rosto`, `Cabelo`, `Chapéus`, `Acessórios`, `Clássicas`, `Roupas 3D`, `Camisas`, `Calças`, `Animações`, `Corpo`).
   - Seletor de **24 cores `BrickColor`** por parte do corpo (`Tudo`, `Cabeça`, `Torso`, `Braços`, `Pernas`).
   - Equipar/desequipar itens do inventário, navegação no catálogo público e barra de desfazer/salvar via endpoints oficiais protegidos por `X-CSRF-TOKEN`.
4. **Amigos e Social (`FriendsScreen`)**
   - 3 sub-abas: **Amigos**, **Solicitações** e **Buscar**.
   - Contagem de amigos, faixa de online agora e indicadores de presença (`Offline`, `Online`, `Em jogo`, `No Studio`).
   - Enviar solicitação, aceitar/recusar pedidos recebidos e remover amigo (com diálogo de confirmação).
   - Acesso direto ao perfil de qualquer jogador.
5. **Perfil de Jogador (`ProfileScreen` + visualização de terceiros)**
   - Funciona tanto para a conta autenticada quanto para qualquer outro jogador.
   - Exibe avatar 3D interativo (com alternância para 2D), Display Name, `@username`, User ID, biografia, data de criação, contagens de Amigos/Seguidores/Seguindo e experiências públicas criadas.
   - Botões de Adicionar/Remover/Aceitar/Recusar amizade ao visitar outro jogador.
   - Status de segurança da sessão, confirmação de logout e informações sobre o RuBlox no próprio perfil.

### 4. Detalhes de Experiências (`GameDetailSheet`)
- Folha modal com thumbnail, descrição, métricas (jogadores, visitas, favoritos, avaliação), botão **Jogar** e acesso ao perfil do criador (quando o criador for do tipo `User`).

---

## Como foi feito (Arquitetura e Tecnologia)

Embora a proposta inicial citasse Rust + wgpu (inspirada na estrutura do RuStudio), este projeto foi construído nativamente em **Android (Kotlin + Jetpack Compose + Material 3 + OpenGL ES 2.0)** para compilar diretamente em APK Android neste ambiente sem camadas extras ou servidores intermediários.

- **Interface:** Kotlin, Jetpack Compose, Material Design 3, `StateFlow` + `ViewModel` (`collectAsStateWithLifecycle`).
- **Rede & Serialização:** Retrofit 2.12, OkHttp 4.10, Moshi 1.15 (com codegen via KSP) e Coil 2.7 para cache/carregamento de imagens.
- **Motor 3D (`app/src/main/java/com/example/avatar3d/`):**
  - `ObjMeshParser.kt` — parser Wavefront `.obj`/`.mtl` com triangulação em leque, normais de fallback, inversão UV e normalização de escala.
  - `RobloxRigBuilder.kt` — geometria articulada R6 (6 partes) e R15 (15 partes) com paleta `BrickColor`.
  - `Avatar3DRenderer.kt` — shader GLSL ES 2.0 com iluminação direcional + hemisférica e texturas.
  - `Avatar3DCanvas.kt` — viewport Compose com gestos de câmera e liberação de recursos GL no ciclo de vida.
- **Cache Local (`app/src/main/java/com/example/data/assets/`):**
  - `AssetCacheManager.kt` — cache em disco LRU de até 32 MB para arquivos 3D/texturas com deduplicação de requisições (`Mutex`), limite de 8 MB por arquivo e confinamento de caminho canônico.
  - `SearchHistoryStore.kt` — histórico leve de pesquisa (não sensível).
  - Cache HTTP OkHttp (24 MB) e cache de imagens Coil (48 MB em disco + 18% de memória).
- **Segurança (`app/src/main/java/com/example/data/security/`):**
  - `SecureSessionStore.kt` — sessão criptografada localmente via **Android Keystore (`AES/GCM/NoPadding`, 256 bits)** em arquivo interno com escrita atômica e sobrescrita ao sair.
  - `backup_rules.xml` e `data_extraction_rules.xml` — excluem arquivos de sessão de backups automáticos.
  - `allowBackup="false"` e `usesCleartextTraffic="false"` no `AndroidManifest.xml`.
  - `RobloxDomainValidator.kt` — exige HTTPS e restringe o envio de `Cookie`/`X-CSRF-TOKEN` exclusivamente a `*.roblox.com`, sem redirecionamentos automáticos.
  - Cliente HTTP isolado e sem cookies para downloads de assets em `*.rbxcdn.com`.
  - `X-CSRF-TOKEN` mantido apenas em memória com retry automático em respostas `403`.
  - Zero logging HTTP ou de credenciais.

---

## Principais Endpoints da Roblox Utilizados

- **Catálogo e Jogos:** `explore-api`, `omni-search`, `games/v1/games/votes`, `games/v2/users/{userId}/games`.
- **Usuários e Social:** `users/v1/users/search`, `friends/v1/users/{userId}/friends`, `friends/v1/users/{userId}/friends/count`, `friends/v1/users/{userId}/request-friendship`, `accept-friend-request`, `decline-friend-request`, `unfriend`, `presence/v1/presence/users`.
- **Avatar 3D e Editor:** `thumbnails/v1/users/avatar-3d`, `avatar/v1/avatar`, `avatar/v4/avatar/users/{id}`, `catalog/v1/search`, `inventory/v2`, `avatar/v1/avatar/set-player-avatar-type`, `avatar/v1/avatar/set-body-colors`, `avatar/v2/avatar/set-wearing-assets`.

---

## Limitações Conhecidas

- **Avatar 3D externo (`avatar-3d`):** Desde março de 2026, a Roblox restringe esse endpoint sem autenticação válida. Quando isso ocorre, o app exibe um aviso transparente e renderiza o rig 3D R6/R15 real em OpenGL ES 2.0 com as cores disponíveis.
- **Execução de jogos:** Por ser um cliente independente em Kotlin/Compose, o botão **Jogar** abre a experiência através do deep link oficial `roblox://experiences/start?placeId=...` (com fallback para o navegador).
- **Compilação Debug:** O APK publicado nesta Release é assinado com chave de debug para facilitar testes diretos em aparelhos Android.
- **Verificação em aparelho real:** O build foi compilado e validado via Gradle (`:app:assembleDebug`), mas testes em dispositivo físico/emulador ainda dependem da instalação pelo usuário.

---

## Como compilar por conta própria

### Requisitos
- JDK 21 (Temurin recomendado)
- Android SDK Platform `android-37.0` e Build-Tools `37.0.0`
- Gradle Wrapper incluso (`./gradlew` — Gradle 9.3.1 / AGP 9.1.1)

### Passos
```bash
# Se o arquivo debug.keystore não estiver presente localmente:
keytool -genkeypair -v -keystore debug.keystore \
  -storepass android -alias androiddebugkey -keypass android \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"

# Compilar o APK de debug:
./gradlew :app:assembleDebug
```

O arquivo gerado ficará em `app/build/outputs/apk/debug/app-debug.apk`.

### Build automático no GitHub Actions
Este repositório inclui `.github/workflows/android-release.yml`, que compila automaticamente o APK na nuvem e publica/atualiza a Release `v0.0.1.2` com o arquivo anexado sempre que houver push na branch principal, criação de tag `v*` ou execução manual na aba **Actions**.
