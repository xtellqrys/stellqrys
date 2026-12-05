use base64::{engine::general_purpose::STANDARD, Engine};
use serde::{Deserialize, Serialize};
use sha2::Digest;
use std::{
    io::Read,
    sync::{
        atomic::{AtomicBool, Ordering},
        Arc, Mutex, OnceLock,
    },
    thread::{self, JoinHandle},
    time::Duration,
};
use tiny_http::{Request, Response as BridgeResponse, Server, StatusCode};

const BODY_LIMIT: u64 = 4 * 1024;
const ARTWORK_LIMIT: u64 = 1024 * 1024;
static SELECTED_SOURCE: OnceLock<Mutex<Option<String>>> = OnceLock::new();

#[derive(Clone, Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct MediaBridgeConfig {
    pub port: u16,
    pub token: String,
}

#[cfg(windows)]
struct WinRtApartment;

#[cfg(windows)]
impl WinRtApartment {
    fn initialize() -> Result<Self, String> {
        unsafe {
            windows::Win32::System::WinRT::RoInitialize(
                windows::Win32::System::WinRT::RO_INIT_MULTITHREADED,
            )
        }
        .map_err(|error| format!("Could not initialize Windows media controls: {error}"))?;
        Ok(Self)
    }
}

#[cfg(windows)]
impl Drop for WinRtApartment {
    fn drop(&mut self) {
        unsafe { windows::Win32::System::WinRT::RoUninitialize() };
    }
}

pub struct MediaBridgeSession {
    pub config: MediaBridgeConfig,
    stop: Arc<AtomicBool>,
    thread: Option<JoinHandle<()>>,
}

impl Drop for MediaBridgeSession {
    fn drop(&mut self) {
        self.stop.store(true, Ordering::SeqCst);
        self.thread.take();
    }
}

#[derive(Clone, Debug, Default, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct MediaState {
    pub supported: bool,
    pub active: bool,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub source_id: String,
    pub source_name: String,
    pub sources: Vec<MediaSource>,
    pub duration_ms: u64,
    pub position_ms: u64,
    pub is_playing: bool,
    pub can_play_pause: bool,
    pub can_skip_next: bool,
    pub can_skip_previous: bool,
    pub can_seek: bool,
    pub artwork_key: String,
    pub artwork_base64: Option<String>,
}

#[derive(Clone, Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct MediaSource {
    pub id: String,
    pub name: String,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase")]
struct MediaCommand {
    action: String,
    #[serde(default)]
    position_ms: Option<u64>,
}

struct CachedArtwork {
    key: String,
    base64: Option<String>,
}

static ARTWORK_CACHE: OnceLock<Mutex<Option<CachedArtwork>>> = OnceLock::new();

pub fn get_or_start_bridge(
    slot: &Mutex<Option<MediaBridgeSession>>,
    game_dir: &str,
    version_id: &str,
) -> Result<MediaBridgeConfig, String> {
    crate::htr_client::install_overlay(game_dir, version_id)?;
    let mut slot = slot
        .lock()
        .map_err(|_| "HTR media controls are unavailable.".to_string())?;
    if let Some(session) = slot.as_ref() {
        return Ok(session.config.clone());
    }
    *slot = Some(start_bridge()?);
    slot.as_ref()
        .map(|session| session.config.clone())
        .ok_or_else(|| "Could not start HTR media controls.".to_string())
}

