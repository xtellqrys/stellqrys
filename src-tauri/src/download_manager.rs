use reqwest::{blocking::Client, header, redirect::Policy, Url};
use serde::Serialize;
use std::{
    collections::HashMap,
    fs::{self, File, OpenOptions},
    io::{Read, Write},
    path::PathBuf,
    sync::{
        atomic::{AtomicU64, Ordering},
        Arc, Condvar, Mutex, OnceLock,
    },
    thread,
    time::{Duration, Instant, SystemTime, UNIX_EPOCH},
};
use tauri::{AppHandle, Emitter};

const MAX_ACTIVE_DOWNLOADS: usize = 3;
const MAX_REDIRECTS: usize = 5;
const PROGRESS_INTERVAL: Duration = Duration::from_millis(120);
pub const MAX_DOWNLOAD_BYTES: u64 = 512 * 1024 * 1024;
static NEXT_DOWNLOAD_ID: AtomicU64 = AtomicU64::new(1);
static MANAGER: OnceLock<Arc<DownloadManager>> = OnceLock::new();
static SESSION_ID: OnceLock<String> = OnceLock::new();

#[derive(Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct DownloadSnapshot {
    pub id: String,
    pub name: String,
    pub url: String,
    pub status: String,
    pub downloaded_bytes: u64,
    pub total_bytes: Option<u64>,
    pub bytes_per_second: u64,
    pub error: Option<String>,
}

struct Job {
    snapshot: Mutex<DownloadSnapshot>,
    url: String,
    scope: String,
    partial_path: PathBuf,
    max_bytes: u64,
    validator: Arc<dyn Fn(&Url) -> Result<(), String> + Send + Sync>,
    control: Mutex<Control>,
    control_changed: Condvar,
    cached_result_url: Mutex<Option<String>>,
}

pub struct DownloadedBytes {
    pub bytes: Vec<u8>,
    pub final_url: String,
}

#[derive(Default)]
struct Control {
    paused: bool,
    cancelled: bool,
    status_before_pause: Option<String>,
}

struct DownloadManager {
    app: Mutex<Option<AppHandle>>,
    jobs: Mutex<HashMap<String, Arc<Job>>>,
    active: Mutex<usize>,
    available: Condvar,
}

struct DownloadPermit(Arc<DownloadManager>);

impl Drop for DownloadPermit {
    fn drop(&mut self) {
        match self.0.active.lock() {
            Ok(mut active) => {
                *active = active.saturating_sub(1);
                self.0.available.notify_one();
            }
            Err(error) => eprintln!("Could not release download queue slot: {error}"),
        }
    }
}

impl DownloadManager {
    fn new() -> Self {
        Self {
            app: Mutex::new(None),
            jobs: Mutex::new(HashMap::new()),
            active: Mutex::new(0),
            available: Condvar::new(),
        }
    }

    fn emit(&self, job: &Job) {
        let snapshot = match job.snapshot.lock() {
            Ok(snapshot) => snapshot.clone(),
            Err(error) => {
                eprintln!("Could not report download progress: {error}");
                return;
            }
        };
        match self.app.lock() {
            Ok(app) => {
                if let Some(app) = app.as_ref() {
                    if let Err(error) = app.emit("htr-download-progress", snapshot) {
                        eprintln!("Could not emit download progress: {error}");
                    }
                }
            }
            Err(error) => eprintln!("Could not report download progress: {error}"),
        }
    }

    fn snapshot(&self) -> Result<Vec<DownloadSnapshot>, String> {
        let jobs = self
            .jobs
            .lock()
            .map_err(|_| "Download manager is unavailable.".to_string())?;
        let mut snapshots = jobs
            .values()
            .map(|job| {
                job.snapshot
                    .lock()
                    .map(|snapshot| snapshot.clone())
                    .map_err(|_| "Download status is unavailable.".to_string())
            })
            .collect::<Result<Vec<_>, _>>()?;
        snapshots.sort_by_key(|item| {
            item.id
                .rsplit('-')
                .next()
                .and_then(|sequence| sequence.parse::<u64>().ok())
                .unwrap_or_default()
        });
        if snapshots.len() > 50 {
            let excess = snapshots.len() - 50;
            snapshots.drain(..excess);
        }
        Ok(snapshots)
    }
}

