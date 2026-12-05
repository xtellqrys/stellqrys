// [ADDED] Read and atomically update Minecraft's enabled/disabled resource-pack settings.
use serde::Serialize;
use std::{
    fs,
    io::Read,
    path::{Path, PathBuf},
};

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct ResourcePackInfo {
    pub name: String,
    pub enabled: bool,
}

pub fn list(game_dir: &str) -> Result<Vec<ResourcePackInfo>, String> {
    let game = checked_game_dir(game_dir)?;
    let directory = game.join("resourcepacks");
    if !directory.exists() {
        return Ok(Vec::new());
    }
    let (enabled, _) = read_pack_options(&game)?;
    let mut packs = Vec::new();
    for entry in
        fs::read_dir(&directory).map_err(|e| format!("Could not list resource packs: {e}"))?
    {
        let entry = entry.map_err(|e| format!("Could not read resource pack entry: {e}"))?;
        let path = entry.path();
        if path.is_file() || path.is_dir() {
            if let Some(filename) = path.file_name().and_then(|n| n.to_str()) {
                if valid_filename(filename) {
                    packs.push(ResourcePackInfo {
                        name: filename.to_string(),
                        enabled: enabled.contains(&format!("file/{filename}")),
                    });
                }
            }
        }
    }
    packs.sort_by(|a, b| a.name.to_lowercase().cmp(&b.name.to_lowercase()));
    Ok(packs)
}

pub fn set_enabled(game_dir: &str, filename: &str, enabled: bool) -> Result<(), String> {
    if !valid_filename(filename) {
        return Err("Resource pack filename must be a plain filename, not a path.".into());
    }
    let game = checked_game_dir(game_dir)?;
    let pack_path = game.join("resourcepacks").join(filename);
    if !pack_path.is_file() && !pack_path.is_dir() {
        return Err(
            "The requested resource pack does not exist in this game's resourcepacks directory."
                .into(),
        );
    }
    let (mut active, mut disabled) = read_pack_options(&game)?;
    let option_name = format!("file/{filename}");
    active.retain(|entry| entry != &option_name);
    disabled.retain(|entry| entry != &option_name);
    if enabled {
        active.push(option_name);
    } else {
        disabled.push(option_name);
    }
    write_pack_options(&game, &active, &disabled)
}

pub fn pack_metadata(
    game_dir: &str,
    version_id: &str,
    description: &str,
) -> Result<Vec<u8>, String> {
    let format = resource_pack_format(Path::new(game_dir), version_id)?;
    let pack = if format >= 69 {
        serde_json::json!({
            "description": description,
            "min_format": [format, 0],
            "max_format": [format, 0],
        })
    } else {
        serde_json::json!({
            "description": description,
            "pack_format": format,
        })
    };
    serde_json::to_vec_pretty(&serde_json::json!({ "pack": pack }))
        .map_err(|error| format!("Could not encode resource pack metadata: {error}"))
}

fn resource_pack_format(game_dir: &Path, version_id: &str) -> Result<u32, String> {
    let minecraft_version = minecraft_version_id(game_dir, version_id);
    let patch = version_121_patch(&minecraft_version).ok_or_else(|| {
        "Launcher theme packs currently support Minecraft 1.21.x releases.".to_string()
    })?;

    let jar_path = game_dir
        .join("versions")
        .join(&minecraft_version)
        .join(format!("{minecraft_version}.jar"));
    if jar_path.is_file() {
        if let Ok(file) = fs::File::open(&jar_path) {
            if let Ok(mut archive) = zip::ZipArchive::new(file) {
                if let Ok(mut entry) = archive.by_name("version.json") {
                    let mut contents = String::new();
                    if entry.read_to_string(&mut contents).is_ok() {
                        if let Ok(version) = serde_json::from_str::<serde_json::Value>(&contents) {
                            let pack_version = &version["pack_version"];
                            if let Some(format) = pack_version["resource_major"]
                                .as_u64()
                                .or_else(|| pack_version["resource"].as_u64())
                                .and_then(|format| u32::try_from(format).ok())
                            {
                                return Ok(format);
                            }
                        }
                    }
                }
            }
        }
    }

    match patch {
        0 | 1 => Ok(34),
        2 | 3 => Ok(42),
        4 => Ok(46),
        5 => Ok(55),
        6 => Ok(63),
        7 | 8 => Ok(64),
        9 => Ok(69),
        10 => Ok(73),
        11 => Ok(75),
        _ => Err(format!(
            "Could not determine the resource pack format for Minecraft {version_id}."
        )),
    }
}

fn minecraft_version_id(game_dir: &Path, version_id: &str) -> String {
    let profile_metadata = game_dir
        .join("versions")
        .join(version_id)
        .join(format!("{version_id}.json"));
    if let Ok(contents) = fs::read_to_string(profile_metadata) {
        if let Ok(metadata) = serde_json::from_str::<serde_json::Value>(&contents) {
            if let Some(inherited_version) = metadata["inheritsFrom"].as_str() {
                if !inherited_version.is_empty()
                    && inherited_version
                        .bytes()
                        .all(|byte| byte.is_ascii_alphanumeric() || byte == b'.' || byte == b'_')
                {
                    return inherited_version.to_string();
                }
            }
        }
    }

    version_id
        .split('-')
        .find(|candidate| version_121_patch(candidate).is_some())
        .unwrap_or(version_id)
        .to_string()
}