fn start_bridge() -> Result<MediaBridgeSession, String> {
    let server = Server::http("127.0.0.1:0")
        .map_err(|_| "Could not start the local HTR media bridge.".to_string())?;
    let port = server
        .server_addr()
        .to_ip()
        .ok_or_else(|| "The HTR media bridge did not bind to IPv4.".to_string())?
        .port();
    let mut random = [0_u8; 32];
    getrandom::fill(&mut random)
        .map_err(|_| "Could not secure the HTR media bridge.".to_string())?;
    let config = MediaBridgeConfig {
        port,
        token: base64::engine::general_purpose::URL_SAFE_NO_PAD.encode(random),
    };
    let token = config.token.clone();
    let stop = Arc::new(AtomicBool::new(false));
    let thread_stop = Arc::clone(&stop);
    let worker = thread::spawn(move || {
        let mut request_workers: Vec<JoinHandle<()>> = Vec::new();
        while !thread_stop.load(Ordering::SeqCst) {
            match server.recv_timeout(Duration::from_millis(250)) {
                Ok(Some(request)) => {
                    request_workers.retain(|worker| !worker.is_finished());
                    if request_workers.len() >= 4 {
                        let _ = respond_json(
                            request,
                            503,
                            serde_json::json!({ "error": "HTR media controls are busy. Try again shortly." }),
                        );
                        continue;
                    }
                    let request_token = token.clone();
                    request_workers.push(thread::spawn(move || {
                        if let Err(error) = handle_request(request, &request_token) {
                            eprintln!("HTR media bridge request failed: {error}");
                        }
                    }));
                }
                Ok(None) => {}
                Err(error) => {
                    eprintln!("HTR media bridge stopped: {error}");
                    break;
                }
            }
        }
        for request_worker in request_workers {
            let _ = request_worker.join();
        }
    });
    Ok(MediaBridgeSession {
        config,
        stop,
        thread: Some(worker),
    })
}

fn handle_request(mut request: Request, expected_token: &str) -> Result<(), String> {
    let authorized = request
        .headers()
        .iter()
        .find(|header| header.field.equiv("Authorization"))
        .map(|header| header.value.as_str() == format!("Bearer {expected_token}"))
        .unwrap_or(false);
    if !authorized {
        return respond_json(request, 401, serde_json::json!({ "error": "Unauthorized" }));
    }

    let url = reqwest::Url::parse(&format!("http://127.0.0.1{}", request.url()))
        .map_err(|_| "Invalid HTR media bridge URL.".to_string())?;
    let result = match (request.method().as_str(), url.path()) {
        ("GET", "/media/state") => {
            let known_artwork = url
                .query_pairs()
                .find(|(key, _)| key == "artworkKey")
                .map(|(_, value)| value.into_owned())
                .unwrap_or_default();
            read_media_state(&known_artwork).and_then(|state| {
                serde_json::to_value(state)
                    .map_err(|_| "Could not encode HTR media status.".to_string())
            })
        }
        ("POST", "/media/command") => (|| {
            let body = read_body(&mut request)?;
            let command: MediaCommand = serde_json::from_str(&body)
                .map_err(|_| "HTR media command is invalid.".to_string())?;
            send_media_command(&command.action, command.position_ms)
                .map(|()| serde_json::json!({ "ok": true }))
        })(),
        _ => Err("Unknown HTR media bridge endpoint.".to_string()),
    };
    match result {
        Ok(value) => respond_json(request, 200, value),
        Err(error) => respond_json(request, 400, serde_json::json!({ "error": error })),
    }
}

pub fn get_state(known_artwork: &str) -> Result<MediaState, String> {
    read_media_state(known_artwork)
}

pub fn select_source(source_id: &str) -> Result<MediaState, String> {
    if source_id.is_empty()
        || !read_media_state("")
            .map(|state| state.sources.iter().any(|source| source.id == source_id))?
    {
        return Err("That media session is no longer available.".into());
    }
    let selected = SELECTED_SOURCE.get_or_init(|| Mutex::new(None));
    *selected
        .lock()
        .map_err(|_| "The selected media session is unavailable.".to_string())? =
        Some(source_id.to_string());
    read_media_state("")
}

pub fn command(action: &str, position_ms: Option<u64>) -> Result<(), String> {
    send_media_command(action, position_ms)
}

fn read_body(request: &mut Request) -> Result<String, String> {
    let mut body = String::new();
    request
        .as_reader()
        .take(BODY_LIMIT)
        .read_to_string(&mut body)
        .map_err(|_| "Could not read HTR media command.".to_string())?;
    if body.len() as u64 >= BODY_LIMIT {
        return Err("HTR media command is too large.".into());
    }
    Ok(body)
}

fn respond_json(request: Request, status: u16, value: serde_json::Value) -> Result<(), String> {
    request
        .respond(
            BridgeResponse::from_string(value.to_string()).with_status_code(StatusCode(status)),
        )
        .map_err(|_| "Could not respond to HTR media request.".to_string())
}

