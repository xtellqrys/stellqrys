use base64::{engine::general_purpose::URL_SAFE_NO_PAD, Engine};
use ed25519_dalek::{Signature, Verifier, VerifyingKey};
use reqwest::{blocking::Client, StatusCode};
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::{
    fs,
    path::PathBuf,
    time::{Duration, SystemTime, UNIX_EPOCH},
};
use tauri::{AppHandle, Emitter, Manager};

const ACCESS_API_BASE_URL: &str = "https://htr-launcher-access.htrlauncher.workers.dev";
const MACHINE_ID_SALT: &str = "com.tan.launcher:friendly-access-v1";
const ACCESS_PUBLIC_KEY_HEX: &str =
    "dbeff9602290b621dfcdf7c196a02299300be1a223b20b985dbd2076fa64048c";
const TOKEN_FILE_NAME: &str = "access-token.json";
const TEN_DAYS_SECONDS: u64 = 10 * 24 * 60 * 60;

#[derive(Clone, Debug, Deserialize, Serialize)]
#[serde(deny_unknown_fields)]
pub struct TokenPayload {
    pub machine_id: String,
    pub issued_at: u64,
    pub expires_at: u64,
}

#[derive(Clone, Debug, Deserialize, Serialize)]
#[serde(deny_unknown_fields)]
pub struct SignedToken {
    pub payload: TokenPayload,
    pub signature: String,
}

#[derive(Clone, Debug, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct AccessResponse {
    pub status: String,
    pub authorized: bool,
}

#[derive(Deserialize)]
struct StatusResponse {
    status: String,
    token: Option<SignedToken>,
}

fn token_path(app: &AppHandle) -> Result<PathBuf, String> {
    app.path()
        .app_data_dir()
        .map(|path| path.join(TOKEN_FILE_NAME))
        .map_err(|error| format!("Could not find the app data directory: {error}"))
}

fn remove_token(app: &AppHandle) -> Result<(), String> {
    let path = token_path(app)?;
    match fs::remove_file(path) {
        Ok(()) => Ok(()),
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => Ok(()),
        Err(error) => Err(format!("Could not remove the saved access token: {error}")),
    }
}

fn public_key() -> Result<VerifyingKey, String> {
    if ACCESS_PUBLIC_KEY_HEX.len() != 64 {
        return Err(
            "The app's access public key is not configured. Paste the generated public key into src-tauri/src/access.rs and rebuild."
                .into(),
        );
    }
    let mut bytes = [0u8; 32];
    for (index, byte) in bytes.iter_mut().enumerate() {
        let start = index * 2;
        *byte = u8::from_str_radix(&ACCESS_PUBLIC_KEY_HEX[start..start + 2], 16)
            .map_err(|_| "The app's access public key is not valid hexadecimal.".to_string())?;
    }
    VerifyingKey::from_bytes(&bytes)
        .map_err(|_| "The app's access public key is invalid.".to_string())
}

fn verify_token(token: &SignedToken, machine_id: &str, now: u64) -> Result<bool, String> {
    let verifying_key = public_key()?;
    verify_token_with_key(token, machine_id, now, &verifying_key)
}

fn verify_token_with_key(
    token: &SignedToken,
    machine_id: &str,
    now: u64,
    verifying_key: &VerifyingKey,
) -> Result<bool, String> {
    if token.payload.machine_id != machine_id
        || token.payload.issued_at > now.saturating_add(60)
        || token.payload.expires_at <= now
        || token.payload.expires_at <= token.payload.issued_at
        || token.payload.expires_at - token.payload.issued_at > TEN_DAYS_SECONDS
    {
        return Ok(false);
    }
    let Ok(signature_bytes) = URL_SAFE_NO_PAD.decode(&token.signature) else {
        return Ok(false);
    };
    let Ok(signature) = Signature::from_slice(&signature_bytes) else {
        return Ok(false);
    };
    let payload = serde_json::to_vec(&token.payload)
        .map_err(|error| format!("Could not verify the access token payload: {error}"))?;
    Ok(verifying_key.verify(&payload, &signature).is_ok())
}

fn current_time() -> Result<u64, String> {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|duration| duration.as_secs())
        .map_err(|error| format!("System clock is before the Unix epoch: {error}"))
}

pub fn machine_id() -> Result<String, String> {
    #[cfg(windows)]
    let machine_guid = {
        use winreg::{enums::HKEY_LOCAL_MACHINE, RegKey};
        RegKey::predef(HKEY_LOCAL_MACHINE)
            .open_subkey("SOFTWARE\\Microsoft\\Cryptography")
            .and_then(|key| key.get_value::<String, _>("MachineGuid"))
            .map_err(|error| format!("Could not read the Windows MachineGuid: {error}"))?
    };

    #[cfg(not(windows))]
    return Err("Friends-only access is currently supported on Windows only.".into());

    #[cfg(windows)]
    {
        let mut hasher = Sha256::new();
        hasher.update(machine_guid.trim().as_bytes());
        hasher.update(MACHINE_ID_SALT.as_bytes());
        Ok(hasher
            .finalize()
            .iter()
            .map(|byte| format!("{byte:02x}"))
            .collect())
    }
}

