pub use htr_core::*;

// [FIXED] Keep long-running native work off the WebView thread and retain game children for shutdown.
use serde::Serialize;
use std::{
    collections::HashMap,
    fs::{create_dir_all, OpenOptions},
    io::Write,
    process::Child,
    sync::{
        atomic::{AtomicBool, AtomicU8, Ordering},
        Arc, Mutex,
    },
    time::Instant,
};
use tauri::{
    menu::{Menu, MenuItem},
    tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent},
    Emitter, Manager, WindowEvent,
};

#[derive(Default)]
struct LauncherState {
    children: Arc<Mutex<HashMap<u32, Child>>>,
    launch_cancelled: Arc<AtomicBool>,
    launch_in_flight: Arc<AtomicBool>,
    launch_progress: Arc<AtomicU8>,
    launch_id: Arc<Mutex<Option<String>>>,
    launch_started_at: Arc<Mutex<Option<Instant>>>,
    shutting_down: Arc<AtomicBool>,
    presence: Arc<presence::PresenceManager>,
}

impl Drop for LauncherState {
    fn drop(&mut self) {
        self.shutting_down.store(true, Ordering::SeqCst);
        self.presence.shutdown();
        if let Ok(mut children) = self.children.lock() {
            for child in children.values_mut() {
                let _ = child.kill();
            }
        }
    }
}

#[derive(Clone, Serialize)]
#[serde(rename_all = "camelCase")]
struct LaunchProgress {
    stage: String,
    progress: u8,
    launch_id: String,
}

#[derive(Clone, Serialize)]
#[serde(rename_all = "camelCase")]
struct IntegrityProgress {
    version_id: String,
    completed_files: usize,
    total_files: usize,
}

struct TauriEventEmitter {
    app: tauri::AppHandle,
}

struct LaunchGuard {
    launch_id: String,
    launch_in_flight: Arc<AtomicBool>,
    launch_cancelled: Arc<AtomicBool>,
    launch_progress: Arc<AtomicU8>,
    launch_id_slot: Arc<Mutex<Option<String>>>,
    launch_started_at: Arc<Mutex<Option<Instant>>>,
}

impl LaunchGuard {
    fn new(launch_id: String, state: &tauri::State<'_, LauncherState>) -> Option<Self> {
        let stale = state
            .launch_started_at
            .lock()
            .ok()
            .and_then(|started| started.map(|time| time.elapsed().as_secs() >= 300))
            .unwrap_or(false);
        if stale {
            state.launch_in_flight.store(false, Ordering::SeqCst);
            if let Ok(mut started) = state.launch_started_at.lock() {
                *started = None;
            }
            if let Ok(mut current) = state.launch_id.lock() {
                *current = None;
            }
        }
        if state
            .launch_in_flight
            .compare_exchange(false, true, Ordering::SeqCst, Ordering::SeqCst)
            .is_err()
        {
            return None;
        }
        Some(Self {
            launch_id: launch_id.clone(),
            launch_in_flight: Arc::clone(&state.launch_in_flight),
            launch_cancelled: Arc::clone(&state.launch_cancelled),
            launch_progress: Arc::clone(&state.launch_progress),
            launch_id_slot: Arc::clone(&state.launch_id),
            launch_started_at: Arc::clone(&state.launch_started_at),
        })
    }
}

impl Drop for LaunchGuard {
    fn drop(&mut self) {
        if let Ok(mut current) = self.launch_id_slot.lock() {
            if current.as_deref() == Some(self.launch_id.as_str()) {
                *current = None;
            }
        }
        self.launch_in_flight.store(false, Ordering::SeqCst);
        self.launch_cancelled.store(false, Ordering::SeqCst);
        self.launch_progress.store(0, Ordering::SeqCst);
        if let Ok(mut started) = self.launch_started_at.lock() {
            *started = None;
        }
    }
}

impl htr_core::events::EventEmitter for TauriEventEmitter {
    fn download_progress(&self, snapshot: download_manager::DownloadSnapshot) {
        if let Err(error) = self.app.emit("htr-download-progress", snapshot) {
            eprintln!("Could not emit download progress: {error}");
        }
    }

    fn game_output(&self, output: game::GameOutput) {
        if let Err(error) = self.app.emit("htr-game-output", output) {
            eprintln!("Could not report Minecraft output: {error}");
        }
    }

    fn game_exited(&self, pid: u32) {
        if let Err(error) = self.app.emit("htr-game-exited", pid) {
            eprintln!("Could not report that Minecraft process {pid} exited: {error}");
        }
    }
}

fn event_emitter(app: &tauri::AppHandle) -> Arc<dyn htr_core::events::EventEmitter> {
    Arc::new(TauriEventEmitter { app: app.clone() })
}

