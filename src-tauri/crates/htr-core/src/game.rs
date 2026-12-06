// [ADDED] Download verified Minecraft assets and launch Java with version-specific arguments.
use crate::events::EventEmitter;
use crate::{downloads, java, manifest, paths, Account};
use serde::{Deserialize, Serialize};
use sha1::{Digest, Sha1};
use std::{
    collections::{HashMap, HashSet},
    fs::{self, OpenOptions},
    io::{BufRead, BufReader, Cursor, Read, Write},
    path::{Component, Path, PathBuf},
    process::{Child, Command, Stdio},
    sync::OnceLock,
    sync::{
        atomic::{AtomicBool, Ordering},
        Arc, Mutex,
    },
    thread,
    time::{Duration, Instant},
};

#[derive(Clone, Copy, Debug, Eq, PartialEq)]
pub enum LaunchState {
    Idle,
    Preparing,
    Downloading,
    Verifying,
    Starting,
    Success,
    Error,
    Cancelled,
}

impl LaunchState {
    pub fn transition(self, next: LaunchState) -> Option<LaunchState> {
        use LaunchState::*;
        match (self, next) {
            (Idle, Preparing) => Some(Preparing),
            (Preparing, Downloading | Verifying | Starting | Error | Cancelled) => Some(next),
            (Downloading, Verifying | Starting | Error | Cancelled) => Some(next),
            (Verifying, Starting | Error | Cancelled) => Some(next),
            (Starting, Success | Error | Cancelled) => Some(next),
            (Success | Error | Cancelled, Idle) => Some(Idle),
            (Error | Cancelled, Preparing) => Some(Preparing),
            _ => None,
        }
    }
}

#[cfg(windows)]
use std::os::windows::process::CommandExt;

#[cfg(windows)]
const CREATE_NO_WINDOW: u32 = 0x08000000;

#[cfg(windows)]
fn watch_windows_process(emitter: Arc<dyn EventEmitter>, pid: u32) {
    use windows::Win32::{
        Foundation::{CloseHandle, WAIT_OBJECT_0},
        System::Threading::{OpenProcess, WaitForSingleObject, INFINITE, PROCESS_SYNCHRONIZE},
    };

    if let Err(error) = thread::Builder::new()
        .name("htr-game-exit-watcher".into())
        .spawn(move || {
            let handle = match unsafe { OpenProcess(PROCESS_SYNCHRONIZE, false, pid) } {
                Ok(handle) => handle,
                Err(error) => {
                    eprintln!("Could not watch Minecraft process {pid}: {error}");
                    return;
                }
            };
            let wait_result = unsafe { WaitForSingleObject(handle, INFINITE) };
            unsafe {
                let _ = CloseHandle(handle);
            }
            if wait_result == WAIT_OBJECT_0 {
                emitter.game_exited(pid);
            }
        })
    {
        eprintln!("Could not start the Minecraft exit watcher: {error}");
    }
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct VersionMeta {
    id: String,
    #[serde(default)]
    main_class: String,
    #[serde(default)]
    r#type: String,
    #[serde(default)]
    assets: Option<String>,
    #[serde(default)]
    asset_index: Option<Download>,
    #[serde(default)]
    downloads: HashMap<String, Download>,
    #[serde(default)]
    libraries: Vec<Library>,
    #[serde(default)]
    arguments: Option<Arguments>,
    #[serde(default)]
    minecraft_arguments: Option<String>,
    #[serde(default)]
    inherits_from: Option<String>,
    #[serde(default)]
    java_version: Option<JavaVersion>,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
struct JavaVersion {
    major_version: u32,
}

#[derive(Debug, Clone, Deserialize)]
struct Download {
    url: String,
    #[serde(default)]
    sha1: Option<String>,
    #[serde(default)]
    size: Option<u64>,
    #[serde(default)]
    path: Option<String>,
    #[serde(default)]
    id: Option<String>,
}

#[derive(Debug, Deserialize)]
struct Library {
    name: String,
    #[serde(default)]
    downloads: Option<LibraryDownloads>,
    #[serde(default)]
    url: Option<String>,
    #[serde(default)]
    sha1: Option<String>,
    #[serde(default)]
    size: Option<u64>,
    #[serde(default)]
    rules: Option<Vec<Rule>>,
    #[serde(default)]
    natives: HashMap<String, String>,
}

#[derive(Debug, Deserialize)]
struct LibraryDownloads {
    #[serde(default)]
    artifact: Option<Download>,
    #[serde(default)]
    classifiers: HashMap<String, Download>,
}

#[derive(Debug, Deserialize)]
struct Arguments {
    #[serde(default)]
    game: Vec<serde_json::Value>,
    #[serde(default)]
    jvm: Vec<serde_json::Value>,
}

#[derive(Debug, Deserialize)]
struct Rule {
    action: String,
    #[serde(default)]
    os: Option<OsRule>,
    #[serde(default)]
    features: Option<HashMap<String, bool>>,
}

#[derive(Debug, Deserialize)]
struct OsRule {
    #[serde(default)]
    name: Option<String>,
    #[serde(default)]
    arch: Option<String>,
    #[serde(default)]
    version: Option<String>,
}

#[derive(Debug, Deserialize)]
struct AssetIndex {
    objects: HashMap<String, AssetObject>,
    #[serde(rename = "virtual", default)]
    virtual_assets: bool,
    #[serde(default)]
    map_to_resources: bool,
}

#[derive(Debug, Deserialize)]
struct AssetObject {
    hash: String,
    size: u64,
}

#[derive(Debug, Deserialize, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Memory {
    min: u32,
    max: u32,
}

#[derive(Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct GameResolution {
    width: u32,
    height: u32,
}

