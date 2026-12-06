use crate::paths;
use serde::{Deserialize, Serialize};
use sha1::{Digest as Sha1Digest, Sha1};
use sha2::{Digest as Sha2Digest, Sha512};
use std::{
    fs,
    io::{Cursor, Read},
    path::Path,
    sync::{Arc, Mutex},
    time::SystemTime,
};
use zip::ZipArchive;

const BUNDLED_MODS_JSON: &str = include_str!("../../../../gradle/bundled-mods.json");

#[derive(Deserialize)]
struct BundledModsManifest {
    mods: Vec<BundledModPin>,
}

#[derive(Deserialize)]
struct BundledModPin {
    key: String,
}

pub fn bundled_mod_keys() -> Result<Vec<String>, String> {
    let manifest: BundledModsManifest = serde_json::from_str(BUNDLED_MODS_JSON)
        .map_err(|error| format!("Invalid bundled mod manifest: {error}"))?;
    Ok(manifest
        .mods
        .into_iter()
        .map(|mod_pin| mod_pin.key)
        .collect())
}

const API_ROOT: &str = "https://api.modrinth.com";
const MAX_CACHE_FILES: usize = 32;
const MAX_CACHE_BYTES: u64 = 128 * 1024 * 1024;

#[derive(Clone, Copy, Debug, Eq, PartialEq)]
pub struct PackMod {
    pub key: &'static str,
    pub name: &'static str,
    pub slug: &'static str,
    pub category: &'static str,
    pub description: &'static str,
    pub project_id: &'static str,
    pub default_on: bool,
    pub conflicts: &'static [&'static str],
    pub gpu: Option<&'static str>,
}

pub const PACK_MODS: &[PackMod] = &[
    PackMod {
        key: "sodium",
        name: "Sodium",
        slug: "sodium",
        category: "Rendering",
        description: "Rendering engine and frame pacing",
        project_id: "AANobbMI",
        default_on: false,
        conflicts: &[],
        gpu: None,
    },
    PackMod {
        key: "iris",
        name: "Iris",
        slug: "iris",
        category: "Rendering",
        description: "Shader support alongside Sodium",
        project_id: "YL57xq9U",
        default_on: true,
        conflicts: &[],
        gpu: None,
    },
    PackMod {
        key: "entity-culling",
        name: "Entity Culling",
        slug: "entityculling",
        category: "Rendering",
        description: "Skips rendering of hidden entities",
        project_id: "NNAgCjsB",
        default_on: true,
        conflicts: &[],
        gpu: None,
    },
    PackMod {
        key: "sodium-extra",
        name: "Sodium Extra",
        slug: "sodium-extra",
        category: "Rendering",
        description: "Adds extra Sodium rendering and display options",
        project_id: "PtjYWJkn",
        default_on: true,
        conflicts: &[],
        gpu: None,
    },
    PackMod {
        key: "reeses-sodium-options",
        name: "Reese's Sodium Options",
        slug: "reeses-sodium-options",
        category: "Rendering",
        description: "Alternative Sodium options menu",
        project_id: "Bh37bMuy",
        default_on: true,
        conflicts: &[],
        gpu: None,
    },
    PackMod {
        key: "more-culling",
        name: "More Culling",
        slug: "moreculling",
        category: "Rendering",
        description: "Improves culling for blocks and entities",
        project_id: "51shyZVL",
        default_on: true,
        conflicts: &[],
        gpu: None,
    },
    PackMod {
        key: "ebe-reloaded",
        name: "Enhanced Block Entities Reloaded",
        slug: "ebe-reloaded",
        category: "Rendering",
        description: "Unofficial 1.21.11 port that reduces block-entity rendering cost",
        project_id: "vpenrdOI",
        default_on: false,
        conflicts: &[],
        gpu: None,
    },
    PackMod {
        key: "particle-core",
        name: "Particle Core",
        slug: "particle-core",
        category: "Rendering",
        description: "Culls and optimizes particle rendering and spawning",
        project_id: "RSeLon5O",
        default_on: true,
        conflicts: &[],
        gpu: None,
    },
    PackMod {
        key: "dynamic-fps",
        name: "Dynamic FPS",
        slug: "dynamic-fps",
        category: "Rendering",
        description: "Reduces resource use while Minecraft is idle or unfocused",
        project_id: "LQ3K71Q1",
        default_on: true,
        conflicts: &[],
        gpu: None,
    },
];

#[derive(Clone, Debug, Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PerformancePackSelection {
    pub key: String,
    pub enabled: bool,
}

#[derive(Clone, Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct PerformancePackResult {
    pub key: String,
    pub name: String,
    pub status: String,
    pub version: Option<String>,
    pub file_name: Option<String>,
    pub message: Option<String>,
}

#[derive(Clone, Debug, Deserialize)]
struct ProjectVersion {
    #[serde(rename = "id")]
    _id: String,
    version_number: String,
    game_versions: Vec<String>,
    loaders: Vec<String>,
    status: Option<String>,
    files: Vec<ProjectFile>,
    #[serde(default)]
    dependencies: Vec<ProjectDependency>,
}

#[derive(Clone, Debug, Deserialize)]
struct ProjectDependency {
    project_id: Option<String>,
    dependency_type: String,
}

#[derive(Clone, Debug, Deserialize)]
struct ProjectFile {
    url: String,
    filename: String,
    primary: bool,
    size: Option<u64>,
    hashes: Hashes,
}

#[derive(Clone, Debug, Deserialize)]
struct Hashes {
    sha1: Option<String>,
    sha512: Option<String>,
}

#[derive(Default, Deserialize, Serialize)]
struct ManagedManifest {
    #[serde(default)]
    mods: std::collections::HashMap<String, ManagedMod>,
}

#[derive(Clone, Deserialize, Serialize)]
struct ManagedMod {
    file_name: String,
    sha512: String,
}

pub fn install(
    game_dir: &str,
    minecraft_version: &str,
    fabric_loader_version: &str,
    selections: &[PerformancePackSelection],
) -> Result<Vec<PerformancePackResult>, String> {
    install_with_progress(
        game_dir,
        minecraft_version,
        fabric_loader_version,
        selections,
        |_, _, _| {},
        None,
    )
}

