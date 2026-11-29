use std::cell::RefCell;
use std::ptr;

use x11_dl::xlib::{Display, Xlib};
use x11_dl::xss::Xss;

struct Connection {
    xlib: Xlib,
    xss: Xss,
    display: *mut Display,
}

impl Drop for Connection {
    fn drop(&mut self) {
        // SAFETY: `display` was returned non-null by XOpenDisplay, is owned by this struct, and
        // this is the only close.
        unsafe { (self.xlib.XCloseDisplay)(self.display) };
    }
}

thread_local! {
    static CONNECTION: RefCell<Option<Option<Connection>>> = const { RefCell::new(None) };
}

pub fn idle_ms() -> Option<u64> {
    CONNECTION.with(|slot| {
        let mut slot = slot.borrow_mut();
        let connection = slot.get_or_insert_with(|| {
            let xlib = Xlib::open().ok()?;
            let xss = Xss::open().ok()?;
            // SAFETY: a null name makes Xlib use $DISPLAY; the result is null-checked before it
            // is stored.
            let display = unsafe { (xlib.XOpenDisplay)(ptr::null()) };
            (!display.is_null()).then_some(Connection { xlib, xss, display })
        });
        let connection = connection.as_ref()?;
        // SAFETY: `connection.display` is the open connection owned by `Connection`. `info` is
        // allocated by XScreenSaverAllocInfo and freed with XFree on every path.
        unsafe {
            let info = (connection.xss.XScreenSaverAllocInfo)();
            if info.is_null() {
                return None;
            }
            let root = (connection.xlib.XDefaultRootWindow)(connection.display);
            let queried = (connection.xss.XScreenSaverQueryInfo)(connection.display, root, info);
            let idle = (queried != 0).then(|| (*info).idle as u64);
            (connection.xlib.XFree)(info.cast());
            idle
        }
    })
}
