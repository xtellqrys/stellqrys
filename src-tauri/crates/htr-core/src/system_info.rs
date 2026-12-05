use serde::Serialize;
use sysinfo::System;

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct SystemInfo {
    total_memory_mb: u64,
    logical_cores: usize,
    recommended_memory_mb: u32,
}

pub fn detect() -> Result<SystemInfo, String> {
    let mut system = System::new();
    system.refresh_memory();
    let total_memory_mb = system.total_memory() / (1024 * 1024);
    if total_memory_mb == 0 {
        return Err("Could not detect the computer's installed memory.".into());
    }
    let logical_cores = std::thread::available_parallelism()
        .map_err(|error| format!("Could not detect available CPU cores: {error}"))?
        .get();

    Ok(SystemInfo {
        total_memory_mb,
        logical_cores,
        recommended_memory_mb: recommended_memory_mb(total_memory_mb),
    })
}

fn recommended_memory_mb(total_memory_mb: u64) -> u32 {
    let recommendation_mb = if total_memory_mb < 4096 {
        total_memory_mb / 4
    } else if total_memory_mb < 12_288 {
        2048
    } else {
        4096
    };
    let recommendation = recommendation_mb.min(total_memory_mb / 2).clamp(512, 4096);
    ((recommendation / 256) * 256) as u32
}

#[cfg(test)]
mod tests {
    use super::recommended_memory_mb;

    #[test]
    fn memory_recommendation_reserves_headroom_and_caps_large_allocations() {
        assert_eq!(recommended_memory_mb(8192), 2048);
        assert_eq!(recommended_memory_mb(16384), 4096);
        assert_eq!(recommended_memory_mb(4096), 2048);
        assert_eq!(recommended_memory_mb(2048), 512);
        assert_eq!(recommended_memory_mb(512), 512);
    }
}
