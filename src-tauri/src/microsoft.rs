// [ADDED] Authenticate Microsoft accounts with PKCE, Xbox Live, XSTS, and Minecraft Services.
use crate::{secrets, Account};
use base64::{engine::general_purpose::URL_SAFE_NO_PAD, Engine};
use reqwest::{
    blocking::{Client, Response},
    redirect::Policy,
    StatusCode, Url,
};
use serde::{de::DeserializeOwned, Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::{
    io::{Read, Write},
    net::{TcpListener, TcpStream},
    time::{Duration, Instant, SystemTime, UNIX_EPOCH},
};

const OAUTH_BASE: &str = "https://login.microsoftonline.com/consumers/oauth2/v2.0";
const OAUTH_SCOPE: &str = "XboxLive.signin offline_access";
const AUTH_TIMEOUT: Duration = Duration::from_secs(180);
// [CHANGED] The public client ID is safe to ship; this lets other users sign in without local setup.
const DEFAULT_CLIENT_ID: &str = "d441e00e-61a7-4ad6-b415-be5f2b4b6be2";

#[derive(Deserialize)]
struct OAuthTokens {
    access_token: String,
    #[serde(default)]
    refresh_token: Option<String>,
}

#[derive(Serialize)]
#[serde(rename_all = "PascalCase")]
struct XboxUserProperties {
    auth_method: &'static str,
    site_name: &'static str,
    rps_ticket: String,
}

#[derive(Serialize)]
#[serde(rename_all = "PascalCase")]
struct XboxUserRequest {
    properties: XboxUserProperties,
    relying_party: &'static str,
    token_type: &'static str,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct XboxTokenResponse {
    token: String,
}

#[derive(Deserialize)]
struct DisplayClaims {
    xui: Vec<XuiClaim>,
}

#[derive(Deserialize)]
struct XuiClaim {
    uhs: String,
    #[serde(default)]
    xid: Option<String>,
}

#[derive(Serialize)]
#[serde(rename_all = "PascalCase")]
struct XstsProperties<'a> {
    sandbox_id: &'static str,
    user_tokens: [&'a str; 1],
}

#[derive(Serialize)]
#[serde(rename_all = "PascalCase")]
struct XstsRequest<'a> {
    properties: XstsProperties<'a>,
    relying_party: &'static str,
    token_type: &'static str,
}

#[derive(Deserialize)]
#[serde(rename_all = "PascalCase")]
struct XstsResponse {
    token: String,
    display_claims: DisplayClaims,
}

#[derive(Serialize)]
#[serde(rename_all = "camelCase")]
struct MinecraftLoginRequest {
    identity_token: String,
}

#[derive(Deserialize)]
struct MinecraftTokens {
    access_token: String,
    expires_in: u64,
}

#[derive(Deserialize)]
struct Entitlements {
    #[serde(default)]
    items: Vec<Entitlement>,
}

#[derive(Deserialize)]
struct Entitlement {
    name: String,
}

#[derive(Deserialize)]
struct MinecraftProfile {
    id: String,
    name: String,
    #[serde(default)]
    skins: Vec<ProfileSkin>,
    #[serde(default)]
    capes: Vec<ProfileCape>,
}

#[derive(Deserialize)]
struct ProfileSkin {
    url: String,
    variant: String,
}

#[derive(Deserialize)]
struct ProfileCape {
    url: String,
    alias: String,
}

struct LoopbackCode {
    code: String,
    verifier: String,
    redirect_uri: String,
}

pub fn authenticate() -> Result<Account, String> {
    secrets::ensure_available()?;
    let client_id = client_id()?;
    let client = http_client()?;
    let callback = receive_authorization_code(&client_id)?;
    let tokens = exchange_authorization_code(&client, &client_id, &callback)?;
    let refresh_token = tokens.refresh_token.as_deref().ok_or_else(|| {
        "Microsoft did not issue a refresh token. Check that offline_access is enabled for the public-client application.".to_string()
    })?;
    let account = account_from_oauth_token(&client, &tokens.access_token, None)?;
    secrets::store_refresh_token(&account.id, refresh_token)?;
    Ok(account)
}