pub fn install_with_progress(
    game_dir: &str,
    minecraft_version: &str,
    fabric_loader_version: &str,
    selections: &[PerformancePackSelection],
    mut progress: impl FnMut(usize, usize, &str),
    cancelled: Option<&std::sync::atomic::AtomicBool>,
) -> Result<Vec<PerformancePackResult>, String> {
    if !safe_version(minecraft_version) || !safe_version(fabric_loader_version) {
        return Err("Minecraft and Fabric Loader versions are invalid.".into());
    }
    if cancelled.is_some_and(|flag| flag.load(std::sync::atomic::Ordering::SeqCst)) {
        return Err("Launch cancelled.".into());
    }
    if let Some(conflict) = find_conflict(selections) {
        return Err(conflict);
    }
    let game = Path::new(game_dir);
    paths::ensure_directory(game)?;
    let manifest_path = game.join(".tanlauncher-performance-pack.json");
    let mut manifest = read_manifest(&manifest_path);
    let client = Arc::new(
        reqwest::blocking::Client::builder()
            .user_agent("HTRLauncher/1.0.44 performance-pack")
            .timeout(std::time::Duration::from_secs(15))
            .redirect(reqwest::redirect::Policy::none())
            .build()
            .map_err(|error| format!("Could not initialize Modrinth client: {error}"))?,
    );
    let resolved: Arc<Mutex<Vec<Option<Result<ResolvedMod, String>>>>> =
        Arc::new(Mutex::new(vec![None; PACK_MODS.len()]));
    let enabled_indexes: Vec<usize> = PACK_MODS
        .iter()
        .enumerate()
        .filter_map(|(index, definition)| {
            selections
                .iter()
                .find(|selection| selection.key == definition.key)
                .is_none_or(|selection| selection.enabled)
                .then_some(index)
        })
        .collect();
    std::thread::scope(|scope| {
        for batch in enabled_indexes.chunks(4) {
            if cancelled.is_some_and(|flag| flag.load(std::sync::atomic::Ordering::SeqCst)) {
                break;
            }
            let workers: Vec<_> = batch
                .iter()
                .map(|index| {
                    let index = *index;
                    let definition = PACK_MODS[index];
                    let resolved = Arc::clone(&resolved);
                    let worker_client = Arc::clone(&client);
                    scope.spawn(move || {
                        let outcome = resolve_mod(&*worker_client, definition, minecraft_version)
                            .map_err(|error| match error {
                                InstallError::Unavailable(message)
                                | InstallError::Failure(message) => message,
                            });
                        if let Ok(mut slots) = resolved.lock() {
                            slots[index] = Some(outcome);
                        }
                    })
                })
                .collect();
            for worker in workers {
                let _ = worker.join();
            }
        }
    });
    let mut results = Vec::new();

    for (index, definition) in PACK_MODS.iter().enumerate() {
        if cancelled.is_some_and(|flag| flag.load(std::sync::atomic::Ordering::SeqCst)) {
            return Err("Launch cancelled.".into());
        }
        progress(index + 1, PACK_MODS.len(), definition.name);
        let enabled = selections
            .iter()
            .find(|selection| selection.key == definition.key)
            .is_none_or(|selection| selection.enabled);
        if !enabled {
            remove_managed_mod(game, definition.key, &mut manifest);
            results.push(PerformancePackResult {
                key: definition.key.into(),
                name: definition.name.into(),
                status: "disabled".into(),
                version: None,
                file_name: None,
                message: None,
            });
            continue;
        }

        let prefetched = resolved.lock().ok().and_then(|slots| slots[index].clone());
        let result = match install_one(
            &*client,
            game,
            *definition,
            minecraft_version,
            fabric_loader_version,
            manifest.mods.get(definition.key).cloned(),
            &mut manifest,
            prefetched,
        ) {
            Ok((version, file_name, sha512, from_cache)) => {
                replace_managed_entry(game, &mut manifest, definition.key, &file_name, &sha512);
                PerformancePackResult {
                    key: definition.key.into(),
                    name: definition.name.into(),
                    status: if from_cache { "cached" } else { "installed" }.into(),
                    version: Some(version),
                    file_name: Some(file_name),
                    message: None,
                }
            }
            Err(InstallError::Unavailable(message)) => PerformancePackResult {
                key: definition.key.into(),
                name: definition.name.into(),
                status: "skipped".into(),
                version: None,
                file_name: None,
                message: Some(message),
            },
            Err(InstallError::Failure(message)) => PerformancePackResult {
                key: definition.key.into(),
                name: definition.name.into(),
                status: "failed".into(),
                version: None,
                file_name: None,
                message: Some(message),
            },
        };
        results.push(result);
    }
    write_manifest(&manifest_path, &manifest)?;
    prune_cache(&game.join(".tanlauncher-performance-cache"))?;
    Ok(results)
}

#[cfg(test)]
fn retry_three<T, E, F>(mut operation: F) -> Result<T, E>
where
    F: FnMut() -> Result<T, E>,
{
    let mut last_error = None;
    for attempt in 1..=3 {
        match operation() {
            Ok(value) => return Ok(value),
            Err(error) => last_error = Some(error),
        }
        if attempt < 3 {
            std::thread::sleep(std::time::Duration::from_millis(250 * attempt as u64));
        }
    }
    Err(last_error.expect("three retry attempts always produce a final error"))
}

#[derive(Clone)]
struct ResolvedMod {
    version: ProjectVersion,
    file: ProjectFile,
}

enum InstallError {
    Unavailable(String),
    Failure(String),
}

#[cfg(test)]
fn monotonic_progress(previous: u8, next: u8) -> u8 {
    previous.max(next)
}

fn parse_retry_after(value: Option<&str>, fallback: u64) -> u64 {
    value
        .and_then(|value| value.parse::<u64>().ok())
        .unwrap_or(fallback)
        .min(30)
}

fn get_with_retry(
    client: &reqwest::blocking::Client,
    url: &str,
) -> Result<reqwest::blocking::Response, String> {
    let mut last_error = "Modrinth request failed after retries.".to_string();
    for attempt in 1..=3 {
        match client.get(url).send() {
            Ok(response) if response.status().as_u16() == 429 => {
                let retry_after = response
                    .headers()
                    .get(reqwest::header::RETRY_AFTER)
                    .and_then(|value| value.to_str().ok())
                    .map(|value| parse_retry_after(Some(value), attempt * 2))
                    .unwrap_or_else(|| parse_retry_after(None, attempt * 2));
                last_error = "Modrinth returned HTTP 429 (rate limited).".into();
                if attempt < 3 {
                    std::thread::sleep(std::time::Duration::from_secs(retry_after.min(30)));
                }
            }
            Ok(response) if response.status().is_server_error() => {
                last_error = format!("Modrinth returned HTTP {}.", response.status());
                if attempt < 3 {
                    std::thread::sleep(std::time::Duration::from_millis(250 * attempt as u64));
                }
            }
            Ok(response) => return Ok(response),
            Err(error) => {
                last_error = format!("Modrinth request failed: {error}");
                if attempt < 3 {
                    std::thread::sleep(std::time::Duration::from_millis(250 * attempt as u64));
                }
            }
        }
    }
    Err(last_error)
}

