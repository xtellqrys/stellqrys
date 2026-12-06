use serde::{Deserialize, Serialize};

pub mod access;
pub mod accounts;
pub mod curseforge;
pub mod download_manager;
pub mod downloads;
pub mod events;
pub mod fabric;
pub mod game;
pub mod game_paths;
pub mod htr_client;
pub mod java;
pub mod manifest;
pub mod microsoft;
pub mod paths;
pub mod performance_pack;
pub mod presence;
pub mod release_art;
pub mod resource_packs;
pub mod secrets;
pub mod skins;
pub mod system_info;
pub mod texture;
pub mod theme_pack;
pub mod updater;

pub const SUPPORTED_MINECRAFT_VERSIONS: &[&str] = &["1.21.11"];

#[derive(Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct Account {
    pub id: String,
    #[serde(rename = "type")]
    pub account_type: String,
    pub username: String,
    #[serde(default)]
    pub uuid: Option<String>,
    #[serde(default)]
    pub xuid: Option<String>,
    #[serde(default)]
    pub access_token: Option<String>,
    #[serde(default)]
    #[serde(skip_serializing)]
    pub refresh_token: Option<String>,
    #[serde(default)]
    pub expires_at: Option<u64>,
    #[serde(default)]
    pub profile: Option<serde_json::Value>,
    #[serde(default)]
    pub is_active: bool,
}