#[cfg(windows)]
fn read_media_state(known_artwork: &str) -> Result<MediaState, String> {
    use windows::{
        Foundation::TimeSpan,
        Media::Control::{
            GlobalSystemMediaTransportControlsSession,
            GlobalSystemMediaTransportControlsSessionManager,
            GlobalSystemMediaTransportControlsSessionPlaybackStatus,
        },
        Storage::Streams::DataReader,
    };

    let _apartment = WinRtApartment::initialize()?;
    let manager = GlobalSystemMediaTransportControlsSessionManager::RequestAsync()
        .and_then(|operation| operation.join())
        .map_err(|error| format!("Could not query Windows media sessions: {error}"))?;
    let session_view = manager
        .GetSessions()
        .map_err(|error| format!("Could not enumerate Windows media sessions: {error}"))?;
    let mut sessions: Vec<(String, String, GlobalSystemMediaTransportControlsSession)> = Vec::new();
    let mut sources = Vec::new();
    for index in 0..session_view.Size().unwrap_or_default() {
        let session = match session_view.GetAt(index) {
            Ok(session) => session,
            Err(error) => {
                eprintln!("Could not read a Windows media session: {error}");
                continue;
            }
        };
        let source_id = session
            .SourceAppUserModelId()
            .map(|value| value.to_string())
            .unwrap_or_default();
        if source_id.is_empty() {
            continue;
        }
        let source_name = source_display_name(&source_id);
        if !sources
            .iter()
            .any(|source: &MediaSource| source.id == source_id)
        {
            sources.push(MediaSource {
                id: source_id.clone(),
                name: source_name.clone(),
            });
        }
        sessions.push((source_id, source_name, session));
    }

    let requested_source = SELECTED_SOURCE
        .get_or_init(|| Mutex::new(None))
        .lock()
        .map_err(|_| "The selected media session is unavailable.".to_string())?
        .clone();
    let current_source = manager
        .GetCurrentSession()
        .ok()
        .and_then(|session| session.SourceAppUserModelId().ok())
        .map(|value| value.to_string());
    let source_preference = requested_source.as_deref().or(current_source.as_deref());
    let selected = source_preference
        .and_then(|source_id| sessions.iter().find(|(id, _, _)| id == source_id))
        .or_else(|| sessions.first());
    let Some((source_id, source_name, session)) = selected else {
        return Ok(MediaState {
            supported: true,
            sources,
            ..MediaState::default()
        });
    };
    let properties = session
        .TryGetMediaPropertiesAsync()
        .and_then(|operation| operation.join())
        .map_err(|error| format!("Could not read current media details: {error}"))?;
    let playback = session
        .GetPlaybackInfo()
        .map_err(|error| format!("Could not read current media status: {error}"))?;
    let timeline = session
        .GetTimelineProperties()
        .map_err(|error| format!("Could not read current media timeline: {error}"))?;

    let title = properties
        .Title()
        .map(|value| value.to_string())
        .unwrap_or_default();
    let title = metadata_text(title);
    let artist = properties
        .Artist()
        .map(|value| value.to_string())
        .unwrap_or_default();
    let artist = metadata_text(artist);
    let album = properties
        .AlbumTitle()
        .map(|value| value.to_string())
        .unwrap_or_default();
    let album = metadata_text(album);
    let key_input = format!("{title}\u{0}{artist}\u{0}{album}");
    let artwork_key = sha2::Sha256::digest(key_input.as_bytes())
        .iter()
        .map(|byte| format!("{byte:02x}"))
        .collect::<String>();
    let artwork_base64 = read_cached_artwork(&artwork_key, known_artwork, || {
        let artwork: Result<Option<String>, String> = (|| {
            let thumbnail = properties
                .Thumbnail()
                .map_err(|error| format!("Could not read album artwork: {error}"))?;
            let stream = thumbnail
                .OpenReadAsync()
                .and_then(|operation| operation.join())
                .map_err(|error| format!("Could not open album artwork: {error}"))?;
            let size = stream
                .Size()
                .map_err(|error| format!("Could not read album artwork size: {error}"))?;
            if size == 0 || size > ARTWORK_LIMIT {
                return Ok(None);
            }
            let reader = DataReader::CreateDataReader(&stream)
                .map_err(|error| format!("Could not decode album artwork: {error}"))?;
            reader
                .LoadAsync(size as u32)
                .and_then(|operation| operation.join())
                .map_err(|error| format!("Could not read album artwork: {error}"))?;
            let mut bytes = vec![0; size as usize];
            reader
                .ReadBytes(&mut bytes)
                .map_err(|error| format!("Could not read album artwork: {error}"))?;
            Ok(Some(STANDARD.encode(bytes)))
        })();
        match artwork {
            Ok(artwork) => Ok(artwork),
            Err(error) => {
                eprintln!("Current media session has no readable album artwork: {error}");
                Ok(None)
            }
        }
    })?;
    let duration = timeline
        .EndTime()
        .map(|value: TimeSpan| value.Duration)
        .unwrap_or_default()
        .max(0) as u64;
    let position = timeline
        .Position()
        .map(|value: TimeSpan| value.Duration)
        .unwrap_or_default()
        .max(0) as u64;
    let is_playing = playback.PlaybackStatus().is_ok_and(|status| {
        status == GlobalSystemMediaTransportControlsSessionPlaybackStatus::Playing
    });
    let controls = playback.Controls().ok();
    let can_play_pause = controls
        .as_ref()
        .and_then(|controls| controls.IsPlayPauseToggleEnabled().ok())
        .unwrap_or(false)
        || controls
            .as_ref()
            .and_then(|controls| controls.IsPlayEnabled().ok())
            .unwrap_or(false)
        || controls
            .as_ref()
            .and_then(|controls| controls.IsPauseEnabled().ok())
            .unwrap_or(false);
    let can_skip_next = controls
        .as_ref()
        .and_then(|controls| controls.IsNextEnabled().ok())
        .unwrap_or(false);
    let can_skip_previous = controls
        .as_ref()
        .and_then(|controls| controls.IsPreviousEnabled().ok())
        .unwrap_or(false);
    let can_seek = controls
        .as_ref()
        .and_then(|controls| controls.IsPlaybackPositionEnabled().ok())
        .unwrap_or(false);

    Ok(MediaState {
        supported: true,
        active: true,
        title,
        artist,
        album,
        source_id: source_id.clone(),
        source_name: source_name.clone(),
        sources,
        duration_ms: duration / 10_000,
        position_ms: position / 10_000,
        is_playing,
        can_play_pause,
        can_skip_next,
        can_skip_previous,
        can_seek,
        artwork_key,
        artwork_base64,
    })
}

