// [ADDED] Install verified Fabric profiles through the official Fabric installer and Meta API.
use crate::{manifest, paths};
use serde::Deserialize;
use sha1::{Digest, Sha1};
use sha2::{Digest as Sha2Digest, Sha512};
use std::{fs, path::Path};

#[derive(Deserialize)]
struct ModrinthModVersion {
    #[serde(default)]
    status: Option<String>,
    files: Vec<ModrinthModFile>,
}

#[derive(Deserialize)]
struct ModrinthModFile {
    filename: String,
    url: String,
    hashes: ModrinthModHashes,
    #[serde(default)]
    size: Option<u64>,
}

#[derive(Deserialize)]
struct ModrinthModHashes {
    #[serde(default)]
    sha1: Option<String>,
    #[serde(default)]
    sha512: Option<String>,
}

#[derive(Deserialize)]
struct LoaderVersion {
    loader: Loader,
}

#[derive(Deserialize)]
struct Loader {
    version: String,
}

#[derive(Deserialize)]
struct InstallerVersion {
    version: String,
    #[serde(default)]
    stable: bool,
}

pub fn install(
    game_dir: &str,
    mc_version: &str,
    loader_version: &str,
    java_path: &str,
) -> Result<String, String> {
    if !safe_version(mc_version) || !safe_version(loader_version) {
        return Err("Minecraft and Fabric versions must be plain version identifiers.".into());
    }
    let game_path = Path::new(game_dir);
    paths::ensure_directory(game_path)?;

    let available: Vec<LoaderVersion> = read_meta(&format!(
        "https://meta.fabricmc.net/v2/versions/loader/{mc_version}"
    ))?;
    if !available
        .iter()
        .any(|entry| entry.loader.version == loader_version)
    {
        return Err(format!(
            "Fabric loader {loader_version} is not listed as available for Minecraft {mc_version}."
        ));
    }
    let installers: Vec<InstallerVersion> =
        read_meta("https://meta.fabricmc.net/v2/versions/installer")?;
    let installer = installers
        .iter()
        .find(|version| version.stable)
        .or_else(|| installers.first())
        .ok_or_else(|| "Fabric Meta did not publish an installer version.".to_string())?;
    if !safe_version(&installer.version) {
        return Err("Fabric Meta returned an invalid installer version.".into());
    }
    let file = format!("fabric-installer-{}.jar", installer.version);
    let base = format!(
        "https://maven.fabricmc.net/net/fabricmc/fabric-installer/{}/{}",
        installer.version, file
    );
    let jar = manifest::download(&base)?;
    let checksum = String::from_utf8(manifest::download(&format!("{base}.sha1"))?)
        .map_err(|_| "Fabric Maven returned an invalid installer checksum.".to_string())?;
    let expected = checksum.split_whitespace().next().unwrap_or("").trim();
    if expected.len() != 40 || !expected.chars().all(|c| c.is_ascii_hexdigit()) {
        return Err("Fabric Maven returned a malformed installer SHA-1 checksum.".into());
    }
    let actual = format!("{:x}", Sha1::digest(&jar));
    if !actual.eq_ignore_ascii_case(expected) {
        return Err("Fabric installer failed SHA-1 validation.".into());
    }

    let installer_path = game_path.join(".tanlauncher-fabric-installer.jar");
    fs_write(&installer_path, &jar)?;
    let result = crate::java::hidden_java(Path::new(java_path))
        .arg("-jar")
        .arg(&installer_path)
        .args([
            "client",
            "-dir",
            game_dir,
            "-mcversion",
            mc_version,
            "-loader",
            loader_version,
            "-noprofile",
        ])
        .output();
    let _ = std::fs::remove_file(&installer_path);
    let output = result.map_err(|e| format!("Could not run the official Fabric installer: {e}"))?;
    if !output.status.success() {
        let detail = format!(
            "{}\n{}",
            String::from_utf8_lossy(&output.stdout),
            String::from_utf8_lossy(&output.stderr)
        );
        if let Some(message) = locked_library_error(&detail) {
            return Err(message);
        }
        let detail = detail.trim();
        return Err(if detail.is_empty() {
            format!(
                "The official Fabric installer exited with status {}.",
                output.status
            )
        } else {
            format!("The official Fabric installer failed: {detail}")
        });
    }
    let installed_id = format!("fabric-loader-{loader_version}-{mc_version}");
    let profile = Path::new(game_dir)
        .join("versions")
        .join(&installed_id)
        .join(format!("{installed_id}.json"));
    if !profile.is_file() {
        return Err(format!("Fabric installer reported success, but the expected installed profile {installed_id} was not found."));
    }
    paths::ensure_directory(&Path::new(game_dir).join("mods"))?;
    Ok(installed_id)
}