pub fn refresh(account: Account) -> Result<Account, String> {
    secrets::ensure_available()?;
    let profile_id = account.id.strip_prefix("microsoft-").unwrap_or("");
    if uuid::Uuid::parse_str(profile_id).is_err() {
        return Err("Microsoft account identifier is invalid; sign in again.".into());
    }
    let client_id = client_id()?;
    let refresh_token = match account.refresh_token.as_deref() {
        Some(token) if !token.is_empty() => {
            secrets::store_refresh_token(&account.id, token)?;
            token.to_string()
        }
        _ => secrets::refresh_token(&account.id)?.ok_or_else(|| {
            "No Microsoft refresh token is saved in Windows Credential Manager. Sign in again."
                .to_string()
        })?,
    };
    let client = http_client()?;
    let tokens = refresh_oauth_token(&client, &client_id, &refresh_token)?;
    let refreshed = account_from_oauth_token(&client, &tokens.access_token, Some(&account.id))?;
    if let Some(rotated) = tokens.refresh_token.as_deref() {
        secrets::store_refresh_token(&refreshed.id, rotated)?;
    }
    Ok(refreshed)
}

fn client_id() -> Result<String, String> {
    let value = std::env::var("TANLAUNCHER_MICROSOFT_CLIENT_ID")
        .unwrap_or_else(|_| DEFAULT_CLIENT_ID.to_string());
    let value = value.trim();
    if uuid::Uuid::parse_str(value).is_err() {
        return Err(
            "TANLAUNCHER_MICROSOFT_CLIENT_ID must be a valid Microsoft Entra application UUID."
                .into(),
        );
    }
    Ok(value.to_string())
}

fn http_client() -> Result<Client, String> {
    Client::builder()
        .user_agent("HTRLauncher/1.0.13")
        .timeout(Duration::from_secs(30))
        .redirect(Policy::none())
        .build()
        .map_err(|_| "Could not initialize the secure Microsoft sign-in client.".into())
}