fn read_valid_token(app: &AppHandle, id: &str) -> Result<Option<SignedToken>, String> {
    let path = token_path(app)?;
    let contents = match fs::read(&path) {
        Ok(contents) => contents,
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => return Ok(None),
        Err(error) => return Err(format!("Could not read the saved access token: {error}")),
    };
    let token = match serde_json::from_slice::<SignedToken>(&contents) {
        Ok(token) => token,
        Err(_) => {
            remove_token(app)?;
            return Ok(None);
        }
    };
    if !verify_token(&token, id, current_time()?)? {
        remove_token(app)?;
        return Ok(None);
    }
    Ok(Some(token))
}

fn store_token(app: &AppHandle, token: &SignedToken, id: &str) -> Result<(), String> {
    if !verify_token(token, id, current_time()?)? {
        return Err("The server returned an invalid or expired access token.".into());
    }
    let path = token_path(app)?;
    let parent = path
        .parent()
        .ok_or_else(|| "The app data directory is unavailable.".to_string())?;
    fs::create_dir_all(parent)
        .map_err(|error| format!("Could not create the app data directory: {error}"))?;
    let contents = serde_json::to_vec(token)
        .map_err(|error| format!("Could not serialize the access token: {error}"))?;
    fs::write(path, contents).map_err(|error| format!("Could not save the access token: {error}"))
}

fn http_client() -> Result<Client, String> {
    Client::builder()
        .timeout(Duration::from_secs(5))
        .build()
        .map_err(|error| format!("Could not initialize access verification: {error}"))
}

fn decode_status_response(status_code: StatusCode, body: &[u8]) -> Result<StatusResponse, String> {
    if !status_code.is_success() && status_code != StatusCode::NOT_FOUND {
        let value = serde_json::from_slice::<serde_json::Value>(body).ok();
        let detail = value
            .as_ref()
            .and_then(|value| value.get("error"))
            .and_then(serde_json::Value::as_str)
            .unwrap_or("request failed");
        return Err(format!(
            "The access server returned HTTP {}: {detail}.",
            status_code.as_u16(),
        ));
    }
    serde_json::from_slice(body).map_err(|error| {
        format!(
            "The access server returned an invalid response (HTTP {}): {error}",
            status_code.as_u16(),
        )
    })
}

fn response_status(response: reqwest::blocking::Response) -> Result<StatusResponse, String> {
    let status_code = response.status();
    let body = response
        .bytes()
        .map_err(|error| format!("Could not read the access server response: {error}"))?;
    decode_status_response(status_code, &body)
}

fn remote_status(id: &str) -> Result<StatusResponse, String> {
    let client = http_client()?;
    let response = client
        .get(format!("{ACCESS_API_BASE_URL}/api/status"))
        .query(&[("machine_id", id)])
        .send()
        .map_err(|error| format!("Could not contact the access server: {error}"))?;
    response_status(response)
}

fn save_approved_token(
    app: &AppHandle,
    id: &str,
    response: StatusResponse,
) -> Result<AccessResponse, String> {
    if response.status != "approved" {
        remove_token(app)?;
        return Ok(AccessResponse {
            status: response.status,
            authorized: false,
        });
    }
    let token = response.token.ok_or_else(|| {
        "The access server approved this device but did not return a token.".to_string()
    })?;
    store_token(app, &token, id)?;
    Ok(AccessResponse {
        status: "approved".into(),
        authorized: true,
    })
}

fn refresh_from_server(app: &AppHandle, id: &str) -> Result<AccessResponse, String> {
    save_approved_token(app, id, remote_status(id)?)
}

fn start_background_refresh(app: AppHandle, id: String) {
    use std::sync::OnceLock;
    static REFRESH_STARTED: OnceLock<std::sync::atomic::AtomicBool> = OnceLock::new();
    let started = REFRESH_STARTED.get_or_init(|| std::sync::atomic::AtomicBool::new(false));
    if started.swap(true, std::sync::atomic::Ordering::SeqCst) {
        return;
    }
    std::thread::spawn(move || loop {
        match refresh_from_server(&app, &id) {
            Ok(response) if !response.authorized => {
                if let Err(error) = app.emit("access-revoked", response.status) {
                    eprintln!("Could not notify the UI that access changed: {error}");
                }
                started.store(false, std::sync::atomic::Ordering::SeqCst);
                return;
            }
            Ok(_) => {}
            Err(error) => {
                eprintln!("Could not refresh the access token: {error}");
                match read_valid_token(&app, &id) {
                    Ok(Some(_)) => {}
                    Ok(None) => {
                        if let Err(error) = app.emit("access-revoked", "expired") {
                            eprintln!("Could not notify the UI that access expired: {error}");
                        }
                        started.store(false, std::sync::atomic::Ordering::SeqCst);
                        return;
                    }
                    Err(error) => {
                        eprintln!("Could not validate the saved access token: {error}");
                    }
                }
            }
        }
        std::thread::sleep(Duration::from_secs(5 * 60));
    });
}