fn manager() -> Arc<DownloadManager> {
    Arc::clone(MANAGER.get_or_init(|| Arc::new(DownloadManager::new())))
}

pub fn initialize(app: AppHandle) {
    let manager = manager();
    match manager.app.lock() {
        Ok(mut current) => *current = Some(app),
        Err(error) => eprintln!("Could not initialize download event reporting: {error}"),
    };
}

pub fn list_downloads() -> Result<Vec<DownloadSnapshot>, String> {
    manager().snapshot()
}

pub fn clear_finished_downloads() -> Result<(), String> {
    let manager = manager();
    let removed = {
        let mut jobs = manager
            .jobs
            .lock()
            .map_err(|_| "Download manager is unavailable.".to_string())?;
        let finished_ids = jobs
            .iter()
            .map(|(id, job)| {
                let snapshot = job
                    .snapshot
                    .lock()
                    .map_err(|_| "Download status is unavailable.".to_string())?;
                Ok::<_, String>(
                    matches!(
                        snapshot.status.as_str(),
                        "completed" | "failed" | "cancelled"
                    )
                    .then(|| id.clone()),
                )
            })
            .collect::<Result<Vec<_>, _>>()?
            .into_iter()
            .flatten()
            .collect::<Vec<_>>();
        finished_ids
            .into_iter()
            .filter_map(|id| jobs.remove(&id))
            .collect::<Vec<_>>()
    };

    let mut cleanup_errors = Vec::new();
    for job in removed {
        if let Err(error) = fs::remove_file(&job.partial_path) {
            if error.kind() != std::io::ErrorKind::NotFound {
                cleanup_errors.push(error.to_string());
            }
        }
    }
    if cleanup_errors.is_empty() {
        Ok(())
    } else {
        Err(format!(
            "Could not clear temporary download data: {}",
            cleanup_errors.join("; ")
        ))
    }
}

pub fn pause_download(id: &str) -> Result<(), String> {
    let job = find_job(id)?;
    let mut control = job
        .control
        .lock()
        .map_err(|_| "Download controls are unavailable.".to_string())?;
    if control.cancelled {
        return Err("A cancelled download cannot be paused.".into());
    }
    let current_status = job
        .snapshot
        .lock()
        .map_err(|_| "Download status is unavailable.".to_string())?
        .status
        .clone();
    if current_status != "queued" && current_status != "downloading" {
        return Err("Only queued or active downloads can be paused.".into());
    }
    control.status_before_pause = Some(current_status);
    control.paused = true;
    let mut snapshot = job
        .snapshot
        .lock()
        .map_err(|_| "Download status is unavailable.".to_string())?;
    snapshot.status = "paused".into();
    snapshot.bytes_per_second = 0;
    drop(snapshot);
    job.control_changed.notify_all();
    drop(control);
    manager().emit(&job);
    Ok(())
}

pub fn resume_download(id: &str) -> Result<(), String> {
    let job = find_job(id)?;
    let mut control = job
        .control
        .lock()
        .map_err(|_| "Download controls are unavailable.".to_string())?;
    if control.cancelled {
        return Err("A cancelled download must be retried.".into());
    }
    control.paused = false;
    let next_status = control
        .status_before_pause
        .take()
        .unwrap_or_else(|| "queued".into());
    let mut snapshot = job
        .snapshot
        .lock()
        .map_err(|_| "Download status is unavailable.".to_string())?;
    if snapshot.status == "paused" {
        snapshot.status = next_status;
    }
    drop(snapshot);
    job.control_changed.notify_all();
    drop(control);
    manager().emit(&job);
    Ok(())
}

pub fn cancel_download(id: &str) -> Result<(), String> {
    let job = find_job(id)?;
    let mut control = job
        .control
        .lock()
        .map_err(|_| "Download controls are unavailable.".to_string())?;
    let status = job
        .snapshot
        .lock()
        .map_err(|_| "Download status is unavailable.".to_string())?
        .status
        .clone();
    if status == "completed" || status == "failed" || status == "cancelled" {
        return Err("Only queued or active downloads can be cancelled.".into());
    }
    control.cancelled = true;
    control.paused = false;
    job.control_changed.notify_all();
    drop(control);
    manager().emit(&job);
    Ok(())
}