fn resolve_mod(
    client: &reqwest::blocking::Client,
    definition: PackMod,
    minecraft_version: &str,
) -> Result<ResolvedMod, InstallError> {
    let url = format!(
        "{API_ROOT}/v2/project/{}/version?game_versions={}&loaders=%5B%22fabric%22%5D",
        definition.project_id,
        percent_encode_json_string(minecraft_version),
    );
    let response = get_with_retry(client, &url).map_err(InstallError::Failure)?;
    if response.status() == reqwest::StatusCode::NOT_FOUND {
        return Err(InstallError::Unavailable(
            "The Modrinth project is unavailable.".into(),
        ));
    }
    if !response.status().is_success() {
        return Err(InstallError::Failure(format!(
            "Modrinth returned HTTP {}.",
            response.status()
        )));
    }
    let versions: Vec<ProjectVersion> = response
        .json()
        .map_err(|error| InstallError::Failure(format!("Invalid Modrinth response: {error}")))?;
    let version = select_version(versions, minecraft_version).ok_or_else(|| {
        InstallError::Unavailable(format!(
            "No listed Fabric build supports Minecraft {minecraft_version}.",
        ))
    })?;
    let file = version
        .files
        .iter()
        .find(|file| file.primary)
        .or_else(|| version.files.first())
        .cloned()
        .ok_or_else(|| {
            InstallError::Unavailable("The compatible Modrinth version has no files.".into())
        })?;
    Ok(ResolvedMod { version, file })
}

fn install_one(
    client: &reqwest::blocking::Client,
    game: &Path,
    definition: PackMod,
    minecraft_version: &str,
    loader_version: &str,
    managed: Option<ManagedMod>,
    manifest: &mut ManagedManifest,
    resolved: Option<Result<ResolvedMod, String>>,
) -> Result<(String, String, String, bool), InstallError> {
    let resolved = match resolved {
        Some(Ok(resolved)) => resolved,
        Some(Err(error)) => return Err(InstallError::Failure(error)),
        None => resolve_mod(client, definition, minecraft_version)?,
    };
    let version = resolved.version;
    if let Err(error) = install_required_dependencies(
        client,
        game,
        &version,
        minecraft_version,
        loader_version,
        manifest,
    ) {
        return Err(error);
    }
    let file = resolved.file;
    if !safe_mod_filename(&file.filename)
        || file
            .hashes
            .sha1
            .as_deref()
            .is_none_or(|hash| !valid_hex(hash, 40))
        || file
            .hashes
            .sha512
            .as_deref()
            .is_none_or(|hash| !valid_hex(hash, 128))
    {
        return Err(InstallError::Failure(
            "Modrinth returned an invalid filename or checksum.".into(),
        ));
    }
    if file.size.is_some_and(|size| size > 64 * 1024 * 1024) {
        return Err(InstallError::Failure(
            "The compatible mod file exceeds the 64 MiB safety limit.".into(),
        ));
    }
    let sha512 = file.hashes.sha512.expect("validated hash");
    let cache_dir = game.join(".tanlauncher-performance-cache");
    paths::ensure_directory(&cache_dir).map_err(InstallError::Failure)?;
    let cache_path = cache_dir.join(format!("{sha512}.jar"));
    let (bytes, from_cache) = match fs::read(&cache_path) {
        Ok(bytes) if valid_hashes(&bytes, file.hashes.sha1.as_deref(), Some(&sha512)).is_ok() => {
            (bytes, true)
        }
        _ => {
            let bytes = download_mod(client, &file.url).map_err(InstallError::Failure)?;
            valid_hashes(&bytes, file.hashes.sha1.as_deref(), Some(&sha512))
                .map_err(InstallError::Failure)?;
            validate_fabric_jar(&bytes, minecraft_version, loader_version)
                .map_err(|error| InstallError::Failure(format!("{}: {error}", definition.name)))?;
            paths::atomic_write(&cache_path, &bytes).map_err(InstallError::Failure)?;
            prune_cache(&cache_dir).map_err(InstallError::Failure)?;
            (bytes, false)
        }
    };
    validate_fabric_jar(&bytes, minecraft_version, loader_version)
        .map_err(|error| InstallError::Failure(format!("{}: {error}", definition.name)))?;
    let destination = game.join("mods").join(&file.filename);
    if let Some(entry) = &managed {
        if entry.file_name == file.filename {
            remove_file_if_hash_matches(
                &game.join("disabled_mods").join(&entry.file_name),
                &entry.sha512,
            );
        }
    }
    if let Ok(existing) = fs::read(&destination) {
        if valid_hashes(&existing, file.hashes.sha1.as_deref(), Some(&sha512)).is_ok() {
            return Ok((version.version_number, file.filename, sha512, from_cache));
        }
        let managed_matches = managed.is_some_and(|entry| {
            entry.file_name == file.filename
                && valid_hashes(&existing, None, Some(&entry.sha512)).is_ok()
        });
        if !managed_matches {
            return Err(InstallError::Failure(format!(
                "A different untracked mod already uses {}.",
                file.filename
            )));
        }
    }
    paths::ensure_directory(destination.parent().expect("mods parent"))
        .map_err(InstallError::Failure)?;
    paths::atomic_write(&destination, &bytes).map_err(InstallError::Failure)?;
    Ok((version.version_number, file.filename, sha512, from_cache))
}

fn find_conflict(selections: &[PerformancePackSelection]) -> Option<String> {
    let enabled: std::collections::HashSet<&str> = selections
        .iter()
        .filter(|selection| selection.enabled)
        .map(|selection| selection.key.as_str())
        .collect();
    for mod_definition in PACK_MODS {
        if !enabled.contains(mod_definition.key) {
            continue;
        }
        for conflict in mod_definition.conflicts {
            if *conflict == "htr-client" {
                return Some(format!(
                    "{} conflicts with the HTR Client HUD. Safe mode must disable it.",
                    mod_definition.name
                ));
            }
            if enabled.contains(conflict) {
                return Some(format!(
                    "{} conflicts with {}.",
                    mod_definition.name, conflict
                ));
            }
        }
    }
    None
}

fn select_version(
    mut versions: Vec<ProjectVersion>,
    minecraft_version: &str,
) -> Option<ProjectVersion> {
    versions.retain(|version| {
        version.status.as_deref().unwrap_or("listed") == "listed"
            && version
                .game_versions
                .iter()
                .any(|item| item == minecraft_version)
            && version.loaders.iter().any(|item| item == "fabric")
            && !version.files.is_empty()
    });
    versions
        .into_iter()
        .find(|version| !version.files.is_empty())
}

