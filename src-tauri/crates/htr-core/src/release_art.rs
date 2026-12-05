use crate::paths;
use base64::{engine::general_purpose::STANDARD, Engine};
use regex::Regex;
use std::{fs, path::Path};

pub const MINECRAFT_1_21_11_ARTICLE_URL: &str =
    "https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-11";

pub fn fetch_and_cache(app_data_dir: &Path) -> Result<String, String> {
    let cache_dir = app_data_dir.join("cache").join("release-art");
    paths::ensure_directory(&cache_dir)?;
    let cache_file = cache_dir.join("1.21.11.mounts-of-mayhem.jpg");
    if cache_file.is_file() {
        if let Ok(bytes) = fs::read(&cache_file) {
            if !bytes.is_empty() && bytes.len() <= 10 * 1024 * 1024 {
                return Ok(format!("data:image/jpeg;base64,{}", STANDARD.encode(bytes)));
            }
        }
    }

    let client = reqwest::blocking::Client::builder()
        .user_agent("HTRLauncher/1.0.44")
        .timeout(std::time::Duration::from_secs(15))
        .build()
        .map_err(|error| format!("Could not initialize release-art client: {error}"))?;
    let html = client
        .get(MINECRAFT_1_21_11_ARTICLE_URL)
        .send()
        .map_err(|error| format!("Could not fetch the Minecraft release article: {error}"))?
        .error_for_status()
        .map_err(|error| format!("Minecraft release article returned {error}"))?
        .text()
        .map_err(|error| format!("Could not read the Minecraft release article: {error}"))?;

    let og_image = Regex::new(r#"(?is)<meta[^>]+(?:property|name)="(?:og:image|twitter:image)"[^>]+content="([^"]+)""#)
        .ok()
        .and_then(|pattern| pattern.captures(&html))
        .and_then(|captures| captures.get(1))
        .map(|capture| capture.as_str().to_string())
        .or_else(|| {
            Regex::new(r#"(?is)<meta[^>]+content="([^"]+)"[^>]+(?:property|name)="(?:og:image|twitter:image)""#)
                .ok()
                .and_then(|pattern| pattern.captures(&html))
                .and_then(|captures| captures.get(1))
                .map(|capture| capture.as_str().to_string())
        })
        .ok_or_else(|| "Minecraft release article did not expose an official image.".to_string())?;

    let mut image_url = og_image;
    if image_url.starts_with('/') {
        image_url = format!("https://www.minecraft.net{image_url}");
    }
    let parsed = reqwest::Url::parse(&image_url)
        .map_err(|_| "Minecraft release article image URL is invalid.".to_string())?;
    if parsed.scheme() != "https"
        || parsed
            .host_str()
            .is_none_or(|host| !host.ends_with("minecraft.net") && !host.ends_with("akamaihd.net"))
    {
        return Err(
            "Minecraft release article image did not come from an allowed official host.".into(),
        );
    }
    let bytes = client
        .get(parsed)
        .send()
        .map_err(|error| format!("Could not download Minecraft release art: {error}"))?
        .error_for_status()
        .map_err(|error| format!("Minecraft release art returned {error}"))?
        .bytes()
        .map_err(|error| format!("Could not read Minecraft release art: {error}"))?;
    if bytes.is_empty() || bytes.len() > 10 * 1024 * 1024 {
        return Err("Minecraft release art is empty or exceeds 10 MiB.".into());
    }
    fs::write(&cache_file, &bytes)
        .map_err(|error| format!("Could not cache Minecraft release art: {error}"))?;
    Ok(format!("data:image/jpeg;base64,{}", STANDARD.encode(bytes)))
}
