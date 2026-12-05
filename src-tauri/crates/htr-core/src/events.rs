use crate::{download_manager::DownloadSnapshot, game::GameOutput};

pub trait EventEmitter: Send + Sync {
    fn download_progress(&self, snapshot: DownloadSnapshot);
    fn game_output(&self, output: GameOutput);
    fn game_exited(&self, pid: u32);
}

#[derive(Clone, Copy)]
pub struct NoopEventEmitter;

impl EventEmitter for NoopEventEmitter {
    fn download_progress(&self, _snapshot: DownloadSnapshot) {}
    fn game_output(&self, _output: GameOutput) {}
    fn game_exited(&self, _pid: u32) {}
}