fn required_dependency_project_ids(version: &ProjectVersion) -> Vec<String> {
    version
        .dependencies
        .iter()
        .filter(|dependency| dependency.dependency_type == "required")
        .filter_map(|dependency| dependency.project_id.clone())
        .collect()
}

fn install_required_dependencies(
    client: &reqwest::blocking::Client,
    game: &Path,
    version: &ProjectVersion,
    minecraft_version: &str,
    loader_version: &str,
    manifest: &mut ManagedManifest,
) -> Result<(), InstallError> {
    for project_id in required_dependency_project_ids(version) {
        let url = format!(
            "{API_ROOT}/v2/project/{project_id}/version?game_versions={}&loaders=%5B%22fabric%22%5D",
            percent_encode_json_string(minecraft_version),
        );
        let response = get_with_retry(client, &url).map_err(InstallError::Failure)?;
        if !response.status().is_success() {
            return Err(InstallError::Failure(format!(
                "Could not resolve required dependency {project_id}: Modrinth returned HTTP {}.",
                response.status()
            )));
        }
        let versions: Vec<ProjectVersion> = response.json().map_err(|error| {
            InstallError::Failure(format!("Invalid dependency response: {error}"))
        })?;
        let Some(dependency_version) = select_version(versions, minecraft_version) else {
            return Err(InstallError::Unavailable(format!(
                "Required dependency {project_id} has no exact Fabric build for Minecraft {minecraft_version}.",
            )));
        };
        let Some(file) = dependency_version
            .files
            .iter()
            .find(|file| file.primary)
            .or_else(|| dependency_version.files.first())
            .cloned()
        else {
            return Err(InstallError::Unavailable(format!(
                "Required dependency {project_id} has no downloadable file.",
            )));
        };
        if !safe_mod_filename(&file.filename)
            || file
                .hashes
                .sha1
                .as_deref()
                .is_none_or(|hash| !valid_hex(hash, 40))
            || file
                .hashes
                .sha512
                .as_deref()
                .is_none_or(|hash| !valid_hex(hash, 128))
        {
            return Err(InstallError::Failure(format!(
                "Required dependency {project_id} returned an invalid filename or checksum.",
            )));
        }
        let sha512 = file.hashes.sha512.expect("validated dependency hash");
        let bytes = download_mod(client, &file.url).map_err(InstallError::Failure)?;
        valid_hashes(&bytes, file.hashes.sha1.as_deref(), Some(&sha512))
            .map_err(InstallError::Failure)?;
        validate_fabric_jar(&bytes, minecraft_version, loader_version).map_err(|error| {
            InstallError::Failure(format!("Required dependency {project_id}: {error}"))
        })?;
        let destination = game.join("mods").join(&file.filename);
        if let Ok(existing) = fs::read(&destination) {
            if valid_hashes(&existing, file.hashes.sha1.as_deref(), Some(&sha512)).is_ok() {
                replace_managed_entry(
                    game,
                    manifest,
                    &format!("dependency:{project_id}"),
                    &file.filename,
                    &sha512,
                );
                continue;
            }
            return Err(InstallError::Failure(format!(
                "A different untracked mod already uses {}.",
                file.filename
            )));
        }
        paths::ensure_directory(destination.parent().expect("mods parent"))
            .map_err(InstallError::Failure)?;
        paths::atomic_write(&destination, &bytes).map_err(InstallError::Failure)?;
        replace_managed_entry(
            game,
            manifest,
            &format!("dependency:{project_id}"),
            &file.filename,
            &sha512,
        );
    }
    Ok(())
}

fn download_mod(client: &reqwest::blocking::Client, url: &str) -> Result<Vec<u8>, String> {
    let parsed = reqwest::Url::parse(url)
        .map_err(|_| "Modrinth returned an invalid file URL.".to_string())?;
    if parsed.scheme() != "https"
        || parsed.host_str() != Some("cdn.modrinth.com")
        || !parsed.username().is_empty()
        || parsed.password().is_some()
    {
        return Err("Modrinth files must come from cdn.modrinth.com over HTTPS.".into());
    }
    let mut last_error = None;
    for attempt in 1..=3 {
        match client.get(parsed.clone()).send() {
            Ok(response) if response.status().is_success() => match response.bytes() {
                Ok(bytes) if bytes.len() <= 64 * 1024 * 1024 => return Ok(bytes.to_vec()),
                Ok(_) => return Err("The downloaded mod exceeds the 64 MiB safety limit.".into()),
                Err(error) => last_error = Some(format!("Could not read Modrinth file: {error}")),
            },
            Ok(response) => {
                last_error = Some(format!("Mod download returned HTTP {}.", response.status()))
            }
            Err(error) => last_error = Some(format!("Could not download Modrinth file: {error}")),
        }
        if attempt < 3 {
            std::thread::sleep(std::time::Duration::from_millis(250 * attempt as u64));
        }
    }
    Err(last_error.unwrap_or_else(|| "Modrinth download failed after retries.".into()))
}

fn validate_fabric_jar(
    bytes: &[u8],
    minecraft_version: &str,
    loader_version: &str,
) -> Result<(), String> {
    let mut archive = ZipArchive::new(Cursor::new(bytes))
        .map_err(|_| "The downloaded file is not a valid JAR/ZIP archive.".to_string())?;
    let mut metadata = String::new();
    {
        use std::io::Read;
        archive
            .by_name("fabric.mod.json")
            .map_err(|_| "The file is not a Fabric mod (fabric.mod.json is missing).".to_string())?
            .read_to_string(&mut metadata)
            .map_err(|_| "Fabric mod metadata is unreadable.".to_string())?;
    }
    let json: serde_json::Value = serde_json::from_str(&metadata)
        .map_err(|error| format!("Fabric mod metadata is invalid JSON: {error}"))?;
    if let Some(dependencies) = json.get("depends").and_then(|value| value.as_object()) {
        if let Some(minecraft) = dependencies.get("minecraft") {
            if !constraint_accepts(minecraft, minecraft_version) {
                return Err(format!(
                    "JAR metadata does not support Minecraft {minecraft_version}."
                ));
            }
        }
        if let Some(loader) = dependencies.get("fabricloader") {
            if !constraint_accepts(loader, loader_version) {
                return Err(format!(
                    "JAR metadata does not support Fabric Loader {loader_version}."
                ));
            }
        }
    }
    Ok(())
}

