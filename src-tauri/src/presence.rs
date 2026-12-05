use discord_rich_presence::{
    activity::{Activity, Button, Timestamps},
    DiscordIpc, DiscordIpcClient,
};
use std::{
    sync::{mpsc, Mutex},
    thread::{self, JoinHandle},
    time::{Duration, Instant, SystemTime, UNIX_EPOCH},
};

const DISCORD_APPLICATION_ID: &str = "REPLACE_WITH_DISCORD_APPLICATION_ID";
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
    sender: mpsc::Sender<Command>,
    worker: Mutex<Option<JoinHandle<()>>>,
}

impl Default for PresenceManager {
    fn default() -> Self {
        let (sender, receiver) = mpsc::channel();
        let worker = thread::Builder::new()
            .name("htr-discord-presence".into())
            .spawn(move || run_worker(receiver));
        if let Err(error) = &worker {
            eprintln!("Could not start Discord Rich Presence worker: {error}");
        }

        Self {
            sender,
            worker: Mutex::new(worker.ok()),
        }
    }
}

impl PresenceManager {
    pub fn set_enabled(&self, enabled: bool) {
        let _ = self.sender.send(Command::SetEnabled(enabled));
    }

    pub fn set_game(&self, version_id: &str) {
        let _ = self.sender.send(Command::SetGame(version_id.to_string()));
    }

    pub fn set_idle(&self) {
        let _ = self.sender.send(Command::SetIdle);
    }

    pub fn shutdown(&self) {
        let _ = self.sender.send(Command::Shutdown);
        if let Ok(mut worker) = self.worker.lock() {
            if let Some(worker) = worker.take() {
                let _ = worker.join();
            }
        }
    }
}

impl Drop for PresenceManager {
    fn drop(&mut self) {
        let _ = self.sender.send(Command::Shutdown);
        if let Ok(worker) = self.worker.get_mut() {
            if let Some(worker) = worker.take() {
                let _ = worker.join();
            }
        }
    }
}

fn run_worker(receiver: mpsc::Receiver<Command>) {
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

        if !enabled || !application_id_is_configured() {
            disconnect(&mut client);
            continue;
        }

        if client.is_none() {
            let mut connection = DiscordIpcClient::new(DISCORD_APPLICATION_ID);
            if connection.connect().is_ok() {
                client = Some(connection);
                state_changed = true;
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
                } else {
                    last_update = Instant::now();
                }
            }
        }
    }
}

fn application_id_is_configured() -> bool {
    !DISCORD_APPLICATION_ID.is_empty()
        && DISCORD_APPLICATION_ID != "REPLACE_WITH_DISCORD_APPLICATION_ID"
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
    use super::minecraft_version;

    #[test]
    fn extracts_minecraft_version_from_fabric_profile_id() {
        assert_eq!(minecraft_version("fabric-loader-0.19.0-26.2"), "26.2");
        assert_eq!(minecraft_version("1.21.11"), "1.21.11");
    }
}

fn disconnect(client: &mut Option<DiscordIpcClient>) {
    if let Some(mut connection) = client.take() {
        let _ = connection.clear_activity();
        let _ = connection.close();
    }
}
