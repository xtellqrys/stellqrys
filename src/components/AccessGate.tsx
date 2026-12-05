import { useEffect, useState, type FormEvent } from 'react';
import { isTauri } from '@tauri-apps/api/core';
import { checkAccess, requestAccess, type AccessResponse } from '../tauri-commands';

let devWarningLogged = false;

type GateState = {
  loading: boolean;
  response: AccessResponse | null;
  error: string | null;
};

export function AccessGate({
  authorizationEpoch,
  onApproved,
}: {
  authorizationEpoch: number;
  onApproved: (observedEpoch: number) => void;
}) {
  const [name, setName] = useState('');
  const [requested, setRequested] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [state, setState] = useState<GateState>({
    loading: true,
    response: null,
    error: null,
  });

  useEffect(() => {
    let disposed = false;

    if (import.meta.env.DEV && __HTR_DEV_VISUAL_CHECK__) {
      if (!devWarningLogged) {
        console.warn('DEV: access check skipped. This marker is unavailable in release builds.');
        devWarningLogged = true;
      }
      onApproved(authorizationEpoch);
    } else if (!isTauri()) {
      setState({
        loading: false,
        response: null,
        error: 'Access approval is available only in the Windows desktop app.',
      });
    } else {
      checkAccess().then((response) => {
        if (disposed) return;
        if (response.authorized) {
          onApproved(authorizationEpoch);
          return;
        }
        setState({ loading: false, response, error: null });
        setRequested(response.status === 'pending');
      }).catch((error: unknown) => {
        if (!disposed) {
          setState({
            loading: false,
            response: null,
            error: error instanceof Error ? error.message : String(error),
          });
        }
      });
    }

    return () => {
      disposed = true;
    };
  }, [authorizationEpoch, onApproved]);

  useEffect(() => {
    if (!requested || state.response?.status !== 'pending' || state.response.authorized) return;
    let disposed = false;
    let timer: number | undefined;
    const poll = async () => {
      try {
        const response = await checkAccess();
        if (disposed) return;
        setState({ loading: false, response, error: null });
        if (response.authorized) {
          onApproved(authorizationEpoch);
          return;
        }
        if (response.status !== 'pending') return;
      } catch (error) {
        if (!disposed) {
          setState((current) => ({
            ...current,
            error: error instanceof Error ? error.message : String(error),
          }));
        }
      }
      schedule();
    };
    const pause = () => {
      if (timer !== undefined) {
        window.clearTimeout(timer);
        timer = undefined;
      }
    };
    const schedule = () => {
      pause();
      if (!disposed && !document.hidden && document.hasFocus()) {
        timer = window.setTimeout(() => void poll(), 7000);
      }
    };
    const onVisibility = () => schedule();
    schedule();
    document.addEventListener('visibilitychange', onVisibility);
    window.addEventListener('focus', schedule);
    window.addEventListener('blur', pause);
    return () => {
      disposed = true;
      pause();
      document.removeEventListener('visibilitychange', onVisibility);
      window.removeEventListener('focus', schedule);
      window.removeEventListener('blur', pause);
    };
  }, [requested, state.response?.status, state.response?.authorized, authorizationEpoch, onApproved]);

  async function submitRequest(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setSubmitting(true);
    setState((current) => ({ ...current, error: null }));
    try {
      const response = await requestAccess(name);
      setState({ loading: false, response, error: null });
      setRequested(response.status === 'pending');
      if (response.authorized) onApproved(authorizationEpoch);
    } catch (error) {
      setState((current) => ({
        ...current,
        error: error instanceof Error ? error.message : String(error),
      }));
    } finally {
      setSubmitting(false);
    }
  }

  const status = state.response?.status;
  const waiting = requested && status === 'pending';
  const blocked = status === 'denied' || status === 'revoked';
  const title = state.loading
    ? 'Checking access'
    : waiting
      ? 'Waiting for approval'
      : blocked
        ? 'Access unavailable'
        : 'Friends-only access';
  const description = state.loading
    ? 'Verifying this device with the access service…'
    : waiting
      ? 'Your request is saved. This screen will update automatically when the launcher owner approves this device.'
      : status === 'denied'
        ? 'This device request was denied. Contact the launcher owner if you think this was a mistake.'
        : status === 'revoked'
          ? 'Access for this device has been revoked. Contact the launcher owner to request access again.'
          : status === 'expired'
            ? 'Your saved access token has expired. Connect to the access service and request a new approval.'
            : 'Ask the launcher owner to approve your device before continuing.';

  return (
    <main className="access-gate">
      <section className="access-card" aria-labelledby="access-title">
        <div className="access-mark" aria-hidden="true">HTR</div>
        <p className="access-eyebrow">.gg/htrdx</p>
        <h1 id="access-title">{title}</h1>
        <p className="access-description">{description}</p>

        {state.error && <p className="access-error" role="alert">{state.error}</p>}

        {!state.loading && !waiting && !blocked && (
          <form className="access-form" onSubmit={submitRequest}>
            <label htmlFor="access-name">Your name</label>
            <input
              id="access-name"
              name="name"
              autoComplete="name"
              maxLength={40}
              required
              value={name}
              onChange={(event) => setName(event.target.value)}
              placeholder="How your friends know you"
            />
            <button type="submit" disabled={submitting || !name.trim()}>
              {submitting ? 'Sending request…' : 'Request access'}
            </button>
          </form>
        )}

        {waiting && (
          <div className="access-waiting" role="status">
            <span className="access-spinner" aria-hidden="true" />
            <span>Checking again automatically…</span>
          </div>
        )}
      </section>
    </main>
  );
}
