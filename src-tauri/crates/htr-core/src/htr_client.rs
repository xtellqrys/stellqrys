use crate::paths;
use serde::Deserialize;
use serde_json::{json, Value};
use std::{
    fs::{self, OpenOptions},
    io::{Cursor, Read, Write},
    path::Path,
};

pub const TAN_CLIENT_FILE_NAME: &str = "tansclient-0.1.0+mc1.21.11.jar";
pub const TAN_CLIENT_26_2_FILE_NAME: &str = "tansclient-0.1.0+mc26.2.jar";
const TAN_CLIENT_SHA1: &str = "ba695186c662d96410dc878fe1c437cc3038042e";
const TAN_CLIENT_26_2_SHA1: &str = "e92f1fd4064046357fb50281abc4d57d3bba2e95";
const TAN_CLIENT_SIZE: u64 = 2_078_851;
const TAN_CLIENT_26_2_SIZE: u64 = 2_077_764;
const LEGACY_OVERLAY_FILE_NAME: &str = "tans-spotify-overlay-1.0.0.jar";
const TAN_CLIENT_JAR: &[u8] = include_bytes!("../../../resources/tansclient-0.1.0+mc1.21.11.jar");
const TAN_CLIENT_26_2_JAR: &[u8] = include_bytes!("../../../resources/tansclient-0.1.0+mc26.2.jar");

#[derive(Clone, Copy)]
struct SupportedClient {
    pub minecraft_version: &'static str,
    minimum_loader_version: &'static str,
    pub java_major: u32,
    file_name: &'static str,
    jar: &'static [u8],
    sha1: &'static str,
    size: u64,
}

pub struct SupportedVersion {
    pub minecraft_version: &'static str,
    pub loader_version: String,
    pub java_major: u32,
    file_name: &'static str,
    jar: &'static [u8],
    pub expected_sha1: &'static str,
    pub expected_size: u64,
}

const SUPPORTED_VERSIONS: [SupportedClient; 2] = [
    SupportedClient {
        minecraft_version: "1.21.11",
        minimum_loader_version: "0.20.1",
        java_major: 21,
        file_name: TAN_CLIENT_FILE_NAME,
        jar: TAN_CLIENT_JAR,
        sha1: TAN_CLIENT_SHA1,
        size: TAN_CLIENT_SIZE,
    },
    SupportedClient {
        minecraft_version: "26.2",
        minimum_loader_version: "0.20.1",
        java_major: 25,
        file_name: TAN_CLIENT_26_2_FILE_NAME,
        jar: TAN_CLIENT_26_2_JAR,
        sha1: TAN_CLIENT_26_2_SHA1,
        size: TAN_CLIENT_26_2_SIZE,
    },
];

#[derive(Clone, Debug, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct HtrThemeConfig {
    pub theme: String,
    pub primary_color: String,
    pub accent_color: String,
    pub background_color: String,
    #[serde(default = "default_success_color")]
    pub success_color: String,
    #[serde(default = "default_danger_color")]
    pub danger_color: String,
    pub gradient_start: String,
    #[serde(default)]
    pub gradient_middle: String,
    pub gradient_end: String,
    #[serde(default = "default_gradient_angle")]
    pub gradient_angle: u16,
    pub corner_radius: u8,
    pub font_family: String,
    pub blur_enabled: bool,
    #[serde(default)]
    pub reduce_motion: bool,
    #[serde(default = "default_design_tokens")]
    pub design_tokens: Value,
}

fn default_gradient_angle() -> u16 {
    135
}

fn default_success_color() -> String {
    "#66D49B".into()
}

fn default_danger_color() -> String {
    "#FF7A7A".into()
}