#[derive(Debug, Serialize)]
pub struct LaunchResult {
    pub success: bool,
    pub pid: Option<u32>,
    pub error: Option<String>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct IntegrityReport {
    pub version_id: String,
    pub checked_files: usize,
    pub corrupt_files: Vec<String>,
}

struct ExpectedFile {
    path: PathBuf,
    sha1: String,
    size: Option<u64>,
}

struct PreparedVersion {
    meta: VersionMeta,
    libraries_dir: PathBuf,
    assets_dir: PathBuf,
    natives_dir: PathBuf,
    asset_index_id: String,
    classpath: Vec<String>,
    client_downloaded: bool,
}

impl LaunchResult {
    fn error(error: String) -> Self {
        Self {
            success: false,
            pid: None,
            error: Some(error),
        }
    }
}

// [ADDED] Prepare the same verified game files used by launch without starting Java.
pub fn prepare(version_id: &str, game_dir: &str) -> Result<bool, String> {
    validate_version_id(version_id)?;
    let game_dir = PathBuf::from(game_dir);
    if game_dir.as_os_str().is_empty() {
        return Err("Choose a game directory before preparing a version.".into());
    }
    let mut ignore_progress = |_: &str, _: u8| {};
    Ok(prepare_version_files(version_id, &game_dir, None, &mut ignore_progress)?.client_downloaded)
}

pub fn repair_installed_files(version_id: &str, game_dir: &str) -> Result<(), String> {
    prepare(version_id, game_dir)?;
    if crate::htr_client::version_for_profile(version_id).is_some() {
        crate::htr_client::install_overlay(game_dir, version_id)?;
    }
    Ok(())
}

pub fn verify_installed_files(
    version_id: &str,
    game_dir: &str,
    progress: &mut impl FnMut(usize, usize),
) -> Result<IntegrityReport, String> {
    validate_version_id(version_id)?;
    let game_dir = PathBuf::from(game_dir);
    if !game_dir.is_dir() {
        return Err("The selected profile's game directory is not installed.".into());
    }

    let version_dir = game_dir.join("versions").join(version_id);
    paths::ensure_directory(&version_dir)?;
    let metadata_path = version_dir.join(format!("{version_id}.json"));
    let meta = load_version_metadata(version_id, &metadata_path)?;
    let mut expected = HashMap::<PathBuf, ExpectedFile>::new();

    let client = meta
        .downloads
        .get("client")
        .ok_or_else(|| "This Minecraft version does not publish a client download.".to_string())?;
    let client_hash = client.sha1.as_deref().ok_or_else(|| {
        "Mojang client metadata did not include a SHA-1 checksum; refusing to verify it."
            .to_string()
    })?;
    add_expected_file(
        &mut expected,
        version_dir.join(format!("{version_id}.jar")),
        client_hash,
        client.size,
    )?;

    let libraries_dir = game_dir.join("libraries");
    let os_name = current_os_name();
    let arch = if cfg!(target_pointer_width = "64") {
        "64"
    } else {
        "32"
    };
    for library in &meta.libraries {
        if !allowed_by_rules(library.rules.as_deref()) {
            continue;
        }
        if let Some(artifact) = library_artifact(library)? {
            let checksum = match artifact.sha1.as_deref() {
                Some(checksum) => checksum.to_string(),
                None => fetch_fabric_library_checksum(&artifact.url).map_err(|error| {
                    format!(
                        "Could not verify library {} because its checksum is unavailable: {error}",
                        library.name
                    )
                })?,
            };
            let relative = artifact
                .path
                .as_deref()
                .ok_or_else(|| format!("Library {} has no artifact path.", library.name))?;
            add_expected_file(
                &mut expected,
                safe_join(&libraries_dir, relative)?,
                &checksum,
                artifact.size,
            )?;
        }
        if let Some(native_template) = library.natives.get(os_name) {
            let classifier = native_template.replace("${arch}", arch);
            let downloads = library.downloads.as_ref().ok_or_else(|| {
                format!(
                    "Minecraft library {} has no native classifier metadata.",
                    library.name
                )
            })?;
            let native = downloads.classifiers.get(&classifier).ok_or_else(|| {
                format!("Minecraft library {} does not include native classifier {classifier} for this operating system.", library.name)
            })?;
            let checksum = native
                .sha1
                .as_deref()
                .ok_or_else(|| format!("Native library {} has no SHA-1 checksum.", library.name))?;
            let relative = native
                .path
                .as_deref()
                .ok_or_else(|| format!("Native library {} has no artifact path.", library.name))?;
            add_expected_file(
                &mut expected,
                safe_join(&libraries_dir, relative)?,
                checksum,
                native.size,
            )?;
        }
    }

    let asset_index = meta
        .asset_index
        .as_ref()
        .ok_or_else(|| "This Minecraft version does not provide an asset index.".to_string())?;
    let asset_index_id = asset_index
        .id
        .as_deref()
        .or(meta.assets.as_deref())
        .ok_or_else(|| "Minecraft version metadata omitted the asset index ID.".to_string())?;
    if !safe_component(asset_index_id) {
        return Err("Invalid Minecraft asset index ID.".into());
    }
    let index_hash = asset_index
        .sha1
        .as_deref()
        .ok_or_else(|| "Mojang asset index metadata omitted its SHA-1 checksum.".to_string())?;
    let index_bytes = manifest::download(&asset_index.url)?;
    if let Some(size) = asset_index.size {
        if index_bytes.len() as u64 != size {
            return Err("Downloaded Minecraft asset index had an unexpected size.".into());
        }
    }
    verify_sha1(&index_bytes, index_hash, "Minecraft asset index")?;
    add_expected_file(
        &mut expected,
        game_dir
            .join("assets")
            .join("indexes")
            .join(format!("{asset_index_id}.json")),
        index_hash,
        asset_index.size,
    )?;
    let index: AssetIndex = serde_json::from_slice(&index_bytes)
        .map_err(|error| format!("Minecraft asset index is invalid: {error}"))?;
    for (name, object) in &index.objects {
        if object.hash.len() != 40 || !object.hash.chars().all(|c| c.is_ascii_hexdigit()) {
            return Err("Minecraft asset index contains an invalid object hash.".into());
        }
        add_expected_file(
            &mut expected,
            game_dir
                .join("assets")
                .join("objects")
                .join(&object.hash[..2])
                .join(&object.hash),
            &object.hash,
            Some(object.size),
        )?;
        if index.virtual_assets {
            add_expected_file(
                &mut expected,
                safe_join(
                    &game_dir.join("assets").join("virtual").join(asset_index_id),
                    name,
                )?,
                &object.hash,
                Some(object.size),
            )?;
        }
        if index.map_to_resources {
            add_expected_file(
                &mut expected,
                safe_join(&game_dir.join("resources"), name)?,
                &object.hash,
                Some(object.size),
            )?;
        }
    }

    if let Some((file_name, expected_sha1, expected_size)) =
        crate::htr_client::expected_managed_client(version_id)
    {
        add_expected_file(
            &mut expected,
            game_dir.join("mods").join(file_name),
            expected_sha1,
            Some(expected_size),
        )?;
    }

    let total = expected.len();
    let mut corrupt_files = Vec::new();
    progress(0, total);
    for (completed, expected_file) in expected.values().enumerate() {
        let matches = expected_file.path.is_file()
            && expected_file
                .size
                .map(|size| {
                    fs::metadata(&expected_file.path)
                        .map(|metadata| metadata.len() == size)
                        .unwrap_or(false)
                })
                .unwrap_or(true)
            && file_matches(&expected_file.path, &expected_file.sha1)?;
        if !matches {
            corrupt_files.push(expected_file.path.to_string_lossy().into_owned());
        }
        progress(completed + 1, total);
    }

    Ok(IntegrityReport {
        version_id: version_id.to_string(),
        checked_files: total,
        corrupt_files,
    })
}

fn add_expected_file(
    expected: &mut HashMap<PathBuf, ExpectedFile>,
    path: PathBuf,
    sha1: &str,
    size: Option<u64>,
) -> Result<(), String> {
    if sha1.len() != 40 || !sha1.chars().all(|character| character.is_ascii_hexdigit()) {
        return Err("Minecraft metadata contained an invalid SHA-1 checksum.".into());
    }
    if let Some(existing) = expected.get_mut(&path) {
        if !existing.sha1.eq_ignore_ascii_case(sha1)
            || matches!((existing.size, size), (Some(left), Some(right)) if left != right)
        {
            return Err(format!(
                "Minecraft metadata contains conflicting integrity details for {}.",
                path.display()
            ));
        }
        existing.size = existing.size.or(size);
        return Ok(());
    }
    expected.insert(
        path.clone(),
        ExpectedFile {
            path,
            sha1: sha1.to_string(),
            size,
        },
    );
    Ok(())
}

pub fn list_local_versions(game_dir: &str) -> Result<Vec<String>, String> {
    let versions_dir = PathBuf::from(game_dir).join("versions");
    let entries = match fs::read_dir(&versions_dir) {
        Ok(entries) => entries,
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => return Ok(Vec::new()),
        Err(error) => {
            return Err(format!(
                "Could not read Minecraft versions folder {}: {error}",
                versions_dir.display()
            ))
        }
    };

    let mut versions = Vec::new();
    for entry in entries {
        let entry = entry.map_err(|error| {
            format!(
                "Could not read an entry in Minecraft versions folder {}: {error}",
                versions_dir.display()
            )
        })?;
        if !entry
            .file_type()
            .map_err(|error| format!("Could not inspect version entry: {error}"))?
            .is_dir()
        {
            continue;
        }

        let Some(version_id) = entry.file_name().to_str().map(str::to_owned) else {
            continue;
        };
        if validate_version_id(&version_id).is_err() {
            continue;
        }

        let metadata_path = entry.path().join(format!("{version_id}.json"));
        let metadata = match fs::read(&metadata_path) {
            Ok(metadata) => metadata,
            Err(error) if error.kind() == std::io::ErrorKind::NotFound => continue,
            Err(error) => {
                return Err(format!(
                    "Could not read installed version profile {}: {error}",
                    metadata_path.display()
                ))
            }
        };
        let Ok(metadata) = serde_json::from_slice::<serde_json::Value>(&metadata) else {
            continue;
        };
        if metadata["id"].as_str() == Some(version_id.as_str())
            && metadata["mainClass"]
                .as_str()
                .is_some_and(|main_class| !main_class.is_empty())
        {
            versions.push(version_id);
        }
    }

    versions.sort();
    Ok(versions)
}

fn validate_version_id(version_id: &str) -> Result<(), String> {
    if version_id.is_empty()
        || version_id.len() > 128
        || !version_id
            .chars()
            .all(|c| c.is_ascii_alphanumeric() || "._-".contains(c))
    {
        return Err("Invalid Minecraft version identifier.".into());
    }
    Ok(())
}

fn preferred_java_executable(java_path: &str) -> String {
    #[cfg(windows)]
    {
        let path = Path::new(java_path);
        if path
            .file_name()
            .and_then(|name| name.to_str())
            .is_some_and(|name| name.eq_ignore_ascii_case("java.exe"))
        {
            if let Some(parent) = path.parent() {
                let javaw = parent.join("javaw.exe");
                if javaw.is_file() {
                    return javaw.to_string_lossy().into_owned();
                }
            }
        }
    }
    java_path.to_string()
}

fn prepare_version_files(
    version_id: &str,
    game_dir: &Path,
    cancelled: Option<&AtomicBool>,
    progress: &mut impl FnMut(&str, u8),
) -> Result<PreparedVersion, String> {
    progress("Checking Minecraft files", 8);
    ensure_optional_launch_not_cancelled(cancelled)?;
    paths::ensure_directory(game_dir)?;
    let versions_dir = game_dir.join("versions").join(version_id);
    paths::ensure_directory(&versions_dir)?;

    let metadata_path = versions_dir.join(format!("{version_id}.json"));
    let meta = load_version_metadata(version_id, &metadata_path)?;
    ensure_optional_launch_not_cancelled(cancelled)?;
    if meta.main_class.is_empty() {
        return Err("Minecraft version metadata does not specify a Java main class.".into());
    }

    let libraries_dir = game_dir.join("libraries");
    let assets_dir = game_dir.join("assets");
    let natives_dir = versions_dir.join("natives");
    paths::ensure_directory(&libraries_dir)?;
    paths::ensure_directory(&natives_dir)?;

    let client = meta
        .downloads
        .get("client")
        .ok_or_else(|| "This Minecraft version does not publish a client download.".to_string())?;
    let client_hash = client.sha1.as_deref()
        .ok_or_else(|| "Mojang client metadata did not include a SHA-1 checksum; refusing to install an unverifiable file.".to_string())?;
    let client_path = versions_dir.join(format!("{version_id}.jar"));
    let client_downloaded = !file_matches(&client_path, client_hash)?;
    progress("Verifying game client", 18);
    get_or_download_to(client, client_hash, &client_path)?;
    progress("Game client ready", 30);
    ensure_optional_launch_not_cancelled(cancelled)?;

    let os_name = current_os_name();
    let arch = if cfg!(target_pointer_width = "64") {
        "64"
    } else {
        "32"
    };
    let mut classpath = vec![client_path.to_string_lossy().into_owned()];
    let mut native_archives = HashSet::new();
    let library_count = meta
        .libraries
        .iter()
        .filter(|library| allowed_by_rules(library.rules.as_deref()))
        .count();
    let mut libraries_completed = 0usize;
    for library in &meta.libraries {
        ensure_optional_launch_not_cancelled(cancelled)?;
        if !allowed_by_rules(library.rules.as_deref()) {
            continue;
        }

        if let Some(artifact) = library_artifact(library)? {
            let checksum = match artifact.sha1.as_deref() {
                Some(checksum) => checksum.to_string(),
                None => fetch_fabric_library_checksum(&artifact.url).map_err(|error| {
                    format!(
                        "Library {} has no SHA-1 checksum in its metadata, and the Fabric Maven checksum could not be verified: {error}",
                        library.name
                    )
                })?,
            };
            let relative = artifact
                .path
                .as_deref()
                .ok_or_else(|| format!("Library {} has no artifact path.", library.name))?;
            let destination = safe_join(&libraries_dir, relative)?;
            get_or_download_to(&artifact, &checksum, &destination)?;
            ensure_optional_launch_not_cancelled(cancelled)?;
            classpath.push(destination.to_string_lossy().into_owned());
        }
        if let Some(native_template) = library.natives.get(os_name) {
            let classifier = native_template.replace("${arch}", arch);
            let downloads = library.downloads.as_ref().ok_or_else(|| {
                format!(
                    "Minecraft library {} has no native classifier metadata.",
                    library.name
                )
            })?;
            let native = downloads.classifiers.get(&classifier).ok_or_else(|| {
                format!("Minecraft library {} does not include native classifier {classifier} for this operating system.", library.name)
            })?;
            let checksum = native
                .sha1
                .as_deref()
                .ok_or_else(|| format!("Native library {} has no SHA-1 checksum.", library.name))?;
            let relative = native
                .path
                .as_deref()
                .ok_or_else(|| format!("Native library {} has no artifact path.", library.name))?;
            let destination = safe_join(&libraries_dir, relative)?;
            let bytes = get_or_download_to(native, checksum, &destination)?;
            ensure_optional_launch_not_cancelled(cancelled)?;
            if native_archives.insert(destination.clone()) {
                extract_natives(&bytes, &natives_dir)?;
            }
        }
        libraries_completed += 1;
        if library_count > 0 {
            let percent = 30 + (libraries_completed * 25 / library_count) as u8;
            progress("Verifying game libraries", percent);
        }
    }

    let asset_index = meta
        .asset_index
        .as_ref()
        .ok_or_else(|| "This Minecraft version does not provide an asset index.".to_string())?;
    let asset_index_id = asset_index
        .id
        .as_deref()
        .or(meta.assets.as_deref())
        .ok_or_else(|| "Minecraft version metadata omitted the asset index ID.".to_string())?;
    if !safe_component(asset_index_id) {
        return Err("Invalid Minecraft asset index ID.".into());
    }
    let index_hash = asset_index
        .sha1
        .as_deref()
        .ok_or_else(|| "Mojang asset index metadata omitted its SHA-1 checksum.".to_string())?;
    let indexes_dir = assets_dir.join("indexes");
    paths::ensure_directory(&indexes_dir)?;
    let index_path = indexes_dir.join(format!("{asset_index_id}.json"));
    progress("Reading asset index", 57);
    let index_bytes = get_or_download_to(asset_index, index_hash, &index_path)?;
    ensure_optional_launch_not_cancelled(cancelled)?;
    let index: AssetIndex = serde_json::from_slice(&index_bytes)
        .map_err(|e| format!("Minecraft asset index is invalid: {e}"))?;
    let objects_dir = assets_dir.join("objects");
    let asset_count = index.objects.len();
    let mut assets_completed = 0usize;
    let mut last_asset_progress = 58u8;
    for (name, object) in &index.objects {
        ensure_optional_launch_not_cancelled(cancelled)?;
        if object.hash.len() != 40 || !object.hash.chars().all(|c| c.is_ascii_hexdigit()) {
            return Err("Minecraft asset index contains an invalid object hash.".into());
        }
        let object_path = objects_dir.join(&object.hash[..2]).join(&object.hash);
        if !file_matches(&object_path, &object.hash)? {
            let url = format!(
                "https://resources.download.minecraft.net/{}/{}",
                &object.hash[..2],
                object.hash
            );
            let bytes = manifest::download(&url)?;
            ensure_optional_launch_not_cancelled(cancelled)?;
            if bytes.len() as u64 != object.size {
                return Err(format!(
                    "Downloaded Minecraft asset {} had an unexpected size.",
                    object.hash
                ));
            }
            verify_sha1(&bytes, &object.hash, "Minecraft asset")?;
            write_if_changed(&object_path, &bytes)?;
        }
        if index.virtual_assets {
            materialize_asset(
                &object_path,
                &game_dir.join("assets").join("virtual").join(asset_index_id),
                name,
                &object.hash,
            )?;
        }
        if index.map_to_resources {
            materialize_asset(
                &object_path,
                &game_dir.join("resources"),
                name,
                &object.hash,
            )?;
        }
        assets_completed += 1;
        let percent = if asset_count == 0 {
            85
        } else {
            58 + (assets_completed * 27 / asset_count) as u8
        };
        if percent > last_asset_progress {
            progress("Verifying game assets", percent);
            last_asset_progress = percent;
        }
    }

    let asset_index_id = asset_index_id.to_string();
    progress("Game files ready", 86);
    Ok(PreparedVersion {
        meta,
        libraries_dir,
        assets_dir,
        natives_dir,
        asset_index_id,
        classpath,
        client_downloaded,
    })
}

pub fn launch(
    account: Account,
    version_id: &str,
    game_dir: &str,
    java_path: &str,
    extra_jvm_args: &[String],
    memory: &Memory,
    resolution: Option<GameResolution>,
    _resource_packs: &[String],
    emitter: Arc<dyn EventEmitter>,
    children: &Mutex<HashMap<u32, Child>>,
    cancelled: &AtomicBool,
    progress: &mut impl FnMut(&str, u8),
) -> Result<LaunchResult, String> {
    let result = launch_inner(
        account,
        version_id,
        game_dir,
        java_path,
        extra_jvm_args,
        memory,
        resolution,
        emitter,
        children,
        cancelled,
        progress,
    );
    match result {
        Ok(pid) => Ok(LaunchResult {
            success: true,
            pid: Some(pid),
            error: None,
        }),
        Err(error) => Ok(LaunchResult::error(error)),
    }
}

fn launch_inner(
    account: Account,
    version_id: &str,
    game_dir: &str,
    java_path: &str,
    extra_jvm_args: &[String],
    memory: &Memory,
    resolution: Option<GameResolution>,
    emitter: Arc<dyn EventEmitter>,
    children: &Mutex<HashMap<u32, Child>>,
    cancelled: &AtomicBool,
    progress: &mut impl FnMut(&str, u8),
) -> Result<u32, String> {
    progress("Validating launch options", 6);
    ensure_launch_not_cancelled(cancelled)?;
    validate_version_id(version_id)?;
    if memory.min == 0 || memory.min > memory.max || memory.max > 65536 {
        return Err("Memory settings must satisfy 0 < minimum ≤ maximum ≤ 65536 MB.".into());
    }
    if let Some(resolution) = &resolution {
        if !(640..=7680).contains(&resolution.width) || !(360..=4320).contains(&resolution.height) {
            return Err("Custom resolution must be between 640×360 and 7680×4320.".into());
        }
    }
    if !Path::new(java_path).is_file() {
        return Err(
            "The selected Java executable does not exist. Detect or configure Java first.".into(),
        );
    }
    if account.username.trim().is_empty() {
        return Err("The selected account has no username.".into());
    }
    let is_offline = match account.account_type.as_str() {
        "offline" => true,
        "microsoft" => false,
        "mojang" => return Err(
            "Mojang authentication is retired. Migrate the account to Microsoft and sign in again."
                .into(),
        ),
        _ => return Err("The selected account type is not supported for launching.".into()),
    };
    if !is_offline && account.access_token.as_deref().unwrap_or("").is_empty() {
        return Err(
            "This online account has no access token. Sign in again before launching.".into(),
        );
    }
    let player_uuid = account.uuid.as_deref().unwrap_or("").replace('-', "");
    if player_uuid.len() != 32 || !player_uuid.chars().all(|c| c.is_ascii_hexdigit()) {
        return Err("The selected account has no valid Minecraft UUID.".into());
    }
    let output_redactions = account
        .access_token
        .as_deref()
        .filter(|token| token.len() >= 8)
        .map(|token| vec![token.to_string()])
        .unwrap_or_default();

    let game_dir = PathBuf::from(game_dir);
    if game_dir.as_os_str().is_empty() {
        return Err("Choose a game directory before launching.".into());
    }
    validate_enabled_mod_loader(version_id, &game_dir)?;
    ensure_launch_not_cancelled(cancelled)?;
    let PreparedVersion {
        meta,
        libraries_dir,
        assets_dir,
        natives_dir,
        asset_index_id: index_id,
        classpath,
        ..
    } = prepare_version_files(version_id, &game_dir, Some(cancelled), progress)?;
    ensure_launch_not_cancelled(cancelled)?;
    progress("Checking Java runtime", 88);
    if let Some(required) = meta
        .java_version
        .as_ref()
        .map(|version| version.major_version)
    {
        let actual = java::major_version(java_path)?;
        if actual < required {
            return Err(format!(
                "Minecraft {version_id} requires Java {required} or newer, but the selected runtime is Java {actual}. Choose a compatible Java runtime in Settings."
            ));
        }
    }
    ensure_launch_not_cancelled(cancelled)?;

    let mut jvm_args = vec![
        format!("-Xms{}M", memory.min),
        format!("-Xmx{}M", memory.max),
    ];
    let libraries_classpath = classpath.join(if cfg!(windows) { ";" } else { ":" });
    let mut game_args = Vec::new();
    if let Some(arguments) = &meta.arguments {
        for value in &arguments.jvm {
            append_argument(value, &mut jvm_args)?;
        }
        for value in &arguments.game {
            append_argument(value, &mut game_args)?;
        }
    } else {
        jvm_args.extend([
            format!("-Djava.library.path={}", natives_dir.to_string_lossy()),
            "-cp".into(),
            "${classpath}".into(),
        ]);
        if let Some(legacy) = &meta.minecraft_arguments {
            game_args.extend(legacy.split_whitespace().map(str::to_string));
        }
    }
    jvm_args.extend(extra_jvm_args.iter().cloned());
    let replacements = replacements(
        &account,
        &player_uuid,
        version_id,
        &game_dir,
        &assets_dir,
        &index_id,
        &libraries_dir,
        &natives_dir,
        &libraries_classpath,
        &meta.r#type,
    );
    let jvm_args = substitute_args(jvm_args, &replacements);
    let mut game_args = substitute_args(game_args, &replacements);
    if let Some(resolution) = resolution {
        game_args.extend([
            "--width".to_string(),
            resolution.width.to_string(),
            "--height".to_string(),
            resolution.height.to_string(),
        ]);
    }
    if game_args.is_empty() {
        game_args.extend([
            "--username".into(),
            account.username.clone(),
            "--version".into(),
            version_id.into(),
            "--gameDir".into(),
            game_dir.to_string_lossy().into_owned(),
            "--assetsDir".into(),
            assets_dir.to_string_lossy().into_owned(),
            "--assetIndex".into(),
            index_id.into(),
            "--uuid".into(),
            player_uuid.clone(),
            "--accessToken".into(),
            account.access_token.unwrap_or_else(|| "0".into()),
            "--userType".into(),
            if is_offline {
                "legacy".into()
            } else {
                "msa".into()
            },
        ]);
    }
    let logs_dir = game_dir.join("logs");
    progress("Preparing Java launch", 91);
    paths::ensure_directory(&logs_dir)?;
    let stdout_log_path = logs_dir.join("tanlauncher-launch.stdout.log");
    let stderr_log_path = logs_dir.join("tanlauncher-launch.stderr.log");
    let stdout_log = OpenOptions::new()
        .create(true)
        .truncate(true)
        .write(true)
        .open(&stdout_log_path)
        .map_err(|error| {
            format!(
                "Could not create Java startup log {}: {error}",
                stdout_log_path.display()
            )
        })?;
    let stderr_log = OpenOptions::new()
        .create(true)
        .truncate(true)
        .write(true)
        .open(&stderr_log_path)
        .map_err(|error| {
            format!(
                "Could not create Java startup log {}: {error}",
                stderr_log_path.display()
            )
        })?;

    let java_executable = preferred_java_executable(java_path);
    let mut command = Command::new(&java_executable);
    command
        .args(&jvm_args)
        .arg(&meta.main_class)
        .args(&game_args)
        .current_dir(&game_dir)
        .stdin(Stdio::null())
        .stdout(Stdio::piped())
        .stderr(Stdio::piped());
    #[cfg(windows)]
    command.creation_flags(CREATE_NO_WINDOW);
    progress("Starting Minecraft", 95);
    let mut child = command
        .spawn()
        .map_err(|e| format!("Could not start Java: {e}"))?;
    let pid = child.id();
    let Some(stdout) = child.stdout.take() else {
        let _ = child.kill();
        let _ = child.wait();
        return Err("Could not capture Minecraft output.".into());
    };
    let Some(stderr) = child.stderr.take() else {
        let _ = child.kill();
        let _ = child.wait();
        return Err("Could not capture Minecraft errors.".into());
    };
    let startup_detected = Arc::new(AtomicBool::new(false));
    if let Err(error) = spawn_game_output_reader(
        stdout,
        stdout_log,
        "stdout",
        output_redactions.clone(),
        Arc::clone(&emitter),
        Some(startup_detected.clone()),
    ) {
        let _ = child.kill();
        let _ = child.wait();
        return Err(error);
    }
    if let Err(error) = spawn_game_output_reader(
        stderr,
        stderr_log,
        "stderr",
        output_redactions,
        Arc::clone(&emitter),
        Some(startup_detected.clone()),
    ) {
        let _ = child.kill();
        let _ = child.wait();
        return Err(error);
    }

    let startup_deadline = Instant::now() + Duration::from_secs(15);
    let process_alive_since = Instant::now();
    let mut startup_stable_since = None;
    loop {
        if cancelled.load(Ordering::SeqCst) {
            let _ = child.kill();
            let _ = child.wait();
            return Err("Launch cancelled.".into());
        }
        match child.try_wait() {
            Ok(Some(status)) => {
                return Err(format!(
                    "Java exited during startup ({status}). Check {} and {} for details.",
                    stdout_log_path.display(),
                    stderr_log_path.display()
                ));
            }
            Ok(None) => {}
            Err(error) => {
                let _ = child.kill();
                let _ = child.wait();
                return Err(format!("Could not monitor Java startup: {error}"));
            }
        }
        if startup_detected.load(Ordering::SeqCst) {
            let stable_since = startup_stable_since.get_or_insert_with(Instant::now);
            if stable_since.elapsed() >= Duration::from_secs(3) {
                break;
            }
        }
        if process_alive_since.elapsed() >= Duration::from_secs(3) {
            break;
        }
        if Instant::now() >= startup_deadline {
            let _ = child.kill();
            let _ = child.wait();
            return Err(format!(
                "Minecraft did not reach a stable startup state within 15 seconds. Check {} and {} for details.",
                stdout_log_path.display(),
                stderr_log_path.display()
            ));
        }
        thread::sleep(Duration::from_millis(200));
    }

    let mut tracked = match children.lock() {
        Ok(tracked) => tracked,
        Err(_) => {
            let _ = child.kill();
            let _ = child.wait();
            return Err("Game process tracker is unavailable.".into());
        }
    };
    tracked.retain(|_, child| child.try_wait().ok().flatten().is_none());
    tracked.insert(pid, child);
    #[cfg(windows)]
    watch_windows_process(emitter, pid);
    progress("Minecraft started", 100);
    Ok(pid)
}

#[derive(Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct GameOutput {
    pub stream: &'static str,
    pub message: String,
}

