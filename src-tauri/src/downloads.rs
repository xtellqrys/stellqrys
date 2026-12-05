// [ADDED] Validate HTTPS downloads and install mods/resource packs into the selected game directory.
use crate::{download_manager, paths, texture};
use base64::{engine::general_purpose::STANDARD, Engine};
use serde::Serialize;
use sha1::{Digest, Sha1};
use sha2::{Digest as Sha2Digest, Sha512};
use std::{
    collections::HashSet,
    fs,
    io::{Cursor, Read, Write},
    net::IpAddr,
    path::{Path, PathBuf},
};
use zip::ZipArchive;

const MAX_FILE_SIZE: u64 = 512 * 1024 * 1024;
const MAX_LOCAL_MODS: usize = 256;
const MAX_LOCAL_MOD_TOTAL_SIZE: u64 = 2 * 1024 * 1024 * 1024;
const MOD_HOSTS: &[&str] = &[
    "cdn.modrinth.com",
    "edge.forgecdn.net",
    "mediafilez.forgecdn.net",
];

#[derive(Clone, Debug, PartialEq, Eq, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct InstalledMod {
    pub file_name: String,
    pub enabled: bool,
    pub sha1: Option<String>,
    pub mod_name: Option<String>,
    pub description: Option<String>,
    pub icon_base64: Option<String>,
    pub minecraft_dependency: Option<String>,
    pub minecraft_breaks: Option<String>,
}

pub fn list_installed_mods(game_dir: &str) -> Result<Vec<InstalledMod>, String> {
    let game = Path::new(game_dir);
    if !game.exists() {
        return Ok(Vec::new());
    }
    if !game.is_dir() {
        return Err("Game directory does not exist or is not a directory.".into());
    }
    let mut mods = Vec::new();
    for (directory_name, enabled) in [("mods", true), ("disabled_mods", false)] {
        let directory = game.join(directory_name);
        validate_mod_directory(&directory, false)?;
        if !directory.is_dir() {
            continue;
        }
        for entry in
            fs::read_dir(&directory).map_err(|e| format!("Could not list installed mods: {e}"))?
        {
            let path = entry
                .map_err(|e| format!("Could not read installed mod entry: {e}"))?
                .path();
            let metadata = fs::symlink_metadata(&path)
                .map_err(|e| format!("Could not inspect installed mod {}: {e}", path.display()))?;
            if metadata.file_type().is_symlink()
                || !metadata.is_file()
                || !path
                    .extension()
                    .is_some_and(|extension| extension.eq_ignore_ascii_case("jar"))
            {
                continue;
            }
            let file_name = path
                .file_name()
                .and_then(|name| name.to_str())
                .ok_or_else(|| format!("Mod filename is not valid Unicode: {}", path.display()))?;
            let (sha1, mod_name, description, icon_base64, minecraft_dependency, minecraft_breaks) =
                read_mod_metadata(&path);
            mods.push(InstalledMod {
                file_name: file_name.to_string(),
                enabled,
                sha1,
                mod_name,
                description,
                icon_base64,
                minecraft_dependency,
                minecraft_breaks,
            });
        }
    }
    mods.sort_by_key(|item| item.file_name.to_ascii_lowercase());
    Ok(mods)
}