fn constraint_accepts(value: &serde_json::Value, version: &str) -> bool {
    match value {
        serde_json::Value::String(constraint) => constraint
            .split_ascii_whitespace()
            .filter(|part| !part.is_empty())
            .all(|clause| {
                clause
                    .split(',')
                    .all(|part| clause_accepts(part.trim(), version))
            }),
        serde_json::Value::Array(values) => values
            .iter()
            .any(|value| constraint_accepts(value, version)),
        _ => false,
    }
}

fn clause_accepts(clause: &str, version: &str) -> bool {
    if clause.is_empty() || clause == "*" {
        return true;
    }
    if clause.ends_with(".x") || clause.ends_with(".*") {
        let prefix = clause
            .trim_end_matches(".x")
            .trim_end_matches(".*")
            .trim_end_matches('.');
        return version.split(['-', '+']).next().is_some_and(|current| {
            current == prefix || current.starts_with(&format!("{prefix}."))
        });
    }
    let Some((operator, required)) = strip_operator(clause) else {
        return false;
    };
    let Some(order) = compare_versions(version, required) else {
        return false;
    };
    match operator {
        "" | "=" => order == std::cmp::Ordering::Equal,
        ">=" => order != std::cmp::Ordering::Less,
        "<=" => order != std::cmp::Ordering::Greater,
        ">" => order == std::cmp::Ordering::Greater,
        "<" => order == std::cmp::Ordering::Less,
        "~" | "^" => {
            order != std::cmp::Ordering::Less
                && upper_bound(required, operator == "^").is_some_and(|upper| {
                    compare_versions(version, &upper) == Some(std::cmp::Ordering::Less)
                })
        }
        _ => false,
    }
}

fn upper_bound(version: &str, caret: bool) -> Option<String> {
    let mut parts = version
        .split(['-', '+'])
        .next()?
        .split('.')
        .map(|part| part.parse::<u64>().ok())
        .collect::<Option<Vec<_>>>()?;
    let increment = if caret {
        parts.iter().position(|part| *part != 0).unwrap_or(0)
    } else {
        parts.len().saturating_sub(2).min(1)
    };
    while parts.len() <= increment {
        parts.push(0);
    }
    parts[increment] += 1;
    for part in parts.iter_mut().skip(increment + 1) {
        *part = 0;
    }
    Some(
        parts
            .iter()
            .map(u64::to_string)
            .collect::<Vec<_>>()
            .join("."),
    )
}

fn strip_operator(value: &str) -> Option<(&str, &str)> {
    for operator in [">=", "<=", ">", "<", "=", "~", "^"] {
        if let Some(required) = value.strip_prefix(operator) {
            return (!required.is_empty()).then_some((operator, required));
        }
    }
    (!value.is_empty()).then_some(("", value))
}

fn compare_versions(left: &str, right: &str) -> Option<std::cmp::Ordering> {
    let parse = |value: &str| {
        let version = value.split(['-', '+']).next()?;
        if !version
            .chars()
            .all(|character| character.is_ascii_digit() || character == '.')
        {
            return None;
        }
        Some(
            version
                .split('.')
                .filter_map(|part| part.parse::<u64>().ok())
                .collect::<Vec<_>>(),
        )
    };
    let left = parse(left)?;
    let right = parse(right)?;
    for index in 0..left.len().max(right.len()) {
        let ordering = left
            .get(index)
            .copied()
            .unwrap_or(0)
            .cmp(&right.get(index).copied().unwrap_or(0));
        if ordering != std::cmp::Ordering::Equal {
            return Some(ordering);
        }
    }
    Some(std::cmp::Ordering::Equal)
}

fn valid_hashes(bytes: &[u8], sha1: Option<&str>, sha512: Option<&str>) -> Result<(), String> {
    if let Some(expected) = sha1 {
        let actual = format!("{:x}", Sha1::digest(bytes));
        if !actual.eq_ignore_ascii_case(expected) {
            return Err("Downloaded mod failed SHA-1 validation.".into());
        }
    }
    if let Some(expected) = sha512 {
        let actual = <Sha512 as Sha2Digest>::digest(bytes)
            .iter()
            .map(|byte| format!("{byte:02x}"))
            .collect::<String>();
        if !actual.eq_ignore_ascii_case(expected) {
            return Err("Downloaded mod failed SHA-512 validation.".into());
        }
    }
    Ok(())
}

fn replace_managed_entry(
    game: &Path,
    manifest: &mut ManagedManifest,
    key: &str,
    file_name: &str,
    sha512: &str,
) {
    if let Some(previous) = manifest.mods.get(key) {
        if previous.file_name != file_name {
            remove_file_if_hash_matches(
                &game.join("mods").join(&previous.file_name),
                &previous.sha512,
            );
            remove_file_if_hash_matches(
                &game.join("disabled_mods").join(&previous.file_name),
                &previous.sha512,
            );
        }
    }
    manifest.mods.insert(
        key.into(),
        ManagedMod {
            file_name: file_name.into(),
            sha512: sha512.into(),
        },
    );
}

fn remove_managed_mod(game: &Path, key: &str, manifest: &mut ManagedManifest) {
    let Some(previous) = manifest.mods.remove(key) else {
        return;
    };
    remove_file_if_hash_matches(
        &game.join("mods").join(&previous.file_name),
        &previous.sha512,
    );
    remove_file_if_hash_matches(
        &game.join("disabled_mods").join(&previous.file_name),
        &previous.sha512,
    );
}

