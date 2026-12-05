use reqwest::blocking::{
    multipart::{Form, Part},
    Client,
};
use std::{
    fs,
    io::Cursor,
    path::{Path, PathBuf},
    time::Duration,
};

const MAX_SKIN_BYTES: u64 = 1024 * 1024;
pub const OFFLINE_SKIN_PACK_NAME: &str = "HTR Offline Skin";

pub fn upload_skin(access_token: String, file_path: String, variant: String) -> Result<(), String> {
    if access_token.trim().is_empty() {
        return Err("The selected Minecraft account has no access token. Sign in again.".into());
    }
    validate_variant(&variant)?;
    let bytes = read_skin_file(&file_path)?;
    validate_skin_png(&bytes)?;

    let file = Part::bytes(bytes)
        .file_name("skin.png")
        .mime_str("image/png")
        .map_err(|error| format!("Could not prepare the skin upload: {error}"))?;
    let form = Form::new().text("variant", variant).part("file", file);
    let response = Client::builder()
        .timeout(Duration::from_secs(30))
        .build()
        .map_err(|error| format!("Could not prepare the Minecraft skin request: {error}"))?
        .post("https://api.minecraftservices.com/minecraft/profile/skins")
        .bearer_auth(access_token)
        .multipart(form)
        .send()
        .map_err(|error| format!("Could not upload the skin to Minecraft: {error}"))?;

    if !response.status().is_success() {
        let status = response.status();
        let body = response.text().map_err(|error| {
            format!("Minecraft rejected the skin upload ({status}); response read failed: {error}")
        })?;
        let detail = body.trim();
        return Err(if detail.is_empty() {
            format!("Minecraft rejected the skin upload ({status}). Check the account and PNG file, then try again.")
        } else {
            format!("Minecraft rejected the skin upload ({status}): {detail}")
        });
    }

    Ok(())
}

pub fn reset_skin(access_token: String) -> Result<(), String> {
    if access_token.trim().is_empty() {
        return Err("The selected Minecraft account has no access token. Sign in again.".into());
    }
    let response = Client::builder()
        .timeout(Duration::from_secs(30))
        .build()
        .map_err(|error| format!("Could not prepare the Minecraft skin request: {error}"))?
        .delete("https://api.minecraftservices.com/minecraft/profile/skins/active")
        .bearer_auth(access_token)
        .send()
        .map_err(|error| format!("Could not reset the Minecraft skin: {error}"))?;
    if !response.status().is_success() {
        let status = response.status();
        let body = response.text().map_err(|error| {
            format!("Minecraft rejected the skin reset ({status}); response read failed: {error}")
        })?;
        let detail = body.trim();
        return Err(if detail.is_empty() {
            format!(
                "Minecraft rejected the skin reset ({status}). Check the account and try again."
            )
        } else {
            format!("Minecraft rejected the skin reset ({status}): {detail}")
        });
    }
    Ok(())
}

pub fn save_local_skin(
    app_data_dir: &Path,
    account_id: &str,
    file_path: &str,
) -> Result<String, String> {
    let bytes = read_skin_file(file_path)?;
    validate_skin_png(&bytes)?;
    let destination = local_skin_path(app_data_dir, account_id)?;
    crate::paths::atomic_write(&destination, &bytes)?;
    Ok(destination.to_string_lossy().into_owned())
}

pub fn delete_local_skin(app_data_dir: &Path, account_id: &str) -> Result<(), String> {
    let destination = local_skin_path(app_data_dir, account_id)?;
    match fs::remove_file(&destination) {
        Ok(()) => {}
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => return Ok(()),
        Err(error) => return Err(format!("Could not remove the saved skin: {error}")),
    }
    if let Some(directory) = destination.parent() {
        match fs::remove_dir(directory) {
            Ok(()) => {}
            Err(error)
                if error.kind() == std::io::ErrorKind::NotFound
                    || error.kind() == std::io::ErrorKind::DirectoryNotEmpty => {}
            Err(error) => return Err(format!("Could not clean up saved skin data: {error}")),
        }
    }
    Ok(())
}