fn default_design_tokens() -> Value {
    json!({
        "spacing": { "xs": 4, "sm": 8, "md": 12, "lg": 16, "xl": 24, "xxl": 32, "xxxl": 48 },
        "typography": {
            "sizes": { "caption": 12, "small": 11, "body": 14, "title": 16, "heading": 20, "pageTitle": 28, "display": 40 },
            "lineHeights": { "caption": 16, "small": 16, "body": 21, "title": 24, "heading": 28, "pageTitle": 34, "display": 48 }
        },
        "radii": { "sm": 10, "md": 14, "lg": 20, "panel": 28, "pill": 999 },
        "glass": {
            "surfaceOpacity": 82, "strongSurfaceOpacity": 94, "subtleSurfaceOpacity": 62,
            "blurRadius": 18, "borderOpacity": 8, "highlightOpacity": 10, "shadowOpacity": 58, "shadowBlur": 38
        },
        "motion": { "fast": 120, "normal": 200, "slow": 300 }
    })
}

pub fn required_java_for_minecraft(minecraft_version: &str) -> Option<u32> {
    SUPPORTED_VERSIONS
        .iter()
        .find(|version| version.minecraft_version == minecraft_version)
        .map(|version| version.java_major)
}

pub fn version_for_profile(version_id: &str) -> Option<SupportedVersion> {
    let profile = version_id.strip_prefix("fabric-loader-")?;
    let (loader_version, minecraft_version) = profile.rsplit_once('-')?;
    SUPPORTED_VERSIONS
        .iter()
        .find(|version| {
            version.minecraft_version == minecraft_version
                && loader_version_at_least(loader_version, version.minimum_loader_version)
        })
        .map(|version| SupportedVersion {
            minecraft_version: version.minecraft_version,
            loader_version: loader_version.to_string(),
            java_major: version.java_major,
            file_name: version.file_name,
            jar: version.jar,
            expected_sha1: version.sha1,
            expected_size: version.size,
        })
}

pub fn expected_managed_client(version_id: &str) -> Option<(&'static str, &'static str, u64)> {
    let client = version_for_profile(version_id)?;
    Some((client.file_name, client.expected_sha1, client.expected_size))
}

fn loader_version_at_least(actual: &str, minimum: &str) -> bool {
    fn components(version: &str) -> Option<[u32; 3]> {
        let mut parts = version.split('.');
        let mut next = || {
            parts
                .next()?
                .split(|character: char| !character.is_ascii_digit())
                .next()?
                .parse::<u32>()
                .ok()
        };
        Some([next()?, next()?, next()?])
    }

    match (components(actual), components(minimum)) {
        (Some(actual), Some(minimum)) => actual >= minimum,
        _ => false,
    }
}

pub fn install_overlay(game_dir: &str, version_id: &str) -> Result<(), String> {
    let client = version_for_profile(version_id).ok_or_else(|| {
        "HTR Client Mod requires a supported Fabric Loader profile for Minecraft 1.21.11 or 26.2."
            .to_string()
    })?;
    let mods_dir = Path::new(game_dir).join("mods");
    fs::create_dir_all(&mods_dir).map_err(|_| {
        "Could not create the Minecraft mods folder for HTR Client Mod.".to_string()
    })?;
    let client_path = mods_dir.join(client.file_name);
    let replace_existing;
    match fs::read(&client_path) {
        Ok(existing) if existing == client.jar => {
            remove_legacy_overlay(&mods_dir)?;
            return Ok(());
        }
        Ok(existing) if is_managed_client_mod(&existing) => replace_existing = true,
        Ok(_) => {
            return Err(
                "A different mod already uses HTR Client Mod's managed filename. Move it before launching.".into(),
            )
        }
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => replace_existing = false,
        Err(_) => return Err("Could not check HTR Client Mod in the Minecraft mods folder.".into()),
    }
    let mut options = OpenOptions::new();
    options.write(true);
    if replace_existing {
        options.truncate(true);
    } else {
        options.create_new(true);
    }
    let mut file = options
        .open(&client_path)
        .map_err(|_| "Could not install HTR Client Mod.".to_string())?;
    if file.write_all(client.jar).is_err() {
        drop(file);
        let _ = fs::remove_file(&client_path);
        return Err("Could not finish installing HTR Client Mod.".into());
    }
    remove_legacy_overlay(&mods_dir)
}

