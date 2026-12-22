# RuBlox v0.0.2.1 — Release Notes

**Arquivo APK na raiz do projeto:** `RuBlox-v0.0.2.1-debug.apk` (22 MB, `versionCode = 2`)  
**Plataforma:** Android 7.0+ (`minSdk 24`)

---

## Principais novidades e correções

### 1. Motor 3D Próprio do RuBlox (`world3d` — OpenGL ES 2.0)
- Tocar em **Jogar** abre o **`RuBloxWorldScreen`**, mundo 3D próprio do RuBlox dentro do app — sem tentar conectar ao servidor oficial nem abrir o aplicativo Roblox externo (`roblox://` removido).
- Spawn com seu avatar real R6 ou R15 equipado (roupas + acessórios), baseplate clássica com textura de studs, `SpawnLocation`, percurso de plataformas/Obby (ou parsing `.rbxlx` quando público), controle analógico virtual, botão de pulo, colisão AABB, gravidade, respawn automático e alternância ao vivo entre R6/R15.

### 2. Correção Completa de Acessórios, Roupas e FileMesh v4
- **Acessórios funcionando em R6 e R15:** suporte ao formato binário **`FileMesh v4.00/v4.01`** (além de v2/v3) sem inversão no eixo Z, fallback de download via `assetdelivery/v1` e leitura XML/RBXM de `MeshID`, `TextureID`, `SurfaceAppearance.ColorMap`, `Size` e matriz de rotação de `AttachmentPoint`.
- **Fallback R6/R15 de encaixe:** suporte completo a `Hat`, `Hair`, `Face`, `Neck`, `Shoulder`, `Collar`, `Front`, `Back`, `Waist` e `DynamicHead`.
- **Botão "Testar no avatar":** na busca (`Descobrir`) e no `Marketplace` do Editor de Avatar, itens de catálogo podem ser experimentados diretamente no palco 3D do RuBlox.

### 3. Suporte Oficial a `Animator`, `KeyframeSequence` e `rbxassetid://`
- `AvatarAnimator` com `loadAnimation`, `RobloxAnimationTrack` (prioridade, peso, fade in/out e velocidade) e `KeyframeSequenceParser` XML (interpolação SLERP em quatérnios + estilos de easing do Roblox).
- Presets oficiais R6/R15 (`Idle`, `Walk`, `Run`, `Jump`, `Fall`, `Acenar`, `Dançar`, `Torcer`) com suas referências `rbxassetid://` e campo no Editor e no jogo para testar qualquer `rbxassetid://{id}`.

---

## Verificações executadas
- `compile_applet` e `./gradlew :app:assembleDebug` concluídos com sucesso.
- **35 de 35 testes unitários e Robolectric aprovados** via `./gradlew :app:testDebugUnitTest` (incluindo `WorldAndAnimatorTest` para `FileMesh v4`, `MeshPart`/`AttachmentPoint`, `KeyframeSequenceParser`/`Animator`, parser `.rbxlx` e física do mundo 3D).