pub fn apply_offline_skin(
    game_dir: &str,
    app_data_dir: &Path,
    account_id: &str,
    variant: &str,
    version_id: &str,
) -> Result<(), String> {
    validate_variant(variant)?;
    let skin_path = local_skin_path(app_data_dir, account_id)?;
    let bytes = fs::read(&skin_path)
        .map_err(|error| format!("Could not read the saved offline skin: {error}"))?;
    validate_skin_png(&bytes)?;

    let pack_dir = Path::new(game_dir)
        .join("resourcepacks")
        .join(OFFLINE_SKIN_PACK_NAME);
    let wide_skin = pack_dir.join("assets/minecraft/textures/entity/player/wide/steve.png");
    let slim_skin = pack_dir.join("assets/minecraft/textures/entity/player/slim/alex.png");
    crate::paths::atomic_write(&wide_skin, &bytes)?;
    crate::paths::atomic_write(&slim_skin, &bytes)?;
    let metadata = crate::resource_packs::pack_metadata(
        game_dir,
        version_id,
        &format!("Offline player skin ({variant} model) managed by HTR Launcher"),
    )?;
    crate::paths::atomic_write(&pack_dir.join("pack.mcmeta"), &metadata)?;
    crate::resource_packs::set_enabled(game_dir, OFFLINE_SKIN_PACK_NAME, true)
}

pub fn disable_offline_skin(game_dir: &str) -> Result<(), String> {
    let pack_dir = Path::new(game_dir)
        .join("resourcepacks")
        .join(OFFLINE_SKIN_PACK_NAME);
    if pack_dir.is_dir() {
        crate::resource_packs::set_enabled(game_dir, OFFLINE_SKIN_PACK_NAME, false)?;
    }
    Ok(())
}

fn local_skin_path(app_data_dir: &Path, account_id: &str) -> Result<PathBuf, String> {
    if account_id.is_empty()
        || account_id.len() > 128
        || !account_id
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || matches!(byte, b'-' | b'_'))
    {
        return Err(
            "The selected account has an invalid identifier for local skin storage.".into(),
        );
    }
    Ok(app_data_dir.join("skins").join(account_id).join("skin.png"))
}

fn read_skin_file(file_path: &str) -> Result<Vec<u8>, String> {
    let path = Path::new(file_path);
    if !path
        .extension()
        .and_then(|extension| extension.to_str())
        .is_some_and(|extension| extension.eq_ignore_ascii_case("png"))
    {
        return Err("Choose a PNG skin file.".into());
    }
    let metadata = fs::symlink_metadata(path)
        .map_err(|error| format!("Could not inspect the selected skin file: {error}"))?;
    if !metadata.file_type().is_file() || metadata.file_type().is_symlink() {
        return Err("The selected skin path is not a regular file.".into());
    }
    if metadata.len() > MAX_SKIN_BYTES {
        return Err("Skin PNG files must be 1 MiB or smaller.".into());
    }
    fs::read(path).map_err(|error| format!("Could not read the selected skin: {error}"))
}

fn validate_variant(variant: &str) -> Result<(), String> {
    if variant != "classic" && variant != "slim" {
        return Err("Choose either the Classic or Slim skin model.".into());
    }
    Ok(())
}

fn validate_skin_png(bytes: &[u8]) -> Result<(), String> {
    let mut reader = png::Decoder::new(Cursor::new(bytes))
        .read_info()
        .map_err(|_| "The selected file is not a valid PNG skin.".to_string())?;
    let (width, height) = (reader.info().width, reader.info().height);
    if width != 64 || (height != 64 && height != 32) {
        return Err("Skin images must be 64×64 pixels (or the legacy 64×32 format).".into());
    }
    let buffer_size = reader
        .output_buffer_size()
        .ok_or_else(|| "The selected PNG skin is too large to validate.".to_string())?;
    let mut decoded = vec![0; buffer_size];
    reader
        .next_frame(&mut decoded)
        .map_err(|_| "The selected file is not a valid PNG skin.".to_string())?;
    Ok(())
}

#[cfg(test)]
mod tests {
    use super::validate_skin_png;

    fn png_header(width: u32, height: u32) -> Vec<u8> {
        let mut bytes = Vec::new();
        let mut encoder = png::Encoder::new(&mut bytes, width, height);
        encoder.set_color(png::ColorType::Rgba);
        encoder.set_depth(png::BitDepth::Eight);
        let mut writer = encoder.write_header().unwrap();
        writer
            .write_image_data(&vec![0; (width * height * 4) as usize])
            .unwrap();
        drop(writer);
        bytes
    }

    #[test]
    fn accepts_supported_skin_dimensions() {
        assert!(validate_skin_png(&png_header(64, 64)).is_ok());
        assert!(validate_skin_png(&png_header(64, 32)).is_ok());
    }

    #[test]
    fn rejects_non_png_and_unsupported_dimensions() {
        assert!(validate_skin_png(b"not a png").is_err());
        assert!(validate_skin_png(&png_header(128, 128)).is_err());
    }
}