fn append_launch_log(app: &tauri::AppHandle, launch_id: &str, stage: &str, outcome: &str) {
    let appdata = std::env::var_os("APPDATA")
        .map(std::path::PathBuf::from)
        .or_else(|| {
            app.path()
                .app_data_dir()
                .ok()
                .and_then(|path| path.parent().map(|parent| parent.join("HTR Launcher")))
        });
    let Some(appdata) = appdata else {
        eprintln!(
            "launch={} stage={} outcome={} (launcher log unavailable)",
            launch_id, stage, outcome
        );
        return;
    };
    let log_dir = if appdata.ends_with("HTR Launcher") {
        appdata.join("logs")
    } else {
        appdata.join("HTR Launcher").join("logs")
    };
    if create_dir_all(&log_dir).is_err() {
        eprintln!("launch={} stage={} outcome={}", launch_id, stage, outcome);
        return;
    }
    let log_path = log_dir.join("launcher.log");
    let timestamp = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|duration| duration.as_secs())
        .unwrap_or_default();
    let mut detail = outcome.replace('\n', " ").replace('\r', " ");
    for key_name in [
        "CURSEFORGE_API_KEY",
        "TANLAUNCHER_MICROSOFT_CLIENT_ID",
        "TANLAUNCHER_DISCORD_APPLICATION_ID",
    ] {
        if let Ok(value) = std::env::var(key_name) {
            if !value.is_empty() {
                detail = detail.replace(&value, "[REDACTED]");
            }
        }
    }
    let line = format!(
        "{timestamp} launch={} stage={} outcome={}\n",
        launch_id, stage, detail
    );
    if let Ok(mut file) = OpenOptions::new().create(true).append(true).open(log_path) {
        let _ = file.write_all(line.as_bytes());
        let _ = file.flush();
    }
    eprintln!("{}", line.trim_end());
}

#[tauri::command]
fn write_launcher_launch_log(
    app: tauri::AppHandle,
    launch_id: String,
    stage: String,
    outcome: String,
) -> Result<(), String> {
    append_launch_log(&app, &launch_id, &stage, &outcome);
    Ok(())
}

fn access_data_dir(app: &tauri::AppHandle) -> Result<std::path::PathBuf, String> {
    app.path()
        .app_data_dir()
        .map_err(|error| format!("Could not find the app data directory: {error}"))
}

fn emit_launch_progress(
    app: &tauri::AppHandle,
    max_progress: &AtomicU8,
    launch_id: &str,
    stage: &str,
    progress: u8,
) {
    let previous = max_progress.load(Ordering::SeqCst);
    if progress < previous {
        return;
    }
    let progress = progress.max(previous);
    max_progress.store(progress, Ordering::SeqCst);
    append_launch_log(app, launch_id, stage, &format!("progress={}%", progress));
    if let Err(error) = app.emit(
        "htr-launch-progress",
        LaunchProgress {
            stage: stage.to_string(),
            progress,
            launch_id: launch_id.to_string(),
        },
    ) {
        eprintln!("Could not report Minecraft launch progress: {error}");
    }
}

fn restore_main_window(app: &tauri::AppHandle) {
    let Some(window) = app.get_webview_window("main") else {
        eprintln!("Could not restore HTR Launcher: the main window is unavailable.");
        return;
    };
    if let Err(error) = window.show() {
        eprintln!("Could not show HTR Launcher from the system tray: {error}");
        return;
    }
    if let Err(error) = window.set_focus() {
        eprintln!("Could not focus HTR Launcher from the system tray: {error}");
    }
}

fn require_access(app: &tauri::AppHandle) -> Result<(), String> {
    #[cfg(debug_assertions)]
    if dev_access_skip_enabled() {
        return Ok(());
    }
    access::require_access(&access_data_dir(app)?)
}

#[cfg(debug_assertions)]
fn dev_access_skip_enabled() -> bool {
    std::env::var("HTR_DEV_SKIP_ACCESS").as_deref() == Ok("1")
}

#[cfg(debug_assertions)]
fn warn_dev_access_skipped() {
    use std::sync::Once;
    static WARN_ONCE: Once = Once::new();
    WARN_ONCE.call_once(|| {
        eprintln!("WARNING: DEV access check skipped. This path is unavailable in release builds.");
    });
}

async fn run_blocking<T: Send + 'static>(
    task: impl FnOnce() -> T + Send + 'static,
) -> Result<T, String> {
    tauri::async_runtime::spawn_blocking(task)
        .await
        .map_err(|_| "Background operation failed before completion.".into())
}

#[tauri::command]
fn get_machine_id() -> Result<String, String> {
    access::machine_id()
}

#[tauri::command]
async fn check_access(app: tauri::AppHandle) -> Result<access::AccessResponse, String> {
    #[cfg(debug_assertions)]
    if dev_access_skip_enabled() {
        warn_dev_access_skipped();
        return Ok(access::AccessResponse {
            status: "approved".into(),
            authorized: true,
        });
    }
    let data_dir = access_data_dir(&app)?;
    run_blocking(move || access::check_access(&data_dir)).await?
}

#[tauri::command]
async fn request_access(
    name: String,
    app: tauri::AppHandle,
) -> Result<access::AccessResponse, String> {
    #[cfg(debug_assertions)]
    if dev_access_skip_enabled() {
        warn_dev_access_skipped();
        return Ok(access::AccessResponse {
            status: "approved".into(),
            authorized: true,
        });
    }
    let data_dir = access_data_dir(&app)?;
    run_blocking(move || access::request_access(&data_dir, name)).await?
}

#[tauri::command]
async fn fetch_version_manifest(
    app: tauri::AppHandle,
) -> Result<manifest::VersionManifest, String> {
    require_access(&app)?;
    run_blocking(manifest::fetch_manifest).await?
}

#[tauri::command]
async fn check_launcher_update() -> Option<updater::UpdateInfo> {
    run_blocking(updater::check_for_update).await.ok().flatten()
}

