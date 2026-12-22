# RuBlox v0.0.2.1 — Release Notes

**Arquivo APK na raiz do projeto:** `RuBlox-v0.0.2.1-debug.apk` (21 MB, `versionCode = 2`)  
**Plataforma:** Android 7.0+ (`minSdk 24`)

---

## Principais correções e novidades

### 1. Personagens 3D reconstruídos (referência RuStudio)
- Arquitetura `AvatarLook` separando rig (`R6`/`R15`), cores (`BrickColor` + `bodyColorsModel` em RGB/`#RRGGBB`), 6 escalas (`height`, `width`, `head`, `depth`, `proportion`, `bodyType`), cabeça dinâmica, roupas clássicas, roupas em camadas e acessórios com ajustes `meta` (`position`, `rotation`, `scale`, `order`, `puffiness`).
- `RobloxRigBuilder` reconstruído com cabeça cilíndrica suavizada + rosto clássico em UV, pescoço, membros chanfrados sem fendas, separação real entre R6 e R15, camadas de roupa e sombra de contato no chão.
- `ObjMeshParser` corrigido: transparência MTL (`d`/`Tr`), máscara alpha (`map_d`), correspondência case-insensitive de texturas, proteção contra vértices `NaN`/`Inf` e normais nulas, alinhamento no chão (`floorY`) e cálculo automático de orientação frontal (`initialYawDegrees`) usando a posição da câmera do manifesto do Roblox.
- `Avatar3DRenderer` atualizado com `GL_BLEND` (2 passes: opacos depois transparentes/sombra), recorte alpha, renderização frente e verso em OBJs reais, iluminação de 3 pontos, animação sutil de respiração e polling automático quando `avatar-3d` retorna `Pending`.

### 2. Interface simplificada e fiel ao aplicativo Roblox
- Barra inferior enxuta de 5 abas sem bolhas exageradas, destaque laranja `#FF5500` e paleta escura/clara fiel ao Roblox, preservando a logo oficial RuBlox e `v0.0.2.1`.
- Remoção de cartões dentro de cartões e excesso de texto em todas as telas:
  - **Início:** cabeçalho limpo com busca e atualizações, carrossel de amigos com presença, carrosséis de experiências (`Continuar jogando`, `Recomendados`, `Populares`, `Patrocinados`) e lista `Mais Jogados` com divisórias finas.
  - **Descobrir:** barra de pesquisa em pílula, abas sublinhadas (`Experiências`, `Pessoas`, `Avatar`), grade limpa e alvos de toque de `48.dp` corrigidos no histórico.
  - **Amigos:** abas sublinhadas, faixa de amigos online, linhas planas e paginação `Carregar mais` na busca.
  - **Editor de Avatar:** palco 3D em tela cheia com `AvatarLook` ao vivo, pílulas compactas (`OBJ`/`3D`/`2D` e `R6`/`R15`), abas `Personalizar`/`Mercado`, 6 controles deslizantes de escala na aba **Corpo**, barra `Salvar`/`Desfazer` flutuante apenas quando há alterações e modal de detalhes ao tocar nos itens do mercado.
  - **Perfil e Perfis de Jogadores:** banner 3D em largura total sem cartões aninhados, estatísticas em linha, botão principal único, menu `⋯` (copiar ID, verificar atualizações, segurança da sessão, sobre `v0.0.2.1`, sair) e overlay não destrutivo que preserva a rolagem das abas.
  - **Página de experiência:** botão laranja **Jogar**, estatísticas em linha, descrição e recomendações.
  - **Login:** tela minimalista mantendo a logo oficial e a versão `v0.0.2.1`.

### 3. Atualização automática via GitHub Releases (com confirmação)
- Consulta automática na inicialização ao endpoint `https://api.github.com/repos/{usuario}/{repositorio}/releases/latest` (configurável em **Perfil → ⋯ → Verificar atualizações** enquanto o repositório oficial não está fixado no código).
- Banner discreto com `ATUALIZAR AGORA` e `DEPOIS`.
- Diálogo com versão atual vs nova versão, notas da release, progresso de download (`%` e MB), **verificação obrigatória de integridade SHA-256** (recusa e descarta arquivos sem hash ou com hash divergente), validação de compatibilidade do pacote Android (`packageName`) e instalação somente após confirmação do usuário via `FileProvider`.

### 4. Auditoria e correções de estabilidade
- Suporte à rotação dinâmica de cookie `.ROBLOSECURITY` via `Set-Cookie` em respostas HTTPS oficiais `*.roblox.com` com persistência criptografada (`AES-256-GCM`).
- `saveAvatarChanges` agora salva apenas os campos realmente alterados (evitando erros `429`) e inclui `set-scales`.
- Cancelamento de requisições em `selectAvatarCategory` com carregamento paralelo (`async`) evitando condição de corrida.
- Correção do botão de `Tentar novamente` e do `show2D` em perfis de outros jogadores.
- Correção do alvo de toque (`48.dp`) no botão de remover item do histórico de pesquisa.

---

## Verificações e testes executados
- Compilação Android validada (`compile_applet` e `./gradlew :app:assembleDebug`).
- 16 testes locais executados e aprovados (`./gradlew :app:testDebugUnitTest`):
  - 10 cenários obrigatórios de avatar (`R6` clássico, `R15`, 12+ acessórios, roupas em camadas, escalas, cores `BrickColor` + RGB hex, cabeça dinâmica, acessórios ajustados `meta`, sem acessórios e assets indisponíveis/OBJ-MTL inválido).
  - Comparador de versões 4 partes, validador de slug `usuario/repositorio`, parser de release (`UpdateAvailable`, `UpToDate`, `draft`, sem APK, digest SHA-256) e cálculo real de `SHA-256`.

---

## Limitações restantes (transparentes)
- **Linguagem/stack:** o projeto existente foi preservado em **Kotlin + Jetpack Compose + OpenGL ES 2.0** (não migrado para Rust/wgpu para manter compatibilidade e estabilidade com o app Android existente).
- **Repositório de atualizações:** `DEFAULT_GITHUB_REPO` permanece vazio até o repositório oficial definitivo do RuBlox ser definido; nenhuma release fictícia é inventada. O usuário pode configurar `usuario/repositorio` direto na tela de atualizações.
- **Endpoints do Roblox:** `thumbnails/v1/users/avatar-3d` e `assetdelivery` exigem sessão autenticada em muitos casos; quando restritos ou indisponíveis, o RuBlox exibe o rig 3D real (`AvatarLook`) com aviso discreto em vez de travar.
- **Malhas externas de roupas em camadas/acessórios no rig procedural:** sem download autenticado de RBXM/MeshPart em tempo real, o rig 3D offline usa geometria estilizada por slot/escala/`meta`, enquanto o modo **OBJ** exibe as malhas e texturas oficiais reais quando o Roblox libera o manifesto.
- **Emulador:** testes visuais/instrumentados ao vivo não são executados neste ambiente sem ADB/emulador.
