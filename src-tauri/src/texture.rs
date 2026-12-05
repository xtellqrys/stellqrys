// [ADDED] Validate ZIP and folder resource packs, then safely copy folder packs into game directories.
use base64::{engine::general_purpose::STANDARD, Engine};
use serde::Serialize;
use std::{
    fs::{self, File},
    io::Read,
    path::{Path, PathBuf},
};
use zip::ZipArchive;

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
pub struct TexturePackInfo {
    pub is_valid: bool,
    pub pack_format: i64,
    pub name: String,
    pub description: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub icon: Option<String>,
}

pub fn validate(path: &str) -> Result<TexturePackInfo, String> {
    let path = Path::new(path);
    let file_type = fs::symlink_metadata(path)
        .map_err(|_| "Texture pack file or folder does not exist.".to_string())?
        .file_type();
    if file_type.is_symlink() {
        return Err("Texture pack cannot be a symbolic link.".into());
    }
    if path.is_dir() {
        return validate_directory(path);
    }
    if !path.is_file() {
        return Err("Texture pack must be a ZIP file or a folder.".into());
    }
    let file = File::open(path).map_err(|e| format!("Could not open texture pack: {e}"))?;
    let mut archive = ZipArchive::new(file)
        .map_err(|e| format!("Texture pack is not a readable ZIP archive: {e}"))?;
    let mut metadata = archive
        .by_name("pack.mcmeta")
        .map_err(|_| "Texture pack is missing pack.mcmeta.".to_string())?;
    if metadata.size() > 1024 * 1024 {
        return Err("Texture pack pack.mcmeta exceeds the 1 MiB safety limit.".into());
    }
    let mut metadata_bytes = Vec::with_capacity(metadata.size() as usize);
    metadata
        .read_to_end(&mut metadata_bytes)
        .map_err(|e| format!("Could not read texture pack metadata: {e}"))?;
    drop(metadata);
    let icon = archive.by_name("pack.png").ok().and_then(read_pack_icon);
    pack_info(&metadata_bytes, pack_name(path), icon)
}

fn validate_directory(path: &Path) -> Result<TexturePackInfo, String> {
    let metadata_path = path.join("pack.mcmeta");
    let metadata = File::open(&metadata_path)
        .map_err(|_| "Resource pack folder is missing pack.mcmeta.".to_string())?;
    if metadata
        .metadata()
        .map_err(|e| format!("Could not inspect resource pack metadata: {e}"))?
        .len()
        > 1024 * 1024
    {
        return Err("Texture pack pack.mcmeta exceeds the 1 MiB safety limit.".into());
    }
    let mut metadata_bytes = Vec::new();
    metadata
        .take(1024 * 1024 + 1)
        .read_to_end(&mut metadata_bytes)
        .map_err(|e| format!("Could not read texture pack metadata: {e}"))?;
    if metadata_bytes.len() > 1024 * 1024 {
        return Err("Texture pack pack.mcmeta exceeds the 1 MiB safety limit.".into());
    }
    let icon = File::open(path.join("pack.png"))
        .ok()
        .and_then(read_pack_icon);
    pack_info(&metadata_bytes, pack_name(path), icon)
}

fn read_pack_icon(icon: impl Read) -> Option<String> {
    let mut bytes = Vec::new();
    icon.take(1024 * 1024 + 1).read_to_end(&mut bytes).ok()?;
    if bytes.len() > 1024 * 1024 || bytes.get(0..8) != Some(b"\x89PNG\r\n\x1a\n") {
        return None;
    }
    Some(format!("data:image/png;base64,{}", STANDARD.encode(bytes)))
}

fn pack_info(
    metadata_bytes: &[u8],
    name: String,
    icon: Option<String>,
) -> Result<TexturePackInfo, String> {
    let json: serde_json::Value = serde_json::from_slice(&metadata_bytes)
        .map_err(|e| format!("Texture pack has invalid pack.mcmeta: {e}"))?;
    let pack = json
        .get("pack")
        .and_then(serde_json::Value::as_object)
        .ok_or_else(|| "Texture pack pack.mcmeta must contain a pack object.".to_string())?;
    let pack_format = pack
        .get("pack_format")
        .and_then(serde_json::Value::as_i64)
        .ok_or_else(|| "Texture pack pack.mcmeta is missing an integer pack_format.".to_string())?;
    let description = pack
        .get("description")
        .map(description_text)
        .unwrap_or_default();
    Ok(TexturePackInfo {
        is_valid: true,
        pack_format,
        name,
        description,
        icon,
    })
}

fn pack_name(path: &Path) -> String {
    path.file_stem()
        .and_then(|name| name.to_str())
        .unwrap_or("Texture pack")
        .to_string()
}

fn description_text(value: &serde_json::Value) -> String {
    match value {
        serde_json::Value::String(text) => text.clone(),
        serde_json::Value::Object(object) => object
            .get("text")
            .and_then(serde_json::Value::as_str)
            .unwrap_or("")
            .to_string(),
        _ => String::new(),
    }
}

