// [ADDED] Locate Java runtimes using environment, PATH, standard Windows directories, and registry.
use std::{
    collections::BTreeSet,
    env,
    fs::{self, File},
    io::Write,
    path::{Path, PathBuf},
    process::Command,
    time::{SystemTime, UNIX_EPOCH},
};

use serde::Deserialize;
use sha2::{Digest, Sha256};

#[cfg(windows)]
use std::os::windows::process::CommandExt;

#[cfg(windows)]
const CREATE_NO_WINDOW: u32 = 0x08000000;

const MAX_RUNTIME_ARCHIVE_BYTES: u64 = 512 * 1024 * 1024;

pub fn detect_java() -> Result<Vec<String>, String> {
    let mut candidates = BTreeSet::new();
    if let Some(home) = env::var_os("JAVA_HOME") {
        add_java(&mut candidates, PathBuf::from(home));
    }

    if let Some(path) = env::var_os("PATH") {
        for directory in env::split_paths(&path) {
            add_executable(&mut candidates, directory.join(java_executable()));
        }
    }

    #[cfg(windows)]
    {
        for variable in ["ProgramFiles", "ProgramFiles(x86)", "ProgramW6432"] {
            if let Some(root) = env::var_os(variable) {
                let root = PathBuf::from(root);
                for vendor in [
                    "Java",
                    "Eclipse Adoptium",
                    "Microsoft",
                    "Zulu",
                    "Amazon Corretto",
                    "BellSoft",
                ] {
                    if let Ok(entries) = std::fs::read_dir(root.join(vendor)) {
                        for entry in entries.flatten() {
                            add_java(&mut candidates, entry.path());
                        }
                    }
                }
            }
        }
        add_registry_java(&mut candidates);
    }

    Ok(candidates
        .into_iter()
        .map(|path| path.to_string_lossy().into_owned())
        .collect())
}

pub fn detect_java_for_major(required_major: u32) -> Result<Vec<String>, String> {
    let mut matching = Vec::new();
    for candidate in detect_java()? {
        if major_version(&candidate).ok() == Some(required_major) {
            matching.push(candidate);
        }
    }
    Ok(matching)
}

pub fn ensure_runtime(
    required_major: u32,
    app_data_dir: &Path,
    preferred_java: Option<&str>,
) -> Result<String, String> {
    if !matches!(required_major, 21 | 25) {
        return Err(format!(
            "Automatic Java installation does not support Java {required_major}."
        ));
    }

    if let Some(preferred) = preferred_java {
        if Path::new(preferred).is_file() && major_version(preferred).ok() == Some(required_major) {
            return Ok(preferred.to_string());
        }
    }
    let java_root = app_data_dir.join("java");
    let managed_root = java_root.join(required_major.to_string());
    if managed_root.exists() {
        if let Some(java_path) = find_java_binary(&managed_root, 0)? {
            let java_path = java_path.to_string_lossy().into_owned();
            if major_version(&java_path).ok() == Some(required_major) {
                return Ok(java_path);
            }
        }
        return Err(format!(
            "The managed Java {required_major} runtime is incomplete at {}. Remove that runtime folder and retry.",
            managed_root.display()
        ));
    }

    for candidate in detect_java()? {
        if major_version(&candidate).ok() == Some(required_major) {
            return Ok(candidate);
        }
    }

    let download = runtime_download_info(required_major)?;
    fs::create_dir_all(&java_root)
        .map_err(|error| format!("Could not create the managed Java folder: {error}"))?;
    let nonce = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_nanos();
    let staging_root = java_root.join(format!(
        ".staging-{required_major}-{}-{nonce}",
        std::process::id()
    ));
    let extracted_root = staging_root.join("runtime");
    let archive_path = staging_root.join(format!("runtime.{}", download.archive_extension));
    fs::create_dir_all(&extracted_root).map_err(|error| {
        format!("Could not prepare Java {required_major} installation: {error}")
    })?;

    let installation = (|| {
        download_runtime_archive(&download, &archive_path)?;
        extract_runtime_archive(&archive_path, &extracted_root)?;
        let java_path = find_java_binary(&extracted_root, 0)?.ok_or_else(|| {
            format!(
                "The downloaded Java {required_major} runtime did not contain a Java executable."
            )
        })?;
        if major_version(&java_path.to_string_lossy()).ok() != Some(required_major) {
            return Err(format!(
                "The downloaded runtime is not Java {required_major}; refusing to install it."
            ));
        }
        let relative_java_path = java_path
            .strip_prefix(&extracted_root)
            .map_err(|_| "Could not locate the downloaded Java executable safely.".to_string())?
            .to_path_buf();
        fs::remove_file(&archive_path)
            .map_err(|error| format!("Could not remove the downloaded Java archive: {error}"))?;
        fs::rename(&extracted_root, &managed_root)
            .map_err(|error| format!("Could not install managed Java {required_major}: {error}"))?;
        fs::remove_dir(&staging_root).map_err(|error| {
            format!("Could not clean the Java installation staging folder: {error}")
        })?;
        Ok(managed_root
            .join(relative_java_path)
            .to_string_lossy()
            .into_owned())
    })();

    match installation {
        Ok(java_path) => Ok(java_path),
        Err(error) => {
            if staging_root.exists() {
                if let Err(cleanup_error) = fs::remove_dir_all(&staging_root) {
                    return Err(format!(
                        "{error} Additionally, the temporary Java installation folder could not be removed: {cleanup_error}"
                    ));
                }
            }
            Err(error)
        }
    }
}