pub fn check_access(app: &AppHandle) -> Result<AccessResponse, String> {
    let id = machine_id()?;
    if read_valid_token(app, &id)?.is_some() {
        start_background_refresh(app.clone(), id);
        return Ok(AccessResponse {
            status: "approved".into(),
            authorized: true,
        });
    }
    let response = refresh_from_server(app, &id)?;
    if response.authorized {
        start_background_refresh(app.clone(), id);
    }
    Ok(response)
}

pub fn request_access(app: &AppHandle, name: String) -> Result<AccessResponse, String> {
    let name = name.trim();
    if name.is_empty() || name.encode_utf16().count() > 40 || name.chars().any(char::is_control) {
        return Err("Enter a name between 1 and 40 characters.".into());
    }
    let id = machine_id()?;
    let client = http_client()?;
    let response = client
        .post(format!("{ACCESS_API_BASE_URL}/api/request"))
        .json(&serde_json::json!({ "machine_id": id, "name": name }))
        .send()
        .map_err(|error| format!("Could not contact the access server: {error}"))?;
    let status = response_status(response)?;
    if status.status == "approved" {
        let result = save_approved_token(app, &id, remote_status(&id)?)?;
        if result.authorized {
            start_background_refresh(app.clone(), id);
        }
        Ok(result)
    } else {
        Ok(AccessResponse {
            status: status.status,
            authorized: false,
        })
    }
}

pub fn require_access(app: &AppHandle) -> Result<(), String> {
    let id = machine_id()?;
    if read_valid_token(app, &id)?.is_some() {
        Ok(())
    } else {
        Err("This device is not approved to use HTR Launcher.".into())
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use ed25519_dalek::{Signer, SigningKey};

    fn signed_token(payload: TokenPayload, signing_key: &SigningKey) -> SignedToken {
        let message = serde_json::to_vec(&payload).unwrap();
        SignedToken {
            payload,
            signature: URL_SAFE_NO_PAD.encode(signing_key.sign(&message).to_bytes()),
        }
    }

    #[test]
    fn reports_http_errors_without_decoding_them_as_success_responses() {
        let error = decode_status_response(
            StatusCode::BAD_GATEWAY,
            b"<html>upstream unavailable</html>",
        )
        .err()
        .expect("an HTTP error should be returned");
        assert_eq!(
            error,
            "The access server returned HTTP 502: request failed."
        );
    }

    #[test]
    fn accepts_json_not_found_status_and_describes_invalid_json() {
        let response =
            decode_status_response(StatusCode::NOT_FOUND, br#"{"status":"not_found"}"#).unwrap();
        assert_eq!(response.status, "not_found");

        let error = decode_status_response(StatusCode::OK, b"not-json")
            .err()
            .expect("malformed JSON should be returned as an error");
        assert!(error.starts_with("The access server returned an invalid response (HTTP 200):"));
    }

    #[test]
    fn verifies_signature_machine_and_expiration() {
        let signing_key = SigningKey::from_bytes(&[7; 32]);
        let token = signed_token(
            TokenPayload {
                machine_id: "a".repeat(64),
                issued_at: 100,
                expires_at: 100 + TEN_DAYS_SECONDS,
            },
            &signing_key,
        );
        assert!(
            verify_token_with_key(&token, &"a".repeat(64), 101, &signing_key.verifying_key(),)
                .unwrap()
        );
        assert!(
            !verify_token_with_key(&token, &"b".repeat(64), 101, &signing_key.verifying_key(),)
                .unwrap()
        );
        assert!(!verify_token_with_key(
            &token,
            &"a".repeat(64),
            100 + TEN_DAYS_SECONDS,
            &signing_key.verifying_key(),
        )
        .unwrap());
    }

    #[test]
    fn rejects_tampered_payload_and_overlong_tokens() {
        let signing_key = SigningKey::from_bytes(&[9; 32]);
        let mut token = signed_token(
            TokenPayload {
                machine_id: "c".repeat(64),
                issued_at: 100,
                expires_at: 101,
            },
            &signing_key,
        );
        token.payload.expires_at = 102;
        assert!(
            !verify_token_with_key(&token, &"c".repeat(64), 100, &signing_key.verifying_key(),)
                .unwrap()
        );

        let too_long = signed_token(
            TokenPayload {
                machine_id: "c".repeat(64),
                issued_at: 100,
                expires_at: 101 + TEN_DAYS_SECONDS,
            },
            &signing_key,
        );
        assert!(!verify_token_with_key(
            &too_long,
            &"c".repeat(64),
            100,
            &signing_key.verifying_key(),
        )
        .unwrap());
    }
}
