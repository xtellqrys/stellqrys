use discord_rich_presence::{
    activity::{Activity, Button, Timestamps},
    DiscordIpc, DiscordIpcClient,
};
use std::{
    sync::{
        atomic::{AtomicBool, Ordering},
        mpsc, Mutex,
    },
    thread::{self, JoinHandle},
    time::{Duration, Instant, SystemTime, UNIX_EPOCH},
};

const DISCORD_INVITE: &str = "https://discord.gg/htrdx";
const ACTIVITY_REFRESH_INTERVAL: Duration = Duration::from_secs(15);

enum Command {
    SetEnabled(bool),
    SetGame(String),
    SetIdle,
    Shutdown,
}

#[derive(Clone, Default, PartialEq, Eq)]
enum ActivityState {
    #[default]
    Idle,
    Playing {
        version: String,
        started_at: i64,
    },
}

pub struct PresenceManager {
    worker: Mutex<Option<PresenceWorker>>,
    enabled: AtomicBool,
}

struct PresenceWorker {
    sender: mpsc::Sender<Command>,
    handle: JoinHandle<()>,
}

impl Default for PresenceManager {
    fn default() -> Self {
        Self {
            worker: Mutex::new(None),
            enabled: AtomicBool::new(false),
        }
    }
}

impl PresenceManager {
    pub fn set_enabled(&self, enabled: bool) -> Result<(), String> {
        self.enabled.store(enabled, Ordering::SeqCst);
        if enabled {
            self.ensure_worker()?;
            let worker = self
                .worker
                .lock()
                .map_err(|_| "Discord Rich Presence worker is unavailable.".to_string())?;
            if let Some(worker) = worker.as_ref() {
                let _ = worker.sender.send(Command::SetEnabled(true));
            }
            Ok(())
        } else {
            self.stop_worker();
            Ok(())
        }
    }

    pub fn set_game(&self, version_id: &str) {
        if !self.enabled.load(Ordering::SeqCst) || self.ensure_worker().is_err() {
            return;
        }
        if let Ok(worker) = self.worker.lock() {
            if let Some(worker) = worker.as_ref() {
                let _ = worker.sender.send(Command::SetGame(version_id.to_string()));
            }
        }
    }

    pub fn set_idle(&self) {
        if !self.enabled.load(Ordering::SeqCst) || self.ensure_worker().is_err() {
            return;
        }
        if let Ok(worker) = self.worker.lock() {
            if let Some(worker) = worker.as_ref() {
                let _ = worker.sender.send(Command::SetIdle);
            }
        }
    }

    pub fn shutdown(&self) {
        self.stop_worker();
    }

    fn stop_worker(&self) {
        let Ok(mut worker) = self.worker.lock() else {
            return;
        };
        if let Some(worker) = worker.take() {
            let _ = worker.sender.send(Command::Shutdown);
            let _ = worker.handle.join();
        }
    }

    fn ensure_worker(&self) -> Result<(), String> {
        let Some(application_id) = application_id() else {
            return Ok(());
        };
        let mut worker = self
            .worker
            .lock()
            .map_err(|_| "Discord Rich Presence worker is unavailable.".to_string())?;
        if worker
            .as_ref()
            .is_some_and(|worker| !worker.handle.is_finished())
        {
            return Ok(());
        }
        if let Some(finished) = worker.take() {
            let _ = finished.handle.join();
        }
        let (sender, receiver) = mpsc::channel();
        let handle = thread::Builder::new()
            .name("htr-discord-presence".into())
            .spawn(move || run_worker(receiver, application_id))
            .map_err(|error| format!("Could not start Discord Rich Presence worker: {error}"))?;
        *worker = Some(PresenceWorker { sender, handle });
        Ok(())
    }
}

impl Drop for PresenceManager {
    fn drop(&mut self) {
        if let Ok(worker) = self.worker.get_mut() {
            if let Some(worker) = worker.take() {
                let _ = worker.sender.send(Command::Shutdown);
                let _ = worker.handle.join();
            }
        }
    }
}

fn run_worker(receiver: mpsc::Receiver<Command>, application_id: String) {
    let mut enabled = true;
    let mut state = ActivityState::Idle;
    let mut client: Option<DiscordIpcClient> = None;
    let mut last_update = Instant::now();

    loop {
        let mut state_changed = false;
        match receiver.recv_timeout(Duration::from_secs(5)) {
            Ok(Command::SetEnabled(value)) => {
                enabled = value;
                state_changed = true;
            }
            Ok(Command::SetGame(version_id)) => {
                state = ActivityState::Playing {
                    version: minecraft_version(&version_id),
                    started_at: unix_timestamp(),
                };
                state_changed = true;
            }
            Ok(Command::SetIdle) => {
                if state != ActivityState::Idle {
                    state = ActivityState::Idle;
                    state_changed = true;
                }
            }
            Ok(Command::Shutdown) => {
                disconnect(&mut client);
                return;
            }
            Err(mpsc::RecvTimeoutError::Disconnected) => {
                disconnect(&mut client);
                return;
            }
            Err(mpsc::RecvTimeoutError::Timeout) => {}
        }

        if !enabled {
            disconnect(&mut client);
            continue;
        }

        if client.is_none() {
            let mut connection = DiscordIpcClient::new(&application_id);
            if connection.connect().is_ok() {
                client = Some(connection);
                state_changed = true;
            } else {
                return;
            }
        }

        if let Some(connection) = client.as_mut() {
            if state_changed || last_update.elapsed() >= ACTIVITY_REFRESH_INTERVAL {
                let activity = match &state {
                    ActivityState::Idle => Activity::new()
                        .details("In the launcher")
                        .state("Ready to play HTR Client"),
                    ActivityState::Playing {
                        version,
                        started_at,
                    } => Activity::new()
                        .details(format!("Playing HTR Client {version}"))
                        .state("In-game")
                        .timestamps(Timestamps::new().start(*started_at))
                        .buttons(vec![Button::new("Join Discord", DISCORD_INVITE)]),
                };

                let failed = connection.set_activity(activity).is_err();
                if failed {
                    disconnect(&mut client);
                    return;
                } else {
                    last_update = Instant::now();
                }
            }
        }
    }
}

fn application_id() -> Option<String> {
    std::env::var("TANLAUNCHER_DISCORD_APPLICATION_ID")
        .ok()
        .or_else(|| option_env!("TANLAUNCHER_DISCORD_APPLICATION_ID").map(str::to_string))
        .map(|value| value.trim().to_string())
        .filter(|value| !value.is_empty())
}

fn minecraft_version(version_id: &str) -> String {
    version_id
        .strip_prefix("fabric-loader-")
        .and_then(|value| value.rsplit_once('-').map(|(_, version)| version))
        .unwrap_or(version_id)
        .to_string()
}

fn unix_timestamp() -> i64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_secs() as i64
}

#[cfg(test)]
mod tests {
    use super::{minecraft_version, DISCORD_INVITE};

    #[test]
    fn extracts_minecraft_version_from_fabric_profile_id() {
        assert_eq!(minecraft_version("fabric-loader-0.19.0-26.2"), "26.2");
        assert_eq!(minecraft_version("1.21.11"), "1.21.11");
    }

    #[test]
    fn keeps_the_discord_join_button_target() {
        assert_eq!(DISCORD_INVITE, "https://discord.gg/htrdx");
    }
}

fn disconnect(client: &mut Option<DiscordIpcClient>) {
    if let Some(mut connection) = client.take() {
        let _ = connection.clear_activity();
        let _ = connection.close();
    }
}
