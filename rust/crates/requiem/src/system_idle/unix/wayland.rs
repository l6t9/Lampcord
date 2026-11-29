use std::process::{Command, Stdio};

pub fn idle_ms() -> Option<u64> {
    let output = Command::new("gdbus")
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
        .stderr(Stdio::null())
        .output()
        .ok()?;
    output
        .status
        .success()
        .then(|| parse_idletime(&String::from_utf8_lossy(&output.stdout)))
        .flatten()
}

fn parse_idletime(reply: &str) -> Option<u64> {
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
    use super::parse_idletime;

    #[test]
    fn the_idle_time_is_read_from_gdbus_output() {
        assert_eq!(parse_idletime("(uint64 4200,)\n"), Some(4200));
        assert_eq!(parse_idletime("(uint64 0,)"), Some(0));
        assert_eq!(parse_idletime("Error: no such service"), None);
    }
}