fn read_mod_metadata(
    path: &Path,
) -> (
    Option<String>,
    Option<String>,
    Option<String>,
    Option<String>,
    Option<String>,
    Option<String>,
) {
    let mut sha = Sha1::new();
    let Ok(bytes) = fs::read(path) else {
        return (None, None, None, None, None, None);
    };
    sha.update(&bytes);
    let sha1 = format!("{:x}", sha.finalize());

    let Ok(mut archive) = ZipArchive::new(Cursor::new(bytes.clone())) else {
        return (Some(sha1), None, None, None, None, None);
    };
    let mut mod_name = None;
    let mut description = None;
    let mut icon_path = None;
    let mut minecraft_dependency = None;
    let mut minecraft_breaks = None;

    let has_fabric_metadata = archive.by_name("fabric.mod.json").is_ok();
    let has_forge_metadata = archive.by_name("META-INF/mods.toml").is_ok();
    if has_fabric_metadata {
        let mut entry = archive
            .by_name("fabric.mod.json")
            .expect("fabric.mod.json was checked above");
        let mut text = String::new();
        if entry.read_to_string(&mut text).is_ok() {
            if let Ok(json) = serde_json::from_str::<serde_json::Value>(&text) {
                mod_name = json
                    .get("name")
                    .and_then(|value| value.as_str())
                    .map(str::to_string);
                description = json
                    .get("description")
                    .and_then(|value| value.as_str())
                    .map(str::to_string);
                icon_path = json
                    .get("icon")
                    .and_then(|value| value.as_str())
                    .map(str::to_string);
                minecraft_dependency = json
                    .get("depends")
                    .and_then(|value| value.get("minecraft"))
                    .and_then(serde_json::Value::as_str)
                    .map(str::to_string);
                minecraft_breaks = json
                    .get("breaks")
                    .and_then(|value| value.get("minecraft"))
                    .and_then(serde_json::Value::as_str)
                    .map(str::to_string);
            }
        }
    } else if has_forge_metadata {
        let mut entry = archive
            .by_name("META-INF/mods.toml")
            .expect("mods.toml was checked above");
        let mut text = String::new();
        if entry.read_to_string(&mut text).is_ok() {
            mod_name = parse_toml_string(&text, "displayName");
            description = parse_toml_string(&text, "description");
            icon_path = parse_toml_string(&text, "logoFile");
        }
    }

    let icon_base64 = icon_path.and_then(|icon| {
        let mut entry = archive.by_name(&icon).ok()?;
        let mut icon_bytes = Vec::new();
        entry.read_to_end(&mut icon_bytes).ok()?;
        (!icon_bytes.is_empty())
            .then(|| format!("data:image/png;base64,{}", STANDARD.encode(icon_bytes)))
    });

    (
        Some(sha1),
        mod_name,
        description,
        icon_base64,
        minecraft_dependency,
        minecraft_breaks,
    )
}

fn parse_toml_string(text: &str, key: &str) -> Option<String> {
    let prefix = format!("{key}=");
    text.lines()
        .map(str::trim)
        .find_map(|line| line.strip_prefix(&prefix))
        .map(str::trim)
        .map(|value| value.trim_matches('"').replace("\\n", " "))
        .filter(|value| !value.is_empty())
}

pub fn ensure_mod_directory(game_dir: &str) -> Result<String, String> {
    let game = Path::new(game_dir);
    paths::ensure_directory(game)?;
    let mods_dir = game.join("mods");
    validate_mod_directory(&mods_dir, true)?;
    Ok(mods_dir.to_string_lossy().into_owned())
}

// [FIX] Keep disabled JARs outside Minecraft's active mods directory and restore them on enable.
pub fn set_mod_enabled(game_dir: &str, filename: &str, enabled: bool) -> Result<(), String> {
    if !valid_mod_filename(filename) {
        return Err("Mod filename must be a plain .jar filename with no path separators.".into());
    }
    let game = Path::new(game_dir);
    if !game.is_dir() {
        return Err("Game directory does not exist or is not a directory.".into());
    }

    let active_dir = game.join("mods");
    let disabled_dir = game.join("disabled_mods");
    let (source_dir, destination_dir) = if enabled {
        (&disabled_dir, &active_dir)
    } else {
        (&active_dir, &disabled_dir)
    };
    validate_mod_directory(source_dir, false)?;
    let source = source_dir.join(filename);
    let destination = destination_dir.join(filename);
    let source_exists = path_entry_exists(&source)?;
    let destination_exists = path_entry_exists(&destination)?;

    if source_exists && destination_exists {
        return Err(format!(
            "Both enabled and disabled copies of {filename} exist; resolve the duplicate before changing its state."
        ));
    }
    if !source_exists && destination_exists {
        validate_regular_mod_file(&destination, filename)?;
        return Ok(());
    }
    if !source_exists {
        return Err(format!("Installed mod {filename} was not found."));
    }
    validate_regular_mod_file(&source, filename)?;
    validate_mod_directory(destination_dir, true)?;
    if path_entry_exists(&destination)? {
        return Err(format!(
            "A mod named {filename} already exists in the destination folder."
        ));
    }
    fs::rename(&source, &destination).map_err(|e| {
        format!(
            "Could not {} mod {filename}: {e}",
            if enabled { "enable" } else { "disable" }
        )
    })
}