pub fn retry_download(id: &str) -> Result<(), String> {
    let job = find_job(id)?;
    {
        let mut snapshot = job
            .snapshot
            .lock()
            .map_err(|_| "Download status is unavailable.".to_string())?;
        if snapshot.status != "failed" && snapshot.status != "cancelled" {
            return Err("Only failed or cancelled downloads can be retried.".into());
        }
        snapshot.status = "queued".into();
        snapshot.error = None;
        snapshot.bytes_per_second = 0;
    }
    {
        let mut control = job
            .control
            .lock()
            .map_err(|_| "Download controls are unavailable.".to_string())?;
        control.cancelled = false;
        control.paused = false;
        control.status_before_pause = None;
    }
    let manager = manager();
    manager.emit(&job);
    let worker_manager = Arc::clone(&manager);
    let worker_job = Arc::clone(&job);
    if let Err(error) = thread::Builder::new()
        .name(format!("htr-download-{}", id))
        .spawn(move || run_job(worker_manager, worker_job, None))
    {
        set_status(&manager, &job, "failed", Some(error.to_string()));
        return Err(format!("Could not retry download: {error}"));
    }
    Ok(())
}

pub fn download_bytes<F>(
    url: &str,
    name: &str,
    max_bytes: u64,
    validate: F,
) -> Result<Vec<u8>, String>
where
    F: Fn(&Url) -> Result<(), String> + Send + Sync + 'static,
{
    Ok(download_with_url_scoped(url, name, max_bytes, "general", validate)?.bytes)
}

pub fn download_with_url_scoped<F>(
    url: &str,
    name: &str,
    max_bytes: u64,
    scope: &str,
    validate: F,
) -> Result<DownloadedBytes, String>
where
    F: Fn(&Url) -> Result<(), String> + Send + Sync + 'static,
{
    let parsed = Url::parse(url).map_err(|_| "Invalid download URL.".to_string())?;
    validate(&parsed)?;
    let manager = manager();
    let effective_name = if name.trim().is_empty() {
        filename_from_url(url)
    } else {
        name.to_string()
    };
    let jobs = manager
        .jobs
        .lock()
        .map_err(|_| "Download manager is unavailable.".to_string())?;
    let mut cached_result = None;
    for job in jobs.values() {
        let matches = job.url == url
            && job.scope == scope
            && job.max_bytes == max_bytes
            && job
                .snapshot
                .lock()
                .map_err(|_| "Download status is unavailable.".to_string())?
                .name
                == effective_name;
        if matches {
            let mut cached_url = job
                .cached_result_url
                .lock()
                .map_err(|_| "Download result cache is unavailable.".to_string())?;
            if let Some(final_url) = cached_url.take() {
                cached_result = Some((Arc::clone(job), final_url));
                break;
            }
        }
    }
    drop(jobs);
    if let Some((job, final_url)) = cached_result {
        let bytes = fs::read(&job.partial_path)
            .map_err(|error| format!("Could not reuse completed download data: {error}"))?;
        fs::remove_file(&job.partial_path)
            .map_err(|error| format!("Could not clean reused download data: {error}"))?;
        return Ok(DownloadedBytes { bytes, final_url });
    }

    let id = format!(
        "download-{}-{}",
        session_id(),
        NEXT_DOWNLOAD_ID.fetch_add(1, Ordering::Relaxed)
    );
    let partial_path = std::env::temp_dir()
        .join("htr-launcher-downloads")
        .join(format!("{id}.part"));
    let job = Arc::new(Job {
        snapshot: Mutex::new(DownloadSnapshot {
            id: id.clone(),
            name: effective_name,
            url: url.to_string(),
            status: "queued".into(),
            downloaded_bytes: 0,
            total_bytes: None,
            bytes_per_second: 0,
            error: None,
        }),
        url: url.to_string(),
        scope: scope.to_string(),
        partial_path,
        max_bytes,
        validator: Arc::new(validate),
        control: Mutex::new(Control::default()),
        control_changed: Condvar::new(),
        cached_result_url: Mutex::new(None),
    });
    manager
        .jobs
        .lock()
        .map_err(|_| "Download manager is unavailable.".to_string())?
        .insert(id.clone(), Arc::clone(&job));
    manager.emit(&job);
    let (sender, receiver) = std::sync::mpsc::channel();
    let worker_manager = Arc::clone(&manager);
    let worker_job = Arc::clone(&job);
    if let Err(error) = thread::Builder::new()
        .name(format!("htr-{id}"))
        .spawn(move || run_job(worker_manager, worker_job, Some(sender)))
    {
        set_status(&manager, &job, "failed", Some(error.to_string()));
        return Err(format!("Could not start download: {error}"));
    }
    receiver
        .recv()
        .map_err(|_| "Download ended before a result was received.".to_string())?
}