fn is_managed_client_mod(bytes: &[u8]) -> bool {
    let Ok(mut archive) = zip::ZipArchive::new(Cursor::new(bytes)) else {
        return false;
    };
    let Ok(mut metadata) = archive.by_name("fabric.mod.json") else {
        return false;
    };
    let mut contents = String::new();
    if metadata.read_to_string(&mut contents).is_err() {
        return false;
    }
    serde_json::from_str::<Value>(&contents)
        .ok()
        .and_then(|metadata| {
            metadata
                .get("id")
                .and_then(Value::as_str)
                .map(str::to_string)
        })
        .as_deref()
        .is_some_and(|id| id == "tansclient" || id == "tans_spotify_overlay")
}

fn remove_legacy_overlay(mods_dir: &Path) -> Result<(), String> {
    let legacy_path = mods_dir.join(LEGACY_OVERLAY_FILE_NAME);
    match fs::read(&legacy_path) {
        Ok(bytes) if is_managed_client_mod(&bytes) => fs::remove_file(legacy_path)
            .map_err(|_| "Could not replace the previous in-game overlay.".to_string()),
        Ok(_) => Ok(()),
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => Ok(()),
        Err(_) => Err("Could not check the previous in-game overlay.".into()),
    }
}

pub fn write_launcher_config(
    game_dir: &str,
    launcher_version: &str,
    account_name: &str,
    default_profile: &str,
    apply_launcher_theme: bool,
    theme: &HtrThemeConfig,
) -> Result<(), String> {
    validate_theme_config(theme)?;
    let config_dir = Path::new(game_dir).join("config").join("tansclient");
    fs::create_dir_all(&config_dir)
        .map_err(|_| "Could not create HTR Client Mod configuration folder.".to_string())?;
    let config = json!({
        "launcherVersion": launcher_version,
        "accountName": account_name,
        "defaultProfile": default_profile,
        "applyLauncherTheme": apply_launcher_theme,
        "lockedModules": []
    });
    let contents = serde_json::to_vec_pretty(&config)
        .map_err(|_| "Could not serialize HTR Client Mod launcher settings.".to_string())?;
    fs::write(config_dir.join("launcher.json"), contents)
        .map_err(|_| "Could not write HTR Client Mod launcher settings.".to_string())?;
    write_theme_config(game_dir, theme)
}

fn validate_theme_config(theme: &HtrThemeConfig) -> Result<(), String> {
    if !matches!(
        theme.theme.as_str(),
        "midnight" | "aurora" | "sunset" | "mono" | "light"
    ) {
        return Err("The selected HTR theme is not supported by the client mod.".into());
    }
    if ![
        theme.primary_color.as_str(),
        theme.accent_color.as_str(),
        theme.background_color.as_str(),
        theme.success_color.as_str(),
        theme.danger_color.as_str(),
        theme.gradient_start.as_str(),
        theme.gradient_middle.as_str(),
        theme.gradient_end.as_str(),
    ]
    .iter()
    .all(|color| is_hex_color(color))
    {
        return Err("The HTR theme contains an invalid color.".into());
    }
    if theme.gradient_angle > 360 {
        return Err("The HTR theme contains an invalid gradient angle.".into());
    }
    if !(2..=20).contains(&theme.corner_radius) {
        return Err("The HTR theme corner radius must be between 2 and 20.".into());
    }
    if !design_tokens_are_valid(&theme.design_tokens) {
        return Err("The HTR design tokens contain unsupported values.".into());
    }
    if !matches!(
        theme.font_family.as_str(),
        "tansclient:inter" | "minecraft:default" | "minecraft:uniform"
    ) {
        return Err("The HTR theme font is not supported by Minecraft.".into());
    }
    Ok(())
}