pub fn uninstall_mod(game_dir: &str, filename: &str) -> Result<(), String> {
    if !valid_mod_filename(filename) {
        return Err("Mod filename must be a plain .jar filename with no path separators.".into());
    }
    let game = Path::new(game_dir);
    if !game.is_dir() {
        return Err("Game directory does not exist or is not a directory.".into());
    }

    let active_dir = game.join("mods");
    let disabled_dir = game.join("disabled_mods");
    validate_mod_directory(&active_dir, false)?;
    validate_mod_directory(&disabled_dir, false)?;
    let active = active_dir.join(filename);
    let disabled = disabled_dir.join(filename);
    let active_exists = path_entry_exists(&active)?;
    let disabled_exists = path_entry_exists(&disabled)?;

    let target = match (active_exists, disabled_exists) {
        (true, true) => {
            return Err(format!(
                "Both enabled and disabled copies of {filename} exist; resolve the duplicate before uninstalling."
            ));
        }
        (true, false) => active,
        (false, true) => disabled,
        (false, false) => return Err(format!("Installed mod {filename} was not found.")),
    };
    validate_regular_mod_file(&target, filename)?;
    fs::remove_file(&target).map_err(|e| format!("Could not uninstall mod {filename}: {e}"))
}

fn validate_mod_directory(path: &Path, create: bool) -> Result<(), String> {
    match fs::symlink_metadata(path) {
        Ok(metadata) if metadata.file_type().is_symlink() => Err(format!(
            "Mod directory must not be a symbolic link: {}",
            path.display()
        )),
        Ok(metadata) if !metadata.is_dir() => {
            Err(format!("Mod path is not a directory: {}", path.display()))
        }
        Ok(_) => Ok(()),
        Err(error) if error.kind() == std::io::ErrorKind::NotFound && create => {
            fs::create_dir_all(path)
                .map_err(|e| format!("Could not create mod directory {}: {e}", path.display()))
        }
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => Ok(()),
        Err(error) => Err(format!(
            "Could not inspect mod directory {}: {error}",
            path.display()
        )),
    }
}

fn path_entry_exists(path: &Path) -> Result<bool, String> {
    match fs::symlink_metadata(path) {
        Ok(_) => Ok(true),
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => Ok(false),
        Err(error) => Err(format!(
            "Could not inspect mod path {}: {error}",
            path.display()
        )),
    }
}

fn validate_regular_mod_file(path: &Path, filename: &str) -> Result<(), String> {
    let metadata =
        fs::symlink_metadata(path).map_err(|e| format!("Could not inspect mod {filename}: {e}"))?;
    if metadata.file_type().is_symlink() || !metadata.is_file() {
        return Err(format!("Mod {filename} is not a regular file."));
    }
    Ok(())
}