#[cfg(windows)]
fn source_display_name(source_id: &str) -> String {
    let source = source_id.to_ascii_lowercase();
    if source.contains("spotify") {
        "Spotify".into()
    } else if source.contains("microsoftedge") || source.contains("edge") {
        "Microsoft Edge".into()
    } else if source.contains("chrome") {
        "Google Chrome".into()
    } else if source.contains("firefox") {
        "Mozilla Firefox".into()
    } else if source.contains("vlc") {
        "VLC".into()
    } else if source.contains("zunemusic") || source.contains("groove") {
        "Media Player".into()
    } else {
        source_id
            .rsplit(['.', '!'])
            .next()
            .unwrap_or(source_id)
            .split('_')
            .next()
            .unwrap_or(source_id)
            .replace(['_', '-'], " ")
    }
}

fn metadata_text(value: String) -> String {
    value
        .chars()
        .map(|character| {
            if character.is_control() {
                ' '
            } else {
                character
            }
        })
        .take(256)
        .collect()
}

#[cfg(not(windows))]
fn read_media_state(_known_artwork: &str) -> Result<MediaState, String> {
    Ok(MediaState {
        source_name: "System media detection is supported on Windows".into(),
        ..MediaState::default()
    })
}

fn read_cached_artwork(
    key: &str,
    known_key: &str,
    load: impl FnOnce() -> Result<Option<String>, String>,
) -> Result<Option<String>, String> {
    let cache = ARTWORK_CACHE.get_or_init(|| Mutex::new(None));
    let mut cache = cache
        .lock()
        .map_err(|_| "HTR media artwork cache is unavailable.".to_string())?;
    if cache.as_ref().is_none_or(|cached| cached.key != key) {
        *cache = Some(CachedArtwork {
            key: key.to_string(),
            base64: load()?,
        });
    }
    let cached = cache
        .as_ref()
        .ok_or_else(|| "HTR media artwork cache is unavailable.".to_string())?;
    Ok((known_key != key).then(|| cached.base64.clone()).flatten())
}

