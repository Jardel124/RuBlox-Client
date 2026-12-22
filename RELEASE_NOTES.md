# RuBlox — v0.0.2.1

Cliente independente para Android com identidade visual em **laranja** (`#FF5500`), avatares **3D reais R6 e R15**, sistema oficial de animação via **`Animator` + `KeyframeSequence` + `rbxassetid://`**, e **motor 3D próprio do RuBlox** (OpenGL ES 2.0) para entrar e jogar dentro do próprio aplicativo — **sem redirecionar nem conectar aos servidores/cliente oficial do Roblox ao clicar em Jogar**.

> **Aviso:** O RuBlox é um projeto independente e não possui afiliação, patrocínio ou endosso da Roblox Corporation.

---

## Como baixar e instalar o APK

1. Nesta Release, baixe o arquivo **`RuBlox-v0.0.2.1-debug.apk`**.
2. No celular Android, abra o arquivo `.apk` baixado.
3. Se solicitado, autorize **Instalar apps desconhecidos**.
4. Conclua a instalação e abra o **RuBlox**.

> **Requisito mínimo:** Android 7.0 (API 24) ou superior.

---

### 1. Modelos Oficiais R6 e R15 Integrados (`models/*.obj`)
- **Geometria autêntica nos rigs:** substituição dos blocos gerados procedurais pelos modelos OBJ fornecidos (`r6_blocky.obj` para as 6 partes clássicas e `r15_blocky.obj` para as 15 partes articuladas `Dummy1..Dummy15`).
- **Mapeamento UV e normais:** projeção UV automática da matriz clássica 585x559 de Camisas/Calças, recálculo de normais para escalas anatômicas do avatar e patch curvado cilíndrico do decalque facial compatível com o perfil da cabeça do Roblox.

### 2. Menu ESC Oficial no Mundo 3D (`RuBloxEscMenuOverlay`)
- **Interface translúcida de 4 abas:**
  - **Jogo:** informações da experiência/servidor, status do avatar, Retomar, Respawn e Sair.
  - **Avatar:** alternância dinâmica entre R6 e R15, status de animação e catálogo de emotes com reprodução direta de `rbxassetid://`.
  - **Servidores:** lista de servidores públicos ativos reais, latência, FPS, jogadores e botão de matchmaking automático.
  - **Config.:** sliders de FOV, sensibilidade de câmera, distância da câmera, switches de textura de studs, sombras de contato, acessórios 3D e predefinições de iluminação do céu.

### 3. Conexão a Servidores Reais e Matchmaking
- **Exploração e conexão real:** consulta direta a `/v1/games/{placeId}/servers/Public`, emissão de tickets `gamejoin.roblox.com` e handshake UDP via RakNet com socket real.
- **Entrada limpa no Mundo 3D:** entrada tanto a partir da tela de detalhes da experiência e da ficha de servidores quanto diretamente de dentro do menu ESC em jogo.

### 4. Parser RBXM Binário (`<roblox!`) com Descompressor LZ4
- Suporte a contêineres binários do Roblox (`.rbxm`) além do XML tradicional, incluindo descompressor LZ4 puro em Kotlin para chunks comprimidos (`INST`, `PROP`, `PRNT`, `SSTR`), permitindo carregar animações, acessórios e malhas em formato binário diretamente da CDN.

### 5. Correções nos Renderizadores 3D (`Avatar3DRenderer` e `RuBloxWorldRenderer`)
- Correção de iluminação com matriz de normais 3x3 inversa-transposta (`uNormalMatrix`).
- Eliminação da caixa branca opaca em texturas de rostos de 420x420 via chroma-key inteligente no helper `GlAvatarTextureHelper`.
- Neblina atmosférica no horizonte e sincronização em tempo real das configurações de vídeo.

---

## Verificações Executadas nesta Build

- `./gradlew :app:assembleDebug` e `compile_applet` concluídos com sucesso (`RuBlox-v0.0.2.1-debug.apk`).
- **37 de 37 testes unitários e de integração aprovados** via `./gradlew :app:testDebugUnitTest`.