fn spawn_game_output_reader<R>(
    output: R,
    mut log_file: std::fs::File,
    stream: &'static str,
    redactions: Vec<String>,
    emitter: Arc<dyn EventEmitter>,
    startup_detected: Option<Arc<AtomicBool>>,
) -> Result<(), String>
where
    R: Read + Send + 'static,
{
    thread::Builder::new()
        .name(format!("htr-game-{stream}-reader"))
        .spawn(move || {
            let mut reader = BufReader::new(output);
            let mut bytes = Vec::new();
            let mut logging_enabled = true;
            loop {
                bytes.clear();
                match reader.read_until(b'\n', &mut bytes) {
                    Ok(0) => break,
                    Ok(_) => {}
                    Err(error) => {
                        emit_game_output(
                            &emitter,
                            "system",
                            &format!("Could not read Minecraft {stream}: {error}"),
                        );
                        break;
                    }
                }

                let bytes = sanitize_output_line(&bytes, &redactions);
                if logging_enabled {
                    if let Err(error) = log_file.write_all(&bytes) {
                        emit_game_output(
                            &emitter,
                            "system",
                            &format!("Could not write Minecraft {stream} log: {error}"),
                        );
                        logging_enabled = false;
                    }
                }

                if let Some(message) = display_output_line(&bytes) {
                    if let Some(marker) = startup_detected.as_ref() {
                        if looks_like_game_started(&message) {
                            marker.store(true, Ordering::SeqCst);
                        }
                    }
                    emit_game_output(&emitter, stream, &message);
                }
            }
            if logging_enabled {
                if let Err(error) = log_file.flush() {
                    emit_game_output(
                        &emitter,
                        "system",
                        &format!("Could not flush Minecraft {stream} log: {error}"),
                    );
                }
            }
        })
        .map(|_| ())
        .map_err(|error| format!("Could not start the Minecraft {stream} log reader: {error}"))
}