fn run_job(
    manager: Arc<DownloadManager>,
    job: Arc<Job>,
    result_sender: Option<std::sync::mpsc::Sender<Result<DownloadedBytes, String>>>,
) {
    let collect_bytes = result_sender.is_some();
    match transfer(&manager, &job, collect_bytes) {
        Ok(download) => {
            match job.snapshot.lock() {
                Ok(mut snapshot) => {
                    snapshot.status = "completed".into();
                    snapshot.error = None;
                    snapshot.bytes_per_second = 0;
                }
                Err(error) => eprintln!("Could not record completed download: {error}"),
            }
            manager.emit(&job);
            let mut retain_partial = false;
            if let Some(sender) = result_sender {
                if let Err(error) = sender.send(Ok(download)) {
                    if let Ok(download) = error.0 {
                        match job.cached_result_url.lock() {
                            Ok(mut cached_url) => {
                                *cached_url = Some(download.final_url);
                                retain_partial = true;
                            }
                            Err(error) => {
                                eprintln!("Could not retain completed download data: {error}")
                            }
                        }
                    }
                }
            } else {
                match job.cached_result_url.lock() {
                    Ok(mut cached_url) => {
                        *cached_url = Some(download.final_url);
                        retain_partial = true;
                    }
                    Err(error) => eprintln!("Could not retain completed download data: {error}"),
                }
            }
            if !retain_partial {
                if let Err(error) = fs::remove_file(&job.partial_path) {
                    if error.kind() != std::io::ErrorKind::NotFound {
                        eprintln!("Could not remove temporary download file: {error}");
                    }
                }
            }
        }
        Err(error) => {
            let cancelled = match job.control.lock() {
                Ok(control) => control.cancelled,
                Err(control_error) => {
                    eprintln!("Could not read download cancellation state: {control_error}");
                    false
                }
            };
            match job.snapshot.lock() {
                Ok(mut snapshot) => {
                    snapshot.status = if cancelled { "cancelled" } else { "failed" }.into();
                    snapshot.error = Some(error.clone());
                    snapshot.bytes_per_second = 0;
                }
                Err(snapshot_error) => {
                    eprintln!("Could not record failed download: {snapshot_error}")
                }
            }
            if cancelled {
                if let Err(cleanup_error) = fs::remove_file(&job.partial_path) {
                    if cleanup_error.kind() != std::io::ErrorKind::NotFound {
                        eprintln!("Could not remove cancelled download data: {cleanup_error}");
                    }
                }
            }
            manager.emit(&job);
            if let Some(sender) = result_sender {
                let _ = sender.send(Err(error));
            }
        }
    }
}