#[tauri::command]
async fn authenticate_microsoft(app: tauri::AppHandle) -> Result<Account, String> {
    require_access(&app)?;
    run_blocking(accounts::authenticate_microsoft).await?
}

#[tauri::command]
fn authenticate_mojang(
    _username: String,
    _password: String,
    app: tauri::AppHandle,
) -> Result<Account, String> {
    require_access(&app)?;
    Err("Mojang password authentication is retired. Migrate your Mojang account to a Microsoft account, then sign in with Microsoft.".into())
}

#[tauri::command]
fn authenticate_offline(username: String, app: tauri::AppHandle) -> Result<Account, String> {
    require_access(&app)?;
    accounts::offline_account(username)
}

#[tauri::command]
async fn refresh_account(account: Account, app: tauri::AppHandle) -> Result<Account, String> {
    require_access(&app)?;
    run_blocking(move || accounts::refresh_account(account)).await?
}

#[tauri::command]
async fn upload_minecraft_skin(
    access_token: String,
    file_path: String,
    variant: String,
    app: tauri::AppHandle,
) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || skins::upload_skin(access_token, file_path, variant)).await?
}

#[tauri::command]
async fn reset_minecraft_skin(access_token: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || skins::reset_skin(access_token)).await?
}

#[tauri::command]
async fn save_account_skin(
    account_id: String,
    file_path: String,
    app: tauri::AppHandle,
) -> Result<String, String> {
    require_access(&app)?;
    let app_data_dir = app
        .path()
        .app_data_dir()
        .map_err(|error| format!("Could not locate the launcher data folder: {error}"))?;
    run_blocking(move || skins::save_local_skin(&app_data_dir, &account_id, &file_path)).await?
}

#[tauri::command]
async fn delete_account_skin(account_id: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    let app_data_dir = app
        .path()
        .app_data_dir()
        .map_err(|error| format!("Could not locate the launcher data folder: {error}"))?;
    run_blocking(move || skins::delete_local_skin(&app_data_dir, &account_id)).await?
}

#[tauri::command]
async fn regenerate_launcher_theme_pack(
    game_dir: String,
    version_id: String,
    theme: htr_client::HtrThemeConfig,
    enabled: bool,
    app: tauri::AppHandle,
) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || theme_pack::regenerate(&game_dir, &version_id, &theme, enabled)).await?
}