pub fn install_mod(
    game_dir: &str,
    url: &str,
    filename: &str,
    expected_sha1: Option<&str>,
    expected_sha512: Option<&str>,
) -> Result<String, String> {
    if !valid_mod_filename(filename) {
        return Err("Mod filename must be a plain .jar filename with no path separators.".into());
    }
    let game = Path::new(game_dir);
    paths::ensure_directory(game)?;
    let destination_dir = game.join("mods");
    let disabled_dir = game.join("disabled_mods");
    validate_mod_directory(&destination_dir, false)?;
    validate_mod_directory(&disabled_dir, false)?;
    if path_entry_exists(&disabled_dir.join(filename))? {
        return Err(format!(
            "A disabled mod named {filename} is already installed; enable or remove it before installing another copy."
        ));
    }
    let response = download_https(url, true)?;
    if let Some(expected_sha1) = expected_sha1 {
        verify_mod_sha1(&response.bytes, expected_sha1)
            .map_err(|error| format!("{error} ({filename})."))?;
    }
    if let Some(expected_sha512) = expected_sha512 {
        verify_mod_sha512(&response.bytes, expected_sha512)
            .map_err(|error| format!("{error} ({filename})."))?;
    }
    zip::ZipArchive::new(Cursor::new(&response.bytes))
        .map_err(|_| "The downloaded mod file is not a valid JAR/ZIP archive.".to_string())?;
    validate_mod_directory(&destination_dir, true)?;
    let destination = destination_dir.join(filename);
    write_download(&destination, &response)?;
    Ok(destination.to_string_lossy().into_owned())
}

fn verify_mod_sha1(bytes: &[u8], expected: &str) -> Result<(), String> {
    if expected.len() != 40
        || !expected
            .chars()
            .all(|character| character.is_ascii_hexdigit())
    {
        return Err("The mod provider returned an invalid SHA-1 checksum".into());
    }
    let actual = format!("{:x}", Sha1::digest(bytes));
    if !actual.eq_ignore_ascii_case(expected) {
        return Err("Downloaded mod failed SHA-1 validation".into());
    }
    Ok(())
}

fn verify_mod_sha512(bytes: &[u8], expected: &str) -> Result<(), String> {
    if expected.len() != 128
        || !expected
            .chars()
            .all(|character| character.is_ascii_hexdigit())
    {
        return Err("The mod provider returned an invalid SHA-512 checksum".into());
    }
    let digest = <Sha512 as Sha2Digest>::digest(bytes);
    let actual = digest
        .iter()
        .map(|byte| format!("{byte:02x}"))
        .collect::<String>();
    if !actual.eq_ignore_ascii_case(expected) {
        return Err("Downloaded mod failed SHA-512 validation".into());
    }
    Ok(())
}