#[derive(Deserialize)]
struct AdoptiumAsset {
    binary: AdoptiumBinary,
}

#[derive(Deserialize)]
struct AdoptiumBinary {
    architecture: String,
    os: String,
    package: AdoptiumPackage,
}

#[derive(Deserialize)]
struct AdoptiumPackage {
    checksum: String,
    link: String,
}

struct RuntimeDownload {
    url: String,
    checksum: String,
    archive_extension: &'static str,
}

fn runtime_download_info(required_major: u32) -> Result<RuntimeDownload, String> {
    let os = if cfg!(target_os = "windows") {
        "windows"
    } else if cfg!(target_os = "linux") {
        "linux"
    } else if cfg!(target_os = "macos") {
        "mac"
    } else {
        return Err(
            "Automatic Java installation is not supported on this operating system.".into(),
        );
    };
    let arch = if cfg!(target_arch = "x86_64") {
        "x64"
    } else if cfg!(target_arch = "aarch64") {
        "aarch64"
    } else {
        return Err(
            "Automatic Java installation is not supported for this processor architecture.".into(),
        );
    };
    let archive_extension = if cfg!(target_os = "windows") {
        "zip"
    } else {
        "tar.gz"
    };
    let metadata_url = format!(
        "https://api.adoptium.net/v3/assets/latest/{required_major}/hotspot?architecture={arch}&image_type=jdk&os={os}&vendor=eclipse"
    );
    let metadata_bytes = crate::manifest::download(&metadata_url)
        .map_err(|error| format!("Could not fetch Java {required_major} metadata: {error}"))?;
    let assets: Vec<AdoptiumAsset> = serde_json::from_slice(&metadata_bytes)
        .map_err(|error| format!("Adoptium returned invalid Java metadata: {error}"))?;
    let asset = assets
        .into_iter()
        .find(|asset| asset.binary.os == os && asset.binary.architecture == arch)
        .ok_or_else(|| {
            format!("Adoptium does not publish Java {required_major} for {os}/{arch}.")
        })?;
    let download_url = reqwest::Url::parse(&asset.binary.package.link)
        .map_err(|_| "Adoptium returned an invalid Java download URL.".to_string())?;
    if download_url.scheme() != "https" || download_url.host_str() != Some("github.com") {
        return Err(
            "Adoptium returned a Java download outside its official HTTPS release host.".into(),
        );
    }
    if asset.binary.package.checksum.len() != 64
        || !asset
            .binary
            .package
            .checksum
            .chars()
            .all(|character| character.is_ascii_hexdigit())
    {
        return Err("Adoptium returned a malformed Java SHA-256 checksum.".into());
    }
    Ok(RuntimeDownload {
        url: asset.binary.package.link,
        checksum: asset.binary.package.checksum,
        archive_extension,
    })
}