#[tauri::command]
async fn launch_game(
    launch_id: String,
    account: Account,
    version_id: String,
    game_dir: String,
    profile_name: String,
    java_path: String,
    jvm_args: Vec<String>,
    memory: game::Memory,
    resolution: Option<game::GameResolution>,
    resource_packs: Vec<String>,
    htr_theme: htr_client::HtrThemeConfig,
    apply_launcher_theme: bool,
    offline_skin_variant: Option<String>,
    _mod_menu: bool,
    app: tauri::AppHandle,
    state: tauri::State<'_, LauncherState>,
) -> Result<game::LaunchResult, String> {
    let Some(_launch_guard) = LaunchGuard::new(launch_id.clone(), &state) else {
        append_launch_log(
            &app,
            &launch_id,
            "Launch guard",
            "ignored: another launch is already running",
        );
        return Err("A launch is already running. Wait for it to finish or cancel it.".into());
    };
    append_launch_log(&app, &launch_id, "Launch start", "started");
    if let Ok(mut started) = state.launch_started_at.lock() {
        *started = Some(Instant::now());
    }
    state.launch_cancelled.store(false, Ordering::SeqCst);
    state.launch_progress.store(0, Ordering::SeqCst);
    if let Ok(mut current) = state.launch_id.lock() {
        *current = Some(launch_id.clone());
    }
    if let Some(htr_version) = htr_client::version_for_profile(&version_id) {
        let quarantined = performance_pack::quarantine_incompatible_bundled_mod_duplicates(
            &game_dir,
            htr_version.minecraft_version,
        )
        .map_err(|error| {
            append_launch_log(
                &app,
                &launch_id,
                "Bundled mod duplicate check",
                &format!("failed: {error}"),
            );
            error
        })?;
        #[cfg(not(debug_assertions))]
        append_launch_log(&app, &launch_id, "Access check", "approved");
        if !quarantined.is_empty() {
            emit_launch_progress(
                &app,
                &state.launch_progress,
                &launch_id,
                "Quarantined incompatible bundled mod copies",
                82,
            );
        }
    }
    #[cfg(debug_assertions)]
    if !dev_access_skip_enabled() {
        access::require_launch_access(&access_data_dir(&app)?).map_err(|error| {
            append_launch_log(
                &app,
                &launch_id,
                "Access check",
                &format!("failed: {error}"),
            );
            error
        })?;
        append_launch_log(&app, &launch_id, "Access check", "approved");
    } else {
        append_launch_log(
            &app,
            &launch_id,
            "Access check",
            "development bypass active",
        );
    }
    #[cfg(not(debug_assertions))]
    access::require_launch_access(&access_data_dir(&app)?).map_err(|error| {
        append_launch_log(
            &app,
            &launch_id,
            "Access check",
            &format!("failed: {error}"),
        );
        error
    })?;
    let app_data_dir = app
        .path()
        .app_data_dir()
        .map_err(|error| format!("Could not locate the launcher data folder: {error}"))?;
    let app_data_dir_for_skins = app_data_dir.clone();
    let account_id = account.id.clone();
    let account_type = account.account_type.clone();
    let theme_for_pack = htr_theme.clone();
    let game_dir_for_packs = game_dir.clone();
    let version_for_packs = version_id.clone();
    run_blocking(move || {
        if account_type == "offline" {
            if let Some(variant) = offline_skin_variant {
                skins::apply_offline_skin(
                    &game_dir_for_packs,
                    &app_data_dir_for_skins,
                    &account_id,
                    &variant,
                    &version_for_packs,
                )?;
            } else {
                skins::disable_offline_skin(&game_dir_for_packs)?;
            }
        }
        let theme_pack_supported =
            version_for_packs != "26.2" && !version_for_packs.ends_with("-26.2");
        if theme_pack_supported && apply_launcher_theme {
            theme_pack::regenerate(
                &game_dir_for_packs,
                &version_for_packs,
                &theme_for_pack,
                true,
            )?;
        } else if theme_pack_supported {
            theme_pack::disable(&game_dir_for_packs)?;
        }
        Ok::<(), String>(())
    })
    .await??;
    let children = Arc::clone(&state.children);
    let presence = Arc::clone(&state.presence);
    let presence_version = version_id.clone();
    let launch_cancelled = Arc::clone(&state.launch_cancelled);
    let shutting_down = Arc::clone(&state.shutting_down);
    let launch_progress = Arc::clone(&state.launch_progress);
    let launch_id_for_closure = launch_id.clone();
    let app_for_closure = app.clone();
    launch_cancelled.store(false, Ordering::SeqCst);
    let emitter = event_emitter(&app);
    let launch_result = run_blocking(move || {
        let mut report_progress = |stage: &str, progress: u8| {
            let monotonic = progress;
            emit_launch_progress(
                &app_for_closure,
                &launch_progress,
                &launch_id_for_closure,
                stage,
                monotonic,
            );
        };
        if launch_cancelled.load(Ordering::SeqCst) {
            return Err("Launch cancelled.".into());
        }
        report_progress("Preparing launch", 2);
        let mut java_path_for_launch = java_path;
        if let Some(htr_version) = htr_client::version_for_profile(&version_id) {
            paths::ensure_directory(std::path::Path::new(&game_dir))?;
            report_progress("Checking Java runtime", 5);
            java_path_for_launch = java::ensure_runtime(
                htr_version.java_major,
                &app_data_dir,
                Some(&java_path_for_launch),
            )?;
            if launch_cancelled.load(Ordering::SeqCst) {
                return Err("Launch cancelled.".into());
            }
            let profile_path = std::path::Path::new(&game_dir)
                .join("versions")
                .join(&version_id)
                .join(format!("{version_id}.json"));
            if !profile_path.is_file() {
                report_progress("Installing Fabric Loader", 5);
                fabric::install(
                    &game_dir,
                    htr_version.minecraft_version,
                    &htr_version.loader_version,
                    &java_path_for_launch,
                )?;
            }
            if launch_cancelled.load(Ordering::SeqCst) {
                return Err("Launch cancelled.".into());
            }
            report_progress("Installing Fabric API", 5);
            fabric::install_api(&game_dir, htr_version.minecraft_version)?;
            if launch_cancelled.load(Ordering::SeqCst) {
                return Err("Launch cancelled.".into());
            }
            if launch_cancelled.load(Ordering::SeqCst) {
                return Err("Launch cancelled.".into());
            }
            report_progress("Preparing the HTR Client mod", 5);
            htr_client::install_overlay(&game_dir, &version_id)?;
            htr_client::write_launcher_config(
                &game_dir,
                env!("CARGO_PKG_VERSION"),
                &account.username,
                &profile_name,
                apply_launcher_theme,
                &htr_theme,
            )?;
        }
        let result = game::launch(
            account,
            &version_id,
            &game_dir,
            &java_path_for_launch,
            &jvm_args,
            &memory,
            resolution,
            &resource_packs,
            emitter,
            &children,
            &launch_cancelled,
            &mut report_progress,
        );
        if shutting_down.load(Ordering::SeqCst) {
            if let Ok(mut children) = children.lock() {
                for child in children.values_mut() {
                    let _ = child.kill();
                }
                children.clear();
            }
        }
        result
    })
    .await?;
    let result = match launch_result {
        Ok(result) => result,
        Err(error) => {
            append_launch_log(
                &app,
                &launch_id,
                "Minecraft spawn",
                &format!("failed: {error}"),
            );
            presence.set_idle();
            return Err(error);
        }
    };
    if result.success {
        append_launch_log(
            &app,
            &launch_id,
            "Minecraft spawn",
            &format!(
                "success pid={}",
                result
                    .pid
                    .map(|pid| pid.to_string())
                    .unwrap_or_else(|| "unknown".into())
            ),
        );
        state.presence.set_game(&presence_version);
    } else {
        append_launch_log(
            &app,
            &launch_id,
            "Minecraft spawn",
            &format!(
                "failed: {}",
                result.error.as_deref().unwrap_or("launch failed")
            ),
        );
        presence.set_idle();
    }
    Ok(result)
}

