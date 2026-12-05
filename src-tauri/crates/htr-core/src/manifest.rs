// [ADDED] Fetch and validate Mojang's official game version manifest and HTTPS downloads.
use crate::download_manager::{self, MAX_DOWNLOAD_BYTES};
use serde::{Deserialize, Serialize};

const MANIFEST_URL: &str = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct VersionManifest {
    pub latest: LatestVersions,
    pub versions: Vec<VersionSummary>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct LatestVersions {
    pub release: String,
    pub snapshot: String,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct VersionSummary {
    pub id: String,
    #[serde(rename = "type")]
    pub version_type: String,
    pub url: String,
    pub time: String,
    pub release_time: String,
    #[serde(default)]
    pub sha1: Option<String>,
}

pub fn fetch_manifest() -> Result<VersionManifest, String> {
    let bytes = download(MANIFEST_URL)
        .map_err(|error| format!("Could not fetch Mojang version manifest: {error}"))?;
    let manifest: VersionManifest = serde_json::from_slice(&bytes)
        .map_err(|e| format!("Mojang returned an invalid version manifest: {e}"))?;
    if manifest.versions.is_empty() {
        return Err("Mojang version manifest contained no versions.".into());
    }
    Ok(manifest)
}

pub fn download(url: &str) -> Result<Vec<u8>, String> {
    validate_https_url(url)?;
    let mut last_error = None;
    for attempt in 1..=3 {
        match download_manager::download_bytes(url, "", MAX_DOWNLOAD_BYTES, |url| {
            validate_https_url(url.as_str())
        }) {
            Ok(bytes) => return Ok(bytes),
            Err(error) => {
                last_error = Some(error);
                if attempt < 3 {
                    std::thread::sleep(std::time::Duration::from_millis(250 * attempt as u64));
                }
            }
        }
    }
    Err(last_error.unwrap_or_else(|| "Download failed after retries.".into()))
}

pub fn validate_https_url(url: &str) -> Result<(), String> {
    let parsed = reqwest::Url::parse(url).map_err(|_| "Invalid download URL.".to_string())?;
    if parsed.scheme() != "https"
        || parsed.host_str().is_none()
        || parsed.username() != ""
        || parsed.password().is_some()
    {
        return Err("Only public HTTPS download URLs are accepted.".into());
    }
    Ok(())
}
