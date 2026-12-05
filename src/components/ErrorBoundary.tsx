import { Component, ErrorInfo, ReactNode } from 'react';
import { AlertTriangle, RefreshCw, Copy } from 'lucide-react';
import { useAccountStore, useAppStore, useProfileStore, useTexturePackStore } from '../stores/appStore';
import { showMessage, exportDiagnostics } from '../tauri-commands';

interface Props {
  children: ReactNode;
  fallback?: ReactNode;
}

interface State {
  hasError: boolean;
  error: Error | null;
  errorInfo: ErrorInfo | null;
}

export class ErrorBoundary extends Component<Props, State> {
  state: State = { hasError: false, error: null, errorInfo: null };

  static getDerivedStateFromError(error: Error): Partial<State> {
    return { hasError: true, error };
  }

  componentDidCatch(error: Error, errorInfo: ErrorInfo) {
    this.setState({ error, errorInfo });
    useAppStore.getState().addLog({
      level: 'error',
      message: 'Uncaught application error',
      context: { error: error.message, stack: error.stack, componentStack: errorInfo.componentStack },
    });
  }

  handleReset = () => {
    this.setState({ hasError: false, error: null, errorInfo: null });
    window.location.reload();
  };

  handleCopyError = async () => {
    const { error, errorInfo } = this.state;
    if (!error) return;

    const errorText = `Error: ${error.message}\nStack: ${error.stack}\nComponent Stack: ${errorInfo?.componentStack}`;
    await navigator.clipboard.writeText(errorText);
    showMessage({ title: 'Copied', message: 'Error details copied to clipboard', kind: 'info' });
  };

  // [FIXED] Exclude credentials and surface failures while exporting a JSON diagnostics file.
  handleExportDiagnostics = async () => {
    try {
      const { logs, settings } = useAppStore.getState();
      const { accounts } = useAccountStore.getState();
      const { profiles } = useProfileStore.getState();
      const { packs } = useTexturePackStore.getState();

      const diagnosticData = {
        logs,
        config: settings,
        version: '1.0.0',
        platform: navigator.platform,
        timestamp: Date.now(),
        accounts: accounts.map(({ accessToken, refreshToken, ...rest }) => rest),
        profiles,
        texturePacks: packs,
      };

      const path = await exportDiagnostics(JSON.stringify(diagnosticData, null, 2));
      if (path) {
        await showMessage({ title: 'Exported', message: `Diagnostics saved to ${path}`, kind: 'info' });
      }
    } catch (error) {
      useAppStore.getState().addLog({ level: 'error', message: 'Failed to export diagnostics', context: { error } });
      await showMessage({ title: 'Export Failed', message: error instanceof Error ? error.message : String(error), kind: 'error' });
    }
  };

  render() {
    if (this.state.hasError) {
      if (this.props.fallback) {
        return this.props.fallback;
      }

      return (
        <div className="flex h-full w-full items-center justify-center p-8 bg-bg">
          <div className="card-elevated max-w-md w-full p-8 text-center animate-in">
            <div className="mx-auto mb-4 flex h-16 w-16 items-center justify-center rounded-2xl bg-danger/20 text-danger">
              <AlertTriangle className="h-8 w-8" />
            </div>
            <h2 className="mb-2 text-heading font-semibold">Something went wrong</h2>
            <p className="mb-6 text-body text-text-muted">
              An unexpected error occurred. You can try resetting the app or copy the error details to report it.
            </p>
            {this.state.error && (
              <details className="mb-6 text-left">
                <summary className="cursor-pointer text-caption text-text-subtle hover:text-text">
                  Error Details
                </summary>
                <pre className="mt-2 overflow-auto rounded-lg bg-surface-elevated p-3 text-xs text-text-muted">
                  {this.state.error.message}
                  {this.state.error.stack && `\n\n${this.state.error.stack}`}
                </pre>
              </details>
            )}
            <div className="flex gap-3 justify-center">
              <button
                onClick={this.handleCopyError}
                className="btn-secondary flex items-center gap-2"
              >
                <Copy className="h-4 w-4" />
                Copy Error
              </button>
              <button
                onClick={this.handleExportDiagnostics}
                className="btn-secondary flex items-center gap-2"
              >
                <AlertTriangle className="h-4 w-4" />
                Export Diagnostics
              </button>
              <button onClick={this.handleReset} className="btn-primary flex items-center gap-2">
                <RefreshCw className="h-4 w-4" />
                Reset App
              </button>
            </div>
          </div>
        </div>
      );
    }

    return this.props.children;
  }
}