#[tauri::command]
fn is_game_running(
    app: tauri::AppHandle,
    state: tauri::State<'_, LauncherState>,
) -> Result<bool, String> {
    require_access(&app)?;
    let mut children = state
        .children
        .lock()
        .map_err(|_| "Game process tracker is unavailable.".to_string())?;
    let mut finished = Vec::new();

    for (&pid, child) in children.iter_mut() {
        match child.try_wait() {
            Ok(Some(_)) => finished.push(pid),
            Ok(None) => {}
            Err(error) => {
                return Err(format!(
                    "Could not inspect Minecraft process {pid}: {error}"
                ));
            }
        }
    }

    for pid in finished {
        children.remove(&pid);
    }

    let is_running = !children.is_empty();
    drop(children);
    if !is_running {
        state.presence.set_idle();
    }
    Ok(is_running)
}

#[tauri::command]
fn stop_game(app: tauri::AppHandle, state: tauri::State<'_, LauncherState>) -> Result<(), String> {
    require_access(&app)?;
    let mut children = state
        .children
        .lock()
        .map_err(|_| "Game process tracker is unavailable.".to_string())?;
    let process_ids: Vec<u32> = children.keys().copied().collect();
    for pid in process_ids {
        let Some(child) = children.get_mut(&pid) else {
            continue;
        };
        match child.try_wait() {
            Ok(Some(_)) => {}
            Ok(None) => {
                child
                    .kill()
                    .map_err(|error| format!("Could not stop Minecraft process {pid}: {error}"))?;
                child.wait().map_err(|error| {
                    format!("Could not wait for Minecraft process {pid}: {error}")
                })?;
            }
            Err(error) => {
                return Err(format!(
                    "Could not inspect Minecraft process {pid} before stopping it: {error}"
                ));
            }
        }
        children.remove(&pid);
    }
    drop(children);
    state.presence.set_idle();
    Ok(())
}

#[tauri::command]
fn set_discord_presence_enabled(
    enabled: bool,
    app: tauri::AppHandle,
    state: tauri::State<'_, LauncherState>,
) -> Result<(), String> {
    require_access(&app)?;
    state.presence.set_enabled(enabled)
}

#[tauri::command]
fn list_downloads(
    app: tauri::AppHandle,
) -> Result<Vec<download_manager::DownloadSnapshot>, String> {
    require_access(&app)?;
    download_manager::list_downloads()
}

#[tauri::command]
fn clear_finished_downloads(app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    download_manager::clear_finished_downloads()
}

#[tauri::command]
fn pause_download(id: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    download_manager::pause_download(&id)
}

#[tauri::command]
fn resume_download(id: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    download_manager::resume_download(&id)
}

#[tauri::command]
fn cancel_download(id: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    download_manager::cancel_download(&id)
}

#[tauri::command]
fn retry_download(id: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    download_manager::retry_download(&id)
}

#[tauri::command]
fn finish_launch(launch_id: String, state: tauri::State<'_, LauncherState>) -> Result<(), String> {
    if let Ok(mut current) = state.launch_id.lock() {
        if current.as_deref() == Some(launch_id.as_str()) {
            *current = None;
        }
    }
    state.launch_in_flight.store(false, Ordering::SeqCst);
    state.launch_cancelled.store(false, Ordering::SeqCst);
    state.launch_progress.store(0, Ordering::SeqCst);
    if let Ok(mut started) = state.launch_started_at.lock() {
        *started = None;
    }
    Ok(())
}

#[tauri::command]
fn cancel_launch(state: tauri::State<'_, LauncherState>) -> Result<(), String> {
    state.launch_cancelled.store(true, Ordering::SeqCst);
    Ok(())
}

#[tauri::command]
async fn quarantine_incompatible_bundled_mods(
    game_dir: String,
    minecraft_version: String,
    app: tauri::AppHandle,
) -> Result<Vec<String>, String> {
    require_access(&app)?;
    run_blocking(move || {
        performance_pack::quarantine_incompatible_bundled_mod_duplicates(
            &game_dir,
            &minecraft_version,
        )
    })
    .await?
}

#[tauri::command]
async fn open_versions_folder(game_dir: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || {
        let versions_dir = std::path::PathBuf::from(game_dir).join("versions");
        paths::ensure_directory(&versions_dir)?;
        open::that(&versions_dir)
            .map_err(|error| format!("Could not open Minecraft versions folder: {error}"))
    })
    .await?
}

#[tauri::command]
async fn open_game_folder(game_dir: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || {
        let directory = std::path::PathBuf::from(game_dir);
        paths::ensure_directory(&directory)?;
        open::that(&directory).map_err(|error| format!("Could not open the game folder: {error}"))
    })
    .await?
}

#[tauri::command]
async fn open_latest_log(game_dir: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || {
        let game_dir = std::path::Path::new(&game_dir);
        let latest_log = game_paths::latest_launcher_log_path(game_dir);
        if !latest_log.is_file() {
            return Err("Minecraft has not created a latest.log file in this profile yet.".into());
        }
        open::that(&latest_log)
            .map_err(|error| format!("Could not open the latest game log: {error}"))
    })
    .await?
}