fn design_tokens_are_valid(tokens: &Value) -> bool {
    let spacing = tokens.get("spacing");
    let sizes = tokens
        .get("typography")
        .and_then(|value| value.get("sizes"));
    let glass = tokens.get("glass");
    let motion = tokens.get("motion");
    [
        ("xs", 4),
        ("sm", 8),
        ("md", 12),
        ("lg", 16),
        ("xl", 24),
        ("xxl", 32),
        ("xxxl", 48),
    ]
    .iter()
    .all(|(key, expected)| token_number(spacing, key) == Some(*expected))
        && [
            ("caption", 10),
            ("small", 10),
            ("body", 12),
            ("title", 14),
            ("heading", 16),
            ("pageTitle", 20),
            ("display", 28),
        ]
        .iter()
        .all(|(key, minimum)| token_number(sizes, key).is_some_and(|value| value >= *minimum))
        && token_range(glass, "surfaceOpacity", 60, 100)
        && token_range(glass, "strongSurfaceOpacity", 70, 100)
        && token_range(glass, "subtleSurfaceOpacity", 40, 100)
        && token_range(glass, "blurRadius", 0, 32)
        && token_range(glass, "borderOpacity", 0, 80)
        && token_range(glass, "highlightOpacity", 0, 30)
        && token_range(glass, "shadowOpacity", 0, 90)
        && token_range(glass, "shadowBlur", 0, 64)
        && token_range(motion, "fast", 0, 500)
        && token_range(motion, "normal", 0, 700)
        && token_range(motion, "slow", 0, 1000)
}

fn token_number(parent: Option<&Value>, key: &str) -> Option<u64> {
    parent?.get(key)?.as_u64()
}

fn token_range(parent: Option<&Value>, key: &str, minimum: u64, maximum: u64) -> bool {
    token_number(parent, key).is_some_and(|value| (minimum..=maximum).contains(&value))
}

fn is_hex_color(value: &str) -> bool {
    value.len() == 7
        && value.starts_with('#')
        && value[1..]
            .chars()
            .all(|character| character.is_ascii_hexdigit())
}

fn write_theme_config(game_dir: &str, theme: &HtrThemeConfig) -> Result<(), String> {
    let config = json!({
        "schemaVersion": 1,
        "theme": theme.theme,
        "primaryColor": theme.primary_color,
        "accentColor": theme.accent_color,
        "backgroundColor": theme.background_color,
        "successColor": theme.success_color,
        "dangerColor": theme.danger_color,
        "gradientStart": theme.gradient_start,
        "gradientMiddle": theme.gradient_middle,
        "gradientEnd": theme.gradient_end,
        "gradientAngle": theme.gradient_angle,
        "cornerRadius": theme.corner_radius,
        "fontFamily": theme.font_family,
        "blurEnabled": theme.blur_enabled,
        "reduceMotion": theme.reduce_motion,
        "designTokens": theme.design_tokens
    });
    let contents = serde_json::to_vec_pretty(&config)
        .map_err(|error| format!("Could not serialize HTR theme configuration: {error}"))?;
    let theme_path = Path::new(game_dir).join("config").join("htr-theme.json");
    paths::atomic_write(&theme_path, &contents)
        .map_err(|error| format!("Could not write HTR theme configuration: {error}"))
}

#[cfg(test)]
mod tests {
    use super::{
        install_overlay, write_launcher_config, HtrThemeConfig, TAN_CLIENT_26_2_FILE_NAME,
        TAN_CLIENT_26_2_JAR, TAN_CLIENT_26_2_SHA1, TAN_CLIENT_26_2_SIZE, TAN_CLIENT_FILE_NAME,
        TAN_CLIENT_JAR, TAN_CLIENT_SHA1, TAN_CLIENT_SIZE,
    };
    use serde_json::{json, Value};
    use sha1::{Digest, Sha1};
    use std::{
        fs,
        io::{Read, Write},
        path::PathBuf,
        time::{SystemTime, UNIX_EPOCH},
    };