fn download_runtime_archive(download: &RuntimeDownload, destination: &Path) -> Result<(), String> {
    let archive_bytes = crate::download_manager::download_bytes(
        &download.url,
        "Java runtime archive",
        MAX_RUNTIME_ARCHIVE_BYTES,
        |url| crate::manifest::validate_https_url(url.as_str()),
    )?;
    let mut hasher = Sha256::new();
    hasher.update(&archive_bytes);
    let mut archive = File::create(destination)
        .map_err(|error| format!("Could not save the Java runtime download: {error}"))?;
    archive
        .write_all(&archive_bytes)
        .map_err(|error| format!("Could not save the Java runtime download: {error}"))?;
    if !to_hex(&hasher.finalize()).eq_ignore_ascii_case(&download.checksum) {
        return Err("The downloaded Java runtime failed SHA-256 validation.".into());
    }
    archive
        .flush()
        .map_err(|error| format!("Could not finish saving the Java runtime download: {error}"))
}

fn to_hex(bytes: &[u8]) -> String {
    const HEX: &[u8; 16] = b"0123456789abcdef";
    let mut encoded = String::with_capacity(bytes.len() * 2);
    for byte in bytes {
        encoded.push(HEX[(*byte >> 4) as usize] as char);
        encoded.push(HEX[(*byte & 0x0f) as usize] as char);
    }
    encoded
}

#[cfg(windows)]
fn extract_runtime_archive(archive_path: &Path, destination: &Path) -> Result<(), String> {
    let archive_file = File::open(archive_path)
        .map_err(|error| format!("Could not open the downloaded Java archive: {error}"))?;
    let mut archive = zip::ZipArchive::new(archive_file)
        .map_err(|error| format!("The downloaded Java ZIP is invalid: {error}"))?;
    archive
        .extract(destination)
        .map_err(|error| format!("Could not unpack the Java runtime: {error}"))
}

#[cfg(not(windows))]
fn extract_runtime_archive(archive_path: &Path, destination: &Path) -> Result<(), String> {
    let archive_file = File::open(archive_path)
        .map_err(|error| format!("Could not open the downloaded Java archive: {error}"))?;
    let decoder = flate2::read::GzDecoder::new(archive_file);
    let mut archive = tar::Archive::new(decoder);
    archive
        .unpack(destination)
        .map_err(|error| format!("Could not unpack the Java runtime: {error}"))
}

fn find_java_binary(root: &Path, depth: usize) -> Result<Option<PathBuf>, String> {
    if depth > 5 {
        return Ok(None);
    }
    let binary = root.join("bin").join(java_executable());
    if binary.is_file() {
        return Ok(Some(binary));
    }
    if !root.is_dir() {
        return Ok(None);
    }
    for entry in fs::read_dir(root)
        .map_err(|error| format!("Could not inspect the managed Java runtime: {error}"))?
    {
        let path = entry
            .map_err(|error| format!("Could not inspect the managed Java runtime: {error}"))?
            .path();
        let metadata = fs::symlink_metadata(&path).map_err(|error| {
            format!(
                "Could not inspect Java runtime entry {}: {error}",
                path.display()
            )
        })?;
        if metadata.is_dir() && !metadata.file_type().is_symlink() {
            if let Some(binary) = find_java_binary(&path, depth + 1)? {
                return Ok(Some(binary));
            }
        }
    }
    Ok(None)
}