#[tauri::command]
async fn get_latest_crash_report(
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<Option<String>, String> {
    require_access(&app)?;
    run_blocking(move || game_paths::read_latest_crash_report(std::path::Path::new(&game_dir)))
        .await?
}

// [ADDED] Prepare a selected Minecraft version without spawning the game process.
#[tauri::command]
async fn prepare_minecraft_version(
    version_id: String,
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<bool, String> {
    require_access(&app)?;
    run_blocking(move || game::prepare(&version_id, &game_dir)).await?
}

#[tauri::command]
async fn verify_minecraft_files(
    version_id: String,
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<game::IntegrityReport, String> {
    require_access(&app)?;
    run_blocking(move || {
        let version_for_progress = version_id.clone();

        let mut report_progress = move |completed_files, total_files| {
            if let Err(error) = app.emit(
                "htr-integrity-progress",
                IntegrityProgress {
                    version_id: version_for_progress.clone(),
                    completed_files,
                    total_files,
                },
            ) {
                eprintln!("Could not report integrity scan progress: {error}");
            }
        };
        game::verify_installed_files(&version_id, &game_dir, &mut report_progress)
    })
    .await?
}

#[tauri::command]
async fn repair_minecraft_files(
    version_id: String,
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || game::repair_installed_files(&version_id, &game_dir)).await?
}

#[tauri::command]
async fn list_local_versions(
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<Vec<String>, String> {
    require_access(&app)?;
    run_blocking(move || game::list_local_versions(&game_dir)).await?
}

#[tauri::command]
async fn detect_java(app: tauri::AppHandle) -> Result<Vec<String>, String> {
    require_access(&app)?;
    run_blocking(java::detect_java).await?
}

#[tauri::command]
async fn get_minecraft_release_art(app: tauri::AppHandle) -> Result<String, String> {
    require_access(&app)?;
    let app_data_dir = app
        .path()
        .app_data_dir()
        .map_err(|error| format!("Could not locate launcher data: {error}"))?;
    run_blocking(move || release_art::fetch_and_cache(&app_data_dir)).await?
}

#[tauri::command]
async fn detect_java21(app: tauri::AppHandle) -> Result<Vec<String>, String> {
    require_access(&app)?;
    run_blocking(|| java::detect_java_for_major(21)).await?
}

#[tauri::command]
async fn ensure_java21(
    preferred_java: Option<String>,
    app: tauri::AppHandle,
) -> Result<String, String> {
    require_access(&app)?;
    let app_data_dir = app
        .path()
        .app_data_dir()
        .map_err(|error| format!("Could not locate the launcher data folder: {error}"))?;
    run_blocking(move || java::ensure_runtime(21, &app_data_dir, preferred_java.as_deref())).await?
}

#[tauri::command]
async fn get_system_info(app: tauri::AppHandle) -> Result<system_info::SystemInfo, String> {
    require_access(&app)?;
    run_blocking(system_info::detect).await?
}

#[tauri::command]
async fn validate_texture_pack(
    path: String,
    app: tauri::AppHandle,
) -> Result<texture::TexturePackInfo, String> {
    require_access(&app)?;
    run_blocking(move || texture::validate(&path)).await?
}

#[tauri::command]
async fn copy_texture_pack(
    source_path: String,
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<String, String> {
    require_access(&app)?;
    run_blocking(move || texture::copy_to_game(&source_path, &game_dir)).await?
}

#[tauri::command]
async fn list_maps(
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<Vec<resource_packs::MapInfo>, String> {
    require_access(&app)?;
    run_blocking(move || resource_packs::list_maps(&game_dir)).await?
}

#[tauri::command]
async fn copy_map_folder(
    source_path: String,
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<String, String> {
    require_access(&app)?;
    run_blocking(move || resource_packs::copy_map_folder(&source_path, &game_dir)).await?
}

#[tauri::command]
async fn open_maps_folder(game_dir: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || {
        let saves_dir = std::path::PathBuf::from(game_dir).join("saves");
        std::fs::create_dir_all(&saves_dir)
            .map_err(|error| format!("Could not create Maps folder: {error}"))?;
        open::that(&saves_dir).map_err(|error| format!("Could not open Maps folder: {error}"))
    })
    .await?
}

#[tauri::command]
async fn get_minecraft_directory(app: tauri::AppHandle) -> Result<String, String> {
    require_access(&app)?;
    run_blocking(|| paths::minecraft_directory().map(|p| p.to_string_lossy().into_owned())).await?
}

#[tauri::command]
async fn list_resource_packs(
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<Vec<resource_packs::ResourcePackInfo>, String> {
    require_access(&app)?;
    run_blocking(move || resource_packs::list(&game_dir)).await?
}

#[tauri::command]
async fn set_resource_pack_enabled(
    game_dir: String,
    filename: String,
    enabled: bool,
    app: tauri::AppHandle,
) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || resource_packs::set_enabled(&game_dir, &filename, enabled)).await?
}

#[tauri::command]
async fn install_mod_from_url(
    game_dir: String,
    url: String,
    filename: String,
    expected_sha1: Option<String>,
    expected_sha512: Option<String>,
    app: tauri::AppHandle,
) -> Result<String, String> {
    require_access(&app)?;
    run_blocking(move || {
        downloads::install_mod(
            &game_dir,
            &url,
            &filename,
            expected_sha1.as_deref(),
            expected_sha512.as_deref(),
        )
    })
    .await?
}

// [ADDED] Copy native file-drop JARs into the selected game's mods directory.
#[tauri::command]
async fn install_local_mods(
    game_dir: String,
    source_paths: Vec<String>,
    app: tauri::AppHandle,
) -> Result<Vec<String>, String> {
    require_access(&app)?;
    run_blocking(move || downloads::install_local_mods(&game_dir, &source_paths)).await?
}

#[tauri::command]
async fn list_bundled_duplicate_files(
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<Vec<String>, String> {
    require_access(&app)?;
    run_blocking(move || performance_pack::list_bundled_duplicate_files(&game_dir)).await?
}

#[tauri::command]
async fn remove_bundled_duplicate_files(
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<Vec<String>, String> {
    require_access(&app)?;
    run_blocking(move || performance_pack::remove_bundled_duplicate_files(&game_dir)).await?
}

#[tauri::command]
async fn install_performance_pack(
    launch_id: Option<String>,
    game_dir: String,
    minecraft_version: String,
    fabric_loader_version: String,
    selections: Vec<performance_pack::PerformancePackSelection>,
    app: tauri::AppHandle,
    state: tauri::State<'_, LauncherState>,
) -> Result<Vec<performance_pack::PerformancePackResult>, String> {
    let launch_started = launch_id.as_deref().is_some_and(|id| {
        state.launch_in_flight.load(Ordering::SeqCst)
            && state
                .launch_id
                .lock()
                .ok()
                .and_then(|current| current.clone())
                .as_deref()
                == Some(id)
    });
    if !launch_started {
        require_access(&app)?;
    }
    let launch_progress = Arc::clone(&state.launch_progress);
    let launch_cancelled = Arc::clone(&state.launch_cancelled);
    let launch_id = launch_id.unwrap_or_else(|| "standalone".into());
    let progress_app = app.clone();
    run_blocking(move || {
        performance_pack::install_with_progress(
            &game_dir,
            &minecraft_version,
            &fabric_loader_version,
            &selections,
            |current, total, name| {
                let progress = 12 + ((current * 70) / total) as u8;
                emit_launch_progress(
                    &progress_app,
                    &launch_progress,
                    &launch_id,
                    &format!("Resolving mods {current}/{total}: {name}"),
                    progress,
                );
            },
            Some(&launch_cancelled),
        )
    })
    .await?
}

// [ADDED] Enumerate installed mods in the native layer so user-selected paths stay outside frontend FS access.
#[tauri::command]
async fn list_installed_mods(
    game_dir: String,
    app: tauri::AppHandle,
) -> Result<Vec<downloads::InstalledMod>, String> {
    require_access(&app)?;
    run_blocking(move || downloads::list_installed_mods(&game_dir)).await?
}

#[tauri::command]
async fn open_mods_folder(game_dir: String, app: tauri::AppHandle) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || {
        let mods_dir = downloads::ensure_mod_directory(&game_dir)?;
        open::that(&mods_dir).map_err(|error| format!("Could not open Mods folder: {error}"))
    })
    .await?
}

#[tauri::command]
async fn set_mod_enabled(
    game_dir: String,
    filename: String,
    enabled: bool,
    app: tauri::AppHandle,
) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || downloads::set_mod_enabled(&game_dir, &filename, enabled)).await?
}

#[tauri::command]
async fn uninstall_mod(
    game_dir: String,
    filename: String,
    app: tauri::AppHandle,
) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || downloads::uninstall_mod(&game_dir, &filename)).await?
}