    #[test]
    fn embedded_client_manifest_matches_both_jars() {
        assert_eq!(TAN_CLIENT_JAR.len() as u64, TAN_CLIENT_SIZE);
        assert_eq!(
            format!("{:x}", Sha1::digest(TAN_CLIENT_JAR)),
            TAN_CLIENT_SHA1
        );
        assert_eq!(TAN_CLIENT_26_2_JAR.len() as u64, TAN_CLIENT_26_2_SIZE);
        assert_eq!(
            format!("{:x}", Sha1::digest(TAN_CLIENT_26_2_JAR)),
            TAN_CLIENT_26_2_SHA1
        );
    }

    #[test]
    fn embedded_client_fonts_include_static_and_unicode_fallbacks() {
        for jar in [TAN_CLIENT_JAR, TAN_CLIENT_26_2_JAR] {
            let mut archive =
                zip::ZipArchive::new(std::io::Cursor::new(jar)).expect("open embedded client jar");
            for entry in archive.file_names() {
                if entry.starts_with("assets/tansclient/font/") {
                    assert_eq!(
                        entry,
                        entry.to_ascii_lowercase(),
                        "font resource path {entry} must be lowercase"
                    );
                }
            }
            archive
                .by_name("assets/tansclient/font/roboto-medium.ttf")
                .expect("find static Roboto fallback font");
            for path in [
                "assets/tansclient/font/inter.json",
                "assets/tansclient/font/inter-display.json",
            ] {
                let mut font = archive.by_name(path).expect("find embedded font");
                let mut definition = String::new();
                font.read_to_string(&mut definition)
                    .expect("read embedded font");
                let definition: Value =
                    serde_json::from_str(&definition).expect("parse embedded font definition");
                let providers = definition["providers"]
                    .as_array()
                    .expect("font providers must be an array");
                assert_eq!(
                    providers[0]["file"], "tansclient:roboto-medium.ttf",
                    "{path} must prioritize the static Roboto font"
                );
                assert_eq!(
                    providers[1]["file"], "tansclient:inter/intervariable.ttf",
                    "{path} must keep Inter as a secondary provider"
                );
                assert_eq!(providers[2]["id"], "minecraft:default");
                assert_eq!(providers[3]["id"], "minecraft:uniform");
            }
            for path in [
                "assets/tansclient/font/inter.json",
                "assets/tansclient/font/inter-display.json",
                "assets/tansclient/font/button.json",
            ] {
                let mut font = archive.by_name(path).expect("find embedded font");
                let mut definition = String::new();
                font.read_to_string(&mut definition)
                    .expect("read embedded font");
                assert!(
                    definition.contains("\"id\": \"minecraft:uniform\""),
                    "{path} must include Minecraft's Unicode font fallback"
                );
            }
        }
    }

    use zip::{write::SimpleFileOptions, ZipWriter};

    fn test_theme() -> HtrThemeConfig {
        HtrThemeConfig {
            theme: "aurora".into(),
            primary_color: "#76D8BA".into(),
            accent_color: "#92E7CE".into(),
            background_color: "#10191A".into(),
            success_color: "#66D49B".into(),
            danger_color: "#FF7A7A".into(),
            gradient_start: "#10191A".into(),
            gradient_middle: "#76D8BA".into(),
            gradient_end: "#202F30".into(),
            gradient_angle: 135,
            corner_radius: 12,
            font_family: "tansclient:inter".into(),
            blur_enabled: true,
            reduce_motion: false,
            design_tokens: json!({
                "spacing": { "xs": 4, "sm": 8, "md": 12, "lg": 16, "xl": 24, "xxl": 32, "xxxl": 48 },
                "typography": { "sizes": { "caption": 12, "small": 11, "body": 14, "title": 16, "heading": 20, "pageTitle": 28, "display": 40 } },
                "glass": {
                    "surfaceOpacity": 82, "strongSurfaceOpacity": 94, "subtleSurfaceOpacity": 62,
                    "blurRadius": 18, "borderOpacity": 8, "highlightOpacity": 10, "shadowOpacity": 58, "shadowBlur": 38
                },
                "motion": { "fast": 120, "normal": 200, "slow": 300 }
            }),
        }
    }

