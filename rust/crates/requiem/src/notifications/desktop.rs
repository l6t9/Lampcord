use std::path::Path;
use std::process::{Command, Stdio};

use requiem_core::notifications::Notification;

#[cfg(target_os = "macos")]
fn applescript_string(text: &str) -> String {
    format!("\"{}\"", text.replace('\\', "\\\\").replace('"', "\\\""))
}

#[cfg(target_os = "macos")]
pub fn show(notification: &Notification, _logo: Option<&Path>) -> std::io::Result<()> {
    let script = format!(
        "display notification {} with title {}",
        applescript_string(&notification.body),
        applescript_string(&notification.title)
    );
    Command::new("osascript")
        .arg("-e")
        .arg(script)
        .stdout(Stdio::null())
        .stderr(Stdio::null())
        .spawn()
        .map(|_| ())
}

#[cfg(not(target_os = "macos"))]
pub fn show(notification: &Notification, logo: Option<&Path>) -> std::io::Result<()> {
    let mut command = Command::new("notify-send");
    command
        .arg(format!("--app-name={}", super::APP_NAME))
        .arg("--category=im.received")
        // A newer message from the same channel replaces the one on screen.
        .arg(format!(
            "--hint=string:x-canonical-private-synchronous:requiem-{}",
            notification.channel_id.get()
        ));
    if let Some(logo) = logo {
        command.arg(format!("--icon={}", logo.display()));
    }
    command
        .arg("--")
        .arg(&notification.title)
        .arg(&notification.body)
        .stdout(Stdio::null())
        .stderr(Stdio::null())
        .spawn()
        .map(|_| ())
}