// [ADDED] Validate dropped JARs and copy them without overwriting existing mods.
pub fn install_local_mods(game_dir: &str, source_paths: &[String]) -> Result<Vec<String>, String> {
    let game = Path::new(game_dir);
    paths::ensure_directory(game)?;
    let destination_dir = game.join("mods");
    let disabled_dir = game.join("disabled_mods");
    validate_mod_directory(&destination_dir, false)?;
    validate_mod_directory(&disabled_dir, false)?;
    if source_paths.is_empty() {
        return Err("Drop one or more .jar files or a folder containing mod JARs.".into());
    }

    let mut candidates = Vec::new();
    for source in source_paths {
        let path = Path::new(source);
        let metadata = fs::symlink_metadata(path)
            .map_err(|e| format!("Could not inspect dropped path {}: {e}", path.display()))?;
        if metadata.file_type().is_symlink() {
            return Err(format!(
                "Symbolic links are not accepted as mod sources: {}",
                path.display()
            ));
        }
        if metadata.is_dir() {
            collect_local_mod_jars(path, &mut candidates)?;
        } else if metadata.is_file()
            && path
                .extension()
                .is_some_and(|extension| extension.eq_ignore_ascii_case("jar"))
        {
            candidates.push(path.to_path_buf());
        } else {
            return Err(format!(
                "Dropped file is not a .jar mod: {}",
                path.display()
            ));
        }
        if candidates.len() > MAX_LOCAL_MODS {
            return Err(format!(
                "A maximum of {MAX_LOCAL_MODS} mod files can be installed at once."
            ));
        }
    }

    let mut unique_candidates = Vec::new();
    let mut seen_sources = HashSet::new();
    for candidate in candidates {
        let canonical = fs::canonicalize(&candidate)
            .map_err(|e| format!("Could not resolve mod source {}: {e}", candidate.display()))?;
        if seen_sources.insert(canonical.clone()) {
            unique_candidates.push(canonical);
        }
    }
    if unique_candidates.is_empty() {
        return Err("No .jar files were found in the dropped folder.".into());
    }

    let destination_dir = PathBuf::from(game_dir).join("mods");
    let mut names = HashSet::new();
    let mut filenames = Vec::with_capacity(unique_candidates.len());
    let mut total_size = 0u64;
    for source in &unique_candidates {
        let filename = source
            .file_name()
            .and_then(|name| name.to_str())
            .ok_or_else(|| format!("Mod filename is not valid Unicode: {}", source.display()))?;
        if !valid_mod_filename(filename) {
            return Err(format!(
                "Mod filename is not a safe .jar filename: {filename}"
            ));
        }
        if !names.insert(filename.to_ascii_lowercase()) {
            return Err(format!(
                "More than one dropped mod has the filename {filename}."
            ));
        }

        let metadata = fs::metadata(source)
            .map_err(|e| format!("Could not inspect mod file {}: {e}", source.display()))?;
        if metadata.len() > MAX_FILE_SIZE {
            return Err(format!("{filename} exceeds the 512 MiB safety limit."));
        }
        total_size = total_size
            .checked_add(metadata.len())
            .ok_or_else(|| "Total mod file size is too large.".to_string())?;
        if total_size > MAX_LOCAL_MOD_TOTAL_SIZE {
            return Err("Dropped mod files exceed the 2 GiB total safety limit.".into());
        }
        let file = fs::File::open(source)
            .map_err(|e| format!("Could not open mod file {}: {e}", source.display()))?;
        zip::ZipArchive::new(file)
            .map_err(|_| format!("{filename} is not a valid JAR/ZIP archive."))?;
        if path_entry_exists(&destination_dir.join(filename))? {
            return Err(format!(
                "A mod named {filename} is already installed; it was not overwritten."
            ));
        }
        if path_entry_exists(&disabled_dir.join(filename))? {
            return Err(format!(
                "A disabled mod named {filename} is already installed; enable or remove it before adding another copy."
            ));
        }
        filenames.push(filename.to_string());
    }

    validate_mod_directory(&destination_dir, true)?;
    let mut installed_paths = Vec::new();
    for (source_path, filename) in unique_candidates.iter().zip(&filenames) {
        let destination = destination_dir.join(filename);
        let mut source = match fs::File::open(source_path) {
            Ok(source) => source,
            Err(error) => {
                for installed in installed_paths {
                    let _ = fs::remove_file(installed);
                }
                return Err(format!("Could not read {}: {error}", source_path.display()));
            }
        };
        let mut target = match fs::OpenOptions::new()
            .write(true)
            .create_new(true)
            .open(&destination)
        {
            Ok(target) => target,
            Err(error) => {
                for installed in installed_paths {
                    let _ = fs::remove_file(installed);
                }
                return Err(format!(
                    "Could not create {}: {error}",
                    destination.display()
                ));
            }
        };
        let result = (|| {
            let copied = std::io::copy(&mut source, &mut target)
                .map_err(|e| format!("Could not copy {filename}: {e}"))?;
            target
                .flush()
                .map_err(|e| format!("Could not finish copying {filename}: {e}"))?;
            if copied
                != fs::metadata(source_path)
                    .map_err(|e| format!("Could not verify {}: {e}", source_path.display()))?
                    .len()
            {
                return Err(format!("The copy of {filename} was incomplete."));
            }
            Ok(())
        })();
        if let Err(error) = result {
            drop(target);
            let _ = fs::remove_file(&destination);
            for installed in installed_paths {
                let _ = fs::remove_file(installed);
            }
            return Err(error);
        }
        installed_paths.push(destination);
    }

    Ok(filenames)
}