fn display_output_line(bytes: &[u8]) -> Option<String> {
    let message = String::from_utf8_lossy(bytes);
    let message = message.trim_end_matches(&['\r', '\n'][..]);
    if message.is_empty() {
        return None;
    }
    Some(message.chars().take(16_384).collect())
}

fn looks_like_game_started(line: &str) -> bool {
    line.starts_with('[') && line.contains("Setting user:")
}

fn sanitize_output_line(bytes: &[u8], redactions: &[String]) -> Vec<u8> {
    let mut line = String::from_utf8_lossy(bytes).into_owned();
    for secret in redactions {
        line = line.replace(secret, "[REDACTED]");
    }
    line.into_bytes()
}

fn emit_game_output(emitter: &Arc<dyn EventEmitter>, stream: &'static str, message: &str) {
    emitter.game_output(GameOutput {
        stream,
        message: message.to_string(),
    });
}

fn ensure_launch_not_cancelled(cancelled: &AtomicBool) -> Result<(), String> {
    if cancelled.load(Ordering::SeqCst) {
        Err("Launch cancelled.".into())
    } else {
        Ok(())
    }
}

fn ensure_optional_launch_not_cancelled(cancelled: Option<&AtomicBool>) -> Result<(), String> {
    if let Some(cancelled) = cancelled {
        ensure_launch_not_cancelled(cancelled)?;
    }
    Ok(())
}