pub fn install_mod_menu(
    game_dir: &str,
    mc_version: &str,
    loader_version: &str,
) -> Result<(), String> {
    if mc_version != "1.21.11" {
        return Err(format!(
            "Mod Menu is only supported for Minecraft 1.21.11, not {mc_version}."
        ));
    }
    if !safe_version(loader_version) {
        return Err("Invalid Fabric loader version for Mod Menu.".into());
    }
    let url = "https://api.modrinth.com/v2/project/modmenu/version?game_versions=%5B%221.21.11%22%5D&loaders=%5B%22fabric%22%5D";
    let bytes = manifest::download(url)
        .map_err(|error| format!("Could not resolve Mod Menu from Modrinth: {error}"))?;
    let mut versions: Vec<ModrinthModVersion> = serde_json::from_slice(&bytes)
        .map_err(|_| "Modrinth returned an invalid Mod Menu version response.".to_string())?;
    versions.retain(|version| version.status.as_deref().unwrap_or("listed") == "listed");
    let file = versions
        .into_iter()
        .flat_map(|version| version.files)
        .find(|file| file.filename.to_ascii_lowercase().ends_with(".jar"))
        .ok_or_else(|| {
            "Modrinth has no compatible Mod Menu jar for Minecraft 1.21.11.".to_string()
        })?;
    let expected_sha1 = file
        .hashes
        .sha1
        .as_deref()
        .filter(|value| value.len() == 40)
        .ok_or_else(|| "Modrinth returned an invalid Mod Menu SHA-1 checksum.".to_string())?;
    let expected_sha512 = file
        .hashes
        .sha512
        .as_deref()
        .filter(|value| value.len() == 128)
        .ok_or_else(|| "Modrinth returned an invalid Mod Menu SHA-512 checksum.".to_string())?;
    if file.size.is_some_and(|size| size > 64 * 1024 * 1024) {
        return Err("The compatible Mod Menu file exceeds the 64 MiB safety limit.".into());
    }
    let cache_dir = Path::new(game_dir).join(".tanlauncher-mod-menu-cache");
    paths::ensure_directory(&cache_dir)?;
    let cache_path = cache_dir.join(format!("{expected_sha512}.jar"));
    let jar = match fs::read(&cache_path) {
        Ok(existing)
            if format!("{:x}", Sha1::digest(&existing)).eq_ignore_ascii_case(expected_sha1)
                && sha512_hex(&existing).eq_ignore_ascii_case(expected_sha512) =>
        {
            existing
        }
        _ => {
            let downloaded = manifest::download(&file.url)
                .map_err(|error| format!("Could not download Mod Menu: {error}"))?;
            if !format!("{:x}", Sha1::digest(&downloaded)).eq_ignore_ascii_case(expected_sha1) {
                return Err("Mod Menu failed SHA-1 validation.".into());
            }
            if !sha512_hex(&downloaded).eq_ignore_ascii_case(expected_sha512) {
                return Err("Mod Menu failed SHA-512 validation.".into());
            }
            paths::atomic_write(&cache_path, &downloaded)?;
            downloaded
        }
    };
    let mods_dir = Path::new(game_dir).join("mods");
    paths::ensure_directory(&mods_dir)?;
    let destination = mods_dir.join(&file.filename);
    match fs::read(&destination) {
        Ok(existing)
            if format!("{:x}", Sha1::digest(&existing)).eq_ignore_ascii_case(expected_sha1)
                && sha512_hex(&existing).eq_ignore_ascii_case(expected_sha512) =>
        {
            return Ok(())
        }
        Ok(_) => {
            for entry in fs::read_dir(&mods_dir).ok().into_iter().flatten().flatten() {
                if entry
                    .file_name()
                    .to_string_lossy()
                    .to_ascii_lowercase()
                    .starts_with("modmenu")
                {
                    fs::remove_file(entry.path()).ok();
                }
            }
        }
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => {}
        Err(error) => {
            return Err(format!(
                "Could not inspect the Mod Menu destination: {error}"
            ))
        }
    }
    paths::atomic_write(&destination, &jar)
}

