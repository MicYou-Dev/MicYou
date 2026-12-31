/*
 * MicYou — Turns your Android device into a high-quality PC microphone.
 * Copyright (C) 2026 LanRhyme <https://github.com/MicYou-Dev/MicYou>
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version, with the MicYou Plugin Exception.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 */


//! Update checks and the sponsor list.

use md5::Digest;
use reqwest::Client;
use std::fs;
use std::time::{SystemTime, UNIX_EPOCH};

fn read_property_from_file(file_path: &str, key: &str) -> Option<String> {
    if let Ok(content) = fs::read_to_string(file_path) {
        for line in content.lines() {
            if line.starts_with(key) {
                let parts: Vec<&str> = line.splitn(2, '=').collect();
                if parts.len() == 2 {
                    return Some(parts[1].trim().to_string());
                }
            }
        }
    }
    None
}

fn get_local_property(key: &str) -> String {
    if let Some(val) = read_property_from_file("../../local.properties", key) {
        return val;
    }
    std::env::var(key).unwrap_or_default()
}

fn get_mirror_os() -> &'static str {
    if cfg!(target_os = "windows") {
        "win"
    } else if cfg!(target_os = "macos") {
        "macos"
    } else {
        "linux"
    }
}

fn get_mirror_arch() -> &'static str {
    if cfg!(target_arch = "aarch64") {
        "arm64"
    } else {
        "x64"
    }
}

#[derive(serde::Deserialize)]
struct MirrorChyanResponse {
    code: i32,
    data: Option<MirrorChyanData>,
}

#[derive(serde::Deserialize)]
struct MirrorChyanData {
    version_name: Option<String>,
    release_note: Option<String>,
    url: Option<String>,
    cdk_expired_time: Option<i64>,
}

#[derive(serde::Serialize)]
#[serde(rename_all = "camelCase")]
pub struct UpdateCheckResult {
    pub has_update: bool,
    pub current_version: String,
    pub latest_version: String,
    pub release_url: String,
    pub release_notes: Option<String>,
    pub is_mirror: bool,
    pub cdk_expired_time: Option<i64>,
}

async fn fetch_mirror_update(
    client: &Client,
    cdk: &str,
    current_version: &str,
    current_semver: &semver::Version,
) -> Option<UpdateCheckResult> {
    let mirror_url = format!(
        "https://mirrorchyan.com/api/resources/MicYou/latest?os={}&arch={}&cdk={}",
        get_mirror_os(),
        get_mirror_arch(),
        cdk
    );
    let res = client.get(&mirror_url).send().await.ok()?;
    if !res.status().is_success() {
        return None;
    }
    let resp = res.json::<MirrorChyanResponse>().await.ok()?;
    if resp.code != 0 {
        return None;
    }
    let data = resp.data?;
    let download_url = data.url.filter(|u| !u.is_empty())?;
    let latest_version = data
        .version_name
        .as_deref()
        .unwrap_or("")
        .trim_start_matches('v')
        .to_string();
    let latest_semver =
        semver::Version::parse(&latest_version).unwrap_or_else(|_| semver::Version::new(0, 0, 0));

    Some(UpdateCheckResult {
        has_update: latest_semver > *current_semver,
        current_version: current_version.to_string(),
        latest_version,
        release_url: download_url,
        release_notes: data.release_note,
        is_mirror: true,
        cdk_expired_time: data.cdk_expired_time,
    })
}

async fn fetch_github_api_update(
    client: &Client,
    current_version: &str,
    current_semver: &semver::Version,
) -> Option<UpdateCheckResult> {
    let res = client
        .get("https://api.github.com/repos/MicYou-Dev/MicYou/releases/latest")
        .header("Accept", "application/vnd.github+json")
        .send()
        .await
        .ok()?;
    if !res.status().is_success() {
        return None;
    }
    let json = res.json::<serde_json::Value>().await.ok()?;
    let tag = json.get("tag_name").and_then(|t| t.as_str())?;
    let latest_version = tag.trim_start_matches('v').to_string();
    let latest_semver =
        semver::Version::parse(&latest_version).unwrap_or_else(|_| semver::Version::new(0, 0, 0));
    let release_url = json
        .get("html_url")
        .and_then(|u| u.as_str())
        .unwrap_or("https://github.com/MicYou-Dev/MicYou/releases/latest")
        .to_string();
    let release_notes = json
        .get("body")
        .and_then(|b| b.as_str())
        .map(ToString::to_string);

    Some(UpdateCheckResult {
        has_update: latest_semver > *current_semver,
        current_version: current_version.to_string(),
        latest_version,
        release_url,
        release_notes,
        is_mirror: false,
        cdk_expired_time: None,
    })
}

pub async fn check_app_update(cdk: Option<String>) -> Result<UpdateCheckResult, String> {
    let current_version = env!("CARGO_PKG_VERSION");
    let current_semver = semver::Version::parse(current_version)
        .unwrap_or_else(|_| semver::Version::new(0, 0, 0));

    let client = Client::builder()
        .user_agent(format!("MicYou-Desktop/{}", current_version))
        .timeout(std::time::Duration::from_secs(10))
        .build()
        .map_err(|e| e.to_string())?;

    if let Some(cdk_str) = cdk.as_deref().map(str::trim).filter(|s| !s.is_empty()) {
        if let Some(result) =
            fetch_mirror_update(&client, cdk_str, current_version, &current_semver).await
        {
            return Ok(result);
        }
    }

    if let Some(result) =
        fetch_github_api_update(&client, current_version, &current_semver).await
    {
        return Ok(result);
    }

    // Fallback to website redirect to avoid GitHub API unauthenticated rate limits.
    let web_res = client
        .get("https://github.com/MicYou-Dev/MicYou/releases/latest")
        .send()
        .await
        .map_err(|e| format!("Network request failed: {e}"))?;

    let final_url = web_res.url().as_str();
    if let Some(tag) = final_url.split("/tag/").nth(1) {
        let latest_version = tag.trim_matches('/').trim_start_matches('v').to_string();
        let latest_semver = semver::Version::parse(&latest_version)
            .unwrap_or_else(|_| semver::Version::new(0, 0, 0));

        return Ok(UpdateCheckResult {
            has_update: latest_semver > current_semver,
            current_version: current_version.to_string(),
            latest_version,
            release_url: final_url.to_string(),
            release_notes: None,
            is_mirror: false,
            cdk_expired_time: None,
        });
    }

    Err("Failed to resolve latest release version".to_string())
}

pub async fn get_sponsors() -> Result<String, String> {
    let api_token = get_local_property("AIFADIAN_API_TOKEN");
    let user_id = get_local_property("AIFADIAN_USER_ID");

    if api_token.is_empty() || user_id.is_empty() {
        return Err("API not configured".to_string());
    }

    let ts = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap()
        .as_secs();
    let params = r#"{"page":"1","per_page":"100"}"#;
    let sign_str = format!("{}params{}ts{}user_id{}", api_token, params, ts, user_id);
    let mut hasher = md5::Md5::new();
    md5::Digest::update(&mut hasher, sign_str.as_bytes());
    let digest = hasher.finalize();
    let sign = digest
        .iter()
        .map(|b| format!("{:02x}", b))
        .collect::<String>();

    let client = Client::new();
    let req_body = serde_json::json!({
        "user_id": user_id,
        "params": params,
        "ts": ts,
        "sign": sign
    });

    let res = client
        .post("https://afdian.com/api/open/query-sponsor")
        .json(&req_body)
        .send()
        .await
        .map_err(|e| e.to_string())?;

    let text = res.text().await.map_err(|e| e.to_string())?;
    Ok(text)
}
