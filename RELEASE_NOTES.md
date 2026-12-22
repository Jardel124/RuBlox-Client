# RuBlox — v0.0.2.1

Cliente independente do Roblox para Android, focado em experiência fiel ao aplicativo oficial, identidade visual própria em **laranja** (`#FF5500`), avatares **3D reais** com rigs **R6** e **R15** articulados via `Motor6D`, sistema de animação completo, verificação automática de atualizações pelo repositório oficial no GitHub e diagnóstico honesto do teste beta de entrada em experiências.

> **Aviso:** O RuBlox é um projeto independente e não possui afiliação, patrocínio ou endosso oficial da Roblox Corporation. Não utiliza servidor próprio nem banco de dados remoto próprio.

---

## Como baixar e instalar o APK

1. Nesta Release, baixe o arquivo **`RuBlox-v0.0.2.1-debug.apk`**.
2. No celular Android, abra o arquivo baixado.
3. Se solicitado, autorize **Instalar apps desconhecidos** para o navegador/gerenciador de arquivos.
4. Conclua a instalação e abra o **RuBlox**.

> **Requisito mínimo:** Android 7.0 (API 24) ou superior.

---

## Principais Correções e Novidades da v0.0.2.1

### 1. Personagens Reais, Rigs R6/R15 (`Motor6D`) e Acessórios
- **Carregamento real da conta e de terceiros:** Consome `avatar/v1/avatar`, `avatar/v4/avatar/users/{id}`, `thumbnails.roblox.com/v1/users/avatar-3d`, `thumbnails.roblox.com/v1/assets-thumbnail-3d` e texturas oficiais em `*.rbxcdn.com` (incluindo Faces e Camisetas clássicas 420x420 PNG), sem substituir jogadores reais por bonecos genéricos.
- **Rigs separados e fiéis ao Roblox:**
  - **R6 (`buildR6Rig`):** exatamente **6 partes visíveis** (`Head`, `Torso`, `Left Arm`, `Right Arm`, `Left Leg`, `Right Leg`) + `HumanoidRootPart` e **6 juntas `Motor6D`** nas dimensões oficiais em studs.
  - **R15 (`buildR15Rig`):** exatamente **15 partes visíveis** + `HumanoidRootPart` e **15 juntas `Motor6D`** hierárquicas respeitando todas as 6 escalas reais (`height`, `width`, `head`, `depth`, `proportion`, `bodyType`).
- **Acessórios presos aos membros corretos:** Solver hierárquico (`Part1.World = Part0.World * C0 * Transform * inverse(C1)`) com `RigAttachment` e transformações `meta` (posição, rotação e escala), garantindo que chapéus, cabelos, ombros e itens de costas acompanhem o movimento de sua parte pai.
- **Transparência em indisponibilidade:** Assets restritos ou indisponíveis são rastreados explicitamente em `unavailableAssetIds`, exibindo aviso honesto na interface sem mascarar falhas.

### 2. Sistema de Animações Reais R6 & R15
- Clipes de keyframes dedicados para **R6** e **R15** nos 5 estados: **Idle**, **Andar (`Walk`)**, **Correr (`Run`)**, **Pular (`Jump`)** e **Queda (`Fall`)**.
- Controle de reprodução/pausa, parada com retorno à pose neutra, prioridades (`IDLE`, `MOVEMENT`, `ACTION`) e **crossfade suave** entre estados em tempo real no `GLSurfaceView`.

### 3. Interfaces, Navegação e Usabilidade
- Correção do catálogo **Descobrir → Itens de Avatar**: ao tocar em qualquer item, uma folha de detalhes real é exibida com criador, preço, descrição e abertura no Roblox.
- Controles de animação integrados ao palco do Editor de Avatar e conformidade de área de toque (`>= 48.dp`) nos botões e chips interativos.
- Canal oficial de atualização automática pré-configurado para **`Jardel124/RuBlox-Client`** com comparação semântica de versões, banner discreto (`ATUALIZAR AGORA` / `DEPOIS`), verificação **SHA-256** e instalação assistida de APK.

### 4. Renderizador Rust — Teste Beta de Entrada em Jogos
- Fluxo diagnóstico real a partir da tela de detalhes da experiência (**`Testar entrada (Beta Rust)`**):
  1. Consulta metadados reais da experiência em `games.roblox.com`.
  2. Solicita entrada oficial via `POST https://gamejoin.roblox.com/v1/join-game` (sem registrar cookies, tokens ou tickets em logs).
  3. Verifica a disponibilidade da biblioteca nativa `librublox_renderer.so` via `System.loadLibrary("rublox_renderer")`.
  4. Exibe log técnico transparente e erro claro quando o join é bloqueado pela Roblox ou quando o runtime nativo/engine proprietária não está disponível — **sem simular jogo em execução**.
- Código-fonte base Rust incluído em `rust_renderer_beta/` (`Cargo.toml`, `src/lib.rs`, `README.md`) com máquina de estados honesta para compilação externa via `cargo-ndk`.

---

## Como foi testado nesta versão

- **Compilação Android (`./gradlew :app:assembleDebug`):** Sucesso.
- **Testes Unitários & Robolectric (`./gradlew :app:testDebugUnitTest`):** **26 de 26 testes aprovados** (0 falhas, 0 ignorados), cobrindo:
  - `AvatarLookAndRigTest` (10 testes)
  - `AvatarRigAndAnimationTest` (7 testes — R6/R15, juntas `Motor6D`, acoplamento de acessórios, 5 estados de animação, crossfade/prioridade e assets indisponíveis)
  - `BetaGameEntryTest` (3 testes — diagnóstico honesto, ausência de vazamento de credenciais e detecção da ausência de `.so`)
  - `GitHubUpdaterTest` (4 testes — comparação semântica de versões e canal oficial `Jardel124/RuBlox-Client`)
  - `ExampleUnitTest` & `ExampleRobolectricTest` (2 testes)

---

## Limitações Reais Conhecidas

- **Biblioteca nativa Rust (`.so`) não compilada neste container:** O ambiente de build não possui `rustc`, `cargo` nem Android NDK instalados, portanto `librublox_renderer.so` não é empacotado automaticamente no APK; a compilação do módulo `rust_renderer_beta` exige `cargo-ndk` em uma máquina com NDK.
- **Execução completa de jogos Roblox:** Experiências ao vivo do Roblox utilizam o cliente proprietário fechado (protocolo de rede RakNet + runtime Luau), não suportado por clientes independentes. Além disso, `gamejoin.roblox.com` frequentemente exige desafio/autenticação da plataforma oficial fora do aplicativo oficial. O botão **Jogar** continua disponível via deep link oficial `roblox://experiences/start?placeId=...`.
- **Assinatura Debug:** `RuBlox-v0.0.2.1-debug.apk` é assinado com chave de debug para instalação direta e testes em aparelhos Android.
