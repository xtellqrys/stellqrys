import { useEffect, useState } from 'react';
import { useAppStore, useAccountStore } from '../stores/appStore';
import { openExternal, refreshAccount, selectFile, showMessage, uploadMinecraftSkin } from '../tauri-commands';
import { AnchoredSelect } from '../components/AnchoredSelect';
import { MinecraftSkinHead } from '../components/MinecraftSkinHead';
import { getMinecraftTextureProfile, refreshMinecraftSkinHead } from '../lib/minecraftSkin';

const MINECRAFT_SKIN_PAGE = 'https://www.minecraft.net/msaprofile/mygames/editskin';

interface AccountSkin {
  capeUrl?: string;
}

export function SkinsScreen() {
  const { accounts, activeAccountId, setActiveAccount, updateAccount } = useAccountStore();
  const { addLog, requestAddAccountDialog, setActiveTab } = useAppStore();
  const account = accounts.find((candidate) => candidate.id === activeAccountId);
  const [accountSkin, setAccountSkin] = useState<AccountSkin>();
  const [skinVariant, setSkinVariant] = useState<'classic' | 'slim'>('classic');
  const [isUploadingSkin, setIsUploadingSkin] = useState(false);
  const [isRefreshingSkinHead, setIsRefreshingSkinHead] = useState(false);
  const [uploadMessage, setUploadMessage] = useState('');
  const [uploadError, setUploadError] = useState('');
  const [skinRefreshKey, setSkinRefreshKey] = useState(0);
  const capes = account?.profile?.capes ?? [];
  const selectedUuid = account?.uuid?.replace(/-/g, '');

  useEffect(() => {
    let cancelled = false;
    setAccountSkin(undefined);
    if (!selectedUuid || !/^[0-9a-f]{32}$/i.test(selectedUuid)) return;

    void (async () => {
      try {
        const textures = await getMinecraftTextureProfile(selectedUuid, skinRefreshKey > 0);
        const skin: AccountSkin = { capeUrl: textures.capeUrl };
        if (!cancelled) setAccountSkin(skin);
      } catch (error) {
        if (!cancelled) {
          const message = error instanceof Error ? error.message : String(error);
          addLog({ level: 'warn', message: 'Could not load the account skin; showing the default skin', context: { error: message } });
        }
      }
    })();

    return () => { cancelled = true; };
  }, [addLog, selectedUuid, skinRefreshKey]);

  const handleRefreshSkinHead = async () => {
    if (!account?.uuid) return;
    setIsRefreshingSkinHead(true);
    setUploadMessage('');
    setUploadError('');
    try {
      const head = await refreshMinecraftSkinHead(account.uuid, account.profile?.skins[0]?.url);
      if (!head) throw new Error('No skin texture was returned for this account.');
      setSkinRefreshKey((key) => key + 1);
      setUploadMessage('Account skin head refreshed.');
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setUploadError(message);
      addLog({ level: 'warn', message: 'Could not refresh the account skin head', context: { error: message } });
    } finally {
      setIsRefreshingSkinHead(false);
    }
  };

  const handleUploadSkin = async () => {
    if (!account || account.type !== 'microsoft') return;
    setIsUploadingSkin(true);
    setUploadMessage('');
    setUploadError('');
    try {
      const filePath = await selectFile({
        title: 'Choose a Minecraft skin PNG',
        filters: [{ name: 'PNG image', extensions: ['png'] }],
      });
      if (!filePath) return;

      const refreshedAccount = await refreshAccount(account);
      updateAccount(account.id, refreshedAccount);
      if (!refreshedAccount.accessToken) {
        throw new Error('The account did not return a Minecraft access token. Sign in again.');
      }
      await uploadMinecraftSkin(refreshedAccount.accessToken, filePath, skinVariant);
      if (account.uuid) {
        void refreshMinecraftSkinHead(account.uuid, refreshedAccount.profile?.skins[0]?.url)
          .catch((error: unknown) => addLog({
            level: 'warn',
            message: 'Could not refresh the uploaded skin head',
            context: { error: error instanceof Error ? error.message : String(error) },
          }));
      }
      setSkinRefreshKey((key) => key + 1);
      setUploadMessage('Skin uploaded to your Minecraft account.');
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      setUploadError(message);
      addLog({ level: 'error', message: 'Could not upload the Minecraft skin', context: { error: message } });
    } finally {
      setIsUploadingSkin(false);
    }
  };

  const handleOpenSkinPage = async () => {
    try {
      await openExternal(MINECRAFT_SKIN_PAGE);
    } catch (error) {
      const message = error instanceof Error ? error.message : String(error);
      addLog({ level: 'error', message: 'Could not open Minecraft skin management', context: { error: message } });
      await showMessage({ title: 'Could Not Open Skin Management', message, kind: 'error' });
    }
  };

  return (
    <div className="mx-auto max-w-5xl space-y-6 animate-in">
      <header className="flex flex-wrap items-end justify-between gap-4 border-b border-border pb-5">
        <div>
          <h1 className="text-heading font-semibold">Skins</h1>
          <p className="mt-1 text-caption text-text-muted">Manage the skin and capes for your selected Minecraft account.</p>
        </div>
        {accounts.length > 0 && (
          <label className="w-full max-w-sm space-y-2">
            <span className="label">Minecraft account</span>
            <AnchoredSelect
              id="skins-account"
              label="Minecraft account"
              value={activeAccountId ?? ''}
              onChange={setActiveAccount}
              options={accounts.map((candidate) => ({
                value: candidate.id,
                label: candidate.username,
                ariaLabel: `${candidate.username} · ${candidate.type} account`,
                icon: <MinecraftSkinHead account={candidate} size={24} />,
              }))}
            />
          </label>
        )}
      </header>

      <div className="grid gap-6">
        <section className="card space-y-5 p-5">
          <div>
            <h2 className="text-title font-semibold">Manage your Minecraft skin</h2>
            <p className="mt-2 text-caption text-text-muted">
              Upload a PNG skin to the selected Microsoft account through Minecraft’s official profile service.
            </p>
          </div>
          {accounts.length === 0 && (
            <button
              type="button"
              onClick={() => {
                requestAddAccountDialog();
                setActiveTab('accounts');
              }}
              className="btn-secondary w-fit"
            >
              Add account
            </button>
          )}
          <div className="flex flex-wrap gap-2">
            <button type="button" onClick={() => void handleOpenSkinPage()} className="btn-primary w-fit">
              Open official skin settings
            </button>
            {account?.uuid && account.type !== 'offline' && (
              <button
                type="button"
                onClick={() => void handleRefreshSkinHead()}
                className="btn-secondary w-fit"
                disabled={isRefreshingSkinHead}
              >
                {isRefreshingSkinHead ? 'Refreshing skin…' : 'Refresh account skin'}
              </button>
            )}
          </div>

          {account?.type === 'microsoft' ? (
            <div className="space-y-3 border-t border-border pt-4">
              <label className="block max-w-xs space-y-2">
                <span className="label">Skin model</span>
                <AnchoredSelect
                  id="skin-upload-model"
                  label="Skin model"
                  value={skinVariant}
                  onChange={(value) => {
                    if (value === 'classic' || value === 'slim') setSkinVariant(value);
                  }}
                  options={[
                    { value: 'classic', label: 'Classic (Steve)' },
                    { value: 'slim', label: 'Slim (Alex)' },
                  ]}
                  disabled={isUploadingSkin}
                />
              </label>
              <button
                type="button"
                onClick={() => void handleUploadSkin()}
                className="btn-secondary"
                disabled={isUploadingSkin}
              >
                {isUploadingSkin ? 'Uploading skin…' : 'Upload skin PNG'}
              </button>
              <p className="text-caption text-text-subtle">
                Use a 64×64 PNG skin (legacy 64×32 skins are also supported; maximum file size 1 MiB).
              </p>
              {uploadMessage && <p role="status" className="text-caption text-success">{uploadMessage}</p>}
              {uploadError && <p role="alert" className="text-caption text-danger">{uploadError}</p>}
            </div>
          ) : (
            <p className="border-t border-border pt-4 text-caption text-text-muted">
              Select a signed-in Microsoft Minecraft account to upload a skin.
            </p>
          )}

          <div className="border-t border-border pt-4">
            <h3 className="font-medium">Capes</h3>
            {!account ? (
              <p className="mt-2 text-caption text-text-muted">Select an account to see its available capes.</p>
            ) : capes.length || accountSkin?.capeUrl ? (
              <ul className="mt-3 space-y-2">
                {accountSkin?.capeUrl && (
                  <li className="flex items-center gap-3 rounded-md border border-primary/40 bg-primary/5 p-3">
                    <img src={accountSkin.capeUrl} alt="" className="h-10 w-10 rounded object-cover" />
                    <span className="font-medium">Equipped cape</span>
                  </li>
                )}
                {capes.map((cape) => (
                  <li key={`${cape.alias}:${cape.url}`} className="rounded-md border border-border bg-surface p-3">
                    <span className="font-medium">{cape.alias}</span>
                    <span className="ml-2 text-caption text-text-subtle">Available on this account</span>
                  </li>
                ))}
              </ul>
            ) : (
              <p className="mt-2 text-caption text-text-muted">
                {account.type === 'offline' ? 'Offline accounts do not have online capes.' : 'No capes were returned for this account.'}
              </p>
            )}
          </div>
        </section>
      </div>
    </div>
  );
}
