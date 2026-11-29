#[cfg(windows)]
mod windows;
#[cfg(windows)]
pub use windows::idle_ms;

#[cfg(target_os = "macos")]
mod macos;
#[cfg(target_os = "macos")]
pub use macos::idle_ms;

#[cfg(all(unix, not(target_os = "macos")))]
mod unix;
#[cfg(all(unix, not(target_os = "macos")))]
pub use unix::idle_ms;
