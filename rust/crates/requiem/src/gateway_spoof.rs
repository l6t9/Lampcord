use std::fs;
use std::path::PathBuf;
use std::time::Duration;

use serde_json::value::RawValue;
use tokio::time as tokio_time;
use winit::event_loop::EventLoopProxy;

use requiem_core::gateway::events::GatewayEvent;

use crate::AppEvent;

pub(crate) fn spawn(path: PathBuf, proxy: EventLoopProxy<AppEvent>) {
    tokio::spawn(async move {
        let mut seen = None;
        loop {
            tokio_time::sleep(Duration::from_millis(500)).await;
            let Ok(modified) = fs::metadata(&path).and_then(|m| m.modified()) else {
                continue;
            };
            if seen.replace(modified) == Some(modified) {
                continue;
            }
            let Ok(text) = fs::read_to_string(&path) else {
                continue;
            };
            let Ok(value) = serde_json::from_str::<serde_json::Value>(&text) else {
                log::warn!("spoof gateway file is not valid JSON");
                continue;
            };
            let (Some(name), Some(data)) = (value["t"].as_str(), value.get("d")) else {
                continue;
            };
            let Ok(raw) = RawValue::from_string(data.to_string()) else {
                continue;
            };
            let _ = proxy.send_event(AppEvent::Gateway(GatewayEvent::from_raw(
                name.to_string(),
                raw,
            )));
        }
    });
}
