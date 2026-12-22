//! RuBlox native Rust renderer — Beta game-entry scaffold.
//!
//! IMPORTANT:
//! This crate was NOT compiled in the cloud Android build container because
//! `rustc`, `cargo`, and the Android NDK are not installed there.
//! It defines the honest session state machine and explicit limitation errors
//! for future compilation with `cargo-ndk` + `wgpu` + `jni`.
//! It MUST NOT simulate or fake a running Roblox live server.

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum EntryStatus {
    Idle,
    LoadingPlaceMetadata { place_id: u64 },
    WaitingForJoinTicket { place_id: u64 },
    UnsupportedProtocol { reason: String },
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct GameEntryRequest {
    pub place_id: u64,
    pub universe_id: u64,
    pub has_auth_session: bool,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct EntryDiagnostic {
    pub status: EntryStatus,
    pub live_world_supported: bool,
    pub message: String,
}

/// Validates a game-entry request and returns an honest diagnostic.
/// Live Roblox experiences require Roblox's proprietary closed RakNet + Luau client runtime.
pub fn validate_entry(req: &GameEntryRequest) -> EntryDiagnostic {
    if req.place_id == 0 {
        return EntryDiagnostic {
            status: EntryStatus::UnsupportedProtocol {
                reason: "place_id inválido (0).".to_string(),
            },
            live_world_supported: false,
            message: "Não é possível entrar sem um placeId válido.".to_string(),
        };
    }
    if !req.has_auth_session {
        return EntryDiagnostic {
            status: EntryStatus::UnsupportedProtocol {
                reason: "Sessão Roblox ausente para solicitar join-ticket.".to_string(),
            },
            live_world_supported: false,
            message: "O endpoint gamejoin.roblox.com exige autenticação.".to_string(),
        };
    }
    EntryDiagnostic {
        status: EntryStatus::UnsupportedProtocol {
            reason: "Protocolo proprietário RakNet/Luau do Roblox ainda não implementado no renderizador Rust beta.".to_string(),
        },
        live_world_supported: false,
        message: format!(
            "Solicitação validada para placeId={}, porém a execução ao vivo do servidor não é suportada neste beta.",
            req.place_id
        ),
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn never_claims_live_world_supported() {
        let diag = validate_entry(&GameEntryRequest {
            place_id: 1818,
            universe_id: 13058,
            has_auth_session: true,
        });
        assert!(!diag.live_world_supported);
    }

    #[test]
    fn rejects_zero_place_id() {
        let diag = validate_entry(&GameEntryRequest {
            place_id: 0,
            universe_id: 0,
            has_auth_session: true,
        });
        assert!(!diag.live_world_supported);
    }
}