fn sha512_hex(bytes: &[u8]) -> String {
    Sha512::digest(bytes)
        .iter()
        .map(|byte| format!("{byte:02x}"))
        .collect()
}

pub fn remove_mod_menu(game_dir: &str) -> Result<(), String> {
    let mods_dir = Path::new(game_dir).join("mods");
    if !mods_dir.is_dir() {
        return Ok(());
    }
    for entry in fs::read_dir(&mods_dir)
        .map_err(|error| format!("Could not inspect the mods directory: {error}"))?
        .flatten()
    {
        if entry
            .file_name()
            .to_string_lossy()
            .to_ascii_lowercase()
            .starts_with("modmenu")
        {
            fs::remove_file(entry.path())
                .map_err(|error| format!("Could not remove Mod Menu: {error}"))?;
        }
    }
    Ok(())
}

pub fn install_api(game_dir: &str, mc_version: &str) -> Result<(), String> {
    let api_version = match mc_version {
        "1.21.11" => "0.141.6+1.21.11",
        _ => {
            return Err(format!(
                "HTR Client has no pinned Fabric API build for Minecraft {mc_version}."
            ))
        }
    };
    let file_name = format!("fabric-api-{api_version}.jar");
    let base_url = format!(
        "https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{api_version}/{file_name}"
    );
    let checksum = String::from_utf8(manifest::download(&format!("{base_url}.sha1"))?)
        .map_err(|_| "Fabric Maven returned an invalid Fabric API checksum.".to_string())?;
    let expected = checksum.split_whitespace().next().unwrap_or("").trim();
    if expected.len() != 40
        || !expected
            .chars()
            .all(|character| character.is_ascii_hexdigit())
    {
        return Err("Fabric Maven returned a malformed Fabric API SHA-1 checksum.".into());
    }
    let mods_dir = Path::new(game_dir).join("mods");
    paths::ensure_directory(&mods_dir)?;
    let destination = mods_dir.join(&file_name);
    match fs::read(&destination) {
        Ok(existing) if format!("{:x}", Sha1::digest(&existing)).eq_ignore_ascii_case(expected) => {
            return Ok(());
        }
        Ok(_) => {
            return Err(
                "A different file already uses the managed Fabric API filename. Move it before launching."
                    .into(),
            );
        }
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => {}
        Err(error) => {
            return Err(format!(
                "Could not inspect the installed Fabric API: {error}"
            ))
        }
    }
    let jar = manifest::download(&base_url)
        .map_err(|error| format!("Could not download Fabric API {api_version}: {error}"))?;
    let actual = format!("{:x}", Sha1::digest(&jar));
    if !actual.eq_ignore_ascii_case(expected) {
        return Err(format!("Fabric API {api_version} failed SHA-1 validation."));
    }
    paths::atomic_write(&destination, &jar)
}

fn locked_library_error(detail: &str) -> Option<String> {
    if detail
        .to_ascii_lowercase()
        .contains("being used by another process")
    {
        Some(
            "Fabric could not update a library file because another process is using it. Close Minecraft and retry the installation."
                .into(),
        )
    } else {
        None
    }
}

fn read_meta<T: for<'de> Deserialize<'de>>(url: &str) -> Result<T, String> {
    let parsed = reqwest::Url::parse(url).map_err(|_| "Fabric Meta URL is invalid.".to_string())?;
    if parsed.scheme() != "https" || parsed.host_str() != Some("meta.fabricmc.net") {
        return Err("Fabric metadata must come from the official HTTPS Fabric Meta host.".into());
    }
    let bytes = manifest::download(url)?;
    serde_json::from_slice(&bytes).map_err(|e| format!("Fabric Meta returned invalid JSON: {e}"))
}

fn safe_version(value: &str) -> bool {
    !value.is_empty()
        && value.len() <= 64
        && value
            .chars()
            .all(|c| c.is_ascii_alphanumeric() || "._-+".contains(c))
}

fn fs_write(path: &Path, bytes: &[u8]) -> Result<(), String> {
    paths::atomic_write(path, bytes)
}

#[cfg(test)]
mod tests {
    use super::locked_library_error;

    #[test]
    fn turns_fabric_library_lock_trace_into_actionable_message() {
        let trace =
            "The process cannot access the file because it is being used by another process";
        let message = locked_library_error(trace).expect("recognize locked library error");
        assert!(message.contains("Close Minecraft"));
        assert!(locked_library_error("Could not download Fabric library").is_none());
    }
}