fn collect_local_mod_jars(directory: &Path, candidates: &mut Vec<PathBuf>) -> Result<(), String> {
    for entry in fs::read_dir(directory)
        .map_err(|e| format!("Could not read dropped folder {}: {e}", directory.display()))?
    {
        let entry = entry.map_err(|e| format!("Could not inspect dropped folder entry: {e}"))?;
        let path = entry.path();
        let metadata = fs::symlink_metadata(&path)
            .map_err(|e| format!("Could not inspect dropped path {}: {e}", path.display()))?;
        if metadata.file_type().is_symlink() {
            continue;
        }
        if metadata.is_dir() {
            collect_local_mod_jars(&path, candidates)?;
        } else if metadata.is_file()
            && path
                .extension()
                .is_some_and(|extension| extension.eq_ignore_ascii_case("jar"))
        {
            candidates.push(path);
            if candidates.len() > MAX_LOCAL_MODS {
                return Err(format!(
                    "A maximum of {MAX_LOCAL_MODS} mod files can be installed at once."
                ));
            }
        }
    }
    Ok(())
}

pub fn download_texture_pack(game_dir: &str, url: &str) -> Result<String, String> {
    if !Path::new(game_dir).is_dir() {
        return Err("Game directory does not exist or is not a directory.".into());
    }
    let response = download_https(url, false)?;
    let filename = response
        .filename
        .as_deref()
        .ok_or_else(|| "Texture pack URL did not provide a safe filename.".to_string())?
        .to_string();
    if !filename.to_ascii_lowercase().ends_with(".zip") || !valid_filename(&filename) {
        return Err("Texture pack URL must resolve to a safe .zip filename.".into());
    }
    let destination_dir = PathBuf::from(game_dir).join("resourcepacks");
    paths::ensure_directory(&destination_dir)?;
    let destination = destination_dir.join(filename);
    write_download(&destination, &response)?;
    if let Err(error) = texture::validate(&destination.to_string_lossy()) {
        let _ = fs::remove_file(&destination);
        return Err(format!(
            "Downloaded file is not a valid Minecraft texture pack: {error}"
        ));
    }
    Ok(destination.to_string_lossy().into_owned())
}

struct Downloaded {
    bytes: Vec<u8>,
    filename: Option<String>,
}

fn download_https(url: &str, mod_hosts_only: bool) -> Result<Downloaded, String> {
    let parsed = reqwest::Url::parse(url).map_err(|_| "Invalid download URL.".to_string())?;
    validate_download_url(&parsed, mod_hosts_only)?;
    let initial_filename = filename_from_url(&parsed);
    let transfer = download_manager::download_with_url_scoped(
        url,
        initial_filename.as_deref().unwrap_or("Download"),
        MAX_FILE_SIZE,
        if mod_hosts_only {
            "mod"
        } else {
            "texture-pack"
        },
        move |current| validate_download_url(current, mod_hosts_only),
    )?;
    let filename = reqwest::Url::parse(&transfer.final_url)
        .ok()
        .and_then(|final_url| filename_from_url(&final_url))
        .or(initial_filename);
    Ok(Downloaded {
        bytes: transfer.bytes,
        filename,
    })
}

fn validate_download_url(url: &reqwest::Url, mod_hosts_only: bool) -> Result<(), String> {
    if url.scheme() != "https"
        || url.host_str().is_none()
        || !url.username().is_empty()
        || url.password().is_some()
    {
        return Err("Downloads require a public HTTPS URL without embedded credentials.".into());
    }
    let host = url
        .host_str()
        .unwrap_or_default()
        .trim_end_matches('.')
        .to_ascii_lowercase();
    if host == "localhost" || host.ends_with(".localhost") || host.ends_with(".local") {
        return Err("Local-network download URLs are not accepted.".into());
    }
    if let Ok(ip) = host.parse::<IpAddr>() {
        let private = match ip {
            IpAddr::V4(ip) => {
                ip.is_private() || ip.is_loopback() || ip.is_link_local() || ip.is_unspecified()
            }
            IpAddr::V6(ip) => {
                ip.is_loopback()
                    || ip.is_unique_local()
                    || ip.is_unicast_link_local()
                    || ip.is_unspecified()
            }
        };
        if private {
            return Err("Private-network download URLs are not accepted.".into());
        }
    }
    if mod_hosts_only && !MOD_HOSTS.contains(&host.as_str()) {
        return Err("Mods may only be downloaded from cdn.modrinth.com, edge.forgecdn.net, or mediafilez.forgecdn.net.".into());
    }
    Ok(())
}