#[cfg(windows)]
fn send_media_command(action: &str, position_ms: Option<u64>) -> Result<(), String> {
    use windows::Media::Control::GlobalSystemMediaTransportControlsSessionManager;

    let _apartment = WinRtApartment::initialize()?;
    let manager = GlobalSystemMediaTransportControlsSessionManager::RequestAsync()
        .and_then(|operation| operation.join())
        .map_err(|error| format!("Could not connect to Windows media controls: {error}"))?;
    let sessions = manager
        .GetSessions()
        .map_err(|error| format!("Could not read Windows media sessions: {error}"))?;
    let selected_source = SELECTED_SOURCE
        .get_or_init(|| Mutex::new(None))
        .lock()
        .map_err(|_| "The selected media session is unavailable.".to_string())?
        .clone();
    let selected_session = if let Some(selected_source) = selected_source {
        let mut matching_session = None;
        for index in 0..sessions.Size().unwrap_or_default() {
            let session = sessions
                .GetAt(index)
                .map_err(|error| format!("Could not read a Windows media session: {error}"))?;
            if session
                .SourceAppUserModelId()
                .is_ok_and(|source| source.to_string() == selected_source)
            {
                matching_session = Some(session);
                break;
            }
        }
        matching_session
    } else {
        None
    };
    let session = selected_session
        .or_else(|| manager.GetCurrentSession().ok())
        .ok_or_else(|| "Nothing is currently playing.".to_string())?;
    let operation = match action {
        "play" => session.TryPlayAsync(),
        "pause" => session.TryPauseAsync(),
        "toggle" => session.TryTogglePlayPauseAsync(),
        "next" => session.TrySkipNextAsync(),
        "previous" => session.TrySkipPreviousAsync(),
        "seek" => {
            let requested_position =
                position_ms.ok_or_else(|| "Choose a position before seeking.".to_string())?;
            session.TryChangePlaybackPositionAsync(
                requested_position.min(u64::MAX / 10_000) as i64 * 10_000,
            )
        }
        _ => return Err("Unsupported media command.".into()),
    };
    let accepted = operation
        .and_then(|operation| operation.join())
        .map_err(|error| format!("Windows media player rejected the command: {error}"))?;
    if !accepted {
        return Err("The active media player did not accept the command.".into());
    }
    Ok(())
}

#[cfg(not(windows))]
fn send_media_command(_action: &str, _position_ms: Option<u64>) -> Result<(), String> {
    Err("System media controls are available through this bridge on Windows only.".into())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn inactive_media_state_has_the_client_wire_shape() {
        let value = serde_json::to_value(MediaState::default()).expect("serialize idle state");

        assert_eq!(value["active"], false);
        assert_eq!(value["isPlaying"], false);
        assert_eq!(value["positionMs"], 0);
        assert_eq!(value["durationMs"], 0);
        assert!(value["artworkBase64"].is_null());
        assert_eq!(value["artworkKey"], "");
    }

    #[test]
    fn artwork_is_only_sent_when_the_client_has_not_cached_it() {
        let cache_slot = ARTWORK_CACHE.get_or_init(|| Mutex::new(None));
        let mut global = cache_slot.lock().expect("lock artwork cache");
        let prior = std::mem::replace(
            &mut *global,
            Some(CachedArtwork {
                key: "track-key".into(),
                base64: Some("encoded-image".into()),
            }),
        );
        drop(global);

        assert_eq!(
            read_cached_artwork("track-key", "", || panic!(
                "cached artwork should be reused"
            ))
            .expect("cached image"),
            Some("encoded-image".into())
        );
        assert_eq!(
            read_cached_artwork("track-key", "track-key", || panic!(
                "client already has art"
            ))
            .expect("unchanged artwork"),
            None
        );

        let mut global = cache_slot.lock().expect("lock artwork cache");
        *global = prior;
    }
}
