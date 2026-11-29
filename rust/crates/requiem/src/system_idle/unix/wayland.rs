pub fn idle_ms() -> Option<u64> {
    mutter_gdbus_idle_ms().or_else(kde_kwin_idle_ms)
}

fn mutter_gdbus_idle_ms() -> Option<u64> {
    let output = std::process::Command::new("gdbus")
        .args([
            "call",
            "--session",
            "--dest",
            "org.gnome.Mutter.IdleMonitor",
            "--object-path",
            "/org/gnome/Mutter/IdleMonitor/Core",
            "--method",
            "org.gnome.Mutter.IdleMonitor.GetIdletime",
        ])
        .stderr(std::process::Stdio::null())
        .output()
        .ok()?;
    output
        .status
        .success()
        .then(|| parse_gdbus_idletime(&String::from_utf8_lossy(&output.stdout)))
        .flatten()
}

fn kde_kwin_idle_ms() -> Option<u64> {
    let output = std::process::Command::new("qdbus6")
        .args([
            "org.kde.KWin",
            "/org/kde/KWin/Idle",
            "org.kde.KWin.Idle.getIdleTime",
        ])
        .stderr(std::process::Stdio::null())
        .output()
        .ok()
        .or_else(|| {
            std::process::Command::new("qdbus")
                .args([
                    "org.kde.KWin",
                    "/org/kde/KWin/Idle",
                    "org.kde.KWin.Idle.getIdleTime",
                ])
                .stderr(std::process::Stdio::null())
                .output()
                .ok()
        })?;
    if !output.status.success() {
        return None;
    }
    String::from_utf8_lossy(&output.stdout)
        .trim()
        .parse::<u64>()
        .ok()
}

fn parse_gdbus_idletime(reply: &str) -> Option<u64> {
    reply
        .split("uint64")
        .nth(1)?
        .trim_start()
        .split(|c: char| !c.is_ascii_digit())
        .next()?
        .parse()
        .ok()
}

#[cfg(test)]
mod tests {
    use super::parse_gdbus_idletime;

    #[test]
    fn the_idle_time_is_read_from_gdbus_output() {
        assert_eq!(parse_gdbus_idletime("(uint64 4200,)\n"), Some(4200));
        assert_eq!(parse_gdbus_idletime("(uint64 0,)"), Some(0));
        assert_eq!(parse_gdbus_idletime("Error: no such service"), None);
    }
}