fn receive_authorization_code(client_id: &str) -> Result<LoopbackCode, String> {
    let listener = TcpListener::bind(("127.0.0.1", 0)).map_err(|_| {
        "Could not start the local Microsoft sign-in callback listener.".to_string()
    })?;
    listener
        .set_nonblocking(true)
        .map_err(|_| "Could not configure the local Microsoft sign-in callback.".to_string())?;
    let port = listener
        .local_addr()
        .map_err(|_| "Could not determine the Microsoft sign-in callback port.".to_string())?
        .port();
    // [FIXED] Browsers may resolve localhost to either address family on Windows.
    let ipv6_listener = TcpListener::bind(("::1", port)).ok();
    if let Some(listener) = &ipv6_listener {
        listener
            .set_nonblocking(true)
            .map_err(|_| "Could not configure the local Microsoft sign-in callback.".to_string())?;
    }
    let redirect_uri = format!("http://localhost:{port}");

    let verifier = random_url_token()?;
    let challenge = URL_SAFE_NO_PAD.encode(Sha256::digest(verifier.as_bytes()));
    let state = random_url_token()?;
    let mut authorization_url = Url::parse(&format!("{OAUTH_BASE}/authorize"))
        .map_err(|_| "Microsoft authorization endpoint is invalid.".to_string())?;
    authorization_url
        .query_pairs_mut()
        .append_pair("client_id", client_id)
        .append_pair("response_type", "code")
        .append_pair("redirect_uri", &redirect_uri)
        .append_pair("response_mode", "query")
        .append_pair("scope", OAUTH_SCOPE)
        .append_pair("state", &state)
        .append_pair("code_challenge", &challenge)
        .append_pair("code_challenge_method", "S256")
        .append_pair("prompt", "select_account");
    open::that(authorization_url.as_str())
        .map_err(|_| "Could not open the system browser for Microsoft sign-in.".to_string())?;

    let deadline = Instant::now() + AUTH_TIMEOUT;
    while Instant::now() < deadline {
        match accept_loopback(&listener, ipv6_listener.as_ref())? {
            Some(mut stream) => {
                let Some(request) = read_loopback_request(&mut stream) else {
                    continue;
                };
                let Some((host, target)) = request_target(&request) else {
                    write_callback_response(&mut stream, false);
                    continue;
                };
                if host != format!("localhost:{port}")
                    && host != format!("127.0.0.1:{port}")
                    && host != format!("[::1]:{port}")
                {
                    write_callback_response(&mut stream, false);
                    continue;
                }
                let Ok(callback_url) = Url::parse(&format!("http://localhost{target}")) else {
                    write_callback_response(&mut stream, false);
                    continue;
                };
                if callback_url.path() != "/" {
                    write_callback_response(&mut stream, false);
                    continue;
                }
                let pairs: Vec<(String, String)> = callback_url
                    .query_pairs()
                    .map(|(key, value)| (key.into_owned(), value.into_owned()))
                    .collect();
                let returned_state = single_query_value(&pairs, "state");
                if !returned_state.is_some_and(|value| constant_time_eq(value, &state)) {
                    write_callback_response(&mut stream, false);
                    continue;
                }
                if let Some(error) = single_query_value(&pairs, "error") {
                    write_callback_response(&mut stream, true);
                    return Err(match error {
                        "access_denied" => "Microsoft sign-in was cancelled.".into(),
                        "unauthorized_client" => "Microsoft rejected the public-client application configuration. Check its supported account types and localhost redirect URI.".into(),
                        "invalid_request" => "Microsoft rejected the authorization request. Check the public-client and PKCE settings.".into(),
                        _ => "Microsoft authorization failed. Verify the app registration and try again.".into(),
                    });
                }
                let code = single_query_value(&pairs, "code")
                    .filter(|value| !value.is_empty())
                    .ok_or_else(|| {
                        "Microsoft authorization callback did not contain a code.".to_string()
                    })?;
                write_callback_response(&mut stream, true);
                return Ok(LoopbackCode {
                    code: code.to_string(),
                    verifier,
                    redirect_uri,
                });
            }
            None => {
                std::thread::sleep(Duration::from_millis(100));
            }
        }
    }
    Err("Microsoft sign-in timed out. Start sign-in again and complete it in the browser.".into())
}

fn accept_loopback(
    ipv4: &TcpListener,
    ipv6: Option<&TcpListener>,
) -> Result<Option<TcpStream>, String> {
    match ipv4.accept() {
        Ok((stream, _)) => return Ok(Some(stream)),
        Err(error) if error.kind() == std::io::ErrorKind::WouldBlock => {}
        Err(_) => return Err("The local Microsoft sign-in callback failed.".into()),
    }
    if let Some(listener) = ipv6 {
        match listener.accept() {
            Ok((stream, _)) => return Ok(Some(stream)),
            Err(error) if error.kind() == std::io::ErrorKind::WouldBlock => {}
            Err(_) => return Err("The local Microsoft sign-in callback failed.".into()),
        }
    }
    Ok(None)
}

fn random_url_token() -> Result<String, String> {
    let mut random = [0u8; 32];
    getrandom::fill(&mut random)
        .map_err(|_| "Could not generate secure OAuth state.".to_string())?;
    Ok(URL_SAFE_NO_PAD.encode(random))
}

fn read_loopback_request(stream: &mut TcpStream) -> Option<String> {
    let _ = stream.set_read_timeout(Some(Duration::from_secs(2)));
    let mut bytes = Vec::new();
    let mut buffer = [0u8; 2048];
    while bytes.len() < 16 * 1024 {
        let count = stream.read(&mut buffer).ok()?;
        if count == 0 {
            break;
        }
        bytes.extend_from_slice(&buffer[..count]);
        if bytes.windows(4).any(|window| window == b"\r\n\r\n") {
            break;
        }
    }
    String::from_utf8(bytes).ok()
}

