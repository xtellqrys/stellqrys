use std::path::{Path, PathBuf};

const MAX_CRASH_REPORT_BYTES: u64 = 1_048_576;

pub fn latest_log_path(game_dir: &Path) -> PathBuf {
    game_dir.join("logs").join("latest.log")
}

pub fn latest_launcher_log_path(game_dir: &Path) -> PathBuf {
    let launcher_log = game_dir.join("logs").join("tanlauncher-launch.stdout.log");
    if launcher_log.is_file() {
        launcher_log
    } else {
        latest_log_path(game_dir)
    }
}

pub fn latest_crash_report_path(game_dir: &Path) -> Result<Option<PathBuf>, String> {
    let crash_directory = game_dir.join("crash-reports");
    if !crash_directory.exists() {
        return Ok(None);
    }

    let entries = std::fs::read_dir(&crash_directory)
        .map_err(|error| format!("Could not read Minecraft crash reports: {error}"))?;
    let mut reports = Vec::new();
    for entry in entries {
        let entry = entry.map_err(|error| format!("Could not inspect a crash report: {error}"))?;
        let path = entry.path();
        if path.extension().and_then(|extension| extension.to_str()) != Some("txt") {
            continue;
        }
        let metadata = entry
            .metadata()
            .map_err(|error| format!("Could not inspect crash report metadata: {error}"))?;
        if metadata.is_file() {
            let modified = metadata
                .modified()
                .map_err(|error| format!("Could not determine crash report time: {error}"))?;
            reports.push((modified, path));
        }
    }
    reports.sort_by(|left, right| right.0.cmp(&left.0));
    Ok(reports.into_iter().next().map(|(_, path)| path))
}

pub fn read_latest_crash_report(game_dir: &Path) -> Result<Option<String>, String> {
    let Some(report) = latest_crash_report_path(game_dir)? else {
        return Ok(None);
    };
    let metadata = std::fs::metadata(&report)
        .map_err(|error| format!("Could not inspect the latest crash report: {error}"))?;
    if metadata.len() > MAX_CRASH_REPORT_BYTES {
        return Err(
            "The latest crash report is larger than 1 MB; open it from the game folder instead."
                .into(),
        );
    }
    std::fs::read_to_string(report)
        .map(Some)
        .map_err(|error| format!("Could not read the latest crash report: {error}"))
}

#[cfg(test)]
mod tests {
    use super::{
        latest_crash_report_path, latest_launcher_log_path, latest_log_path,
        read_latest_crash_report,
    };
    use std::{
        fs,
        path::PathBuf,
        sync::atomic::{AtomicU64, Ordering},
        thread,
        time::Duration,
    };

    struct TestDirectory(PathBuf);

    impl TestDirectory {
        fn new() -> Self {
            static NEXT_DIRECTORY: AtomicU64 = AtomicU64::new(0);
            let path = std::env::temp_dir().join(format!(
                "htr-launcher-game-paths-{}-{}",
                std::process::id(),
                NEXT_DIRECTORY.fetch_add(1, Ordering::Relaxed)
            ));
            fs::create_dir_all(&path).expect("create test directory");
            Self(path)
        }
    }

    impl Drop for TestDirectory {
        fn drop(&mut self) {
            fs::remove_dir_all(&self.0).expect("remove test directory");
        }
    }

    #[test]
    fn resolves_latest_log_inside_instance_logs_directory() {
        let game_dir = TestDirectory::new();

        assert_eq!(
            latest_log_path(&game_dir.0),
            game_dir.0.join("logs").join("latest.log")
        );
    }

    #[test]
    fn prefers_launcher_stdout_over_minecraft_latest_log() {
        let game_dir = TestDirectory::new();
        let logs = game_dir.0.join("logs");
        fs::create_dir_all(&logs).expect("create logs");
        fs::write(logs.join("latest.log"), "minecraft").expect("write minecraft log");
        fs::write(logs.join("tanlauncher-launch.stdout.log"), "launcher")
            .expect("write launcher log");
        assert_eq!(
            latest_launcher_log_path(&game_dir.0),
            logs.join("tanlauncher-launch.stdout.log")
        );
    }

    #[test]
    fn selects_and_reads_the_newest_text_crash_report() {
        let game_dir = TestDirectory::new();
        let crash_directory = game_dir.0.join("crash-reports");
        fs::create_dir_all(&crash_directory).expect("create crash directory");
        fs::write(crash_directory.join("older.txt"), "older report").expect("write old report");
        thread::sleep(Duration::from_millis(20));
        fs::write(crash_directory.join("newer.txt"), "newer report").expect("write new report");
        fs::write(crash_directory.join("ignored.log"), "not a crash report")
            .expect("write unrelated file");

        assert_eq!(
            latest_crash_report_path(&game_dir.0).expect("find latest report"),
            Some(crash_directory.join("newer.txt"))
        );
        assert_eq!(
            read_latest_crash_report(&game_dir.0).expect("read latest report"),
            Some("newer report".into())
        );
    }

    #[test]
    fn missing_crash_directory_returns_no_report() {
        let game_dir = TestDirectory::new();

        assert_eq!(
            latest_crash_report_path(&game_dir.0).expect("find crash report"),
            None
        );
        assert_eq!(
            read_latest_crash_report(&game_dir.0).expect("read crash report"),
            None
        );
    }

    #[test]
    fn rejects_crash_reports_larger_than_one_megabyte() {
        let game_dir = TestDirectory::new();
        let crash_directory = game_dir.0.join("crash-reports");
        fs::create_dir_all(&crash_directory).expect("create crash directory");
        fs::write(crash_directory.join("large.txt"), vec![b'x'; 1_048_577])
            .expect("write large crash report");

        let error = read_latest_crash_report(&game_dir.0).expect_err("reject large report");
        assert!(error.contains("larger than 1 MB"));
    }
}
