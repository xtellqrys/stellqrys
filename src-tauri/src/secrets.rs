// [ADDED] Store Microsoft refresh tokens in Windows Credential Manager rather than frontend storage.
#[cfg(windows)]
const SERVICE: &str = "com.tan.launcher";

#[cfg(windows)]
pub fn ensure_available() -> Result<(), String> {
    Ok(())
}

#[cfg(windows)]
pub fn store_refresh_token(account_id: &str, token: &str) -> Result<(), String> {
    let entry = keyring::Entry::new(SERVICE, account_id)
        .map_err(|_| "Could not access Windows Credential Manager.".to_string())?;
    entry
        .set_password(token)
        .map_err(|_| "Could not securely store the Microsoft refresh token.".to_string())
}

#[cfg(windows)]
pub fn remove_legacy_media_credential() -> Result<(), String> {
    let entry = keyring::Entry::new(SERVICE, "spotify-refresh-token")
        .map_err(|_| "Could not access Windows Credential Manager.".to_string())?;
    match entry.delete_credential() {
        Ok(()) | Err(keyring::Error::NoEntry) => Ok(()),
        Err(_) => Err(
            "Could not remove an obsolete media credential from Windows Credential Manager.".into(),
        ),
    }
}

#[cfg(not(windows))]
pub fn ensure_available() -> Result<(), String> {
    Err("Microsoft sign-in requires a supported operating-system credential store; this build currently enables Windows Credential Manager only.".into())
}

#[cfg(windows)]
pub fn refresh_token(account_id: &str) -> Result<Option<String>, String> {
    let entry = keyring::Entry::new(SERVICE, account_id)
        .map_err(|_| "Could not access Windows Credential Manager.".to_string())?;
    match entry.get_password() {
        Ok(token) => Ok(Some(token)),
        Err(keyring::Error::NoEntry) => Ok(None),
        Err(_) => Err(
            "Could not read the Microsoft refresh token from Windows Credential Manager.".into(),
        ),
    }
}

#[cfg(not(windows))]
pub fn store_refresh_token(_account_id: &str, _token: &str) -> Result<(), String> {
    Err("Secure Microsoft token storage is currently implemented only for Windows Credential Manager.".into())
}

#[cfg(not(windows))]
pub fn refresh_token(_account_id: &str) -> Result<Option<String>, String> {
    Ok(None)
}

#[cfg(not(windows))]
pub fn remove_legacy_media_credential() -> Result<(), String> {
    Ok(())
}
