import React, { useRef, useEffect, useState } from 'react';
import { useMusicStore } from '../stores/appStore';
import { useAppStore } from '../stores/appStore';
import { Play, Pause, Volume2, VolumeX, Music, MonitorPlay, ChevronUp, ChevronDown, FolderOpen, SkipBack, SkipForward, Trash2, Check } from 'lucide-react';
import { getSystemMediaState, selectSystemMediaSource, selectFile, sendSystemMediaCommand } from '../tauri-commands';
import { convertFileSrc, isTauri } from '@tauri-apps/api/core';
import { getCurrentWindow } from '@tauri-apps/api/window';
import { AnchoredPopover } from './AnchoredPopover';
import type { SystemMediaState } from '../types';

const EMPTY_MEDIA_STATE: SystemMediaState = {
  supported: false,
  active: false,
  title: '',
  artist: '',
  album: '',
  sourceId: '',
  sourceName: 'System media detection is supported on Windows',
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
};

export function MusicPlayer() {
  const { tracks, currentTrackId, isPlaying, volume, isMuted, setCurrentTrack, setPlaying, setVolume, setMuted, addTrack, removeTrack } = useMusicStore();
  const { settings, addLog, activePopoverId, setActivePopover } = useAppStore();
  const audioRef = useRef<HTMLAudioElement | null>(null);
  const volumeButtonRef = useRef<HTMLButtonElement>(null);
  const sourceButtonRef = useRef<HTMLButtonElement>(null);
  const mediaStateRef = useRef<SystemMediaState>(EMPTY_MEDIA_STATE);
  const lastMediaErrorRef = useRef('');
  const [currentTime, setCurrentTime] = useState(0);
  const [duration, setDuration] = useState(0);
  const [isExpanded, setIsExpanded] = useState(false);
  const [mediaState, setMediaState] = useState<SystemMediaState>(EMPTY_MEDIA_STATE);
  const [mediaError, setMediaError] = useState('');
  const [pendingMediaAction, setPendingMediaAction] = useState<string | null>(null);
  const [seekDraft, setSeekDraft] = useState<number | null>(null);
  const [source, setSource] = useState<'media' | 'local'>('media');
  const showVolume = activePopoverId === 'media-volume';
  const showSourcePicker = activePopoverId === 'media-source';

  const currentTrack = tracks.find(t => t.id === currentTrackId);

  useEffect(() => {
    mediaStateRef.current = mediaState;
  }, [mediaState]);

  // [FIXED] Keep one audio instance for the component lifetime; volume changes no longer destroy playback.
  useEffect(() => {
    const audio = new Audio();
    audio.loop = true;
    audioRef.current = audio;
    audio.addEventListener('timeupdate', () => setCurrentTime(audio.currentTime));
    audio.addEventListener('loadedmetadata', () => setDuration(audio.duration));
    audio.addEventListener('ended', () => setPlaying(false));
    audio.addEventListener('error', (event) => {
      addLog({ level: 'error', message: 'Audio playback error', context: { error: event.type } });
      setPlaying(false);
    });

    return () => {
      audio.pause();
      audio.removeAttribute('src');
      audio.load();
      audioRef.current = null;
    };
  }, [addLog, setPlaying]);

  useEffect(() => {
    const audio = audioRef.current;
    if (!audio) return;
    if (!currentTrack) {
      audio.pause();
      audio.removeAttribute('src');
      audio.load();
      setCurrentTime(0);
      setDuration(0);
      return;
    }

    const audioSource = /^https?:\/\//i.test(currentTrack.path) || !isTauri()
      ? currentTrack.path
      : convertFileSrc(currentTrack.path);
    if (audio.src !== audioSource) {
      audio.src = audioSource;
      audio.load();
    }
    if (isPlaying && settings.music.enabled && source === 'local') {
      audio.play().catch((error) => {
        addLog({ level: 'error', message: 'Unable to start music playback', context: { error } });
        setPlaying(false);
      });
    } else {
      audio.pause();
    }
  }, [currentTrack, isPlaying, settings.music.enabled, source, setPlaying, addLog]);

  useEffect(() => {
    if (audioRef.current) {
      audioRef.current.volume = isMuted ? 0 : volume;
    }
  }, [volume, isMuted]);

  useEffect(() => {
    const handleVisibilityChange = () => {
      if (document.hidden && settings.music.autoPauseOnHidden) {
        setPlaying(false);
      }
    };
    document.addEventListener('visibilitychange', handleVisibilityChange);
    return () => document.removeEventListener('visibilitychange', handleVisibilityChange);
  }, [settings.music.autoPauseOnHidden, setPlaying]);

  useEffect(() => {
    if (!isTauri()) return;
    let active = true;
    let timeout: number | undefined;
    const poll = async () => {
      if (!active || document.hidden) return;
      try {
        const minimized = await getCurrentWindow().isMinimized();
        if (!active || document.hidden || minimized) return;
        const state = await getSystemMediaState(mediaStateRef.current.artworkKey);
        if (active) {
          setMediaState(state);
          setMediaError('');
          lastMediaErrorRef.current = '';
        }
      } catch (error) {
        if (active) {
          const message = error instanceof Error ? error.message : String(error);
          setMediaError(message);
          if (lastMediaErrorRef.current !== message) {
            addLog({ level: 'warn', message: 'Could not read the current system media session', context: { error: message } });
            lastMediaErrorRef.current = message;
          }
        }
      } finally {
        if (active && !document.hidden) timeout = window.setTimeout(() => void poll(), 1000);
      }
    };
    const resumePolling = () => {
      if (timeout !== undefined) window.clearTimeout(timeout);
      timeout = window.setTimeout(() => void poll(), 0);
    };
    const pausePolling = () => {
      if (timeout !== undefined) {
        window.clearTimeout(timeout);
        timeout = undefined;
      }
    };
    resumePolling();
    document.addEventListener('visibilitychange', pausePolling);
    document.addEventListener('visibilitychange', resumePolling);
    window.addEventListener('blur', pausePolling);
    window.addEventListener('focus', resumePolling);
    return () => {
      active = false;
      pausePolling();
      document.removeEventListener('visibilitychange', pausePolling);
      document.removeEventListener('visibilitychange', resumePolling);
      window.removeEventListener('blur', pausePolling);
      window.removeEventListener('focus', resumePolling);
    };
  }, [addLog]);

  const runMediaCommand = async (
    action: 'play' | 'pause' | 'toggle' | 'next' | 'previous' | 'seek',
    positionMs?: number,
  ) => {
    setPendingMediaAction(action);
    setMediaError('');
    try {
      await sendSystemMediaCommand(action, positionMs);
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setMediaError(message);
      addLog({ level: 'warn', message: 'System media command failed', context: { action, error: message } });
    } finally {
      setPendingMediaAction(null);
    }
  };

  const handleSelectMediaSource = async (sourceId: string) => {
    setMediaError('');
    try {
      const state = await selectSystemMediaSource(sourceId);
      setMediaState(state);
      setActivePopover(null);
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setMediaError(message);
      addLog({ level: 'warn', message: 'Could not switch media source', context: { error: message } });
    }
  };

  const commitSeek = (positionMs: number) => {
    setSeekDraft(null);
    void runMediaCommand('seek', positionMs);
  };

  const formatTime = (time: number) => {
    const mins = Math.floor(time / 60);
    const secs = Math.floor(time % 60);
    return `${mins}:${secs.toString().padStart(2, '0')}`;
  };

  const handleSeek = (e: React.ChangeEvent<HTMLInputElement>) => {
    const time = parseFloat(e.target.value);
    if (audioRef.current) {
      audioRef.current.currentTime = time;
      setCurrentTime(time);
    }
  };

  const handleVolumeChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const vol = parseFloat(e.target.value);
    setVolume(vol);
    setMuted(vol === 0);
  };

  const handleAddTrack = async () => {
    try {
      const path = await selectFile({
        title: 'Select Music File',
        filters: [{ name: 'Audio', extensions: ['mp3', 'ogg', 'wav', 'flac', 'm4a'] }],
      });
      if (path) {
        const name = path.split(/[\\/]/).pop() || 'Unknown Track';
        const track = addTrack({ name, path, isDefault: false });
        if (!currentTrackId) setCurrentTrack(track.id);
      }
    } catch (error) {
      addLog({ level: 'error', message: 'Failed to add music track', context: { error } });
    }
  };

  const selectRelativeTrack = (offset: number) => {
    if (!tracks.length) return;
    const currentIndex = tracks.findIndex((track) => track.id === currentTrackId);
    const startIndex = currentIndex < 0 ? 0 : currentIndex;
    setCurrentTrack(tracks[(startIndex + offset + tracks.length) % tracks.length].id);
  };

  const mediaPositionMs = seekDraft ?? mediaState.positionMs;
  const mediaArtwork = mediaState.artworkBase64
    ? `data:image/png;base64,${mediaState.artworkBase64}`
    : undefined;

  return (
    <div
      className={`mx-3 mb-3 w-[calc(100%-1.5rem)] shrink-0 overflow-hidden rounded-lg glass-surface shadow-soft transition-[height] duration-normal ${
        isExpanded ? 'h-[min(36vh,320px)] min-h-[220px]' : 'h-14'
      } shrink-0`}
      role="region"
      aria-label="Media player"
    >
      <div className="drag-region flex h-14 items-center justify-between gap-3 px-3">
        <div className="drag-region no-drag flex items-center gap-3 min-w-0">
          <button
            type="button"
            onClick={() => setIsExpanded(!isExpanded)}
            className="btn-icon flex-shrink-0 p-1"
            aria-label={isExpanded ? 'Collapse player' : 'Expand player'}
            aria-expanded={isExpanded}
            aria-controls="music-player-content"
          >
            {isExpanded ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
          </button>

          {source === 'media'
            ? <MonitorPlay className="h-5 w-5 flex-shrink-0 text-primary" />
            : <Music className="h-5 w-5 flex-shrink-0 text-primary" />}

          <div className="flex-1 min-w-0">
            <p className="truncate text-small font-medium" title={source === 'media' ? mediaState.title : currentTrack?.name}>
              {source === 'media'
                ? (mediaState.supported && mediaState.active ? mediaState.title || 'Unknown track' : 'Media')
                : currentTrack?.name || 'No local track selected'}
            </p>
            {source === 'media' && (
              <p className="truncate text-caption text-text-subtle" title={`${mediaState.artist}${mediaState.album ? ` · ${mediaState.album}` : ''}`}>
                {!mediaState.supported
                  ? 'Media detection is supported on Windows.'
                  : mediaState.active
                    ? [mediaState.artist, mediaState.album, mediaState.sourceName].filter(Boolean).join(' · ')
                    : 'Nothing playing'}
              </p>
            )}
            {source === 'local' && !settings.music.enabled && (
              <p className="text-caption text-text-subtle">Local playback is disabled in Settings.</p>
            )}
            {isExpanded && source === 'media' && mediaState.active && mediaState.durationMs > 0 && (
              <div className="flex items-center gap-2">
                <input
                  type="range"
                  min={0}
                  max={mediaState.durationMs}
                  value={Math.min(mediaPositionMs, mediaState.durationMs)}
                  onChange={(event) => setSeekDraft(Number(event.target.value))}
                  onPointerUp={(event) => commitSeek(Number(event.currentTarget.value))}
                  onKeyUp={(event) => commitSeek(Number(event.currentTarget.value))}
                  disabled={!mediaState.canSeek || pendingMediaAction === 'seek'}
                  className="h-1 min-w-12 flex-1 appearance-none rounded-full bg-border accent-primary disabled:opacity-50"
                  aria-label="Seek media"
                  title={mediaState.canSeek ? 'Seek' : 'Seeking is not supported by this media session'}
                />
                <span className="w-16 text-right font-mono text-caption text-text-subtle">
                  {formatTime(mediaPositionMs / 1000)} / {formatTime(mediaState.durationMs / 1000)}
                </span>
              </div>
            )}
            {isExpanded && source === 'local' && currentTrack && settings.music.enabled && (
              <div className="flex items-center gap-2">
                <input
                  type="range"
                  min={0}
                  max={duration || 100}
                  value={currentTime}
                  onChange={handleSeek}
                  className="flex-1 h-1 appearance-none bg-border rounded-full accent-primary"
                  aria-label="Seek"
                />
                <span className="text-caption text-text-subtle font-mono w-16 text-right">
                  {formatTime(currentTime)} / {formatTime(duration)}
                </span>
              </div>
            )}
          </div>
        </div>

        <div className="drag-region no-drag flex shrink-0 items-center gap-1">
          {source === 'media' && (
            <div className="flex items-center gap-1">
              <button
                type="button"
                onClick={() => void runMediaCommand('previous')}
                className="btn-icon p-1"
                aria-label="Previous track"
                disabled={!mediaState.active || !mediaState.canSkipPrevious || pendingMediaAction !== null}
              >
                <SkipBack className="h-[18px] w-[18px]" />
              </button>
              <button
                type="button"
                onClick={() => void runMediaCommand('toggle')}
                className="btn-icon rounded-md bg-primary p-2 text-bg"
                aria-label={mediaState.isPlaying ? 'Pause' : 'Play'}
                disabled={!mediaState.active || !mediaState.canPlayPause || pendingMediaAction !== null}
              >
                {mediaState.isPlaying ? <Pause className="h-[18px] w-[18px]" /> : <Play className="h-[18px] w-[18px]" />}
              </button>
              <button
                type="button"
                onClick={() => void runMediaCommand('next')}
                className="btn-icon p-1"
                aria-label="Next track"
                disabled={!mediaState.active || !mediaState.canSkipNext || pendingMediaAction !== null}
              >
                <SkipForward className="h-[18px] w-[18px]" />
              </button>
            </div>
          )}

          {source === 'local' && <div>
            <button
              type="button"
              ref={volumeButtonRef}
              onClick={() => setActivePopover(showVolume ? null : 'media-volume')}
              className="btn-icon p-1"
              aria-label={isMuted ? 'Unmute' : 'Mute'}
              aria-expanded={showVolume}
              aria-controls="media-volume-popover"
            >
              {isMuted || volume === 0 ? <VolumeX className="h-4 w-4" /> : <Volume2 className="h-4 w-4" />}
            </button>

            <AnchoredPopover
              id="media-volume-popover"
              label="Local player volume"
              anchor={volumeButtonRef.current}
              open={showVolume}
              onClose={() => setActivePopover(null)}
              width={176}
              align="right"
              className="flex items-center gap-2 p-3"
            >
                <input
                  type="range"
                  min={0}
                  max={1}
                  step={0.05}
                  value={isMuted ? 0 : volume}
                  onChange={handleVolumeChange}
                  className="h-1 w-24 appearance-none bg-border rounded-full accent-primary"
                  aria-label="Volume"
                />
                <span className="text-caption text-text-muted font-mono w-10">
                  {Math.round((isMuted ? 0 : volume) * 100)}%
                </span>
            </AnchoredPopover>
          </div>}

          {source === 'local' && (
            <div className="flex items-center gap-1">
              <button
                type="button"
                onClick={() => selectRelativeTrack(-1)}
                className="btn-icon p-1"
                aria-label="Previous track"
              >
                <SkipBack className="h-[18px] w-[18px]" />
              </button>
              <button
                type="button"
                onClick={() => setPlaying(!isPlaying)}
                className="btn-icon p-2 bg-primary text-bg rounded-lg"
                aria-label={isPlaying ? 'Pause' : 'Play'}
                disabled={!settings.music.enabled}
              >
                {isPlaying ? <Pause className="h-5 w-5" /> : <Play className="h-5 w-5" />}
              </button>
              <button
                type="button"
                onClick={() => selectRelativeTrack(1)}
                className="btn-icon p-1"
                aria-label="Next track"
              >
                <SkipForward className="h-[18px] w-[18px]" />
              </button>
              <button type="button" onClick={handleAddTrack} className="btn-icon p-1" aria-label="Add music track">
                <FolderOpen className="h-4 w-4" />
              </button>
            </div>
          )}
        </div>
      </div>

      {isExpanded && (
        <div id="music-player-content" className="h-[calc(100%-56px)] overflow-y-auto px-4 py-2">
          <div
            className="mb-3 flex gap-2 border-b border-border pb-2"
            role="tablist"
            aria-label="Player source"
            onKeyDown={(event) => {
              if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
              event.preventDefault();
              const nextSource = source === 'media' ? 'local' : 'media';
              setSource(nextSource);
              setActivePopover(null);
              document.getElementById(nextSource === 'media' ? 'music-media-tab' : 'music-local-tab')?.focus();
            }}
          >
            <button
              type="button"
              id="music-media-tab"
              role="tab"
              aria-selected={source === 'media'}
              aria-controls="music-source-panel"
              tabIndex={source === 'media' ? 0 : -1}
              onClick={() => {
                setPlaying(false);
                setSource('media');
                setActivePopover(null);
              }}
              className={`border-b-2 px-2 py-2 text-caption focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                source === 'media' ? 'border-primary text-text' : 'border-transparent text-text-muted hover:text-text'
              }`}
            >
              Media
            </button>
            <button
              type="button"
              id="music-local-tab"
              role="tab"
              aria-selected={source === 'local'}
              aria-controls="music-source-panel"
              tabIndex={source === 'local' ? 0 : -1}
              onClick={() => {
                setPlaying(false);
                setSource('local');
                setActivePopover(null);
              }}
              className={`border-b-2 px-2 py-2 text-caption focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                source === 'local' ? 'border-primary text-text' : 'border-transparent text-text-muted hover:text-text'
              }`}
            >
              Local files
            </button>
          </div>
          <div
            id="music-source-panel"
            role="tabpanel"
            aria-labelledby={source === 'media' ? 'music-media-tab' : 'music-local-tab'}
          >
          {source === 'media' ? (
            <div className="space-y-3">
              {mediaError && <p role="alert" className="text-caption text-danger">{mediaError}</p>}
              {!mediaState.supported ? (
                <p className="rounded-lg bg-surface-elevated px-3 py-3 text-caption text-text-muted">
                  Media detection is supported on Windows.
                </p>
              ) : !mediaState.active ? (
                <div className="rounded-lg bg-surface-elevated px-3 py-4 text-center">
                  <MonitorPlay className="mx-auto mb-2 h-6 w-6 text-text-subtle" aria-hidden="true" />
                  <p className="text-body font-medium">Nothing playing</p>
                  <p className="mt-1 text-caption text-text-muted">
                    Start playback in Spotify, a browser, VLC, or another app that publishes a Windows media session.
                  </p>
                </div>
              ) : (
                <div className="flex min-w-0 items-center gap-3">
                  {mediaArtwork ? (
                    <img
                      src={mediaArtwork}
                      alt=""
                      className="h-14 w-14 shrink-0 rounded-md bg-surface object-cover"
                    />
                  ) : (
                    <div className="flex h-14 w-14 shrink-0 items-center justify-center rounded-md bg-surface text-primary">
                      <Music className="h-6 w-6" aria-hidden="true" />
                    </div>
                  )}
                  <div className="min-w-0 flex-1">
                    <p className="truncate text-body font-medium" title={mediaState.title}>
                      {mediaState.title || 'Unknown track'}
                    </p>
                    <p className="truncate text-caption text-text-muted" title={mediaState.artist}>
                      {mediaState.artist || 'Unknown artist'}
                    </p>
                    {mediaState.album && (
                      <p className="truncate text-caption text-text-subtle" title={mediaState.album}>
                        {mediaState.album}
                      </p>
                    )}
                  </div>
                  <div className="relative">
                    {mediaState.sources.length > 1 && (
                      <>
                        <button
                          type="button"
                          ref={sourceButtonRef}
                          onClick={() => setActivePopover(showSourcePicker ? null : 'media-source')}
                          className="btn-secondary max-w-40 gap-2 truncate px-3 py-1.5 text-caption"
                          aria-expanded={showSourcePicker}
                          aria-controls="media-source-popover"
                          title={mediaState.sourceName}
                        >
                          <MonitorPlay className="h-4 w-4 shrink-0" />
                          <span className="truncate">{mediaState.sourceName}</span>
                          <ChevronDown className={`h-3.5 w-3.5 shrink-0 transition-transform ${showSourcePicker ? 'rotate-180' : ''}`} />
                        </button>
                        <AnchoredPopover
                          id="media-source-popover"
                          label="Choose media source"
                          anchor={sourceButtonRef.current}
                          open={showSourcePicker}
                          onClose={() => setActivePopover(null)}
                          width={240}
                          align="right"
                          className="space-y-1 p-2"
                        >
                          {mediaState.sources.map((mediaSource) => (
                            <button
                              key={mediaSource.id}
                              type="button"
                              data-popover-item="true"
                              onClick={() => void handleSelectMediaSource(mediaSource.id)}
                              className={`flex w-full items-center gap-2 rounded-md px-3 py-2 text-left text-caption focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary ${
                                mediaSource.id === mediaState.sourceId ? 'bg-primary/10 text-text' : 'text-text-muted hover:bg-surface-elevated'
                              }`}
                              title={mediaSource.name}
                            >
                              <span className="min-w-0 flex-1 truncate">{mediaSource.name}</span>
                              {mediaSource.id === mediaState.sourceId && <Check className="h-4 w-4 shrink-0 text-primary" />}
                            </button>
                          ))}
                        </AnchoredPopover>
                      </>
                    )}
                    {mediaState.sources.length <= 1 && (
                      <span className="rounded-pill bg-surface px-3 py-1 text-caption text-text-muted">
                        {mediaState.sourceName}
                      </span>
                    )}
                  </div>
                </div>
              )}
              {mediaState.active && mediaState.durationMs > 0 && (
                <div className="flex items-center gap-3">
                  <span className="w-10 text-right font-mono text-caption text-text-subtle">
                    {formatTime(mediaPositionMs / 1000)}
                  </span>
                  <input
                    type="range"
                    min={0}
                    max={mediaState.durationMs}
                    value={Math.min(mediaPositionMs, mediaState.durationMs)}
                    onChange={(event) => setSeekDraft(Number(event.target.value))}
                    onPointerUp={(event) => commitSeek(Number(event.currentTarget.value))}
                    onKeyUp={(event) => commitSeek(Number(event.currentTarget.value))}
                    disabled={!mediaState.canSeek || pendingMediaAction === 'seek'}
                    className="h-1 flex-1 appearance-none rounded-full bg-border accent-primary disabled:opacity-50"
                    aria-label="Seek media"
                  />
                  <span className="w-10 font-mono text-caption text-text-subtle">
                    {formatTime(mediaState.durationMs / 1000)}
                  </span>
                </div>
              )}
            </div>
          ) : (
          <div className="space-y-1">
            {tracks.map((track) => (
              <div
                key={track.id}
                className={`w-full flex items-center gap-3 px-3 py-2 rounded-lg transition-colors text-left ${
                  track.id === currentTrackId
                    ? 'bg-primary/10 border border-primary/30'
                    : 'hover:bg-surface-elevated'
                }`}
              >
                <button onClick={() => setCurrentTrack(track.id)} className="flex flex-1 items-center gap-3 min-w-0 text-left">
                  <Music className={`h-4 w-4 ${track.id === currentTrackId ? 'text-primary' : 'text-text-subtle'}`} />
                  <span className="truncate text-body">{track.name}</span>
                </button>
                {track.isDefault && <span className="badge-primary text-xs">Default</span>}
                <button
                  onClick={(e) => {
                    e.stopPropagation();
                    removeTrack(track.id);
                  }}
                  className="btn-icon p-1 text-text-subtle hover:text-danger"
                  aria-label={`Remove ${track.name}`}
                >
                  <Trash2 className="h-3.5 w-3.5" />
                </button>
              </div>
            ))}
            {tracks.length === 0 && (
              <div className="text-center py-4 text-text-subtle">
                <Music className="mx-auto mb-2 h-8 w-8 text-text-subtle" />
                <p>No local audio files added yet.</p>
                <button type="button" onClick={handleAddTrack} className="btn-secondary mt-3">
                  <FolderOpen className="h-4 w-4" />
                  Add audio file
                </button>
              </div>
            )}
          </div>
          )}
          </div>
        </div>
      )}
    </div>
  );
}