fn load_version_metadata(version_id: &str, local_path: &Path) -> Result<VersionMeta, String> {
    let manifest = manifest::fetch_manifest()?;
    if let Some(summary) = manifest
        .versions
        .iter()
        .find(|version| version.id == version_id)
    {
        let bytes = manifest::download(&summary.url)?;
        let expected = summary.sha1.as_deref().ok_or_else(|| {
            "Mojang manifest omitted the version metadata SHA-1; refusing to install it."
                .to_string()
        })?;
        verify_sha1(&bytes, expected, "version metadata")?;
        write_if_changed(local_path, &bytes)?;
        let meta: VersionMeta = serde_json::from_slice(&bytes)
            .map_err(|e| format!("Mojang version metadata is invalid: {e}"))?;
        if meta.id != version_id {
            return Err("Mojang version metadata ID did not match the requested version.".into());
        }
        return Ok(meta);
    }

    let child_bytes = fs::read(local_path).map_err(|_| {
        format!("Minecraft version {version_id} is not in Mojang's manifest and no installed version profile was found.")
    })?;
    let mut child: VersionMeta = serde_json::from_slice(&child_bytes)
        .map_err(|e| format!("Installed version profile is invalid: {e}"))?;
    if child.id != version_id {
        return Err("Installed version profile ID did not match the requested version.".into());
    }
    let parent_id = child.inherits_from.as_deref().ok_or_else(|| {
        format!("Version {version_id} is not a Mojang version and does not inherit from a supported base version.")
    })?;
    let parent = manifest
        .versions
        .iter()
        .find(|version| version.id == parent_id)
        .ok_or_else(|| {
            format!("Base Minecraft version {parent_id} is not in Mojang's manifest.")
        })?;
    let bytes = manifest::download(&parent.url)?;
    let expected = parent.sha1.as_deref().ok_or_else(|| {
        "Mojang manifest omitted the base metadata SHA-1; refusing to install it.".to_string()
    })?;
    verify_sha1(&bytes, expected, "base version metadata")?;
    let mut base: VersionMeta = serde_json::from_slice(&bytes)
        .map_err(|e| format!("Base Minecraft version metadata is invalid: {e}"))?;
    if base.id != parent_id {
        return Err("Base Minecraft metadata ID did not match its manifest entry.".into());
    }
    if !child.main_class.is_empty() {
        base.main_class = child.main_class;
    }
    base.libraries.append(&mut child.libraries);
    if let Some(mut child_arguments) = child.arguments {
        if let Some(base_arguments) = base.arguments.as_mut() {
            base_arguments.jvm.append(&mut child_arguments.jvm);
            base_arguments.game.append(&mut child_arguments.game);
        } else {
            base.arguments = Some(child_arguments);
        }
    }
    if child.minecraft_arguments.is_some() {
        base.minecraft_arguments = child.minecraft_arguments;
    }
    if child.java_version.is_some() {
        base.java_version = child.java_version;
    }
    if !child.r#type.is_empty() {
        base.r#type = child.r#type;
    }
    base.id = version_id.to_string();
    if base.main_class.is_empty() {
        return Err("Installed loader profile does not specify a Java main class.".into());
    }
    write_if_changed(local_path, &child_bytes)?;
    Ok(base)
}