pub fn major_version(java_path: &str) -> Result<u32, String> {
    let output = hidden_java(Path::new(java_path))
        .arg("-version")
        .output()
        .map_err(|error| format!("Could not query the selected Java runtime: {error}"))?;
    if !output.status.success() {
        return Err("The selected Java runtime failed its version check.".into());
    }

    let version = format!(
        "{}{}",
        String::from_utf8_lossy(&output.stdout),
        String::from_utf8_lossy(&output.stderr)
    );
    parse_java_major(&version)
        .ok_or_else(|| "Could not determine the selected Java runtime version.".into())
}

fn parse_java_major(output: &str) -> Option<u32> {
    output.lines().find_map(|line| {
        let (_, version) = line.split_once("version")?;
        let version = version.split_whitespace().next()?.trim_matches('"');
        let version = version.strip_prefix("1.").unwrap_or(version);
        version
            .split(|character: char| !character.is_ascii_digit())
            .next()?
            .parse()
            .ok()
    })
}

fn java_executable() -> &'static str {
    if cfg!(windows) {
        "java.exe"
    } else {
        "java"
    }
}

#[cfg(windows)]
pub(crate) fn hidden_java(java_path: &Path) -> Command {
    let mut command = Command::new(java_path);
    command.creation_flags(CREATE_NO_WINDOW);
    command
}

#[cfg(not(windows))]
pub(crate) fn hidden_java(java_path: &Path) -> Command {
    Command::new(java_path)
}

fn add_java(results: &mut BTreeSet<PathBuf>, home: PathBuf) {
    add_executable(results, home.join("bin").join(java_executable()));
    if home
        .file_name()
        .map(|n| n.eq_ignore_ascii_case("bin"))
        .unwrap_or(false)
    {
        add_executable(results, home.join(java_executable()));
    }
}

fn add_executable(results: &mut BTreeSet<PathBuf>, path: PathBuf) {
    // [FIXED] Verify candidates execute as Java instead of treating any file named java.exe as valid.
    if !path.is_file() {
        return;
    }
    let Ok(path) = path.canonicalize() else {
        return;
    };
    if results.contains(&path) {
        return;
    }
    let Ok(output) = hidden_java(&path).arg("-version").output() else {
        return;
    };
    let version = format!(
        "{}{}",
        String::from_utf8_lossy(&output.stdout),
        String::from_utf8_lossy(&output.stderr)
    )
    .to_ascii_lowercase();
    if output.status.success() && version.contains("version") {
        results.insert(path);
    }
}

#[cfg(windows)]
fn add_registry_java(results: &mut BTreeSet<PathBuf>) {
    use winreg::{enums::HKEY_LOCAL_MACHINE, RegKey};
    let machine = RegKey::predef(HKEY_LOCAL_MACHINE);
    for subkey in [
        r"SOFTWARE\JavaSoft\Java Runtime Environment",
        r"SOFTWARE\JavaSoft\JDK",
        r"SOFTWARE\Eclipse Adoptium\JDK",
    ] {
        if let Ok(key) = machine.open_subkey(subkey) {
            if let Ok(version) = key.get_value::<String, _>("CurrentVersion") {
                if let Ok(version_key) = key.open_subkey(version) {
                    for value in ["JavaHome", "InstallationPath"] {
                        if let Ok(home) = version_key.get_value::<String, _>(value) {
                            add_java(results, PathBuf::from(home));
                        }
                    }
                }
            }
        }
    }
}

#[cfg(not(windows))]
fn add_registry_java(_results: &mut BTreeSet<PathBuf>) {}

#[allow(dead_code)]
fn _path_exists(path: &Path) -> bool {
    path.is_file()
}

#[cfg(test)]
mod tests {
    use super::parse_java_major;

    #[test]
    fn parses_modern_and_legacy_java_versions() {
        assert_eq!(
            parse_java_major("openjdk version \"21.0.8\" 2026-07-14"),
            Some(21)
        );
        assert_eq!(parse_java_major("java version \"1.8.0_452\""), Some(8));
    }
}