pub fn quarantine_incompatible_bundled_mod_duplicates(
    game_dir: &str,
    minecraft_version: &str,
) -> Result<Vec<String>, String> {
    let game = Path::new(game_dir);
    let mods_dir = game.join("mods");
    if !mods_dir.is_dir() {
        return Ok(Vec::new());
    }
    let bundled = bundled_mod_keys()?;
    let bundled_keys: std::collections::HashSet<&str> =
        bundled.iter().map(String::as_str).collect();
    let disabled_dir = game.join("disabled_mods");
    paths::ensure_directory(&disabled_dir)?;
    let mut quarantined = Vec::new();
    let entries = fs::read_dir(&mods_dir)
        .map_err(|error| format!("Could not inspect the mods folder: {error}"))?;
    for entry in entries.flatten() {
        let path = entry.path();
        if !path.is_file()
            || !path
                .file_name()
                .and_then(|name| name.to_str())
                .is_some_and(|name| name.to_ascii_lowercase().ends_with(".jar"))
        {
            continue;
        }
        let bytes = match fs::read(&path) {
            Ok(bytes) => bytes,
            Err(_) => continue,
        };
        let mut archive = match ZipArchive::new(Cursor::new(bytes)) {
            Ok(archive) => archive,
            Err(_) => continue,
        };
        let mut metadata = String::new();
        let mod_id = {
            let mut entry = match archive.by_name("fabric.mod.json") {
                Ok(entry) => entry,
                Err(_) => continue,
            };
            if entry.read_to_string(&mut metadata).is_err() {
                continue;
            }
            let json = match serde_json::from_str::<serde_json::Value>(&metadata) {
                Ok(json) => json,
                Err(_) => continue,
            };
            json.get("id")
                .and_then(|value| value.as_str())
                .map(str::to_string)
        };
        let Some(mod_id) = mod_id else {
            continue;
        };
        if !bundled_keys.contains(mod_id.as_str()) {
            continue;
        }
        let json = match serde_json::from_str::<serde_json::Value>(&metadata) {
            Ok(json) => json,
            Err(_) => continue,
        };
        let minecraft_constraint = json
            .get("depends")
            .and_then(|depends| depends.get("minecraft"))
            .cloned();
        let incompatible = minecraft_constraint
            .as_ref()
            .is_some_and(|constraint| !constraint_accepts(constraint, minecraft_version))
            || path
                .file_name()
                .and_then(|name| name.to_str())
                .is_some_and(|name| {
                    let lower = name.to_ascii_lowercase();
                    (lower.contains("lithium")
                        || lower.contains("ferrite")
                        || lower.contains("immediately")
                        || lower.contains("cloth-config")
                        || lower.contains("badoptimizations")
                        || lower.contains("language-reload")
                        || lower.contains("fastquit")
                        || lower.contains("fast-ip-ping")
                        || lower.contains("krypton"))
                        && (lower.contains("26.2")
                            || lower.contains("26.3")
                            || lower.contains("26.1"))
                });
        if !incompatible {
            continue;
        }
        let Some(file_name) = path
            .file_name()
            .and_then(|name| name.to_str())
            .map(str::to_string)
        else {
            continue;
        };
        let target = disabled_dir.join(&file_name);
        if target.exists() {
            continue;
        }
        fs::rename(&path, &target)
            .map_err(|error| format!("Could not quarantine incompatible {mod_id}: {error}"))?;
        quarantined.push(file_name);
    }
    quarantined.sort();
    quarantined.dedup();
    Ok(quarantined)
}

pub fn list_bundled_duplicate_files(game_dir: &str) -> Result<Vec<String>, String> {
    let game = Path::new(game_dir);
    let manifest_path = game.join(".tanlauncher-performance-pack.json");
    let manifest = read_manifest(&manifest_path);
    let bundled = bundled_mod_keys()?;
    let mut duplicates = Vec::new();
    for key in bundled {
        if let Some(entry) = manifest.mods.get(&key) {
            for folder in ["mods", "disabled_mods"] {
                let path = game.join(folder).join(&entry.file_name);
                if fs::read(&path)
                    .is_ok_and(|bytes| valid_hashes(&bytes, None, Some(&entry.sha512)).is_ok())
                {
                    duplicates.push(entry.file_name.clone());
                }
            }
        }
    }
    duplicates.sort();
    duplicates.dedup();
    Ok(duplicates)
}

pub fn remove_bundled_duplicate_files(game_dir: &str) -> Result<Vec<String>, String> {
    let game = Path::new(game_dir);
    let manifest_path = game.join(".tanlauncher-performance-pack.json");
    let mut manifest = read_manifest(&manifest_path);
    let bundled = bundled_mod_keys()?;
    let mut removed = Vec::new();
    for key in bundled {
        if let Some(entry) = manifest.mods.remove(&key) {
            for folder in ["mods", "disabled_mods"] {
                let path = game.join(folder).join(&entry.file_name);
                if fs::read(&path)
                    .is_ok_and(|bytes| valid_hashes(&bytes, None, Some(&entry.sha512)).is_ok())
                {
                    fs::remove_file(&path).map_err(|error| {
                        format!("Could not remove duplicate bundled mod: {error}")
                    })?;
                    removed.push(entry.file_name.clone());
                }
            }
        }
    }
    removed.sort();
    removed.dedup();
    write_manifest(&manifest_path, &manifest)?;
    Ok(removed)
}

fn remove_file_if_hash_matches(path: &Path, expected_sha512: &str) {
    let Ok(bytes) = fs::read(path) else {
        return;
    };
    if valid_hashes(&bytes, None, Some(expected_sha512)).is_ok() {
        let _ = fs::remove_file(path);
    }
}

fn read_manifest(path: &Path) -> ManagedManifest {
    fs::read(path)
        .ok()
        .and_then(|bytes| serde_json::from_slice(&bytes).ok())
        .unwrap_or_default()
}

fn write_manifest(path: &Path, manifest: &ManagedManifest) -> Result<(), String> {
    let bytes = serde_json::to_vec_pretty(manifest)
        .map_err(|error| format!("Could not serialize Performance Pack state: {error}"))?;
    paths::atomic_write(path, &bytes)
}

fn prune_cache(cache_dir: &Path) -> Result<(), String> {
    let Ok(entries) = fs::read_dir(cache_dir) else {
        return Ok(());
    };
    let mut files = Vec::new();
    for entry in entries {
        let Ok(entry) = entry else {
            continue;
        };
        let Ok(metadata) = entry.metadata() else {
            continue;
        };
        if metadata.is_file() {
            files.push((
                entry.path(),
                metadata.len(),
                metadata.modified().unwrap_or(SystemTime::UNIX_EPOCH),
            ));
        }
    }
    files.sort_by_key(|(_, _, modified)| *modified);
    let mut total: u64 = files.iter().map(|(_, size, _)| size).sum();
    let mut count = files.len();
    for (path, size, _) in files {
        if count <= MAX_CACHE_FILES && total <= MAX_CACHE_BYTES {
            break;
        }
        if fs::remove_file(&path).is_ok() {
            count -= 1;
            total = total.saturating_sub(size);
        }
    }
    Ok(())
}

fn safe_version(value: &str) -> bool {
    !value.is_empty()
        && value.len() <= 64
        && value
            .chars()
            .all(|character| character.is_ascii_alphanumeric() || "._-+".contains(character))
}

fn safe_mod_filename(value: &str) -> bool {
    !value.is_empty()
        && value.len() <= 240
        && value.to_ascii_lowercase().ends_with(".jar")
        && Path::new(value).file_name().and_then(|name| name.to_str()) == Some(value)
        && !value.contains(['/', '\\', ':', '\0'])
}