fn request_target(request: &str) -> Option<(&str, &str)> {
    let mut lines = request.split("\r\n");
    let mut request_line = lines.next()?.split_whitespace();
    if request_line.next()? != "GET" {
        return None;
    }
    let target = request_line.next()?;
    if request_line.next()?.starts_with("HTTP/") {
        let host = lines.find_map(|line| {
            let (name, value) = line.split_once(':')?;
            name.eq_ignore_ascii_case("host").then_some(value.trim())
        })?;
        Some((host, target))
    } else {
        None
    }
}

fn single_query_value<'a>(pairs: &'a [(String, String)], name: &str) -> Option<&'a str> {
    let mut values = pairs.iter().filter(|(key, _)| key == name);
    let value = values.next()?.1.as_str();
    if values.next().is_some() {
        return None;
    }
    Some(value)
}

fn constant_time_eq(left: &str, right: &str) -> bool {
    if left.len() != right.len() {
        return false;
    }
    left.bytes()
        .zip(right.bytes())
        .fold(0u8, |difference, (a, b)| difference | (a ^ b))
        == 0
}

fn write_callback_response(stream: &mut TcpStream, accepted: bool) {
    let (status, message) = if accepted {
        (
            "200 OK",
            "Microsoft sign-in complete. You may close this browser tab.",
        )
    } else {
        (
            "400 Bad Request",
            "Invalid sign-in callback. Return to HTR Launcher and try again.",
        )
    };
    let body = format!(
        "<!doctype html><meta charset=\"utf-8\"><title>HTR Launcher</title><p>{message}</p><script>history.replaceState(null,\"\",\"/\")</script>"
    );
    let response = format!(
        "HTTP/1.1 {status}\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: {}\r\nConnection: close\r\nX-Content-Type-Options: nosniff\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'none'; script-src 'unsafe-inline'\r\n\r\n{body}",
        body.len()
    );
    let _ = stream.write_all(response.as_bytes());
    let _ = stream.flush();
}

fn exchange_authorization_code(
    client: &Client,
    client_id: &str,
    callback: &LoopbackCode,
) -> Result<OAuthTokens, String> {
    let response = client
        .post(format!("{OAUTH_BASE}/token"))
        .form(&[
            ("client_id", client_id),
            ("grant_type", "authorization_code"),
            ("code", callback.code.as_str()),
            ("redirect_uri", callback.redirect_uri.as_str()),
            ("code_verifier", callback.verifier.as_str()),
            ("scope", OAUTH_SCOPE),
        ])
        .send()
        .map_err(|_| "Could not exchange Microsoft authorization code.".to_string())?;
    parse_oauth_response(response, "Microsoft rejected the authorization code.")
}

fn refresh_oauth_token(
    client: &Client,
    client_id: &str,
    refresh_token: &str,
) -> Result<OAuthTokens, String> {
    let response = client
        .post(format!("{OAUTH_BASE}/token"))
        .form(&[
            ("client_id", client_id),
            ("grant_type", "refresh_token"),
            ("refresh_token", refresh_token),
            ("scope", OAUTH_SCOPE),
        ])
        .send()
        .map_err(|_| "Could not refresh Microsoft sign-in.".to_string())?;
    parse_oauth_response(
        response,
        "Microsoft refresh failed. Sign in again and check that the application registration is valid.",
    )
}

fn parse_oauth_response(response: Response, failure: &str) -> Result<OAuthTokens, String> {
    let status = response.status();
    if !status.is_success() {
        let value: serde_json::Value = response.json().unwrap_or_default();
        let code = value
            .get("error")
            .and_then(serde_json::Value::as_str)
            .unwrap_or("unknown_error");
        return Err(format!("{failure} (HTTP {status}, {code})."));
    }
    response
        .json()
        .map_err(|_| "Microsoft returned an invalid token response.".into())
}