fn transfer(
    manager: &Arc<DownloadManager>,
    job: &Arc<Job>,
    collect_bytes: bool,
) -> Result<DownloadedBytes, String> {
    let _permit = acquire(manager, job)?;
    wait_for_control(manager, job)?;
    set_status(manager, job, "downloading", None);
    let parsed = Url::parse(&job.url).map_err(|_| "Invalid download URL.".to_string())?;
    (job.validator)(&parsed)?;
    if let Some(parent) = job.partial_path.parent() {
        fs::create_dir_all(parent)
            .map_err(|error| format!("Could not prepare download storage: {error}"))?;
    }
    let existing_bytes = fs::metadata(&job.partial_path)
        .map(|metadata| metadata.len())
        .unwrap_or(0);
    if existing_bytes > job.max_bytes {
        return Err("Partial download exceeds its size limit.".into());
    }
    let client = Client::builder()
        .user_agent("HTRLauncher/1.0.20")
        .timeout(Duration::from_secs(300))
        .redirect(Policy::none())
        .build()
        .map_err(|error| format!("Could not initialize download client: {error}"))?;
    let mut current = parsed;
    let mut redirects = 0;
    let response = loop {
        (job.validator)(&current)?;
        let mut request = client.get(current.clone());
        if existing_bytes > 0 {
            request = request.header(header::RANGE, format!("bytes={existing_bytes}-"));
        }
        let response = request
            .send()
            .map_err(|error| format!("Download failed: {error}"))?;
        if response.status().is_redirection() {
            if redirects >= MAX_REDIRECTS {
                return Err("Download exceeded the redirect limit.".into());
            }
            redirects += 1;
            let location = response
                .headers()
                .get(header::LOCATION)
                .and_then(|value| value.to_str().ok())
                .ok_or_else(|| "Download redirect did not include a valid location.".to_string())?;
            current = current
                .join(location)
                .map_err(|_| "Download redirect URL was invalid.".to_string())?;
            continue;
        }
        break response
            .error_for_status()
            .map_err(|error| format!("Download request failed: {error}"))?;
    };
    let status = response.status();
    let append = existing_bytes > 0 && status == reqwest::StatusCode::PARTIAL_CONTENT;
    if status == reqwest::StatusCode::PARTIAL_CONTENT && !append {
        return Err("Server returned a partial response without a resumable request.".into());
    }
    let content_range = response
        .headers()
        .get(header::CONTENT_RANGE)
        .and_then(|value| value.to_str().ok())
        .map(str::to_string);
    if append {
        let range_start = content_range
            .as_deref()
            .and_then(|range| range.split_once(' ').map(|(_, range)| range))
            .and_then(|range| range.split_once('-').map(|(start, _)| start))
            .and_then(|start| start.parse::<u64>().ok());
        if range_start != Some(existing_bytes) {
            return Err("Server resumed the download at an unexpected byte offset.".into());
        }
    }
    let starting_bytes = if append { existing_bytes } else { 0 };
    let mut options = OpenOptions::new();
    options.create(true).write(true);
    if append {
        options.append(true);
    } else {
        options.truncate(true);
    }
    let mut output = options
        .open(&job.partial_path)
        .map_err(|error| format!("Could not open temporary download file: {error}"))?;
    let content_length = response.content_length();
    let range_total = content_range
        .as_deref()
        .and_then(|range| range.rsplit_once('/').map(|(_, total)| total))
        .and_then(|total| total.parse::<u64>().ok());
    let total_bytes =
        range_total.or_else(|| content_length.map(|length| starting_bytes.saturating_add(length)));
    if let Some(total) = total_bytes {
        if total > job.max_bytes {
            return Err("Download exceeds its configured size limit.".into());
        }
        if let Ok(mut snapshot) = job.snapshot.lock() {
            snapshot.total_bytes = Some(total);
        }
    }
    let mut response = response;
    let mut buffer = vec![0_u8; 64 * 1024];
    let mut downloaded = starting_bytes;
    let mut last_report = Instant::now();
    let mut last_bytes = downloaded;
    let mut last_speed_at = Instant::now();
    loop {
        wait_for_control(manager, job)?;
        let count = response
            .read(&mut buffer)
            .map_err(|error| format!("Could not read download data: {error}"))?;
        if count == 0 {
            break;
        }
        downloaded = downloaded.saturating_add(count as u64);
        if downloaded > job.max_bytes {
            return Err("Download exceeds its configured size limit.".into());
        }
        output
            .write_all(&buffer[..count])
            .map_err(|error| format!("Could not save download data: {error}"))?;
        if last_report.elapsed() >= PROGRESS_INTERVAL {
            let elapsed = last_speed_at.elapsed().as_secs_f64().max(0.001);
            if let Ok(mut snapshot) = job.snapshot.lock() {
                snapshot.downloaded_bytes = downloaded;
                snapshot.bytes_per_second =
                    ((downloaded.saturating_sub(last_bytes)) as f64 / elapsed) as u64;
            }
            manager.emit(job);
            last_report = Instant::now();
            last_speed_at = last_report;
            last_bytes = downloaded;
        }
    }
    output
        .flush()
        .map_err(|error| format!("Could not finish saving download: {error}"))?;
    if let Some(total) = total_bytes {
        if downloaded != total {
            return Err("Download ended before the expected file size was received.".into());
        }
    }
    if let Ok(mut snapshot) = job.snapshot.lock() {
        snapshot.downloaded_bytes = downloaded;
    }
    drop(output);
    let bytes = if collect_bytes {
        let mut input = File::open(&job.partial_path)
            .map_err(|error| format!("Could not read completed download: {error}"))?;
        let capacity = usize::try_from(downloaded)
            .map_err(|_| "Download is too large to load into memory.".to_string())?;
        let mut bytes = Vec::with_capacity(capacity);
        input
            .read_to_end(&mut bytes)
            .map_err(|error| format!("Could not read completed download: {error}"))?;
        bytes
    } else {
        Vec::new()
    };
    Ok(DownloadedBytes {
        bytes,
        final_url: current.to_string(),
    })
}

