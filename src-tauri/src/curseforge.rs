// [ADDED] Search CurseForge through the native API so developer keys never enter frontend assets.
use reqwest::{
    blocking::{Client, Response},
    header::{HeaderMap, HeaderValue, ACCEPT},
};
use serde::{Deserialize, Serialize};
#[cfg(debug_assertions)]
use std::sync::OnceLock;

const SEARCH_URL: &str = "https://api.curseforge.com/v1/mods/search";
const MODS_URL: &str = "https://api.curseforge.com/v1/mods";

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CurseForgeMod {
    pub id: u64,
    pub name: String,
    pub summary: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub slug: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub icon_url: Option<String>,
    pub download_count: u64,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub download_url: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub file_name: Option<String>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CurseForgeSearchPage {
    pub results: Vec<CurseForgeMod>,
    pub total_count: u64,
    pub index: u32,
    pub page_size: u32,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CurseForgeModDetails {
    pub name: String,
    pub game_versions: Vec<String>,
    pub loaders: Vec<String>,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CurseForgeDependency {
    pub mod_id: u64,
    pub relation_type: u8,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct CurseForgeFile {
    pub id: u64,
    pub display_name: String,
    pub file_name: String,
    pub release_type: u8,
    pub file_date: String,
    pub download_count: u64,
    pub file_length: u64,
    pub download_url: Option<String>,
    pub sha1: Option<String>,
    pub game_versions: Vec<String>,
    pub dependencies: Vec<CurseForgeDependency>,
}

#[derive(Deserialize)]
struct SearchResponse {
    data: Vec<SearchMod>,
    #[serde(default)]
    pagination: SearchPagination,
}

#[derive(Default, Deserialize)]
#[serde(rename_all = "camelCase")]
struct SearchPagination {
    #[serde(default)]
    total_count: u64,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct SearchMod {
    id: u64,
    name: String,
    #[serde(default)]
    slug: Option<String>,
    #[serde(default)]
    summary: String,
    #[serde(default)]
    download_count: u64,
    #[serde(default)]
    logo: Option<SearchLogo>,
    #[serde(default)]
    latest_files: Vec<SearchFile>,
}

#[derive(Deserialize)]
struct SearchLogo {
    url: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct SearchFile {
    #[serde(default)]
    download_url: Option<String>,
    #[serde(default)]
    file_name: Option<String>,
}

#[derive(Deserialize)]
struct ModDetailsResponse {
    data: ModDetails,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct ModDetails {
    name: String,
    #[serde(default)]
    latest_files_indexes: Vec<ModFileIndex>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct ModFileIndex {
    game_version: String,
    mod_loader: u8,
}

#[derive(Deserialize)]
struct FilesResponse {
    data: Vec<FileData>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct FileData {
    id: u64,
    #[serde(default)]
    display_name: String,
    file_name: String,
    #[serde(default)]
    release_type: u8,
    file_date: String,
    #[serde(default)]
    download_count: u64,
    #[serde(default)]
    file_length: u64,
    download_url: Option<String>,
    #[serde(default)]
    hashes: Vec<FileHash>,
    #[serde(default)]
    game_versions: Vec<String>,
    #[serde(default)]
    dependencies: Vec<FileDependencyData>,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct FileDependencyData {
    mod_id: u64,
    relation_type: u8,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct FileHash {
    algo: u8,
    value: String,
}

fn get_api_key() -> Result<String, String> {
    let env_file = std::path::Path::new(env!("CARGO_MANIFEST_DIR"))
        .parent()
        .ok_or_else(|| "Could not locate the launcher repository root.".to_string())?
        .join(".env");
    if let Err(error) = dotenvy::from_path(&env_file) {
        if !matches!(
            &error,
            dotenvy::Error::Io(io_error)
                if io_error.kind() == std::io::ErrorKind::NotFound
        ) {
            return Err(format!("Could not load the local .env file: {error}"));
        }
    }

    let key = std::env::var("CURSEFORGE_API_KEY")
        .ok()
        .filter(|key| !key.trim().is_empty())
        .ok_or_else(|| {
            "CurseForge requires CURSEFORGE_API_KEY. Set it in the launcher's environment or in the ignored repository-root .env file; no API key is bundled.".to_string()
        })?;

    #[cfg(debug_assertions)]
    {
        static KEY_DIAGNOSTIC_LOGGED: OnceLock<()> = OnceLock::new();
        KEY_DIAGNOSTIC_LOGGED.get_or_init(|| eprintln!("{}", api_key_diagnostic(&key)));
    }
    Ok(key)
}

#[cfg(any(debug_assertions, test))]
fn api_key_diagnostic(key: &str) -> String {
    let prefix: String = key.chars().take(4).collect();
    format!(
        "CurseForge API key loaded (length={}, first4={prefix})",
        key.len()
    )
}

fn loader_type(mod_loader: &str) -> Result<u8, String> {
    match mod_loader.to_ascii_lowercase().as_str() {
        "forge" => Ok(1),
        "fabric" => Ok(4),
        "quilt" => Ok(5),
        "neoforge" => Ok(6),
        _ => {
            Err("Unsupported CurseForge mod loader. Use forge, fabric, quilt, or neoforge.".into())
        }
    }
}

fn loader_name(mod_loader: u8) -> Option<&'static str> {
    match mod_loader {
        1 => Some("forge"),
        4 => Some("fabric"),
        5 => Some("quilt"),
        6 => Some("neoforge"),
        _ => None,
    }
}

fn api_client() -> Result<Client, String> {
    let mut headers = HeaderMap::new();
    headers.insert(ACCEPT, HeaderValue::from_static("application/json"));
    Client::builder()
        .user_agent("HTRLauncher/1.0.15")
        .default_headers(headers)
        .timeout(std::time::Duration::from_secs(30))
        .build()
        .map_err(|error| format!("Could not initialize CurseForge client: {error}"))
}

fn checked_response(
    response: Response,
    operation: &str,
    api_key: &str,
) -> Result<Response, String> {
    let status = response.status();
    if status.is_success() {
        return Ok(response);
    }

    let body = response
        .text()
        .map_err(|error| format!("CurseForge {operation} failed with HTTP {status}; could not read the error response: {error}"))?;
    let sanitized_body = body.replace(api_key, "[REDACTED]");
    let body_excerpt: String = sanitized_body.chars().take(1000).collect();
    eprintln!("CurseForge {operation} failed with HTTP {status}: {body_excerpt}");

    let message = match status.as_u16() {
        401 => "The CurseForge API key was rejected (401). Check that it is a real API key and has not expired.".to_string(),
        403 => "CurseForge denied this request (403). Check the API key permissions and project access.".to_string(),
        429 => "CurseForge rate limit reached (429). Wait a few minutes before searching again.".to_string(),
        _ => format!("CurseForge {operation} failed with HTTP {status}: {body_excerpt}"),
    };
    Err(message)
}

fn search_params(
    query: &str,
    mc_version: &str,
    loader_type: u8,
    sort_by_downloads: bool,
    index: u32,
) -> Vec<(&'static str, String)> {
    let mut params = vec![
        ("gameId", "432".to_string()),
        ("classId", "6".to_string()),
        ("gameVersion", mc_version.to_string()),
        ("modLoaderType", loader_type.to_string()),
        (
            "sortField",
            if sort_by_downloads { "6" } else { "2" }.to_string(),
        ),
        ("sortOrder", "desc".to_string()),
        ("pageSize", "20".to_string()),
        ("index", index.to_string()),
    ];
    if !query.trim().is_empty() {
        params.push(("searchFilter", query.trim().to_string()));
    }
    params
}

fn search_at(
    client: &Client,
    endpoint: &str,
    api_key: &str,
    query: &str,
    mc_version: &str,
    loader_type: u8,
    sort_by_downloads: bool,
    index: u32,
) -> Result<CurseForgeSearchPage, String> {
    let response = client
        .get(endpoint)
        .header("x-api-key", api_key)
        .query(&search_params(
            query,
            mc_version,
            loader_type,
            sort_by_downloads,
            index,
        ))
        .send()
        .map_err(|error| format!("CurseForge search request failed: {error}"))?;
    let response = checked_response(response, "search", api_key)?;
    let page: SearchResponse = response
        .json()
        .map_err(|error| format!("CurseForge returned invalid search results: {error}"))?;
    let results = page
        .data
        .into_iter()
        .map(|item| {
            let latest = item.latest_files.into_iter().next();
            CurseForgeMod {
                id: item.id,
                name: item.name,
                summary: item.summary,
                slug: item.slug,
                icon_url: item.logo.map(|logo| logo.url),
                download_count: item.download_count,
                download_url: latest.as_ref().and_then(|file| file.download_url.clone()),
                file_name: latest.and_then(|file| file.file_name),
            }
        })
        .collect();
    Ok(CurseForgeSearchPage {
        results,
        total_count: page.pagination.total_count,
        index,
        page_size: 20,
    })
}

pub fn search(
    query: &str,
    mc_version: &str,
    mod_loader: &str,
    sort_by_downloads: bool,
    index: u32,
) -> Result<CurseForgeSearchPage, String> {
    let api_key = get_api_key()?;
    let loader_type = match mod_loader.to_ascii_lowercase().as_str() {
        "vanilla" => 0,
        "forge" => 1,
        "fabric" => 4,
        "quilt" => 5,
        "neoforge" => 6,
        _ => return Err(
            "Unsupported CurseForge mod loader. Use vanilla, forge, fabric, quilt, or neoforge."
                .into(),
        ),
    };
    if query.trim().is_empty() && !sort_by_downloads {
        return Err("CurseForge search query cannot be empty.".into());
    }

    search_at(
        &api_client()?,
        SEARCH_URL,
        &api_key,
        query,
        mc_version,
        loader_type,
        sort_by_downloads,
        index,
    )
}

pub fn get_mod_details(mod_id: u64) -> Result<CurseForgeModDetails, String> {
    let api_key = get_api_key()?;
    let response = api_client()?
        .get(format!("{MODS_URL}/{mod_id}"))
        .header("x-api-key", &api_key)
        .send()
        .map_err(|error| format!("CurseForge mod details request failed: {error}"))?;
    let response = checked_response(response, "mod details", &api_key)?;
    let details: ModDetailsResponse = response
        .json()
        .map_err(|error| format!("CurseForge returned invalid mod details: {error}"))?;
    let mut game_versions = Vec::new();
    let mut loaders = Vec::new();
    for index in details.data.latest_files_indexes {
        if !game_versions.contains(&index.game_version) {
            game_versions.push(index.game_version);
        }
        if let Some(loader) = loader_name(index.mod_loader) {
            if !loaders.iter().any(|known| known == loader) {
                loaders.push(loader.to_string());
            }
        }
    }
    Ok(CurseForgeModDetails {
        name: details.data.name,
        game_versions,
        loaders,
    })
}

pub fn get_mod_files(
    mod_id: u64,
    mc_version: &str,
    mod_loader: &str,
) -> Result<Vec<CurseForgeFile>, String> {
    let api_key = get_api_key()?;
    let loader_type = loader_type(mod_loader)?.to_string();
    let response = api_client()?
        .get(format!("{MODS_URL}/{mod_id}/files"))
        .header("x-api-key", &api_key)
        .query(&[
            ("gameVersion", mc_version),
            ("modLoaderType", loader_type.as_str()),
            ("pageSize", "50"),
            ("index", "0"),
        ])
        .send()
        .map_err(|error| format!("CurseForge file versions request failed: {error}"))?;
    let response = checked_response(response, "file versions", &api_key)?;
    let files: FilesResponse = response
        .json()
        .map_err(|error| format!("CurseForge returned invalid file versions: {error}"))?;
    Ok(files
        .data
        .into_iter()
        .map(|file| {
            let sha1 = file
                .hashes
                .into_iter()
                .find(|hash| hash.algo == 1)
                .map(|hash| hash.value);
            CurseForgeFile {
                id: file.id,
                display_name: file.display_name,
                file_name: file.file_name,
                release_type: file.release_type,
                file_date: file.file_date,
                download_count: file.download_count,
                file_length: file.file_length,
                download_url: file.download_url,
                sha1,
                game_versions: file.game_versions,
                dependencies: file
                    .dependencies
                    .into_iter()
                    .map(|dependency| CurseForgeDependency {
                        mod_id: dependency.mod_id,
                        relation_type: dependency.relation_type,
                    })
                    .collect(),
            }
        })
        .collect())
}

#[cfg(test)]
mod tests {
    use super::{api_client, api_key_diagnostic, checked_response, search_at, search_params};
    use std::thread;
    use tiny_http::{Response as MockResponse, Server};

    #[test]
    fn search_params_include_required_filters_and_page_offset() {
        let params = search_params("sodium", "1.21.1", 4, false, 40);
        assert!(params.contains(&("gameId", "432".to_string())));
        assert!(params.contains(&("classId", "6".to_string())));
        assert!(params.contains(&("gameVersion", "1.21.1".to_string())));
        assert!(params.contains(&("modLoaderType", "4".to_string())));
        assert!(params.contains(&("searchFilter", "sodium".to_string())));
        assert!(params.contains(&("sortField", "2".to_string())));
        assert!(params.contains(&("sortOrder", "desc".to_string())));
        assert!(params.contains(&("pageSize", "20".to_string())));
        assert!(params.contains(&("index", "40".to_string())));
    }

    #[test]
    fn popular_search_uses_download_sort_and_omits_empty_query() {
        let params = search_params("", "26.2", 4, true, 0);
        assert!(params.contains(&("sortField", "6".to_string())));
        assert!(!params.iter().any(|(key, _)| *key == "searchFilter"));
        assert!(params.contains(&("gameVersion", "26.2".to_string())));
    }

    #[test]
    fn search_request_uses_required_headers_and_filters_with_mock_server() {
        let server = Server::http("127.0.0.1:0").expect("start mock CurseForge server");
        let endpoint = format!(
            "http://{}",
            server.server_addr().to_ip().expect("mock address")
        );
        let worker = thread::spawn(move || {
            let request = server.recv().expect("receive mocked request");
            let captured_url = request.url().to_string();
            let api_key = request
                .headers()
                .iter()
                .find(|header| header.field.equiv("x-api-key"))
                .expect("API key header")
                .value
                .as_str()
                .to_string();
            let accept = request
                .headers()
                .iter()
                .find(|header| header.field.equiv("accept"))
                .expect("Accept header")
                .value
                .as_str()
                .to_string();
            request
                .respond(MockResponse::from_string(
                    r#"{"data":[],"pagination":{"totalCount":0}}"#,
                ))
                .expect("send mocked response");
            (captured_url, api_key, accept)
        });

        let page = search_at(
            &api_client().expect("create API client"),
            &endpoint,
            "safe-test-key",
            "sodium",
            "1.21.1",
            4,
            false,
            40,
        )
        .expect("parse mocked search response");
        let (url, sent_key, accept) = worker.join().expect("join mock server");
        assert_eq!(page.total_count, 0);
        assert_eq!(sent_key, "safe-test-key");
        assert_eq!(accept, "application/json");
        for expected in [
            "gameId=432",
            "classId=6",
            "gameVersion=1.21.1",
            "modLoaderType=4",
            "searchFilter=sodium",
            "sortField=2",
            "sortOrder=desc",
            "pageSize=20",
            "index=40",
        ] {
            assert!(url.contains(expected), "missing {expected} in {url}");
        }
    }

    #[test]
    fn mocked_http_errors_are_mapped_and_response_keys_are_redacted() {
        for (status, expected) in [
            (401, "API key was rejected"),
            (403, "denied this request"),
            (429, "rate limit reached"),
        ] {
            let server = Server::http("127.0.0.1:0").expect("start mock server");
            let endpoint = format!(
                "http://{}",
                server.server_addr().to_ip().expect("mock address")
            );
            let worker = thread::spawn(move || {
                let request = server.recv().expect("receive mocked request");
                request
                    .respond(
                        MockResponse::from_string("upstream body with safe-test-key")
                            .with_status_code(status),
                    )
                    .expect("send mocked error");
            });
            let response = api_client()
                .expect("create API client")
                .get(endpoint)
                .send()
                .expect("receive mocked response");
            let error = checked_response(response, "search", "safe-test-key")
                .expect_err("map mocked HTTP error");
            worker.join().expect("join mock server");
            assert!(error.contains(expected), "unexpected error: {error}");
            assert!(!error.contains("safe-test-key"));
        }

        let server = Server::http("127.0.0.1:0").expect("start mock server");
        let endpoint = format!(
            "http://{}",
            server.server_addr().to_ip().expect("mock address")
        );
        let worker = thread::spawn(move || {
            let request = server.recv().expect("receive mocked request");
            request
                .respond(MockResponse::from_string("safe-test-key").with_status_code(500))
                .expect("send mocked error");
        });
        let response = api_client()
            .expect("create API client")
            .get(endpoint)
            .send()
            .expect("receive mocked response");
        let error = checked_response(response, "search", "safe-test-key")
            .expect_err("map mocked HTTP error");
        worker.join().expect("join mock server");
        assert!(error.contains("[REDACTED]"));
        assert!(!error.contains("safe-test-key"));
    }

    #[test]
    fn api_key_diagnostic_only_contains_length_and_four_character_prefix() {
        let key = "four$characters$and-more";
        let diagnostic = api_key_diagnostic(key);

        assert!(diagnostic.contains(&format!("length={}", key.len())));
        assert!(diagnostic.contains("first4=four"));
        assert!(!diagnostic.contains(key));
    }
}