fn version_121_patch(version_id: &str) -> Option<u32> {
    version_id
        .strip_prefix("1.21.")
        .filter(|patch| !patch.is_empty() && patch.bytes().all(|byte| byte.is_ascii_digit()))
        .and_then(|patch| patch.parse::<u32>().ok())
}

fn checked_game_dir(path: &str) -> Result<PathBuf, String> {
    let path = PathBuf::from(path);
    if !path.is_dir() {
        return Err("Game directory does not exist or is not a directory.".into());
    }
    Ok(path)
}

#[cfg(test)]
mod tests {
    use super::{pack_metadata, resource_pack_format};
    use std::path::Path;

    #[test]
    fn maps_supported_minecraft_121_resource_pack_formats() {
        for (version, format) in [
            ("1.21.1", 34),
            ("1.21.2", 42),
            ("1.21.4", 46),
            ("1.21.5", 55),
            ("1.21.6", 63),
            ("1.21.8", 64),
            ("1.21.9", 69),
            ("1.21.10", 73),
            ("1.21.11", 75),
        ] {
            assert_eq!(
                resource_pack_format(Path::new("missing"), version).unwrap(),
                format
            );
        }
        assert_eq!(
            resource_pack_format(Path::new("missing"), "fabric-loader-0.20.1-1.21.11").unwrap(),
            75
        );
        assert!(resource_pack_format(Path::new("missing"), "1.20.4").is_err());
    }

    #[test]
    fn writes_version_appropriate_pack_metadata() {
        let legacy = pack_metadata("missing", "1.21.8", "HTR theme").unwrap();
        let legacy: serde_json::Value = serde_json::from_slice(&legacy).unwrap();
        assert_eq!(legacy["pack"]["pack_format"], 64);

        let current = pack_metadata("missing", "1.21.11", "HTR theme").unwrap();
        let current: serde_json::Value = serde_json::from_slice(&current).unwrap();
        assert_eq!(current["pack"]["min_format"], serde_json::json!([75, 0]));
        assert_eq!(current["pack"]["max_format"], serde_json::json!([75, 0]));
    }
}

fn valid_filename(filename: &str) -> bool {
    !filename.is_empty()
        && filename != "."
        && filename != ".."
        && !filename.contains(['/', '\\', ':'])
        && Path::new(filename).file_name().and_then(|n| n.to_str()) == Some(filename)
}

fn read_pack_options(game: &Path) -> Result<(Vec<String>, Vec<String>), String> {
    let path = game.join("options.txt");
    if !path.exists() {
        return Ok((Vec::new(), Vec::new()));
    }
    let contents = fs::read_to_string(path)
        .map_err(|e| format!("Could not read Minecraft options.txt: {e}"))?;
    let mut enabled = Vec::new();
    let mut disabled = Vec::new();
    for line in contents.lines() {
        if let Some(value) = line.strip_prefix("resourcePacks:") {
            enabled = parse_pack_list(value, "resourcePacks")?;
        } else if let Some(value) = line.strip_prefix("resourcePacksDisabled:") {
            disabled = parse_pack_list(value, "resourcePacksDisabled")?;
        }
    }
    Ok((enabled, disabled))
}

fn parse_pack_list(value: &str, key: &str) -> Result<Vec<String>, String> {
    let parsed: Vec<String> = serde_json::from_str(value)
        .map_err(|e| format!("Minecraft options.txt has invalid {key} data: {e}"))?;
    if parsed
        .iter()
        .any(|entry| entry.contains(['\r', '\n', '\0']))
    {
        return Err(format!(
            "Minecraft options.txt contains an invalid entry in {key}."
        ));
    }
    Ok(parsed)
}

fn write_pack_options(game: &Path, enabled: &[String], disabled: &[String]) -> Result<(), String> {
    let path = game.join("options.txt");
    let contents = if path.exists() {
        fs::read_to_string(&path)
            .map_err(|e| format!("Could not read Minecraft options.txt: {e}"))?
    } else {
        String::new()
    };
    let mut output = Vec::new();
    let mut wrote_enabled = false;
    let mut wrote_disabled = false;
    for line in contents.lines() {
        if line.starts_with("resourcePacks:") {
            if !wrote_enabled {
                output.push(format!(
                    "resourcePacks:{}",
                    serde_json::to_string(enabled).map_err(|e| e.to_string())?
                ));
                wrote_enabled = true;
            }
        } else if line.starts_with("resourcePacksDisabled:") {
            if !wrote_disabled {
                output.push(format!(
                    "resourcePacksDisabled:{}",
                    serde_json::to_string(disabled).map_err(|e| e.to_string())?
                ));
                wrote_disabled = true;
            }
        } else {
            output.push(line.to_string());
        }
    }
    if !wrote_enabled {
        output.push(format!(
            "resourcePacks:{}",
            serde_json::to_string(enabled).map_err(|e| e.to_string())?
        ));
    }
    if !wrote_disabled {
        output.push(format!(
            "resourcePacksDisabled:{}",
            serde_json::to_string(disabled).map_err(|e| e.to_string())?
        ));
    }
    let mut bytes = output.join("\n");
    bytes.push('\n');
    crate::paths::atomic_write(&path, bytes.as_bytes())
}
