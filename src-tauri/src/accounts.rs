// [ADDED] Build local offline accounts and route Microsoft sign-in through its dedicated auth module.
use crate::Account;
use md5::{Digest, Md5};

pub fn offline_account(username: String) -> Result<Account, String> {
    let name = username.trim();
    if name.is_empty()
        || name.chars().count() > 16
        || !name
            .chars()
            .all(|ch| ch.is_ascii_alphanumeric() || ch == '_')
    {
        return Err("Offline usernames must be 1–16 characters using only letters, numbers, and underscores.".into());
    }

    // Matches Java's UUID.nameUUIDFromBytes("OfflinePlayer:<name>") convention.
    let mut digest = Md5::digest(format!("OfflinePlayer:{name}").as_bytes());
    digest[6] = (digest[6] & 0x0f) | 0x30;
    digest[8] = (digest[8] & 0x3f) | 0x80;
    let uuid = format!(
        "{:02x}{:02x}{:02x}{:02x}-{:02x}{:02x}-{:02x}{:02x}-{:02x}{:02x}-{:02x}{:02x}{:02x}{:02x}{:02x}{:02x}",
        digest[0], digest[1], digest[2], digest[3], digest[4], digest[5],
        digest[6], digest[7], digest[8], digest[9], digest[10], digest[11],
        digest[12], digest[13], digest[14], digest[15]
    );
    Ok(Account {
        id: format!("offline-{uuid}"),
        account_type: "offline".into(),
        username: name.to_string(),
        uuid: Some(uuid),
        xuid: None,
        access_token: Some("0".into()),
        refresh_token: None,
        expires_at: None,
        profile: None,
        is_active: true,
    })
}

pub fn authenticate_microsoft() -> Result<Account, String> {
    crate::microsoft::authenticate()
}

pub fn refresh_account(account: Account) -> Result<Account, String> {
    match account.account_type.as_str() {
        "offline" => Ok(account),
        "microsoft" => crate::microsoft::refresh(account),
        "mojang" => Err("Mojang password authentication and refresh are retired. Migrate to Microsoft and sign in with Microsoft.".into()),
        _ => Err("Cannot refresh an account with an unknown account type.".into()),
    }
}