fn acquire(manager: &Arc<DownloadManager>, job: &Arc<Job>) -> Result<DownloadPermit, String> {
    let mut active = manager
        .active
        .lock()
        .map_err(|_| "Download queue is unavailable.".to_string())?;
    while *active >= MAX_ACTIVE_DOWNLOADS {
        drop(active);
        wait_for_control(manager, job)?;
        let current = manager
            .active
            .lock()
            .map_err(|_| "Download queue is unavailable.".to_string())?;
        let (next_active, _) = manager
            .available
            .wait_timeout(current, Duration::from_millis(200))
            .map_err(|_| "Download queue is unavailable.".to_string())?;
        active = next_active;
    }
    wait_for_control(manager, job)?;
    *active += 1;
    Ok(DownloadPermit(Arc::clone(manager)))
}

fn wait_for_control(manager: &Arc<DownloadManager>, job: &Arc<Job>) -> Result<(), String> {
    let mut control = job
        .control
        .lock()
        .map_err(|_| "Download controls are unavailable.".to_string())?;
    while control.paused && !control.cancelled {
        drop(control);
        if let Ok(mut snapshot) = job.snapshot.lock() {
            snapshot.status = "paused".into();
            snapshot.bytes_per_second = 0;
        }
        manager.emit(job);
        control = job
            .control
            .lock()
            .map_err(|_| "Download controls are unavailable.".to_string())?;
        control = job
            .control_changed
            .wait(control)
            .map_err(|_| "Download controls are unavailable.".to_string())?;
    }
    if control.cancelled {
        return Err("Download cancelled.".into());
    }
    Ok(())
}

fn set_status(manager: &Arc<DownloadManager>, job: &Arc<Job>, status: &str, error: Option<String>) {
    if let Ok(mut snapshot) = job.snapshot.lock() {
        snapshot.status = status.to_string();
        snapshot.error = error;
    }
    manager.emit(job);
}

fn find_job(id: &str) -> Result<Arc<Job>, String> {
    manager()
        .jobs
        .lock()
        .map_err(|_| "Download manager is unavailable.".to_string())?
        .get(id)
        .cloned()
        .ok_or_else(|| "Download was not found.".to_string())
}

fn filename_from_url(url: &str) -> String {
    Url::parse(url)
        .ok()
        .and_then(|url| {
            url.path_segments()
                .and_then(|mut segments| segments.next_back())
                .filter(|segment| !segment.is_empty())
                .map(str::to_string)
        })
        .unwrap_or_else(|| "Download".into())
}

fn session_id() -> &'static str {
    SESSION_ID.get_or_init(|| {
        let started_at = SystemTime::now()
            .duration_since(UNIX_EPOCH)
            .unwrap_or_default()
            .as_nanos();
        format!("{}-{started_at}", std::process::id())
    })
}

#[cfg(test)]
mod tests {
    use super::filename_from_url;

    #[test]
    fn derives_download_name_from_url() {
        assert_eq!(
            filename_from_url("https://cdn.example.test/files/client.jar?token=abc"),
            "client.jar"
        );
        assert_eq!(filename_from_url("https://cdn.example.test/"), "Download");
    }
}