#[tauri::command]
async fn download_texture_pack_from_url(
    game_dir: String,
    url: String,
    app: tauri::AppHandle,
) -> Result<String, String> {
    require_access(&app)?;
    run_blocking(move || downloads::download_texture_pack(&game_dir, &url)).await?
}

#[tauri::command]
async fn install_fabric_loader(
    game_dir: String,
    mc_version: String,
    loader_version: String,
    app: tauri::AppHandle,
) -> Result<String, String> {
    require_access(&app)?;
    let app_data_dir = app
        .path()
        .app_data_dir()
        .map_err(|error| format!("Could not locate the launcher data folder: {error}"))?;
    run_blocking(move || {
        let java_path = if let Some(major) = htr_client::required_java_for_minecraft(&mc_version) {
            java::ensure_runtime(major, &app_data_dir, None)?
        } else {
            java::detect_java()?.into_iter().next().ok_or_else(|| {
                "Java was not found. Install a supported Java runtime or configure JAVA_HOME before installing Fabric."
                    .to_string()
            })?
        };
        fabric::install(&game_dir, &mc_version, &loader_version, &java_path)
    })
    .await?
}

#[tauri::command]
async fn install_htr_client(
    game_dir: String,
    version_id: String,
    app: tauri::AppHandle,
) -> Result<(), String> {
    require_access(&app)?;
    run_blocking(move || htr_client::install_overlay(&game_dir, &version_id)).await?
}

#[tauri::command]
async fn search_curseforge(
    query: String,
    mc_version: String,
    mod_loader: String,
    sort_by_downloads: bool,
    index: u32,
    app: tauri::AppHandle,
) -> Result<curseforge::CurseForgeSearchPage, String> {
    require_access(&app)?;
    run_blocking(move || {
        curseforge::search(&query, &mc_version, &mod_loader, sort_by_downloads, index)
    })
    .await?
}

#[tauri::command]
async fn curseforge_get_mod_details(
    mod_id: u64,
    app: tauri::AppHandle,
) -> Result<curseforge::CurseForgeModDetails, String> {
    require_access(&app)?;
    run_blocking(move || curseforge::get_mod_details(mod_id)).await?
}

