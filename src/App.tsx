import { useCallback, useEffect, useRef, useState } from 'react';
import { listen } from '@tauri-apps/api/event';
import { isTauri } from '@tauri-apps/api/core';
import { AccessGate } from './components/AccessGate';
import { ErrorBoundary } from './components/ErrorBoundary';
import { AppShell } from './components/AppShell';

export default function App() {
  const [approved, setApproved] = useState(false);
  const [authorizationEpoch, setAuthorizationEpoch] = useState(0);
  const authorizationEpochRef = useRef(0);
  const markApproved = useCallback((observedEpoch: number) => {
    if (observedEpoch === authorizationEpochRef.current) setApproved(true);
  }, []);

  useEffect(() => {
    if (!isTauri()) return;
    let disposed = false;
    let unlisten: (() => void) | undefined;
    listen<string>('access-revoked', () => {
      authorizationEpochRef.current += 1;
      setAuthorizationEpoch(authorizationEpochRef.current);
      setApproved(false);
    })
      .then((stopListening) => {
        if (disposed) stopListening();
        else unlisten = stopListening;
      })
      .catch((error: unknown) => {
        console.error('Could not listen for access changes:', error);
      });
    return () => {
      disposed = true;
      unlisten?.();
    };
  }, []);

  return (
    <ErrorBoundary>
      {approved ? (
        <>
          {import.meta.env.DEV && __HTR_DEV_VISUAL_CHECK__ && (
            <div className="dev-access-banner" role="status">DEV: access check skipped</div>
          )}
          <AppShell />
        </>
      ) : (
        <AccessGate
          authorizationEpoch={authorizationEpoch}
          onApproved={markApproved}
        />
      )}
    </ErrorBoundary>
  );
}