fn account_from_oauth_token(
    client: &Client,
    oauth_access_token: &str,
    expected_account_id: Option<&str>,
) -> Result<Account, String> {
    let xbox = xbox_user_authenticate(client, oauth_access_token)?;
    let xsts = xbox_xsts_authorize(client, &xbox.token)?;
    let uhs = xsts
        .display_claims
        .xui
        .first()
        .map(|claim| claim.uhs.as_str())
        .ok_or_else(|| "Xbox XSTS response did not contain a user hash.".to_string())?;
    let xuid = xuid_from_claims(&xsts.display_claims);
    let minecraft = minecraft_login(client, uhs, &xsts.token)?;
    verify_entitlements(client, &minecraft.access_token)?;
    let profile = minecraft_profile(client, &minecraft.access_token)?;
    if profile.id.len() != 32 || !profile.id.chars().all(|c| c.is_ascii_hexdigit()) {
        return Err("Minecraft Services returned an invalid player profile ID.".into());
    }
    let account_id = format!("microsoft-{}", profile.id.to_ascii_lowercase());
    if expected_account_id.is_some_and(|expected| expected != account_id) {
        return Err("This Microsoft refresh token belongs to a different Minecraft profile. Select the matching account or sign in again.".into());
    }
    let profile_json = profile_to_json(&profile)?;
    let expires_at = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_millis()
        .saturating_add(u128::from(minecraft.expires_in).saturating_mul(1000));
    Ok(Account {
        id: account_id,
        account_type: "microsoft".into(),
        username: profile.name.clone(),
        uuid: Some(profile.id.to_ascii_lowercase()),
        xuid,
        access_token: Some(minecraft.access_token),
        refresh_token: None,
        expires_at: Some(u64::try_from(expires_at).unwrap_or(u64::MAX)),
        profile: Some(profile_json),
        is_active: true,
    })
}

fn xuid_from_claims(claims: &DisplayClaims) -> Option<String> {
    claims
        .xui
        .first()
        .and_then(|claim| claim.xid.as_deref())
        .filter(|value| !value.is_empty() && value.chars().all(|c| c.is_ascii_digit()))
        .map(str::to_owned)
}

fn xbox_user_authenticate(
    client: &Client,
    access_token: &str,
) -> Result<XboxTokenResponse, String> {
    let request = XboxUserRequest {
        properties: XboxUserProperties {
            auth_method: "RPS",
            site_name: "user.auth.xboxlive.com",
            rps_ticket: format!("d={access_token}"),
        },
        relying_party: "http://auth.xboxlive.com",
        token_type: "JWT",
    };
    let response = client
        .post("https://user.auth.xboxlive.com/user/authenticate")
        .json(&request)
        .send()
        .map_err(|_| "Could not authenticate with Xbox Live. Check the Microsoft account and network connection.".to_string())?;
    parse_service_response(response, "Xbox Live rejected this Microsoft account.")
}

fn xbox_xsts_authorize(client: &Client, xbox_token: &str) -> Result<XstsResponse, String> {
    let request = XstsRequest {
        properties: XstsProperties {
            sandbox_id: "RETAIL",
            user_tokens: [xbox_token],
        },
        relying_party: "rp://api.minecraftservices.com/",
        token_type: "JWT",
    };
    let response = client
        .post("https://xsts.auth.xboxlive.com/xsts/authorize")
        .json(&request)
        .send()
        .map_err(|_| "Could not verify Xbox Live access for Minecraft.".to_string())?;
    if !response.status().is_success() {
        let status = response.status();
        let value: serde_json::Value = response.json().unwrap_or_default();
        let xerr = value.get("XErr").and_then(|value| {
            value
                .as_u64()
                .or_else(|| value.as_str().and_then(|text| text.parse().ok()))
        });
        if let Some(code) = xerr {
            return Err(xsts_error(code));
        }
        return Err(format!("Xbox XSTS authorization failed (HTTP {status})."));
    }
    response
        .json()
        .map_err(|_| "Xbox XSTS returned an invalid authorization response.".into())
}

