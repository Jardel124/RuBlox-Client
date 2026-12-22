# RuBlox v0.0.2.1 — Release Notes

**Arquivo APK na raiz do projeto:** `RuBlox-v0.0.2.1-debug.apk` (22 MB, `versionCode = 2`)  
**Plataforma:** Android 7.0+ (`minSdk 24`)

---

## Principais correções e novidades

### 1. Avatares R6 e R15 idênticos à arquitetura oficial Roblox
- **Motor6D real (`RobloxRigModel` + `RigSolver`):** R6 com 6 partes e 6 juntas e R15 com 15 partes e 15 juntas hierárquicas, aplicando cinemática direta (`Part1.World = Part0.World * C0 * Transform * inverse(C1)`) e escalas completas (`height`, `width`, `head`, `depth`, `proportion`, `bodyType`).
- **Mapeamento UV oficial 585×559 (`RobloxRigBuilder` + `Avatar3DRenderer`):** faces de tronco, braços e pernas (R6 e segmentos superiores/inferiores/mãos/pés no R15) mapeadas diretamente para as coordenadas oficiais de camisa e calça clássicas do Roblox, com composição `BrickColor/RGB da pele + Calça PNG + Camisa PNG` diretamente no renderer OpenGL ES 2.0.
- **Resolução real via `assetdelivery.roblox.com/v2/assetId/{id}` e `assets-thumbnail-3d`:**
  - Polling automático quando `assets-thumbnail-3d` retorna `Pending`.
  - `RobloxAssetXmlParser` extrai os IDs reais de PNG para camisas (`ShirtTemplate`), calças (`PantsTemplate`), camisetas (`Graphic`), rostos (`Texture`) e especificações de acessórios (`AttachmentPoint`, `MeshId`, `TextureId`, `Scale`).
  - `RobloxFileMeshParser` decodifica malhas binárias `FileMesh v2.00/v3.00` quando o thumbnail 3D falha.
  - Remoção automática de fundo uniforme quando o fallback de thumbnail retorna quadrado opaco para rostos, preservando PNGs transparentes.
  - Atualização ao vivo no editor ao equipar/desequipar itens no rascunho.

### 2. Protótipo real de conexão a servidores e entrada em experiências (`BetaGameEntrySheet`)
- **Servidores públicos ativos:** consulta `games.roblox.com/v1/games/{placeId}/servers/Public` listando instâncias ativas (`JobId`, jogadores, ping e FPS).
- **Negociação de entrada real:** solicita entrada em `gamejoin.roblox.com/v1/join-game` (matchmaking automático) e `/v1/join-game-instance` (servidor específico selecionado) com `Referer`, `Origin`, `User-Agent: Roblox/WinInet` e `X-CSRF-TOKEN`.
- **Handshake UDP RakNet real (`RobloxServerConnector`):** quando `joinScript` devolve `MachineAddress:ServerPort` ou `UdmuxEndpoints`, envia pacotes UDP reais (`ID_UNCONNECTED_PING 0x01` e `ID_OPEN_CONNECTION_REQUEST_1 0x05`) via `DatagramSocket` e mede a latência real (`ms`) sem simulações.

### 3. Interface Roblox Mobile, Atualização Automática e Estabilidade
- Barra de 5 abas, paleta laranja `#FF5500`, editor de avatar ao vivo com pré-visualização `OBJ`/`Rig 3D`/`2D` e animações (`Idle`, `Walk`, `Run`, `Jump`, `Fall`).
- Auto-updater apontado para `Jardel124/RuBlox-Client` no GitHub Releases com verificação SHA-256 e confirmação antes da instalação.
- Rotação automática de cookie `.ROBLOSECURITY` criptografado em AES-256-GCM via Android Keystore (nunca registrado em logs).

---

## Verificações e testes executados
- `compile_applet` e `./gradlew :app:assembleDebug` concluídos com sucesso.
- **31 testes automatizados executados e aprovados (100% — 0 falhas, 0 erros)** via `./gradlew :app:testDebugUnitTest`:
  - `AvatarLookAndRigTest` (10 testes: R6, R15, 12+ acessórios, roupas em camadas, escalas, cores `BrickColor` + hex, cabeça dinâmica, ajustes `meta`, sem acessórios, OBJ/MTL inválido).
  - `AvatarRigAndAnimationTest` (7 testes: juntas/partes R6 e R15, cinemática `Neck`, estados e crossfade de animação, fallback transparente de acessórios).
  - `RobloxPrototypeUpgradeTest` (5 testes: parser XML de camisa/calça/rosto/acessório, parser binário `FileMesh v2.00`, UVs 585×559 em R6/R15, pacote RakNet 33B + resposta `ID_UNCONNECTED_PONG` em socket UDP local real).
  - `BetaGameEntryTest` (3 testes), `GitHubUpdaterTest` (4 testes), `ExampleRobolectricTest` (1 teste), `ExampleUnitTest` (1 teste).

---

## Limitações restantes (transparentes)
- **Execução completa de jogos ao vivo:** embora o RuBlox liste servidores públicos, negocie `gamejoin.roblox.com` e envie pacotes UDP RakNet reais ao servidor, executar mundos 3D ao vivo com scripts Luau e replicação de rede completa exige o motor proprietário fechado da Roblox Corp. (e `librublox_renderer.so` não está compilado no APK pela ausência do toolchain Rust/NDK no ambiente). Para jogar normalmente, use **Abrir no Roblox**.
- **Endpoints autenticados do Roblox:** `assetdelivery.roblox.com/v2` e `gamejoin.roblox.com` exigem sessão autenticada e podem retornar HTTP `401`/`403` conforme restrições de cliente externo e anti-bot do próprio Roblox.