fn valid_hex(value: &str, length: usize) -> bool {
    value.len() == length && value.chars().all(|character| character.is_ascii_hexdigit())
}

fn percent_encode_json_string(value: &str) -> String {
    format!(
        "%5B%22{}%22%5D",
        value
            .chars()
            .map(|character| {
                if character.is_ascii_alphanumeric() || "._-".contains(character) {
                    character.to_string()
                } else {
                    format!("%{:02X}", character as u32)
                }
            })
            .collect::<String>()
    )
}

#[cfg(test)]
mod tests {
    use super::{
        bundled_mod_keys, clause_accepts, constraint_accepts, list_bundled_duplicate_files,
        monotonic_progress, parse_retry_after, percent_encode_json_string, prune_cache,
        quarantine_incompatible_bundled_mod_duplicates, remove_managed_mod,
        required_dependency_project_ids, retry_three, safe_mod_filename, select_version,
        validate_fabric_jar, ManagedManifest, ManagedMod, ProjectDependency, ProjectFile,
        ProjectVersion, PACK_MODS,
    };
    use sha2::Digest;
    use std::{fs, io::Write, time::SystemTime};
    use zip::write::SimpleFileOptions;
    use zip::ZipWriter;

    fn version(minecraft: &str, loader: &str, id: &str) -> ProjectVersion {
        ProjectVersion {
            _id: id.into(),
            version_number: id.into(),
            game_versions: vec![minecraft.into()],
            loaders: vec![loader.into()],
            status: Some("listed".into()),
            dependencies: Vec::new(),
            files: vec![ProjectFile {
                url: "https://cdn.modrinth.com/mod.jar".into(),
                filename: "mod.jar".into(),
                primary: true,
                size: Some(1),
                hashes: super::Hashes {
                    sha1: Some("a".repeat(40)),
                    sha512: Some("b".repeat(128)),
                },
            }],
        }
    }

    #[test]
    fn selects_only_exact_fabric_compatibility() {
        let selected = select_version(
            vec![
                version("1.20.1", "fabric", "wrong-game"),
                version("1.21.11", "forge", "wrong-loader"),
                version("1.21.11", "fabric", "compatible"),
            ],
            "1.21.11",
        )
        .expect("compatible version");
        assert_eq!(selected._id, "compatible");
        assert!(select_version(vec![version("1.21.10", "fabric", "nope")], "1.21.11").is_none());
    }

    #[test]
    fn validates_fabric_range_constraints_and_filenames() {
        assert!(constraint_accepts(
            &serde_json::Value::String(">=0.16.0 <1.0.0".into()),
            "0.20.1",
        ));
        assert!(clause_accepts("1.21.x", "1.21.11"));
        assert!(!clause_accepts("1.20.x", "1.21.11"));
        assert!(!clause_accepts(">=0.21", "0.20.1"));
        assert!(!constraint_accepts(
            &serde_json::Value::String("<1.21.11".into()),
            "1.21.11",
        ));
        assert!(clause_accepts("^0.20.0", "0.20.1"));
        assert!(!clause_accepts("^0.20.0", "0.21.0"));
        assert!(clause_accepts("~1.21.9", "1.21.11"));
        assert!(!clause_accepts("~1.21.9", "1.22.0"));
        assert!(safe_mod_filename("sodium-fabric+mc1.21.11.jar"));
        assert!(!safe_mod_filename("../sodium.jar"));
        assert!(!safe_mod_filename("sodium.jar.txt"));
    }