    fn temporary_directory(prefix: &str) -> PathBuf {
        let nonce = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .expect("system clock")
            .as_nanos();
        std::env::temp_dir().join(format!("{prefix}-{nonce}"))
    }

    #[test]
    fn installs_managed_client_idempotently_only_for_its_minecraft_version() {
        let game_dir = temporary_directory("tans-client-test");
        let game_dir_string = game_dir.to_string_lossy().to_string();
        assert!(install_overlay(&game_dir_string, "1.21.11").is_err());
        install_overlay(&game_dir_string, "fabric-loader-0.20.1-1.21.11").expect("install client");
        install_overlay(&game_dir_string, "fabric-loader-0.20.1-1.21.11")
            .expect("idempotent install");
        let installed =
            fs::read(game_dir.join("mods").join(TAN_CLIENT_FILE_NAME)).expect("read installed jar");
        assert_eq!(installed, TAN_CLIENT_JAR);
        fs::remove_dir_all(game_dir).expect("remove test directory");
    }

    #[test]
    fn installs_the_26_2_client_jar_only_for_a_compatible_fabric_profile() {
        let game_dir = temporary_directory("tans-client-26-2-test");
        let game_dir_string = game_dir.to_string_lossy().to_string();
        assert!(install_overlay(&game_dir_string, "fabric-loader-0.20.0-26.2").is_err());
        install_overlay(&game_dir_string, "fabric-loader-0.20.1-26.2").expect("install client");
        let installed = fs::read(game_dir.join("mods").join(TAN_CLIENT_26_2_FILE_NAME))
            .expect("read installed 26.2 jar");
        assert_eq!(installed, TAN_CLIENT_26_2_JAR);
        assert!(!game_dir.join("mods").join(TAN_CLIENT_FILE_NAME).exists());
        fs::remove_dir_all(game_dir).expect("remove test directory");
    }