fn filename_from_url(url: &reqwest::Url) -> Option<String> {
    url.path_segments()?
        .filter(|segment| !segment.is_empty())
        .last()
        .map(|segment| segment.to_string())
}

fn valid_mod_filename(filename: &str) -> bool {
    valid_filename(filename)
        && filename.to_ascii_lowercase().ends_with(".jar")
        && filename
            .chars()
            .all(|c| !c.is_control() && !"<>\"|?*".contains(c))
}

fn valid_filename(filename: &str) -> bool {
    !filename.is_empty()
        && filename != "."
        && filename != ".."
        && !filename.contains(['/', '\\', ':', '\0'])
        && Path::new(filename).file_name().and_then(|n| n.to_str()) == Some(filename)
}

fn write_download(destination: &Path, download: &Downloaded) -> Result<(), String> {
    paths::atomic_write(destination, &download.bytes)
}

#[cfg(test)]
mod tests {
    use super::{
        ensure_mod_directory, install_local_mods, list_installed_mods, set_mod_enabled,
        uninstall_mod, verify_mod_sha1, verify_mod_sha512, Sha1, Sha512,
    };
    use sha1::Digest;
    use sha2::Digest as Sha2Digest;
    use std::{fs, io::Write, time::SystemTime};

    #[test]
    fn verifies_modrinth_sha1_and_rejects_mismatches() {
        let bytes = b"example mod bytes";
        let expected = format!("{:x}", Sha1::digest(bytes));
        assert!(verify_mod_sha1(bytes, &expected).is_ok());
        assert!(verify_mod_sha1(bytes, &"0".repeat(40)).is_err());
    }

    #[test]
    fn verifies_modrinth_sha512_and_rejects_mismatches() {
        let bytes = b"example mod bytes";
        let digest = <Sha512 as Sha2Digest>::digest(bytes);
        let expected = digest
            .iter()
            .map(|byte| format!("{byte:02x}"))
            .collect::<String>();
        assert!(verify_mod_sha512(bytes, &expected).is_ok());
        assert!(verify_mod_sha512(bytes, &"0".repeat(128)).is_err());
    }

    #[test]
    fn creates_mod_directory_when_open_folder_is_requested() {
        let nonce = SystemTime::now()
            .duration_since(SystemTime::UNIX_EPOCH)
            .expect("system clock should be after Unix epoch")
            .as_nanos();
        let game = std::env::temp_dir().join(format!(
            "tan-launcher-open-mod-folder-test-{}-{nonce}",
            std::process::id()
        ));
        let game_dir = game.to_str().expect("game path is valid Unicode");

        let result = ensure_mod_directory(game_dir);
        let mods_dir = game.join("mods");
        let created = mods_dir.is_dir();
        let game_created = game.is_dir();
        let _ = fs::remove_dir_all(&game);

        assert!(result.expect("create mods folder").ends_with("mods"));
        assert!(game_created);
        assert!(created);
    }

    #[test]
    fn lists_no_mods_for_a_not_yet_created_instance() {
        let nonce = SystemTime::now()
            .duration_since(SystemTime::UNIX_EPOCH)
            .expect("system clock should be after Unix epoch")
            .as_nanos();
        let game = std::env::temp_dir().join(format!(
            "tan-launcher-empty-instance-test-{}-{nonce}",
            std::process::id()
        ));
        let game_dir = game.to_str().expect("game path is valid Unicode");

        let listed = list_installed_mods(game_dir).expect("missing instance starts with no mods");

        assert!(listed.is_empty());
        assert!(!game.exists());
    }

