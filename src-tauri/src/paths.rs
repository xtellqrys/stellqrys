// [ADDED] Resolve platform game directories and provide safe atomic file writes.
use std::path::PathBuf;

pub fn minecraft_directory() -> Result<PathBuf, String> {
    #[cfg(target_os = "windows")]
    {
        return dirs::data_dir()
            .map(|p| p.join(".minecraft"))
            .ok_or_else(|| "Could not locate the Windows application data directory.".into());
    }
    #[cfg(target_os = "macos")]
    {
        return dirs::home_dir()
            .map(|p| {
                p.join("Library")
                    .join("Application Support")
                    .join("minecraft")
            })
            .ok_or_else(|| "Could not locate the home directory.".into());
    }
    #[cfg(all(unix, not(target_os = "macos")))]
    {
        return dirs::home_dir()
            .map(|p| p.join(".minecraft"))
            .ok_or_else(|| "Could not locate the home directory.".into());
    }
    #[allow(unreachable_code)]
    Err("Minecraft directory detection is unsupported on this platform.".into())
}

pub fn ensure_directory(path: &std::path::Path) -> Result<(), String> {
    std::fs::create_dir_all(path)
        .map_err(|e| format!("Could not create directory {}: {e}", path.display()))
}

pub fn atomic_write(path: &std::path::Path, contents: &[u8]) -> Result<(), String> {
    if let Some(parent) = path.parent() {
        ensure_directory(parent)?;
    }
    let filename = path
        .file_name()
        .and_then(|name| name.to_str())
        .ok_or_else(|| "Cannot safely write a path without a filename.".to_string())?;
    let suffix = format!(
        "{}-{}",
        std::process::id(),
        std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .unwrap_or_default()
            .as_nanos()
    );
    let parent = path.parent().unwrap_or_else(|| std::path::Path::new("."));
    let temporary = parent.join(format!(".{filename}.{suffix}.tmp"));
    let backup = parent.join(format!(".{filename}.{suffix}.backup"));
    std::fs::write(&temporary, contents)
        .map_err(|e| format!("Could not write temporary file for {}: {e}", path.display()))?;
    let had_original = path.exists();
    if had_original {
        if let Err(error) = std::fs::rename(path, &backup) {
            let _ = std::fs::remove_file(&temporary);
            return Err(format!(
                "Could not safely replace {}: {error}",
                path.display()
            ));
        }
    }
    if let Err(error) = std::fs::rename(&temporary, path) {
        if had_original {
            let _ = std::fs::rename(&backup, path);
        }
        let _ = std::fs::remove_file(&temporary);
        return Err(format!("Could not install {}: {error}", path.display()));
    }
    if had_original {
        let _ = std::fs::remove_file(backup);
    }
    Ok(())
}