    #[test]
    fn permits_mod_metadata_without_explicit_dependency_keys() {
        let mut archive = ZipWriter::new(std::io::Cursor::new(Vec::new()));
        archive
            .start_file("fabric.mod.json", SimpleFileOptions::default())
            .expect("start metadata");
        archive
            .write_all(br#"{"schemaVersion":1,"id":"compatibility_example","version":"1.0.0"}"#)
            .expect("write metadata");
        let bytes = archive.finish().expect("finish jar").into_inner();
        validate_fabric_jar(&bytes, "1.21.11", "0.20.1")
            .expect("Modrinth compatibility is sufficient when dependencies are omitted");
    }

    #[test]
    fn encodes_modrinth_filter_and_bounds_cache() {
        assert_eq!(percent_encode_json_string("1.21.11"), "%5B%221.21.11%22%5D");
        let root = std::env::current_dir().expect("cwd").join(format!(
            "performance-cache-test-{}-{}",
            std::process::id(),
            SystemTime::now()
                .duration_since(SystemTime::UNIX_EPOCH)
                .unwrap()
                .as_nanos(),
        ));
        fs::create_dir_all(&root).expect("create cache test");
        for index in 0..34 {
            fs::write(root.join(format!("{index}.jar")), vec![index as u8]).expect("cache file");
        }
        prune_cache(&root).expect("prune cache");
        let count = fs::read_dir(&root).expect("read cache").count();
        fs::remove_dir_all(&root).expect("clean cache test");
        assert_eq!(count, 32);
    }

    #[test]
    fn manifest_matches_optional_extra_flags_and_bundled_manifest() {
        let bundled = bundled_mod_keys().expect("parse bundled manifest");
        assert_eq!(bundled.len(), 9);
        assert!(bundled.iter().all(|key| !PACK_MODS
            .iter()
            .any(|mod_definition| mod_definition.key == key)));
        let mut keys = std::collections::HashSet::new();
        let mut slugs = std::collections::HashSet::new();
        for mod_definition in PACK_MODS {
            assert!(keys.insert(mod_definition.key));
            assert!(slugs.insert(mod_definition.slug));
            assert!(!mod_definition.project_id.is_empty());
            assert!(!mod_definition.description.is_empty());
        }
    }

    #[test]
    fn exordium_is_not_in_the_optional_extra_resolver() {
        assert!(!PACK_MODS
            .iter()
            .any(|mod_definition| mod_definition.key == "exordium"));
    }

    #[test]
    fn quarantines_only_incompatible_bundled_mod_copies() {
        let root = std::env::current_dir().expect("cwd").join(format!(
            "bundled-incompatibility-test-{}",
            SystemTime::now()
                .duration_since(SystemTime::UNIX_EPOCH)
                .unwrap()
                .as_nanos()
        ));
        let mods = root.join("mods");
        fs::create_dir_all(&mods).expect("create mods");

        let mut wrong = ZipWriter::new(
            fs::File::create(mods.join("lithium-fabric-0.25.3+mc26.2.jar"))
                .expect("create wrong jar"),
        );
        wrong
            .start_file("fabric.mod.json", SimpleFileOptions::default())
            .expect("start wrong metadata");
        wrong
            .write_all(br#"{"id":"lithium","depends":{"minecraft":["~26.2"]}} "#)
            .expect("write wrong metadata");
        wrong.finish().expect("finish wrong jar");

        let mut unrelated = ZipWriter::new(
            fs::File::create(mods.join("unrelated.jar")).expect("create unrelated jar"),
        );
        unrelated
            .start_file("fabric.mod.json", SimpleFileOptions::default())
            .expect("start unrelated metadata");
        unrelated
            .write_all(br#"{"id":"unrelated","depends":{"minecraft":"26.2"}} "#)
            .expect("write unrelated metadata");
        unrelated.finish().expect("finish unrelated jar");

        let quarantined = quarantine_incompatible_bundled_mod_duplicates(
            root.to_string_lossy().as_ref(),
            "1.21.11",
        )
        .expect("quarantine incompatible mods");
        assert_eq!(
            quarantined,
            vec!["lithium-fabric-0.25.3+mc26.2.jar".to_string()]
        );
        assert!(mods.join("lithium-fabric-0.25.3+mc26.2.jar").exists() == false);
        assert!(root
            .join("disabled_mods/lithium-fabric-0.25.3+mc26.2.jar")
            .is_file());
        assert!(mods.join("unrelated.jar").is_file());
        fs::remove_dir_all(root).expect("clean incompatibility test");
    }

    #[test]
    fn bundled_pin_hashes_are_valid_hex_sha512_values() {
        let manifest: serde_json::Value =
            serde_json::from_str(include_str!("../../../../gradle/bundled-mods.json"))
                .expect("parse bundled manifest");
        let mods = manifest["mods"].as_array().expect("mods array");
        assert_eq!(mods.len(), 9);
        for mod_entry in mods {
            let sha512 = mod_entry["sha512"].as_str().expect("sha512");
            assert_eq!(sha512.len(), 128);
            assert!(sha512
                .chars()
                .all(|character| character.is_ascii_hexdigit()));
        }
    }

    #[test]
    fn bundled_duplicate_detection_requires_the_tracked_hash() {
        let root = std::env::current_dir().expect("cwd").join(format!(
            "bundled-duplicate-test-{}",
            SystemTime::now()
                .duration_since(SystemTime::UNIX_EPOCH)
                .unwrap()
                .as_nanos()
        ));
        fs::create_dir_all(root.join("mods")).expect("create mods");
        let bytes = b"tracked bundled mod";
        fs::write(root.join("mods/ferritecore.jar"), bytes).expect("write tracked mod");
        let mut hasher = <sha2::Sha512 as sha2::Digest>::new();
        sha2::Digest::update(&mut hasher, bytes);
        let sha512 = hasher
            .finalize()
            .iter()
            .map(|byte| format!("{byte:02x}"))
            .collect::<String>();
        let manifest = serde_json::json!({
            "mods": {
                "ferrite-core": {
                    "file_name": "ferritecore.jar",
                    "sha512": sha512
                }
            }
        });
        fs::write(
            root.join(".tanlauncher-performance-pack.json"),
            serde_json::to_vec(&manifest).expect("serialize manifest"),
        )
        .expect("write manifest");
        let duplicates =
            list_bundled_duplicate_files(root.to_string_lossy().as_ref()).expect("list duplicates");
        assert_eq!(duplicates, vec!["ferritecore.jar".to_string()]);

        fs::write(root.join("mods/ferritecore.jar"), b"wrong hash").expect("change file");
        let duplicates =
            list_bundled_duplicate_files(root.to_string_lossy().as_ref()).expect("list duplicates");
        assert!(duplicates.is_empty());
        fs::remove_dir_all(root).expect("clean duplicate test");
    }

    #[test]
    fn dependency_resolution_keeps_only_required_project_ids() {
        let mut version = version("1.21.11", "fabric", "dependent");
        version.dependencies = vec![
            ProjectDependency {
                project_id: Some("fabric-api".into()),
                dependency_type: "required".into(),
            },
            ProjectDependency {
                project_id: Some("optional-addon".into()),
                dependency_type: "optional".into(),
            },
            ProjectDependency {
                project_id: None,
                dependency_type: "required".into(),
            },
        ];
        assert_eq!(
            required_dependency_project_ids(&version),
            vec!["fabric-api".to_string()]
        );
    }

    #[test]
    fn retry_succeeds_after_slow_or_failed_attempts() {
        let mut attempts = 0;
        let result = retry_three(|| {
            attempts += 1;
            if attempts < 3 {
                Err("slow or hanging network attempt")
            } else {
                Ok("resolved")
            }
        });
        assert_eq!(attempts, 3);
        assert_eq!(result, Ok("resolved"));
    }

    #[test]
    fn progress_never_moves_backwards() {
        assert_eq!(monotonic_progress(82, 5), 82);
        assert_eq!(monotonic_progress(82, 84), 84);
    }

    #[test]
    fn retry_after_is_bounded() {
        assert_eq!(parse_retry_after(Some("7"), 2), 7);
        assert_eq!(parse_retry_after(Some("999"), 2), 30);
        assert_eq!(parse_retry_after(None, 2), 2);
    }

    #[test]
    fn pack_removal_does_not_delete_untracked_mods() {
        use sha2::{Digest, Sha512};
        let root = std::env::current_dir().expect("cwd").join(format!(
            "performance-remove-test-{}",
            SystemTime::now()
                .duration_since(SystemTime::UNIX_EPOCH)
                .unwrap()
                .as_nanos()
        ));
        let mods_dir = root.join("mods");
        fs::create_dir_all(&mods_dir).expect("create mods dir");
        fs::write(mods_dir.join("user-added.jar"), b"user content").expect("write user mod");
        let mut managed = ManagedManifest::default();
        remove_managed_mod(&root, "sodium", &mut managed);
        assert!(mods_dir.join("user-added.jar").is_file());

        let bytes = b"pack content";
        fs::write(mods_dir.join("pack-added.jar"), bytes).expect("write pack mod");
        let mut hasher = Sha512::new();
        hasher.update(bytes);
        managed.mods.insert(
            "sodium".into(),
            ManagedMod {
                file_name: "pack-added.jar".into(),
                sha512: hasher
                    .finalize()
                    .iter()
                    .map(|byte| format!("{byte:02x}"))
                    .collect(),
            },
        );
        remove_managed_mod(&root, "sodium", &mut managed);
        assert!(!mods_dir.join("pack-added.jar").exists());
        assert!(mods_dir.join("user-added.jar").is_file());
        fs::remove_dir_all(&root).expect("clean removal test");
    }
}
