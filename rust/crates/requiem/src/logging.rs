use std::backtrace::Backtrace;
use std::env;
use std::fmt as std_fmt;
use std::fmt::Write as _;
use std::fs;
use std::fs::OpenOptions;
use std::io;
use std::panic;
use std::path::PathBuf;
use std::sync::Mutex;

use requiem_core::utils::prefs;
use requiem_core::voice::diag;
use tracing::field;
use tracing_subscriber::Layer;
use tracing_subscriber::fmt;
use tracing_subscriber::layer;
use tracing_subscriber::layer::SubscriberExt;
use tracing_subscriber::util::SubscriberInitExt;

pub fn init() {
    let _ = tracing_log::LogTracer::init();
    let mut filter = tracing_subscriber::EnvFilter::try_from_default_env()
        .unwrap_or_else(|_| tracing_subscriber::EnvFilter::new("info"));
    for directive in [
        "requiem_core::gateway=debug",
        "requiem_core::state=debug",
        "requiem_core::voice=debug",
        "requiem_core::voice::dave=trace",
        "requiem_ui::rebuild=debug",
    ] {
        if let Ok(directive) = directive.parse() {
            filter = filter.add_directive(directive);
        }
    }
    let (path, file) = app_log_file();
    let fmt = fmt::layer()
        .with_writer(Mutex::new(LogTee { file }))
        .with_ansi(false)
        .boxed();
    tracing_subscriber::registry()
        .with(filter)
        .with(fmt)
        .with(VoiceLog)
        .init();
    log::info!(
        "logging to {}",
        path.unwrap_or_else(|| "<stderr>".into()).display()
    );

    // A panic would otherwise reach only stderr, which a windowed build doesn't show, and
    // the log would just end.
    let previous = panic::take_hook();
    panic::set_hook(Box::new(move |info| {
        log::error!(
            "panic: {info}
{}",
            Backtrace::force_capture()
        );
        previous(info);
    }));
}

struct LogTee {
    file: Option<fs::File>,
}

impl io::Write for LogTee {
    fn write(&mut self, buf: &[u8]) -> io::Result<usize> {
        let _ = io::stderr().write_all(buf);
        if let Some(file) = &mut self.file {
            let _ = file.write_all(buf);
            let _ = file.flush();
        }
        Ok(buf.len())
    }

    fn flush(&mut self) -> io::Result<()> {
        let _ = io::stderr().flush();
        if let Some(file) = &mut self.file {
            file.flush()?;
        }
        Ok(())
    }
}

fn app_log_file() -> (Option<PathBuf>, Option<fs::File>) {
    let path = env::var_os("REQUIEM_LOG_FILE")
        .map(PathBuf::from)
        .or_else(|| prefs::config_dir().map(|dir| dir.join("logs").join("requiem.log")));
    let Some(path) = path else {
        return (None, None);
    };
    if let Some(parent) = path.parent() {
        let _ = fs::create_dir_all(parent);
    }
    let file = OpenOptions::new()
        .create(true)
        .append(true)
        .open(&path)
        .ok();
    (Some(path), file)
}

struct VoiceLog;

impl<S> Layer<S> for VoiceLog
where
    S: tracing::Subscriber,
{
    fn on_event(&self, event: &tracing::Event<'_>, _ctx: layer::Context<'_, S>) {
        let target = event.metadata().target();
        if !target.starts_with("requiem_core::voice") {
            return;
        }
        let mut message = String::new();
        event.record(&mut VoiceMessage(&mut message));
        diag::write_log(
            log_level(event.metadata().level()),
            target,
            &format_args!("{message}"),
        );
    }
}

struct VoiceMessage<'a>(&'a mut String);

impl field::Visit for VoiceMessage<'_> {
    fn record_debug(&mut self, field: &field::Field, value: &dyn std_fmt::Debug) {
        if !self.0.is_empty() {
            self.0.push(' ');
        }
        if field.name() == "message" {
            let _ = std_fmt::write(self.0, format_args!("{value:?}"));
        } else {
            let _ = write!(self.0, "{}={value:?}", field.name());
        }
    }
}

fn log_level(level: &tracing::Level) -> log::Level {
    match *level {
        tracing::Level::ERROR => log::Level::Error,
        tracing::Level::WARN => log::Level::Warn,
        tracing::Level::INFO => log::Level::Info,
        tracing::Level::DEBUG => log::Level::Debug,
        tracing::Level::TRACE => log::Level::Trace,
    }
}