fn xsts_error(code: u64) -> String {
    match code {
        2_148_916_233 => "This Microsoft account has no Xbox profile. Create an Xbox profile and try again.".into(),
        2_148_916_235 => "Xbox services are not available in this account's region.".into(),
        2_148_916_236 => "This child account requires a parent or guardian to add it to an Xbox family.".into(),
        2_148_916_237 => "This child account requires parent or guardian consent for Xbox services.".into(),
        2_148_916_238 => "Xbox account settings prevent Minecraft sign-in. Review the account's age and family settings.".into(),
        _ => format!("Xbox XSTS denied access (error {code}). Review Xbox account and family settings."),
    }
}

fn minecraft_login(
    client: &Client,
    user_hash: &str,
    xsts_token: &str,
) -> Result<MinecraftTokens, String> {
    let response = client
        .post("https://api.minecraftservices.com/authentication/login_with_xbox")
        .json(&MinecraftLoginRequest {
            identity_token: format!("XBL3.0 x={user_hash};{xsts_token}"),
        })
        .send()
        .map_err(|_| "Could not sign in to Minecraft Services.".to_string())?;
    if response.status() == StatusCode::FORBIDDEN {
        let body = response.text().map_err(|_| {
            "Minecraft Services rejected sign-in (HTTP 403; could not read the error details)."
                .to_string()
        })?;
        if is_unapproved_minecraft_client(&body) {
            return Err("Minecraft Services returned HTTP 403 Invalid app registration at POST /authentication/login_with_xbox. The service has not approved HTR Launcher's Microsoft client ID; the launcher maintainer must submit it for Java Edition API review at https://aka.ms/AppRegInfo. This is not an Xbox account or token error.".into());
        }
        let detail = service_error_detail(&body);
        return Err(match detail {
            Some(detail) => {
                format!("Minecraft Services rejected the Xbox session (HTTP 403: {detail}).")
            }
            None => "Minecraft Services rejected the Xbox session (HTTP 403).".into(),
        });
    }
    parse_service_response(response, "Minecraft Services rejected the Xbox session.")
}

fn is_unapproved_minecraft_client(body: &str) -> bool {
    body.to_ascii_lowercase()
        .contains("invalid app registration")
        || body.contains("aka.ms/AppRegInfo")
}

fn verify_entitlements(client: &Client, minecraft_token: &str) -> Result<(), String> {
    let response = client
        .get("https://api.minecraftservices.com/entitlements/mcstore")
        .bearer_auth(minecraft_token)
        .send()
        .map_err(|_| "Could not verify Minecraft ownership.".to_string())?;
    let entitlements: Entitlements = parse_service_response(
        response,
        "Minecraft Services could not verify ownership for this account.",
    )?;
    if !entitlements
        .items
        .iter()
        .any(|item| matches!(item.name.as_str(), "game_minecraft" | "product_minecraft"))
    {
        return Err("This Microsoft account does not own Minecraft: Java Edition. Purchase or redeem the game on this account, then try again.".into());
    }
    Ok(())
}

fn minecraft_profile(client: &Client, minecraft_token: &str) -> Result<MinecraftProfile, String> {
    let response = client
        .get("https://api.minecraftservices.com/minecraft/profile")
        .bearer_auth(minecraft_token)
        .send()
        .map_err(|_| "Could not retrieve the Minecraft Java profile.".to_string())?;
    if response.status() == StatusCode::NOT_FOUND {
        return Err("This Microsoft account has no Minecraft Java profile. Complete Minecraft profile setup and choose a player name, then sign in again.".into());
    }
    parse_service_response(
        response,
        "Minecraft Services could not retrieve a Java player profile for this account.",
    )
}