fn library_artifact(library: &Library) -> Result<Option<Download>, String> {
    if let Some(downloads) = &library.downloads {
        return Ok(downloads.artifact.clone());
    }

    let repository = library.url.as_deref().ok_or_else(|| {
        format!(
            "Minecraft library {} has neither artifact metadata nor a Maven repository URL.",
            library.name
        )
    })?;
    manifest::validate_https_url(repository)?;

    let (coordinate, extension) = library
        .name
        .split_once('@')
        .map_or((library.name.as_str(), "jar"), |(coordinate, extension)| {
            (coordinate, extension)
        });
    let parts: Vec<&str> = coordinate.split(':').collect();
    if !(3..=4).contains(&parts.len())
        || parts.iter().any(|part| !valid_maven_segment(part))
        || extension.is_empty()
        || !extension
            .chars()
            .all(|character| character.is_ascii_alphanumeric())
    {
        return Err(format!(
            "Minecraft library {} has an invalid Maven coordinate.",
            library.name
        ));
    }
    let group_path = parts[0].split('.').collect::<Vec<_>>();
    if group_path.iter().any(|part| !valid_maven_segment(part)) {
        return Err(format!(
            "Minecraft library {} has an invalid Maven group.",
            library.name
        ));
    }

    let group = group_path.join("/");
    let artifact = parts[1];
    let version = parts[2];
    let classifier = parts
        .get(3)
        .map_or(String::new(), |value| format!("-{value}"));
    let relative_path =
        format!("{group}/{artifact}/{version}/{artifact}-{version}{classifier}.{extension}");
    safe_join(Path::new(""), &relative_path)?;
    let url = format!("{}/{}", repository.trim_end_matches('/'), relative_path);
    manifest::validate_https_url(&url)?;

    Ok(Some(Download {
        url,
        sha1: library.sha1.clone(),
        size: library.size,
        path: Some(relative_path),
        id: None,
    }))
}

fn validate_enabled_mod_loader(version_id: &str, game_dir: &Path) -> Result<(), String> {
    if version_id.starts_with("fabric-loader-") || !game_dir.is_dir() {
        return Ok(());
    }

    let installed = downloads::list_installed_mods(&game_dir.to_string_lossy())?;
    let enabled_count = installed
        .iter()
        .filter(|mod_file| {
            mod_file.enabled && mod_file.file_name != crate::htr_client::TAN_CLIENT_FILE_NAME
        })
        .count();
    if enabled_count > 0 {
        return Err(format!(
            "Found {enabled_count} enabled mod JAR(s), but the selected version {version_id} is vanilla. Mods cannot load without Fabric. Open Mods, install Fabric for this Minecraft version, then launch the Fabric profile."
        ));
    }
    Ok(())
}

fn fetch_fabric_library_checksum(url: &str) -> Result<String, String> {
    let parsed = reqwest::Url::parse(url).map_err(|_| "Invalid Fabric library URL.".to_string())?;
    if parsed.scheme() != "https"
        || parsed.host_str() != Some("maven.fabricmc.net")
        || !parsed.username().is_empty()
        || parsed.password().is_some()
    {
        return Err(
            "Checksum sidecars are only accepted from Fabric's official Maven host.".into(),
        );
    }

    let sidecar = manifest::download(&format!("{url}.sha1"))?;
    parse_fabric_library_checksum(&sidecar)
}

fn parse_fabric_library_checksum(sidecar: &[u8]) -> Result<String, String> {
    let checksum = std::str::from_utf8(sidecar)
        .map_err(|_| "Fabric Maven returned a non-text SHA-1 checksum.".to_string())?
        .trim()
        .to_string();
    if checksum.len() != 40
        || !checksum
            .chars()
            .all(|character| character.is_ascii_hexdigit())
    {
        return Err("Fabric Maven returned an invalid SHA-1 checksum.".into());
    }
    Ok(checksum)
}

fn valid_maven_segment(value: &str) -> bool {
    !value.is_empty()
        && value != "."
        && value != ".."
        && value
            .chars()
            .all(|character| character.is_ascii_alphanumeric() || "._-+".contains(character))
}

fn get_or_download_to(download: &Download, checksum: &str, path: &Path) -> Result<Vec<u8>, String> {
    if checksum.len() != 40 || !checksum.chars().all(|c| c.is_ascii_hexdigit()) {
        return Err("Mojang metadata contained an invalid SHA-1 checksum.".into());
    }
    if file_matches(path, checksum)? {
        return fs::read(path)
            .map_err(|e| format!("Could not read verified file {}: {e}", path.display()));
    }
    let bytes = manifest::download(&download.url)?;
    if let Some(size) = download.size {
        if bytes.len() as u64 != size {
            return Err(format!(
                "Downloaded file {} had an unexpected size.",
                download.url
            ));
        }
    }
    verify_sha1(&bytes, checksum, "Minecraft download")?;
    write_if_changed(path, &bytes)?;
    Ok(bytes)
}

fn verify_sha1(bytes: &[u8], expected: &str, description: &str) -> Result<(), String> {
    let actual = format!("{:x}", Sha1::digest(bytes));
    if !actual.eq_ignore_ascii_case(expected) {
        return Err(format!("{description} failed SHA-1 validation."));
    }
    Ok(())
}

fn file_matches(path: &Path, expected: &str) -> Result<bool, String> {
    if !path.is_file() {
        return Ok(false);
    }
    let bytes = fs::read(path).map_err(|e| format!("Could not verify {}: {e}", path.display()))?;
    Ok(format!("{:x}", Sha1::digest(bytes)).eq_ignore_ascii_case(expected))
}

fn write_if_changed(path: &Path, bytes: &[u8]) -> Result<(), String> {
    if fs::read(path)
        .map(|existing| existing == bytes)
        .unwrap_or(false)
    {
        return Ok(());
    }
    paths::atomic_write(path, bytes)
}

fn safe_join(root: &Path, relative: &str) -> Result<PathBuf, String> {
    let path = Path::new(relative);
    if path.is_absolute()
        || path
            .components()
            .any(|c| !matches!(c, Component::Normal(_)))
    {
        return Err("Mojang metadata contains an unsafe download path.".into());
    }
    Ok(root.join(path))
}

fn materialize_asset(source: &Path, root: &Path, name: &str, hash: &str) -> Result<(), String> {
    let destination = safe_join(root, name)?;
    if file_matches(&destination, hash)? {
        return Ok(());
    }
    if let Some(parent) = destination.parent() {
        paths::ensure_directory(parent)?;
    }
    if destination.exists() {
        fs::remove_file(&destination)
            .map_err(|e| format!("Could not replace virtual Minecraft asset: {e}"))?;
    }
    if fs::hard_link(source, &destination).is_err() {
        fs::copy(source, &destination)
            .map_err(|e| format!("Could not materialize Minecraft asset: {e}"))?;
    }
    Ok(())
}

