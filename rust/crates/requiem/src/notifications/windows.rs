use requiem_core::models::Id;
use requiem_core::models::id::marker::ChannelMarker;
use requiem_core::notifications::Notification;
use std::path;
use std::ptr;
use windows::Data::Xml::Dom::XmlDocument;
use windows::Foundation::TypedEventHandler;
use windows::UI::Notifications::{ToastNotification, ToastNotificationManager};
use windows::core::HSTRING;
use windows::core;
use windows_sys::Win32::System::Registry::HKEY;
use windows_sys::Win32::System::Registry::HKEY_CURRENT_USER;
use windows_sys::Win32::System::Registry::REG_SZ;
use windows_sys::Win32::System::Registry::RegCloseKey;
use windows_sys::Win32::System::Registry::RegCreateKeyW;
use windows_sys::Win32::System::Registry::RegSetValueExW;
use windows_sys::Win32::UI::Shell::QUNS_BUSY;
use windows_sys::Win32::UI::Shell::QUNS_PRESENTATION_MODE;
use windows_sys::Win32::UI::Shell::QUNS_QUIET_TIME;
use windows_sys::Win32::UI::Shell::QUNS_RUNNING_D3D_FULL_SCREEN;
use windows_sys::Win32::UI::Shell::SHQueryUserNotificationState;
use windows_sys::Win32::UI::Shell::SetCurrentProcessExplicitAppUserModelID;

use super::{APP_NAME, AUMID, ON_CLICK};

fn wide(s: &str) -> Vec<u16> {
    s.encode_utf16().chain(Some(0)).collect()
}

pub fn register() {
    let path = wide(&format!("Software\\Classes\\AppUserModelId\\{AUMID}"));
    let mut key: HKEY = ptr::null_mut();

    // SAFETY: every pointer is a NUL-terminated UTF-16 buffer (or the key handle just returned
    // by RegCreateKeyW) that outlives its call, and `name`'s byte length matches the buffer.
    unsafe {
        if RegCreateKeyW(HKEY_CURRENT_USER, path.as_ptr(), &mut key) == 0 {
            let name = wide(APP_NAME);
            RegSetValueExW(
                key,
                wide("DisplayName").as_ptr(),
                0,
                REG_SZ,
                name.as_ptr().cast(),
                (name.len() * 2) as u32,
            );
            RegCloseKey(key);
        } else {
            log::warn!("could not register the notification identity");
        }
        SetCurrentProcessExplicitAppUserModelID(wide(AUMID).as_ptr());
    }
}

pub fn accepts() -> bool {
    let mut state = 0;

    // SAFETY: SHQueryUserNotificationState writes into a valid local.
    if unsafe { SHQueryUserNotificationState(&mut state) } != 0 {
        return true;
    }
    !matches!(
        state,
        QUNS_BUSY | QUNS_RUNNING_D3D_FULL_SCREEN | QUNS_PRESENTATION_MODE | QUNS_QUIET_TIME
    )
}

fn escape(text: &str) -> String {
    text.replace('&', "&amp;")
        .replace('<', "&lt;")
        .replace('>', "&gt;")
        .replace('"', "&quot;")
}

pub fn show(
    notification: &Notification,
    logo: Option<&path::Path>,
) -> core::Result<ToastNotification> {
    let image = logo
        .map(|path| {
            format!(
                r#"<image placement="appLogoOverride" src="file:///{}"/>"#,
                escape(&path.to_string_lossy().replace('\\', "/"))
            )
        })
        .unwrap_or_default();
    let xml = format!(
        r#"<toast><visual><binding template="ToastGeneric"><text>{}</text><text>{}</text>{image}</binding></visual><audio silent="true"/></toast>"#,
        escape(&notification.title),
        escape(&notification.body),
    );
    let document = XmlDocument::new()?;
    document.LoadXml(&HSTRING::from(xml))?;
    let toast = ToastNotification::CreateToastNotification(&document)?;
    toast.SetTag(&HSTRING::from(notification.message_id.get().to_string()))?;
    toast.SetGroup(&HSTRING::from(notification.channel_id.get().to_string()))?;
    let channel_id = notification.channel_id;
    toast.Activated(&TypedEventHandler::new(move |_, _| {
        if let Some(on_click) = ON_CLICK.get() {
            on_click(channel_id);
        }
        Ok(())
    }))?;
    ToastNotificationManager::CreateToastNotifierWithId(&HSTRING::from(AUMID))?.Show(&toast)?;
    Ok(toast)
}

pub fn remove(tag: &str, channel_id: Id<ChannelMarker>) {
    if let Ok(history) = ToastNotificationManager::History() {
        let _ = history.RemoveGroupedTagWithId(
            &HSTRING::from(tag),
            &HSTRING::from(channel_id.get().to_string()),
            &HSTRING::from(AUMID),
        );
    }
}

pub fn remove_group(channel_id: Id<ChannelMarker>) {
    if let Ok(history) = ToastNotificationManager::History() {
        let _ = history.RemoveGroupWithId(
            &HSTRING::from(channel_id.get().to_string()),
            &HSTRING::from(AUMID),
        );
    }
}