pub fn copy_to_game(source: &str, game_dir: &str) -> Result<String, String> {
    let source = Path::new(source);
    validate(&source.to_string_lossy())?;
    let filename = source
        .file_name()
        .filter(|name| {
            let value = name.to_string_lossy();
            !value.is_empty()
                && value != "."
                && value != ".."
                && !value.contains(['/', '\\', ':', '\0'])
        })
        .ok_or_else(|| "Texture pack path has no safe filename.".to_string())?;
    let game = PathBuf::from(game_dir);
    if !game.is_dir() {
        return Err("Game directory does not exist or is not a directory.".into());
    }
    let packs = game.join("resourcepacks");
    std::fs::create_dir_all(&packs)
        .map_err(|e| format!("Could not create resourcepacks directory: {e}"))?;
    let destination = packs.join(filename);
    if destination.exists() {
        return Err("A resource pack with this name is already installed. Remove or rename it before copying.".into());
    }
    if source.is_dir() {
        let staging = packs.join(format!(
            ".tanlauncher-pack-{}-{}.tmp",
            std::process::id(),
            std::time::SystemTime::now()
                .duration_since(std::time::UNIX_EPOCH)
                .unwrap_or_default()
                .as_nanos()
        ));
        fs::create_dir(&staging)
            .map_err(|e| format!("Could not prepare resource pack copy: {e}"))?;
        if let Err(error) = copy_directory_contents(source, &staging) {
            let _ = fs::remove_dir_all(&staging);
            return Err(error);
        }
        if let Err(error) = fs::rename(&staging, &destination) {
            let _ = fs::remove_dir_all(&staging);
            return Err(format!("Could not install resource pack folder: {error}"));
        }
    } else {
        fs::copy(source, &destination).map_err(|e| format!("Could not copy texture pack: {e}"))?;
    }
    Ok(destination.to_string_lossy().into_owned())
}

fn copy_directory_contents(source: &Path, destination: &Path) -> Result<(), String> {
    for entry in
        fs::read_dir(source).map_err(|e| format!("Could not read resource pack folder: {e}"))?
    {
        let entry = entry.map_err(|e| format!("Could not read resource pack entry: {e}"))?;
        let file_type = entry
            .file_type()
            .map_err(|e| format!("Could not inspect resource pack entry: {e}"))?;
        if file_type.is_symlink() {
            return Err("Resource pack folders cannot contain symbolic links.".into());
        }
        let target = destination.join(entry.file_name());
        if file_type.is_dir() {
            fs::create_dir(&target)
                .map_err(|e| format!("Could not create resource pack folder: {e}"))?;
            copy_directory_contents(&entry.path(), &target)?;
        } else if file_type.is_file() {
            fs::copy(entry.path(), &target)
                .map_err(|e| format!("Could not copy resource pack file: {e}"))?;
        }
    }
    Ok(())
}

#[cfg(test)]
// [ADDED] Verify folder-based resource packs validate and install without overwriting existing packs.
mod tests {
    use super::*;

    struct TemporaryDirectory(PathBuf);

    impl TemporaryDirectory {
        fn new() -> Self {
            let path = std::env::temp_dir().join(format!(
                "tanlauncher-texture-test-{}-{}",
                std::process::id(),
                std::time::SystemTime::now()
                    .duration_since(std::time::UNIX_EPOCH)
                    .unwrap_or_default()
                    .as_nanos()
            ));
            fs::create_dir_all(&path).expect("create temporary test directory");
            Self(path)
        }
    }

    impl Drop for TemporaryDirectory {
        fn drop(&mut self) {
            let _ = fs::remove_dir_all(&self.0);
        }
    }

    #[test]
    fn validates_and_copies_folder_resource_packs() {
        let temporary = TemporaryDirectory::new();
        let source = temporary.0.join("source");
        let game = temporary.0.join("game");
        let pack = source.join("My Pack");
        fs::create_dir_all(pack.join("assets/example")).expect("create resource pack folder");
        fs::create_dir_all(&game).expect("create game directory");
        fs::write(
            pack.join("pack.mcmeta"),
            r#"{"pack":{"pack_format":15,"description":"Folder pack"}}"#,
        )
        .expect("write pack metadata");
        fs::write(pack.join("assets/example/file.txt"), "asset").expect("write pack asset");

        let info = validate(&pack.to_string_lossy()).expect("validate folder pack");
        assert!(info.is_valid);
        assert_eq!(info.name, "My Pack");
        assert_eq!(info.description, "Folder pack");

        let installed = copy_to_game(&pack.to_string_lossy(), &game.to_string_lossy())
            .expect("copy folder pack");
        assert_eq!(
            fs::read_to_string(Path::new(&installed).join("assets/example/file.txt"))
                .expect("read installed asset"),
            "asset"
        );
        assert!(copy_to_game(&pack.to_string_lossy(), &game.to_string_lossy()).is_err());
    }
}
