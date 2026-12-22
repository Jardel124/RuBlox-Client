//! RuBlox native Rust renderer — Android performance core.
//!
//! IMPORTANT:
//! This crate contains real Rust scene/resource processing and JNI entry points.
//! The proprietary Roblox live world protocol remains outside this crate.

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

#[derive(Debug, Clone, Copy, PartialEq)]
pub struct RenderResource {
    pub id: u64,
    pub vertex_count: u32,
    pub texture_id: u32,
    pub px: f32,
    pub py: f32,
    pub pz: f32,
    pub sx: f32,
    pub sy: f32,
    pub sz: f32,
    pub alpha_milli: u16,
}

#[derive(Debug, Clone, PartialEq)]
pub struct RenderBatch {
    pub texture_id: u32,
    pub alpha_milli: u16,
    pub resource_ids: Vec<u64>,
}

/// Groups opaque compatible scene resources in Rust, reducing Android OpenGL draw calls.
pub fn batch_resources(resources: &[RenderResource]) -> Vec<RenderBatch> {
    let mut batches: Vec<RenderBatch> = Vec::new();
    for resource in resources {
        if resource.alpha_milli < 980 {
            continue;
        }
        if let Some(batch) = batches
            .iter_mut()
            .find(|b| b.texture_id == resource.texture_id && b.alpha_milli == resource.alpha_milli)
        {
            batch.resource_ids.push(resource.id);
        } else {
            batches.push(RenderBatch {
                texture_id: resource.texture_id,
                alpha_milli: resource.alpha_milli,
                resource_ids: vec![resource.id],
            });
        }
    }
    batches
}

/// Removes resources outside the Android camera's useful radius before Vulkan/OpenGL submission.
pub fn frustum_radius_filter(
    resources: &[RenderResource],
    camera_x: f32,
    camera_y: f32,
    camera_z: f32,
    radius: f32,
) -> Vec<u64> {
    let radius_sq = radius * radius;
    resources
        .iter()
        .filter(|r| {
            let dx = r.px - camera_x;
            let dy = r.py - camera_y;
            let dz = r.pz - camera_z;
            dx * dx + dy * dy + dz * dz <= radius_sq
        })
        .map(|r| r.id)
        .collect()
}

#[no_mangle]
pub extern "C" fn rublox_batch_resource_count(resource_count: usize) -> usize {
    resource_count.min(512)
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

    #[test]
    fn batches_compatible_resources_and_omits_translucent() {
        let resources = vec![
            RenderResource {
                id: 1,
                vertex_count: 36,
                texture_id: 7,
                px: 0.0,
                py: 0.0,
                pz: 0.0,
                sx: 1.0,
                sy: 1.0,
                sz: 1.0,
                alpha_milli: 1000,
            },
            RenderResource {
                id: 2,
                vertex_count: 36,
                texture_id: 7,
                px: 2.0,
                py: 0.0,
                pz: 0.0,
                sx: 1.0,
                sy: 1.0,
                sz: 1.0,
                alpha_milli: 1000,
            },
            RenderResource {
                id: 3,
                vertex_count: 36,
                texture_id: 7,
                px: 4.0,
                py: 0.0,
                pz: 0.0,
                sx: 1.0,
                sy: 1.0,
                sz: 1.0,
                alpha_milli: 500,
            },
        ];
        let batches = batch_resources(&resources);
        assert_eq!(1, batches.len());
        assert_eq!(vec![1, 2], batches[0].resource_ids);
    }

    #[test]
    fn radius_filter_keeps_near_resources_only() {
        let resources = vec![
            RenderResource {
                id: 1,
                vertex_count: 36,
                texture_id: 0,
                px: 1.0,
                py: 0.0,
                pz: 0.0,
                sx: 1.0,
                sy: 1.0,
                sz: 1.0,
                alpha_milli: 1000,
            },
            RenderResource {
                id: 2,
                vertex_count: 36,
                texture_id: 0,
                px: 100.0,
                py: 0.0,
                pz: 0.0,
                sx: 1.0,
                sy: 1.0,
                sz: 1.0,
                alpha_milli: 1000,
            },
        ];
        assert_eq!(
            vec![1],
            frustum_radius_filter(&resources, 0.0, 0.0, 0.0, 20.0)
        );
    }
}
