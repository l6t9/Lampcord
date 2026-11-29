mod wayland;
mod x11;

pub fn idle_ms() -> Option<u64> {
    let on_wayland = std::env::var_os("WAYLAND_DISPLAY").is_some_and(|v| !v.is_empty());
    if on_wayland {
        wayland::idle_ms().or_else(x11::idle_ms)
    } else {
        x11::idle_ms().or_else(wayland::idle_ms)
    }
}