fn safe_component(value: &str) -> bool {
    !value.is_empty()
        && value
            .chars()
            .all(|c| c.is_ascii_alphanumeric() || "._-".contains(c))
}

fn extract_natives(bytes: &[u8], destination: &Path) -> Result<(), String> {
    let mut archive = zip::ZipArchive::new(Cursor::new(bytes))
        .map_err(|e| format!("Native library is not a valid ZIP archive: {e}"))?;
    for index in 0..archive.len() {
        let mut entry = archive
            .by_index(index)
            .map_err(|e| format!("Could not read native archive: {e}"))?;
        if entry.is_dir() {
            continue;
        }
        let name = entry.name().to_string();
        if name.starts_with("META-INF/") || name.starts_with("META-INF\\") {
            continue;
        }
        let relative = safe_join(Path::new(""), &name)?;
        let output = destination.join(relative);
        if !output.starts_with(destination) {
            return Err("Native archive contains an unsafe file path.".into());
        }
        if let Some(parent) = output.parent() {
            paths::ensure_directory(parent)?;
        }
        let mut file = fs::File::create(&output)
            .map_err(|e| format!("Could not extract native library: {e}"))?;
        std::io::copy(&mut entry, &mut file)
            .map_err(|e| format!("Could not extract native library: {e}"))?;
        file.flush()
            .map_err(|e| format!("Could not finish extracting native library: {e}"))?;
    }
    Ok(())
}

fn current_os_name() -> &'static str {
    if cfg!(windows) {
        "windows"
    } else if cfg!(target_os = "macos") {
        "osx"
    } else {
        "linux"
    }
}

fn os_rule_matches(rule: &Rule) -> bool {
    if let Some(os) = &rule.os {
        if let Some(name) = &os.name {
            if name != current_os_name() {
                return false;
            }
        }
        if let Some(arch) = &os.arch {
            let current = match std::env::consts::ARCH {
                "x86_64" => "x86_64",
                "x86" => "x86",
                "aarch64" => "aarch64",
                other => other,
            };
            if arch != current {
                return false;
            }
        }
        if let Some(version) = &os.version {
            let current = os_version();
            if regex::Regex::new(version)
                .map(|pattern| !pattern.is_match(&current))
                .unwrap_or(true)
            {
                return false;
            }
        }
    }
    if let Some(features) = &rule.features {
        if features.values().any(|required| *required) {
            return false;
        }
    }
    true
}

fn os_version() -> String {
    static VERSION: OnceLock<String> = OnceLock::new();
    VERSION.get_or_init(detect_os_version).clone()
}

fn detect_os_version() -> String {
    #[cfg(windows)]
    {
        use winreg::{enums::HKEY_LOCAL_MACHINE, RegKey};
        let current = RegKey::predef(HKEY_LOCAL_MACHINE)
            .open_subkey(r"SOFTWARE\Microsoft\Windows NT\CurrentVersion");
        if let Ok(key) = current {
            let major = key
                .get_value::<u32, _>("CurrentMajorVersionNumber")
                .unwrap_or(10);
            let minor = key
                .get_value::<u32, _>("CurrentMinorVersionNumber")
                .unwrap_or(0);
            let build = key
                .get_value::<String, _>("CurrentBuildNumber")
                .unwrap_or_default();
            return format!("{major}.{minor}.{build}");
        }
        String::new()
    }
    #[cfg(target_os = "macos")]
    {
        Command::new("sw_vers")
            .arg("-productVersion")
            .output()
            .ok()
            .filter(|output| output.status.success())
            .map(|output| String::from_utf8_lossy(&output.stdout).trim().to_string())
            .unwrap_or_default()
    }
    #[cfg(all(unix, not(target_os = "macos")))]
    {
        Command::new("uname")
            .arg("-r")
            .output()
            .ok()
            .filter(|output| output.status.success())
            .map(|output| String::from_utf8_lossy(&output.stdout).trim().to_string())
            .unwrap_or_default()
    }
    #[cfg(not(any(windows, unix)))]
    {
        String::new()
    }
}

fn allowed_by_rules(rules: Option<&[Rule]>) -> bool {
    let Some(rules) = rules else { return true };
    let mut allowed = false;
    for rule in rules {
        if os_rule_matches(rule) {
            allowed = rule.action == "allow";
        }
    }
    allowed
}

fn append_argument(value: &serde_json::Value, output: &mut Vec<String>) -> Result<(), String> {
    match value {
        serde_json::Value::String(argument) => output.push(argument.clone()),
        serde_json::Value::Object(object) => {
            let Some(rules) = object.get("rules").and_then(serde_json::Value::as_array) else {
                return Err("Minecraft argument entry had no rules array.".into());
            };
            let rule_values: Result<Vec<Rule>, _> =
                serde_json::from_value(serde_json::Value::Array(rules.clone()));
            let rules =
                rule_values.map_err(|e| format!("Minecraft argument rules were invalid: {e}"))?;
            if !allowed_by_rules(Some(&rules)) {
                return Ok(());
            }
            let value = object
                .get("value")
                .ok_or_else(|| "Minecraft argument entry had no value.".to_string())?;
            match value {
                serde_json::Value::String(argument) => output.push(argument.clone()),
                serde_json::Value::Array(arguments) => {
                    for argument in arguments {
                        output.push(
                            argument
                                .as_str()
                                .ok_or_else(|| {
                                    "Minecraft argument value must be text.".to_string()
                                })?
                                .to_string(),
                        );
                    }
                }
                _ => {
                    return Err("Minecraft argument value must be text or an array of text.".into())
                }
            }
        }
        _ => return Err("Minecraft argument entry had an unexpected type.".into()),
    }
    Ok(())
}

fn replacements(
    account: &Account,
    uuid: &str,
    version_id: &str,
    game_dir: &Path,
    assets_dir: &Path,
    asset_index: &str,
    libraries_dir: &Path,
    natives_dir: &Path,
    classpath: &str,
    version_type: &str,
) -> HashMap<String, String> {
    let mut map = HashMap::new();
    let access_token = account.access_token.as_deref().unwrap_or("0");
    let values = [
        ("${auth_player_name}", account.username.as_str()),
        ("${auth_uuid}", uuid),
        ("${auth_access_token}", access_token),
        (
            "${user_type}",
            if account.account_type == "offline" {
                "legacy"
            } else {
                "msa"
            },
        ),
        ("${version_name}", version_id),
        (
            "${version_type}",
            if version_type.is_empty() {
                "release"
            } else {
                version_type
            },
        ),
        ("${game_directory}", &game_dir.to_string_lossy()),
        ("${assets_root}", &assets_dir.to_string_lossy()),
        ("${assets_index_name}", asset_index),
        ("${library_directory}", &libraries_dir.to_string_lossy()),
        ("${natives_directory}", &natives_dir.to_string_lossy()),
        ("${classpath}", classpath),
        (
            "${classpath_separator}",
            if cfg!(windows) { ";" } else { ":" },
        ),
        ("${launcher_name}", "HTRLauncher"),
        ("${launcher_version}", "0.1.0"),
        ("${clientid}", ""),
        ("${auth_xuid}", account.xuid.as_deref().unwrap_or_default()),
        ("${user_properties}", "{}"),
    ];
    for (key, value) in values {
        map.insert(key.into(), value.into());
    }
    map
}

fn substitute_args(args: Vec<String>, replacements: &HashMap<String, String>) -> Vec<String> {
    args.into_iter()
        .map(|mut argument| {
            for (key, value) in replacements {
                argument = argument.replace(key, value);
            }
            argument
        })
        .collect()
}

#[cfg(test)]
mod tests {
    use super::LaunchState;

