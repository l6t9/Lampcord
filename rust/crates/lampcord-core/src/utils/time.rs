use std::sync::{OnceLock, RwLock};

use chrono::{Datelike, Timelike};

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum TimeFormat {
    Auto,
    TwelveHour,
    TwentyFourHour,
}

impl TimeFormat {
    pub fn key(self) -> &'static str {
        match self {
            Self::Auto => "auto",
            Self::TwelveHour => "12h",
            Self::TwentyFourHour => "24h",
        }
    }

    pub fn from_key(key: &str) -> Option<Self> {
        match key {
            "auto" => Some(Self::Auto),
            "12h" => Some(Self::TwelveHour),
            "24h" => Some(Self::TwentyFourHour),
            _ => None,
        }
    }
}

static FORMAT: OnceLock<RwLock<TimeFormat>> = OnceLock::new();

fn format() -> TimeFormat {
    *FORMAT
        .get_or_init(|| RwLock::new(TimeFormat::Auto))
        .read()
        .unwrap_or_else(|e| e.into_inner())
}

pub fn set_time_format(format: TimeFormat) {
    *FORMAT
        .get_or_init(|| RwLock::new(TimeFormat::Auto))
        .write()
        .unwrap_or_else(|e| e.into_inner()) = format;
}

fn month_long(month0: u32) -> &'static str {
    ["January","February","March","April","May","June","July","August","September","October","November","December"]
        .get(month0 as usize).copied().unwrap_or("")
}

fn month_short(month0: u32) -> &'static str {
    ["Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec"]
        .get(month0 as usize).copied().unwrap_or("")
}

pub fn clock<T: Timelike>(time: &T) -> String {
    let (hour, minute) = (time.hour(), time.minute());
    match format() {
        TimeFormat::TwentyFourHour => format!("{hour:02}:{minute:02}"),
        TimeFormat::Auto | TimeFormat::TwelveHour => {
            let h12 = if hour % 12 == 0 { 12 } else { hour % 12 };
            let ampm = if hour >= 12 { "PM" } else { "AM" };
            format!("{h12}:{minute:02} {ampm}")
        }
    }
}

pub fn date_medium<D: Datelike>(date: &D) -> String {
    format!("{} {}, {}", month_short(date.month0()), date.day(), date.year())
}

pub fn date_long<D: Datelike>(date: &D) -> String {
    format!("{} {}, {}", month_long(date.month0()), date.day(), date.year())
}

pub fn date_numeric<D: Datelike>(date: &D) -> String {
    format!("{:02}/{:02}/{}", date.month(), date.day(), date.year())
}