#[tauri::command]
async fn curseforge_get_mod_files(
    mod_id: u64,
    mc_version: String,
    mod_loader: String,
    app: tauri::AppHandle,
) -> Result<Vec<curseforge::CurseForgeFile>, String> {
    require_access(&app)?;
    run_blocking(move || curseforge::get_mod_files(mod_id, &mc_version, &mod_loader)).await?
}

#[cfg(windows)]
fn register_windows_app_paths() {
    use std::{env, path::Path};
    use winreg::{enums::HKEY_CURRENT_USER, RegKey};

    let Ok(executable) = env::current_exe() else {
        return;
    };
    let executable = executable.to_string_lossy().into_owned();
    let search_directory = Path::new(&executable)
        .parent()
        .map(|path| path.to_string_lossy().into_owned())
        .unwrap_or_default();

    let hkcu = RegKey::predef(HKEY_CURRENT_USER);
    for app_name in ["stellqrys.exe", "htr-launcher.exe"] {
        let key_path =
            format!("Software\\Microsoft\\Windows\\CurrentVersion\\App Paths\\{app_name}");
        if let Ok((key, _)) = hkcu.create_subkey(&key_path) {
            let _ = key.set_value("", &executable);
            let _ = key.set_value("Path", &search_directory);
            let _ = key.set_value("AppName", &"stellqrys");
        }
    }
}

#[cfg(not(windows))]
fn register_windows_app_paths() {}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    tauri::Builder::default()
        .plugin(tauri_plugin_single_instance::init(|app, _args, _cwd| {
            restore_main_window(app);
        }))
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_fs::init())
        .plugin(tauri_plugin_opener::init())
        .plugin(tauri_plugin_shell::init())
        .plugin(tauri_plugin_updater::Builder::new().build())
        .on_window_event(|window, event| {
            if window.label() == "main" {
                if let WindowEvent::CloseRequested { api, .. } = event {
                    api.prevent_close();
                    if let Err(error) = window.hide() {
                        eprintln!("Could not hide HTR Launcher to the system tray: {error}");
                    }
                }
            }
        })
        .setup(|app| {
            download_manager::initialize(event_emitter(app.handle()));
            register_windows_app_paths();
            let show = MenuItem::with_id(app, "show", "Show HTR Launcher", true, None::<&str>)?;
            let play = MenuItem::with_id(app, "play", "Play Minecraft", true, None::<&str>)?;
            let quit = MenuItem::with_id(app, "quit", "Quit HTR Launcher", true, None::<&str>)?;
            let menu = Menu::with_items(app, &[&play, &show, &quit])?;
            let icon = app.default_window_icon().cloned().ok_or_else(|| {
                std::io::Error::new(
                    std::io::ErrorKind::NotFound,
                    "The HTR Launcher tray icon is not configured.",
                )
            })?;
            TrayIconBuilder::new()
                .icon(icon)
                .tooltip("HTR Launcher")
                .menu(&menu)
                .on_menu_event(|app, event| match event.id().as_ref() {
                    "show" => restore_main_window(app),
                    "play" => {
                        restore_main_window(app);
                        if let Err(error) = app.emit("htr-tray-play", ()) {
                            eprintln!("Could not start Minecraft from the tray: {error}");
                        }
                    }
                    "quit" => app.exit(0),
                    _ => {}
                })
                .on_tray_icon_event(|tray, event| {
                    if let TrayIconEvent::Click {
                        button: MouseButton::Left,
                        button_state: MouseButtonState::Up,
                        ..
                    } = event
                    {
                        restore_main_window(tray.app_handle());
                    }
                })
                .build(app)?;
            Ok(())
        })
        .manage(LauncherState::default())
        .invoke_handler(tauri::generate_handler![
            get_machine_id,
            request_access,
            check_access,
            finish_launch,
            write_launcher_launch_log,
            fetch_version_manifest,
            check_launcher_update,
            authenticate_microsoft,
            authenticate_mojang,
            authenticate_offline,
            refresh_account,
            upload_minecraft_skin,
            reset_minecraft_skin,
            save_account_skin,
            delete_account_skin,
            regenerate_launcher_theme_pack,
            launch_game,
            is_game_running,
            stop_game,
            set_discord_presence_enabled,
            list_downloads,
            clear_finished_downloads,
            pause_download,
            resume_download,
            cancel_download,
            retry_download,
            cancel_launch,
            quarantine_incompatible_bundled_mods,
            open_versions_folder,
            open_game_folder,
            open_latest_log,
            get_latest_crash_report,
            prepare_minecraft_version,
            verify_minecraft_files,
            repair_minecraft_files,
            list_local_versions,
            detect_java,
            detect_java21,
            ensure_java21,
            get_minecraft_release_art,
            get_system_info,
            validate_texture_pack,
            copy_texture_pack,
            list_maps,
            copy_map_folder,
            open_maps_folder,
            get_minecraft_directory,
            list_resource_packs,
            set_resource_pack_enabled,
            install_mod_from_url,
            install_local_mods,
            list_bundled_duplicate_files,
            remove_bundled_duplicate_files,
            install_performance_pack,
            list_installed_mods,
            open_mods_folder,
            set_mod_enabled,
            uninstall_mod,
            install_fabric_loader,
            install_htr_client,
            download_texture_pack_from_url,
            search_curseforge,
            curseforge_get_mod_details,
            curseforge_get_mod_files
        ])
        .run(tauri::generate_context!())
        .expect("error while running tauri application");
}