fn parse_service_response<T: DeserializeOwned>(
    response: Response,
    failure: &str,
) -> Result<T, String> {
    let status = response.status();
    if !status.is_success() {
        let body = response.text().map_err(|_| {
            format!("{failure} (HTTP {status}; could not read the service error details).")
        })?;
        if let Some(detail) = service_error_detail(&body) {
            return Err(format!("{failure} (HTTP {status}: {detail})."));
        }
        return Err(format!("{failure} (HTTP {status})."));
    }
    response
        .json()
        .map_err(|_| "An authentication service returned an invalid response.".into())
}

fn service_error_detail(body: &str) -> Option<String> {
    let value: serde_json::Value = serde_json::from_str(body).ok()?;
    let detail = ["errorMessage", "message", "error", "error_description"]
        .iter()
        .find_map(|key| value.get(key).and_then(serde_json::Value::as_str))?;
    let detail: String = detail
        .chars()
        .filter(|character| !character.is_control())
        .take(240)
        .collect();
    (!detail.trim().is_empty()).then_some(detail)
}

#[cfg(test)]
mod tests {
    use super::{
        is_unapproved_minecraft_client, service_error_detail, xuid_from_claims, DisplayClaims,
    };

    #[test]
    fn identifies_minecraft_client_registration_approval_errors() {
        assert!(is_unapproved_minecraft_client(
            r#"{"errorMessage":"Invalid app registration, see https://aka.ms/AppRegInfo"}"#
        ));
        assert!(!is_unapproved_minecraft_client(
            r#"{"errorMessage":"Minecraft profile not found"}"#
        ));
    }

    #[test]
    fn xsts_claims_without_xid_still_allow_minecraft_auth() {
        let claims: DisplayClaims = serde_json::from_str(r#"{"xui":[{"uhs":"user-hash"}]}"#)
            .expect("XSTS claims without xid should deserialize");

        assert_eq!(xuid_from_claims(&claims), None);
    }

    #[test]
    fn xsts_xid_is_used_only_when_numeric() {
        let valid: DisplayClaims = serde_json::from_str(r#"{"xui":[{"uhs":"hash","xid":"123"}]}"#)
            .expect("valid XSTS claims should deserialize");
        let invalid: DisplayClaims =
            serde_json::from_str(r#"{"xui":[{"uhs":"hash","xid":"not-a-number"}]}"#)
                .expect("invalid xid claim should deserialize");

        assert_eq!(xuid_from_claims(&valid).as_deref(), Some("123"));
        assert_eq!(xuid_from_claims(&invalid), None);
    }

    #[test]
    fn service_errors_surface_provider_detail_without_control_characters() {
        assert_eq!(
            service_error_detail(
                r#"{"error":"Forbidden","errorMessage":"Invalid Xbox token\ntry again"}"#
            )
            .as_deref(),
            Some("Invalid Xbox tokentry again")
        );
    }
}

fn profile_to_json(profile: &MinecraftProfile) -> Result<serde_json::Value, String> {
    let skins = profile
        .skins
        .iter()
        .map(|skin| {
            let variant = match skin.variant.to_ascii_lowercase().as_str() {
                "classic" => "classic",
                "slim" => "slim",
                _ => {
                    return Err(
                        "Minecraft profile contains an unsupported skin variant.".to_string()
                    )
                }
            };
            Ok(serde_json::json!({ "url": skin.url, "variant": variant }))
        })
        .collect::<Result<Vec<_>, String>>()?;
    let capes = profile
        .capes
        .iter()
        .map(|cape| serde_json::json!({ "url": cape.url, "alias": cape.alias }))
        .collect::<Vec<_>>();
    Ok(serde_json::json!({
        "name": profile.name,
        "skins": skins,
        "capes": capes
    }))
}
