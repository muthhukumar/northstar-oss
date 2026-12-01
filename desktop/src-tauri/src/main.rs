#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use std::fs;
use std::path::PathBuf;
use std::process::Command;
use tauri::{Manager, RunEvent, WindowEvent};

/// Where the signed-in session (a Firebase refresh token, never the password) is kept.
fn session_path(app: &tauri::AppHandle) -> Result<PathBuf, String> {
    let dir = app.path().app_config_dir().map_err(|e| e.to_string())?;
    fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
    Ok(dir.join("session.json"))
}

#[tauri::command]
fn load_session(app: tauri::AppHandle) -> Result<Option<String>, String> {
    let path = session_path(&app)?;
    Ok(fs::read_to_string(path).ok())
}

#[tauri::command]
fn save_session(app: tauri::AppHandle, json: String) -> Result<(), String> {
    let path = session_path(&app)?;
    fs::write(&path, json).map_err(|e| e.to_string())?;
    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        let _ = fs::set_permissions(&path, fs::Permissions::from_mode(0o600));
    }
    Ok(())
}

#[tauri::command]
fn clear_session(app: tauri::AppHandle) -> Result<(), String> {
    let path = session_path(&app)?;
    let _ = fs::remove_file(path);
    Ok(())
}

/// The login `northstar-mcp login` already stored, so the Mac app can start signed in.
#[tauri::command]
fn mcp_login() -> Option<String> {
    let home = std::env::var("HOME").ok()?;
    fs::read_to_string(PathBuf::from(home).join(".config/northstar-mcp/config.json")).ok()
}

/// Fetches a web page (or oEmbed JSON) for link titles. The webview can't: other sites don't allow
/// cross-origin reads. Uses the system curl; reads at most 256 KB, follows redirects, 8 s timeout.
#[tauri::command]
async fn fetch_text(url: String, accept: Option<String>) -> Result<String, String> {
    if !(url.starts_with("https://") || url.starts_with("http://")) {
        return Err("not a web link".into());
    }
    let out = Command::new("/usr/bin/curl")
        .args([
            "-sSL",
            "--max-time",
            "8",
            "--max-redirs",
            "5",
            "--proto",
            "=http,https",
            "-r",
            "0-262143",
            "-A",
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 14_0) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36",
            "-H",
            &format!("Accept: {}", accept.unwrap_or_else(|| "text/html,application/xhtml+xml".into())),
            "-H",
            "Accept-Language: en",
            "--",
            &url,
        ])
        .output()
        .map_err(|e| e.to_string())?;
    if !out.status.success() {
        return Err(String::from_utf8_lossy(&out.stderr).trim().to_string());
    }
    let bytes = &out.stdout[..out.stdout.len().min(262_144)];
    Ok(String::from_utf8_lossy(bytes).into_owned())
}

fn b64(input: &str) -> Result<Vec<u8>, String> {
    let mut out = Vec::with_capacity(input.len() * 3 / 4);
    let (mut buf, mut bits) = (0u32, 0u32);
    for c in input.bytes() {
        let v = match c {
            b'A'..=b'Z' => c - b'A',
            b'a'..=b'z' => c - b'a' + 26,
            b'0'..=b'9' => c - b'0' + 52,
            b'+' | b'-' => 62,
            b'/' | b'_' => 63,
            b'=' | b'\n' | b'\r' => continue,
            _ => return Err("bad base64".into()),
        } as u32;
        buf = (buf << 6) | v;
        bits += 6;
        if bits >= 8 {
            bits -= 8;
            out.push((buf >> bits) as u8);
        }
    }
    Ok(out)
}

fn safe_name(name: &str) -> String {
    let n: String = name.chars().map(|c| if c == '/' || c == ':' || c == '\0' { '_' } else { c }).collect();
    let n = n.trim().trim_start_matches('.').to_string();
    if n.is_empty() { "file".into() } else { n }
}

/// Writes an attachment to the cache and opens it with its default app.
#[tauri::command]
fn open_attachment(app: tauri::AppHandle, id: String, name: String, data: String) -> Result<(), String> {
    let dir = app.path().app_cache_dir().map_err(|e| e.to_string())?.join("attachments").join(safe_name(&id));
    fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
    let path = dir.join(safe_name(&name));
    fs::write(&path, b64(&data)?).map_err(|e| e.to_string())?;
    Command::new("/usr/bin/open").arg(&path).spawn().map_err(|e| e.to_string())?;
    Ok(())
}

/// Saves an export to ~/Downloads (never overwriting) and shows it in Finder.
#[tauri::command]
fn save_download(name: String, contents: String) -> Result<String, String> {
    let home = std::env::var("HOME").map_err(|e| e.to_string())?;
    let dir = PathBuf::from(home).join("Downloads");
    fs::create_dir_all(&dir).map_err(|e| e.to_string())?;
    let name = safe_name(&name);
    let (stem, ext) = match name.rfind('.') {
        Some(i) => (name[..i].to_string(), name[i..].to_string()),
        None => (name.clone(), String::new()),
    };
    let mut path = dir.join(&name);
    let mut n = 2;
    while path.exists() {
        path = dir.join(format!("{stem} {n}{ext}"));
        n += 1;
    }
    fs::write(&path, contents).map_err(|e| e.to_string())?;
    let _ = Command::new("/usr/bin/open").arg("-R").arg(&path).spawn();
    Ok(path.to_string_lossy().into_owned())
}

#[tauri::command]
fn open_url(url: String) -> Result<(), String> {
    if !(url.starts_with("https://") || url.starts_with("http://") || url.starts_with("mailto:")) {
        return Err("not a link".into());
    }
    Command::new("/usr/bin/open").arg(url).spawn().map_err(|e| e.to_string())?;
    Ok(())
}

fn main() {
    let app = tauri::Builder::default()
        .plugin(tauri_plugin_notification::init())
        .invoke_handler(tauri::generate_handler![
            load_session,
            save_session,
            clear_session,
            mcp_login,
            fetch_text,
            open_attachment,
            save_download,
            open_url
        ])
        // Closing the window hides it, like other Mac apps: reminders keep firing until ⌘Q.
        .on_window_event(|window, event| {
            if let WindowEvent::CloseRequested { api, .. } = event {
                api.prevent_close();
                let _ = window.hide();
            }
        })
        .build(tauri::generate_context!())
        .expect("error while building the app");
    app.run(|handle, event| {
        #[cfg(target_os = "macos")]
        if let RunEvent::Reopen { .. } = event {
            if let Some(w) = handle.get_webview_window("main") {
                let _ = w.show();
                let _ = w.set_focus();
            }
        }
        let _ = (handle, event);
    });
}
