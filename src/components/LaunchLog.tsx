import React, { useRef, useEffect } from 'react';
import { useAppStore } from '../stores/appStore';
import { ChevronUp, ChevronDown, Trash2, Copy, AlertCircle, Info, MessageSquare, Bug } from 'lucide-react';
import { showMessage } from '../tauri-commands';
import { AnchoredSelect } from './AnchoredSelect';

const levelIcons = {
  info: Info,
  warn: AlertCircle,
  error: MessageSquare,
  debug: Bug,
};

const levelColors = {
  info: 'text-accent',
  warn: 'text-warning',
  error: 'text-danger',
  debug: 'text-text-subtle',
};

export function LaunchLog() {
  const { logs, clearLogs, addLog, isLaunchLogExpanded: isExpanded, setLaunchLogExpanded } = useAppStore();
  const [filter, setFilter] = React.useState<'all' | 'info' | 'warn' | 'error' | 'debug'>('all');
  const logContainerRef = useRef<HTMLDivElement>(null);
  const [autoScroll, setAutoScroll] = React.useState(true);

  const filteredLogs = logs.filter((log) => filter === 'all' || log.level === filter);

  useEffect(() => {
    if (isExpanded && autoScroll && logContainerRef.current) {
      logContainerRef.current.scrollTop = logContainerRef.current.scrollHeight;
    }
  }, [filteredLogs.length, autoScroll, isExpanded]);

  const handleCopyLog = async (log: typeof logs[0]) => {
    const text = `[${new Date(log.timestamp).toISOString()}] [${log.level.toUpperCase()}] ${log.message}${
      log.context ? ` ${JSON.stringify(log.context)}` : ''
    }`;
    try {
      await navigator.clipboard.writeText(text);
      addLog({ level: 'info', message: 'Log entry copied to clipboard' });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not copy log entry', context: { error: message } });
      showMessage({ title: 'Copy Failed', message, kind: 'error' });
    }
  };

  const handleCopyAll = async () => {
    const text = filteredLogs
      .map(
        (log) =>
          `[${new Date(log.timestamp).toISOString()}] [${log.level.toUpperCase()}] ${log.message}${
            log.context ? ` ${JSON.stringify(log.context)}` : ''
          }`
      )
      .join('\n');
    try {
      await navigator.clipboard.writeText(text);
      addLog({ level: 'info', message: `${filteredLogs.length} log entries copied to clipboard` });
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not copy logs', context: { error: message } });
      showMessage({ title: 'Copy Failed', message, kind: 'error' });
    }
  };

  if (logs.length === 0 && !isExpanded) {
    return null;
  }

  return (
    <div
      className={`launch-log-panel shrink-0 border-t border-border bg-surface transition-[height] duration-normal ${
        isExpanded ? 'h-[min(28vh,200px)]' : 'h-10'
      }`}
      role="region"
      aria-label="Launch log"
    >
      <div className="drag-region flex h-10 items-center justify-between gap-3 px-3">
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={() => setLaunchLogExpanded(!isExpanded)}
            className="btn-icon p-1"
            aria-label={isExpanded ? 'Collapse log' : 'Expand log'}
            aria-expanded={isExpanded}
          >
            {isExpanded ? <ChevronUp className="h-4 w-4" /> : <ChevronDown className="h-4 w-4" />}
          </button>
          <span className="text-caption font-medium text-text-muted">Launch log</span>
          <span className="badge bg-surface-elevated text-text-muted" aria-label={`${logs.length} log entries`}>{logs.length}</span>
        </div>

        {isExpanded && <div className="drag-region no-drag flex items-center gap-1">
          <AnchoredSelect
            id="launch-log-filter"
            label="Filter logs"
            value={filter}
            onChange={(value) => setFilter(value as typeof filter)}
            className="py-1.5 px-2.5 text-small w-auto"
            options={[
              { value: 'all', label: 'All' },
              { value: 'info', label: 'Info' },
              { value: 'warn', label: 'Warnings' },
              { value: 'error', label: 'Errors' },
              { value: 'debug', label: 'Debug' },
            ]}
          />

          <label className="btn-icon p-1" htmlFor="auto-scroll" title="Auto-scroll logs">
            <input
              id="auto-scroll"
              type="checkbox"
              checked={autoScroll}
              onChange={(e) => setAutoScroll(e.target.checked)}
              className="sr-only"
              aria-label="Auto-scroll logs"
            />
            <span className={autoScroll ? 'text-accent' : 'text-text-subtle'}>↓</span>
          </label>

          <button type="button" onClick={handleCopyAll} className="btn-icon p-1" aria-label="Copy all logs">
            <Copy className="h-4 w-4" />
          </button>
          <button type="button" onClick={clearLogs} className="btn-icon launch-log-clear p-1" aria-label="Clear logs">
            <Trash2 className="h-4 w-4" />
          </button>
        </div>}
      </div>

      {isExpanded && (
        <div
          ref={logContainerRef}
          className="h-[calc(100%-40px)] overflow-y-auto p-4 font-mono text-small"
          onScroll={(e) => {
            const target = e.currentTarget;
            const isAtBottom = target.scrollHeight - target.scrollTop - target.clientHeight < 2;
            setAutoScroll(isAtBottom);
          }}
        >
          {filteredLogs.length === 0 ? (
            <div className="flex h-full items-center justify-center text-text-subtle">
              {logs.length === 0 ? 'No log entries yet' : 'No logs match the current filter'}
            </div>
          ) : (
            <div className="space-y-1">
              {filteredLogs.map((log) => (
                <div
                  key={log.id}
                  className={`group flex gap-2 border-b border-border/70 py-2 ${
                    log.level === 'error' ? 'bg-danger-muted/40' : ''
                  }`}
                >
                  <span className="flex-shrink-0 text-text-subtle font-mono text-xs">
                    {new Date(log.timestamp).toLocaleTimeString()}
                  </span>
                  {React.createElement(levelIcons[log.level], {
                    className: `flex-shrink-0 h-4 w-4 ${levelColors[log.level]}`,
                  })}
                  <span className="flex-1 break-all text-text-muted">{log.message}</span>
                  {log.context && (
                    <button
                      onClick={() => handleCopyLog(log)}
                      className="btn-icon p-1 opacity-0 group-hover:opacity-100 text-text-subtle hover:text-text"
                      aria-label="Copy log entry"
                    >
                      <Copy className="h-3.5 w-3.5" />
                    </button>
                  )}
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}