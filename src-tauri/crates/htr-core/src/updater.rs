use semver::Version;
use serde::{Deserialize, Serialize};
use std::time::Duration;

const UPDATE_FEED_URL: &str = "https://api.github.com/repos/xtellqrys/HTR-Launcher/releases/latest";
const REQUEST_TIMEOUT: Duration = Duration::from_secs(8);

#[derive(Clone, Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct UpdateInfo {
    pub version: String,
    pub notes: Option<String>,
    pub url: String,
}

#[derive(Deserialize)]
struct RemoteRelease {
    version: Option<String>,
    tag_name: Option<String>,
    notes: Option<String>,
    body: Option<String>,
    url: Option<String>,
    html_url: Option<String>,
}

pub fn check_for_update() -> Option<UpdateInfo> {
    let current_version = Version::parse(env!("CARGO_PKG_VERSION")).ok()?;
    let response = reqwest::blocking::Client::builder()
        .user_agent(concat!("HTRLauncher/", env!("CARGO_PKG_VERSION")))
        .timeout(REQUEST_TIMEOUT)
        .build()
        .ok()?
        .get(UPDATE_FEED_URL)
        .send()
        .ok()?
        .error_for_status()
        .ok()?;
    let release = response.json::<RemoteRelease>().ok()?;
    let remote_version = release.version.or(release.tag_name)?;
    let version = parse_version(&remote_version)?;
    if version <= current_version {
        return None;
    }

    let url = release.html_url.or(release.url)?;
    let parsed_url = reqwest::Url::parse(&url).ok()?;
    if parsed_url.scheme() != "https" {
        return None;
    }

    let notes = release
        .notes
        .or(release.body)
        .map(|value| value.trim().to_string())
        .filter(|value| !value.is_empty());

    Some(UpdateInfo {
        version: version.to_string(),
        notes,
        url,
    })
}

fn parse_version(value: &str) -> Option<Version> {
    let value = value.trim();
    let value = value
        .strip_prefix('v')
        .or_else(|| value.strip_prefix('V'))
        .unwrap_or(value);
    Version::parse(value).ok()
}

#[cfg(test)]
mod tests {
    use super::parse_version;
    use semver::Version;

    #[test]
    fn parses_release_tags_with_or_without_v_prefix() {
        assert_eq!(parse_version("v1.2.3"), Version::parse("1.2.3").ok());
        assert_eq!(parse_version("1.2.3"), Version::parse("1.2.3").ok());
    }

    #[test]
    fn rejects_invalid_semver() {
        assert!(parse_version("latest").is_none());
    }
}