    #[test]
    fn installs_jars_from_a_dropped_folder_without_overwriting_existing_mods() {
        let nonce = SystemTime::now()
            .duration_since(SystemTime::UNIX_EPOCH)
            .expect("system clock should be after Unix epoch")
            .as_nanos();
        let root = std::env::temp_dir().join(format!(
            "tan-launcher-mod-drop-test-{}-{nonce}",
            std::process::id()
        ));
        let source = root.join("source");
        let game = root.join("game");
        fs::create_dir_all(&source).expect("create source folder");
        fs::create_dir_all(&game).expect("create game folder");

        let mut archive = zip::ZipWriter::new(std::io::Cursor::new(Vec::new()));
        archive
            .start_file("fabric.mod.json", zip::write::SimpleFileOptions::default())
            .expect("add mod metadata");
        archive
            .write_all(b"{\"id\":\"test\"}")
            .expect("write mod metadata");
        let bytes = archive.finish().expect("finish JAR archive").into_inner();
        fs::write(source.join("example.jar"), &bytes).expect("write source mod");

        let game_dir = game.to_str().expect("game path is valid Unicode");
        let source_dir = source.to_str().expect("source path is valid Unicode");
        let installed = install_local_mods(game_dir, &[source_dir.to_string()]);
        let copied = fs::read(game.join("mods").join("example.jar")).ok();
        let duplicate = install_local_mods(game_dir, &[source_dir.to_string()]);
        let disabled = set_mod_enabled(game_dir, "example.jar", false);
        let disabled_listing = list_installed_mods(game_dir);
        let active_copy_after_disable = game.join("mods").join("example.jar").exists();
        let enabled = set_mod_enabled(game_dir, "example.jar", true);
        let enabled_listing = list_installed_mods(game_dir);
        let _ = fs::remove_dir_all(&root);

        assert_eq!(installed.expect("install valid mod"), vec!["example.jar"]);
        assert_eq!(copied, Some(bytes));
        assert!(duplicate
            .expect_err("duplicate mod must not overwrite")
            .contains("was not overwritten"));
        disabled.expect("disable installed mod");
        assert_eq!(
            disabled_listing
                .expect("list disabled mod")
                .iter()
                .map(|item| (item.file_name.as_str(), item.enabled))
                .collect::<Vec<_>>(),
            vec![("example.jar", false)]
        );
        assert!(!active_copy_after_disable);
        enabled.expect("re-enable installed mod");
        assert_eq!(
            enabled_listing
                .expect("list enabled mod")
                .iter()
                .map(|item| (item.file_name.as_str(), item.enabled))
                .collect::<Vec<_>>(),
            vec![("example.jar", true)]
        );
    }

    #[test]
    fn uninstalls_only_the_named_mod_from_enabled_or_disabled_folder() {
        let nonce = SystemTime::now()
            .duration_since(SystemTime::UNIX_EPOCH)
            .expect("system clock should be after Unix epoch")
            .as_nanos();
        let root = std::env::temp_dir().join(format!(
            "tan-launcher-mod-uninstall-test-{}-{nonce}",
            std::process::id()
        ));
        let game = root.join("game");
        let active_dir = game.join("mods");
        let disabled_dir = game.join("disabled_mods");
        fs::create_dir_all(&active_dir).expect("create active mods folder");
        fs::create_dir_all(&disabled_dir).expect("create disabled mods folder");
        fs::write(active_dir.join("active+[release].jar"), b"active").expect("write active mod");
        fs::write(disabled_dir.join("disabled.jar"), b"disabled").expect("write disabled mod");
        fs::write(root.join("keep.txt"), b"keep").expect("write unrelated file");

        let game_dir = game.to_str().expect("game path is valid Unicode");
        let active_result = uninstall_mod(game_dir, "active+[release].jar");
        let disabled_result = uninstall_mod(game_dir, "disabled.jar");
        let invalid_path = uninstall_mod(game_dir, "..\\keep.txt.jar");
        let active_remains = active_dir.join("active+[release].jar").exists();
        let disabled_remains = disabled_dir.join("disabled.jar").exists();
        let unrelated_remains = root.join("keep.txt").exists();
        let _ = fs::remove_dir_all(&root);

        active_result.expect("uninstall active mod");
        disabled_result.expect("uninstall disabled mod");
        assert!(invalid_path.is_err());
        assert!(!active_remains);
        assert!(!disabled_remains);
        assert!(unrelated_remains);
    }
}
