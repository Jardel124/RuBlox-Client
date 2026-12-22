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

## Principais Novidades e Correções (v0.0.2.1)

### 1. Motor 3D Próprio de Jogos no RuBlox (`world3d`)
- Ao tocar em **Jogar** (início, detalhes ou catálogo), o usuário entra diretamente no **`RuBloxWorldScreen`**, renderizado localmente pelo próprio **OpenGL ES 2.0** do RuBlox.
- **Zero conexão ao servidor/app oficial do Roblox:** todos os links externos (`roblox://`, `com.roblox.client`) e fluxos de entrada em servidor oficial foram removidos das ações de jogo.
- **Avatar real dentro do mundo:** gera o avatar R6/R15 real do usuário com pele, camisa/calça compostas e acessórios acoplados sobre uma cena Baseplate com texturas de studs, `SpawnLocation`, percurso Obby/Plaza (ou partes `.rbxlx` públicas quando disponíveis), colisão AABB, salto, gravidade, respawn automático e câmera orbital touch + thumbstick virtual.

### 2. Personagens R6/R15, Acessórios, Roupas e FileMesh v4
- **Carregamento completo de acessórios:** resolução via `assetdelivery.roblox.com` (`v2` e `v1`) com suporte a **FileMesh v2.00, v3.00 e v4.00/v4.01** (sem inversão de eixo Z), extração XML/RBXM de `MeshID`, `TextureID`, `ColorMap`, `Size` e rotação completa de `AttachmentPoint` (`CoordinateFrame`), além de aliases entre `CollarAttachment` e `Shoulder`/`Neck` em R6 e R15.
- **Roupas e rostos reais:** `resolveClothingOrDecalPng` extrai PNG/JPEG direto de XML de `Shirt`, `Pants`, `ShirtGraphic` e `Decal` com fallback de recorte limpo.
- **Testar no avatar (`Discover` e `Marketplace`):** agora é possível equipar/testar qualquer item do catálogo ao vivo no avatar 3D sem sair do RuBlox.

### 3. Sistema Oficial de `Animator` + `KeyframeSequence` + `rbxassetid://`
- Implementação de `AvatarAnimator`, `RobloxAnimationTrack` (play/stop/blend/priority/speed) e `KeyframeSequenceParser` (XML DOM protegido contra XXE com interpolação SLERP por quatérnio e easing Roblox).
- **IDs oficiais `rbxassetid://`:** estados de locomoção R6/R15 e emotes oficiais (`Acenar`, `Dançar`, `Torcer`) com suas respectivas referências `rbxassetid://`, além de carregamento direto de qualquer `rbxassetid://{id}` pelo Editor de Avatar ou pelo HUD dentro do jogo.

---

## Verificações Executadas nesta Build

- `./gradlew :app:assembleDebug` e `compile_applet` concluídos com sucesso (`RuBlox-v0.0.2.1-debug.apk`).
- **35 de 35 testes unitários e Robolectric aprovados** via `./gradlew :app:testDebugUnitTest` (`AvatarLookAndRigTest`, `AvatarRigAndAnimationTest`, `RobloxPrototypeUpgradeTest`, `WorldAndAnimatorTest`, `BetaGameEntryTest`, `GitHubUpdaterTest`, `ExampleUnitTest`, `ExampleRobolectricTest`).