    #[test]
    fn launch_state_transitions_cover_success_error_cancel_and_retry() {
        use LaunchState::*;
        assert_eq!(Idle.transition(Preparing), Some(Preparing));
        assert_eq!(Preparing.transition(Downloading), Some(Downloading));
        assert_eq!(Downloading.transition(Verifying), Some(Verifying));
        assert_eq!(Verifying.transition(Starting), Some(Starting));
        assert_eq!(Starting.transition(Success), Some(Success));
        assert_eq!(Starting.transition(Error), Some(Error));
        assert_eq!(Downloading.transition(Cancelled), Some(Cancelled));
        assert_eq!(Error.transition(Preparing), Some(Preparing));
        assert_eq!(Cancelled.transition(Idle), Some(Idle));
        assert_eq!(Success.transition(Downloading), None);
    }
    use super::{
        display_output_line, ensure_launch_not_cancelled, library_artifact, list_local_versions,
        looks_like_game_started, parse_fabric_library_checksum, sanitize_output_line,
        validate_enabled_mod_loader, Library,
    };
    use std::{
        fs,
        sync::atomic::{AtomicBool, Ordering},
        time::SystemTime,
    };

    #[test]
    fn game_output_lines_are_trimmed_bounded_and_utf8_safe() {
        assert_eq!(
            display_output_line("Minecraft ready\r\n".as_bytes()).as_deref(),
            Some("Minecraft ready")
        );
        assert_eq!(display_output_line(b"\xff\n").as_deref(), Some("\u{fffd}"));
        assert!(display_output_line(b"\r\n").is_none());
        let long_line = format!("{}x", "a".repeat(16_384));
        assert_eq!(
            display_output_line(long_line.as_bytes()).map(|line| line.chars().count()),
            Some(16_384)
        );
    }

    #[test]
    fn crash_report_metadata_does_not_count_as_game_startup() {
        assert!(looks_like_game_started(
            "[Render thread/INFO]: Setting user: Example"
        ));
        assert!(!looks_like_game_started(
            "\tBackend library: LWJGL version 3.3.3-snapshot"
        ));
        assert!(!looks_like_game_started(
            "#@!@# Game crashed! Crash report saved to: latest.txt"
        ));
    }

    #[test]
    fn game_output_redacts_access_tokens_before_saving_or_emitting() {
        let line = b"auth token=secret-access-token";
        let sanitized = sanitize_output_line(line, &["secret-access-token".to_string()]);
        assert_eq!(
            String::from_utf8(sanitized).expect("sanitized output should be UTF-8"),
            "auth token=[REDACTED]"
        );
    }

    #[test]
    fn launch_cancellation_is_reported_before_starting_the_game() {
        let cancelled = AtomicBool::new(true);
        assert_eq!(
            ensure_launch_not_cancelled(&cancelled),
            Err("Launch cancelled.".into())
        );

        cancelled.store(false, Ordering::SeqCst);
        assert!(ensure_launch_not_cancelled(&cancelled).is_ok());
    }

    #[test]
    fn lists_only_valid_installed_version_profiles() {
        let nonce = SystemTime::now()
            .duration_since(SystemTime::UNIX_EPOCH)
            .expect("system clock should be after Unix epoch")
            .as_nanos();
        let game_dir = std::env::temp_dir().join(format!(
            "tan-launcher-local-versions-test-{}-{nonce}",
            std::process::id()
        ));
        let versions_dir = game_dir.join("versions");
        let fabric_id = "fabric-loader-0.20.1-1.21.11";
        let release_id = "1.21.11";
        fs::create_dir_all(versions_dir.join(fabric_id)).expect("create Fabric profile folder");
        fs::create_dir_all(versions_dir.join(release_id)).expect("create release profile folder");
        fs::create_dir_all(versions_dir.join("missing-profile"))
            .expect("create incomplete profile");
        fs::write(
            versions_dir
                .join(fabric_id)
                .join(format!("{fabric_id}.json")),
            format!(r#"{{"id":"{fabric_id}","mainClass":"net.fabricmc.loader.impl.launch.knot.KnotClient"}}"#),
        )
        .expect("write Fabric profile metadata");
        fs::write(
            versions_dir
                .join(release_id)
                .join(format!("{release_id}.json")),
            format!(r#"{{"id":"{release_id}","mainClass":"net.minecraft.client.main.Main"}}"#),
        )
        .expect("write release profile metadata");
        fs::write(
            versions_dir
                .join("missing-profile")
                .join("missing-profile.json"),
            r#"{"id":"missing-profile"}"#,
        )
        .expect("write incomplete profile metadata");

        let result =
            list_local_versions(&game_dir.to_string_lossy()).expect("list installed profiles");
        let _ = fs::remove_dir_all(&game_dir);

        assert_eq!(result, vec![release_id.to_string(), fabric_id.to_string()]);
    }

    #[test]
    fn resolves_fabric_maven_library_without_downloads_block() {
        let library: Library = serde_json::from_str(
            r#"{
                "name":"org.ow2.asm:asm:9.10.1",
                "url":"https://maven.fabricmc.net/",
                "sha1":"ada2141c0cc52ee8f5c48cd5fa4ce0e794f22236",
                "size":126151
            }"#,
        )
        .expect("Fabric library metadata should deserialize");

        let artifact = library_artifact(&library)
            .expect("Maven metadata should resolve")
            .expect("library should have a downloadable artifact");

        assert_eq!(
            artifact.url,
            "https://maven.fabricmc.net/org/ow2/asm/asm/9.10.1/asm-9.10.1.jar"
        );
        assert_eq!(
            artifact.sha1.as_deref(),
            Some("ada2141c0cc52ee8f5c48cd5fa4ce0e794f22236")
        );
        assert_eq!(artifact.size, Some(126151));
    }

    #[test]
    fn rejects_unsafe_maven_library_coordinates() {
        let library: Library = serde_json::from_str(
            r#"{"name":"org.ow2.asm:asm:../escape","url":"https://maven.fabricmc.net/"}"#,
        )
        .expect("library metadata should deserialize");

        assert!(library_artifact(&library).is_err());
    }

    #[test]
    fn parses_only_valid_fabric_sha1_sidecars() {
        assert_eq!(
            parse_fabric_library_checksum(b"ada2141c0cc52ee8f5c48cd5fa4ce0e794f22236\n")
                .expect("valid sidecar checksum"),
            "ada2141c0cc52ee8f5c48cd5fa4ce0e794f22236"
        );
        assert!(parse_fabric_library_checksum(b"not-a-checksum").is_err());
    }

    #[test]
    fn refuses_to_silently_launch_enabled_mods_on_vanilla() {
        let nonce = SystemTime::now()
            .duration_since(SystemTime::UNIX_EPOCH)
            .expect("system clock should be after Unix epoch")
            .as_nanos();
        let game_dir = std::env::temp_dir().join(format!(
            "tan-launcher-mod-loader-test-{}-{nonce}",
            std::process::id()
        ));
        let mods_dir = game_dir.join("mods");
        fs::create_dir_all(&mods_dir).expect("create mods folder");
        fs::write(mods_dir.join("example.jar"), b"jar").expect("create mod file");

        let vanilla = validate_enabled_mod_loader("1.21.11", &game_dir);
        let fabric = validate_enabled_mod_loader("fabric-loader-0.20.1-1.21.11", &game_dir);
        let _ = fs::remove_dir_all(&game_dir);

        assert!(vanilla
            .expect_err("vanilla must not silently launch enabled mods")
            .contains("Mods cannot load without Fabric"));
        assert!(fabric.is_ok());
    }

    #[test]
    fn launcher_managed_tan_client_does_not_block_vanilla_launch() {
        let nonce = SystemTime::now()
            .duration_since(SystemTime::UNIX_EPOCH)
            .expect("system clock should be after Unix epoch")
            .as_nanos();
        let game_dir = std::env::temp_dir().join(format!(
            "tan-launcher-client-mod-loader-test-{}-{nonce}",
            std::process::id()
        ));
        let mods_dir = game_dir.join("mods");
        fs::create_dir_all(&mods_dir).expect("create mods folder");
        fs::write(
            mods_dir.join(crate::htr_client::TAN_CLIENT_FILE_NAME),
            b"managed client jar",
        )
        .expect("create Tan Client mod file");

        let result = validate_enabled_mod_loader("1.21.11", &game_dir);
        let _ = fs::remove_dir_all(&game_dir);

        assert!(result.is_ok());
    }
}
