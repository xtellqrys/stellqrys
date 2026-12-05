export async function visualMockInvoke<T>(
  command: string,
  args?: Record<string, unknown>,
): Promise<T> {
  const valueByCommand: Record<string, unknown> = {
    fetch_version_manifest: {
      latest: { release: '26.2', snapshot: '26.2' },
      versions: [],
    },
    get_minecraft_directory: 'C:\\VisualCheck\\Minecraft',
    list_local_versions: ['fabric-loader-0.20.1-1.21.11', 'fabric-loader-0.20.1-26.2'],
    list_downloads: [],
    list_installed_mods: [],
    list_resource_packs: [],
    detect_java: [],
    get_system_info: {
      totalMemoryMb: 16384,
      logicalCores: 8,
      recommendedMemoryMb: 4096,
    },
    is_game_running: false,
    get_latest_crash_report: null,
    check_launcher_update: null,
    media_get_state: {
      supported: true,
      active: false,
      title: '',
      artist: '',
      album: '',
      sourceId: '',
      sourceName: '',
      sources: [],
      durationMs: 0,
      positionMs: 0,
      isPlaying: false,
      canPlayPause: false,
      canSkipNext: false,
      canSkipPrevious: false,
      canSeek: false,
      artworkKey: '',
      artworkBase64: null,
    },
    verify_minecraft_files: {
      versionId: String(args?.versionId ?? ''),
      checkedFiles: 12,
      corruptFiles: [],
    },
    install_performance_pack: [],
    search_curseforge: {
      pagination: { index: 0, pageSize: 24, totalCount: 0, resultCount: 0 },
      data: [],
    },
  };

  if (command in valueByCommand) {
    return valueByCommand[command] as T;
  }
  if (command.includes('install') || command.includes('download')) {
    return (Array.isArray(args?.selections) ? [] : '') as T;
  }
  if (command === 'authenticate_offline') {
    return {
      id: 'visual-offline',
      type: 'offline',
      username: String(args?.username ?? 'Visual Tester'),
      uuid: '12345678123412341234123412345678',
      isActive: true,
    } as T;
  }
  return undefined as T;
}