    #[test]
    fn replaces_only_the_legacy_client_overlay_and_preserves_unrelated_mods() {
        let game_dir = temporary_directory("tans-client-upgrade-test");
        let mods_dir = game_dir.join("mods");
        fs::create_dir_all(&mods_dir).expect("create mods folder");
        let legacy_path = mods_dir.join("tans-spotify-overlay-1.0.0.jar");
        let mut archive = ZipWriter::new(std::io::Cursor::new(Vec::new()));
        archive
            .start_file("fabric.mod.json", SimpleFileOptions::default())
            .expect("create mod metadata");
        archive
            .write_all(br#"{"id":"tans_spotify_overlay","version":"0.9.0"}"#)
            .expect("write old metadata");
        fs::write(
            &legacy_path,
            archive.finish().expect("finish old overlay").into_inner(),
        )
        .expect("write old overlay");

        install_overlay(&game_dir.to_string_lossy(), "fabric-loader-0.20.1-1.21.11")
            .expect("install HTR Client Mod and remove the old overlay");
        assert_eq!(
            fs::read(mods_dir.join(TAN_CLIENT_FILE_NAME)).expect("read installed client"),
            TAN_CLIENT_JAR
        );
        assert!(!legacy_path.exists());

        let managed_path = mods_dir.join(TAN_CLIENT_FILE_NAME);
        fs::write(&managed_path, b"unrelated mod").expect("write unrelated mod");
        assert!(
            install_overlay(&game_dir.to_string_lossy(), "fabric-loader-0.20.1-1.21.11").is_err()
        );
        assert_eq!(
            fs::read(&managed_path).expect("read preserved mod"),
            b"unrelated mod"
        );
        fs::remove_dir_all(game_dir).expect("remove temporary game folder");
    }

    #[test]
    fn writes_launcher_and_theme_metadata_without_credentials() {
        let game_dir = temporary_directory("tans-config-test");
        write_launcher_config(
            &game_dir.to_string_lossy(),
            "1.0.8",
            "Tan",
            "Survival",
            false,
            &test_theme(),
        )
        .expect("write launcher config");
        let config: serde_json::Value = serde_json::from_slice(
            &fs::read(game_dir.join("config/tansclient/launcher.json")).expect("read config"),
        )
        .expect("parse config");
        assert_eq!(config["launcherVersion"], "1.0.8");
        assert_eq!(config["accountName"], "Tan");
        assert_eq!(config["defaultProfile"], "Survival");
        assert_eq!(config["applyLauncherTheme"], false);
        assert_eq!(config["lockedModules"], json!([]));
        assert!(config.get("accessToken").is_none());
        let theme: serde_json::Value = serde_json::from_slice(
            &fs::read(game_dir.join("config/htr-theme.json")).expect("read HTR theme"),
        )
        .expect("parse HTR theme");
        assert_eq!(theme["theme"], "aurora");
        assert_eq!(theme["primaryColor"], "#76D8BA");
        assert_eq!(theme["successColor"], "#66D49B");
        assert_eq!(theme["dangerColor"], "#FF7A7A");
        assert_eq!(theme["gradientMiddle"], "#76D8BA");
        assert_eq!(theme["gradientAngle"], 135);
        assert_eq!(theme["designTokens"]["spacing"]["xl"], 24);
        assert_eq!(theme["designTokens"]["typography"]["sizes"]["body"], 14);
        fs::remove_dir_all(game_dir).expect("remove test directory");
    }

    #[test]
    fn config_persistence_replaces_existing_values_on_subsequent_writes() {
        let game_dir = temporary_directory("tans-config-persistence-test");
        let mut theme = test_theme();
        write_launcher_config(
            &game_dir.to_string_lossy(),
            "1.0.8",
            "First Account",
            "First Profile",
            false,
            &theme,
        )
        .expect("write initial config");

        theme.primary_color = "#12AB34".into();
        write_launcher_config(
            &game_dir.to_string_lossy(),
            "1.0.9",
            "Second Account",
            "Second Profile",
            true,
            &theme,
        )
        .expect("overwrite config");

        let config: serde_json::Value = serde_json::from_slice(
            &fs::read(game_dir.join("config/tansclient/launcher.json")).expect("read config"),
        )
        .expect("parse persisted config");
        let persisted_theme: serde_json::Value = serde_json::from_slice(
            &fs::read(game_dir.join("config/htr-theme.json")).expect("read theme"),
        )
        .expect("parse persisted theme");
        assert_eq!(config["launcherVersion"], "1.0.9");
        assert_eq!(config["accountName"], "Second Account");
        assert_eq!(config["defaultProfile"], "Second Profile");
        assert_eq!(config["applyLauncherTheme"], true);
        assert_eq!(persisted_theme["primaryColor"], "#12AB34");

        fs::remove_dir_all(game_dir).expect("remove test directory");
    }

    #[test]
    fn rejects_invalid_theme_before_writing_config() {
        let game_dir = temporary_directory("tans-invalid-theme-test");
        let mut theme = test_theme();
        theme.primary_color = "not-a-color".into();
        assert!(write_launcher_config(
            &game_dir.to_string_lossy(),
            "1.0.8",
            "Tan",
            "Default",
            true,
            &theme,
        )
        .is_err());
        assert!(!game_dir.exists());
    }
}
