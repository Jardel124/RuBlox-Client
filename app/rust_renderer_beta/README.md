# RuBlox Rust Renderer (Beta Scaffold)

Esqueleto técnico do renderizador nativo em Rust (`librublox_renderer.so`) para validação de entrada em experiências no RuBlox.

## Status real no ambiente atual
- **Não compilado em `.so` neste container**, pois `rustc`, `cargo`, `rustup` e o **Android NDK** não estão instalados no ambiente de build.
- **Execução de jogos live do Roblox não é simulada.** Entrar em servidores oficiais exige o protocolo de rede proprietário fechado (RakNet + runtime Luau).
- O aplicativo Android (`BetaGameEntrySheet.kt`) verifica honestamente os metadados reais (`games.roblox.com`), a resposta real de `gamejoin.roblox.com/v1/join-game` (sem registrar tickets/cookies) e a presença da biblioteca nativa `librublox_renderer.so`.

## Como compilar futuramente em uma máquina com Rust + NDK
```bash
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo install cargo-ndk
cargo ndk -t arm64-v8a -t armeabi-v7a -o ../app/src/main/jniLibs build --release
```
