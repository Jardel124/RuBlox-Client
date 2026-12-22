# RuBlox - v0.0.2.2

Versao 0.0.2.2 do cliente Android RuBlox.

## Novidades

- Ambiente de jogo urbano em vez do mapa Obby, com terreno, avenida, praça, lago, edificios e vegetacao.
- Tela de entrada real antes do mundo, com etapas de download, carregamento e barra de progresso.
- Conexao a servidores com probe UDP/RakNet real e estados de conexao honestos.
- Controles mobile essenciais: joystick analogico e botao de pular.
- Remocao dos controles desnecessarios de emote, sair e redefinir.
- Otimizacoes no renderizador OpenGL ES para limitar distancia de desenho e recursos transparentes.
- Core Rust com batching e culling de recursos, com testes unitarios.

## Limites conhecidos

- Servidores oficiais da Roblox continuam exigindo protocolo RakNet/Luau e replicacao proprietaria nao disponiveis neste projeto.
- O mundo local e renderizado pelo motor proprio OpenGL ES do RuBlox.
- A biblioteca Rust beta precisa ser confirmada no artefato publicado como `librublox_renderer.so` para `arm64-v8a` e `armeabi-v7a`.

## Instalacao

Baixe `RuBlox-v0.0.2.2-debug.apk`, autorize a instalacao de aplicativos desconhecidos no Android e abra o aplicativo.

Requisito minimo: Android 7.0 (API 24).# RuBlox - v0.0.2.2

Versao 0.0.2.2 do cliente Android RuBlox.

## Novidades

- Ambiente de jogo urbano em vez do mapa Obby, com terreno, avenida, praça, lago, edificios e vegetacao.
- Tela de entrada real antes do mundo, com etapas de download, carregamento e barra de progresso.
- Conexao a servidores com probe UDP/RakNet real e estados de conexao honestos.
- Controles mobile essenciais: joystick analogico e botao de pular.
- Remocao dos controles desnecessarios de emote, sair e redefinir.
- Otimizacoes no renderizador OpenGL ES para limitar distancia de desenho e recursos transparentes.
- Core Rust com batching e culling de recursos, com testes unitarios.

## Limites conhecidos

- Servidores oficiais da Roblox continuam exigindo protocolo RakNet/Luau e replicacao proprietaria nao disponiveis neste projeto.
- O mundo local e renderizado pelo motor proprio OpenGL ES do RuBlox.
- A biblioteca Rust ainda nao possui `.so` Android integrado ao APK nesta versao.

## Instalacao

Baixe `RuBlox-v0.0.2.2-debug.apk`, autorize a instalacao de aplicativos desconhecidos no Android e abra o aplicativo.

Requisito minimo: Android 7.0 (API 24).
