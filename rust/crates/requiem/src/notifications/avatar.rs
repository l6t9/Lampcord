use std::env;
use std::fs;
use std::path;

use skia_safe::surfaces;

pub fn avatar_file(image: &skia_safe::Image, user_id: u64) -> Option<path::PathBuf> {
    let size = 128;
    let mut surface = surfaces::raster_n32_premul((size, size))?;
    let canvas = surface.canvas();
    canvas.clear(skia_safe::Color::TRANSPARENT);
    let rect = skia_safe::Rect::from_wh(size as f32, size as f32);
    canvas.clip_rrect(
        skia_safe::RRect::new_oval(rect),
        skia_safe::ClipOp::Intersect,
        true,
    );
    let paint = skia_safe::Paint::default();
    canvas.draw_image_rect_with_sampling_options(
        image,
        None,
        rect,
        skia_safe::SamplingOptions::new(
            skia_safe::FilterMode::Linear,
            skia_safe::MipmapMode::None,
        ),
        &paint,
    );
    let png = surface
        .image_snapshot()
        .encode(None, skia_safe::EncodedImageFormat::PNG, None)?;
    let dir = env::temp_dir().join("requiem-notifications");
    fs::create_dir_all(&dir).ok()?;
    let path = dir.join(format!("{user_id}.png"));
    fs::write(&path, png.as_bytes()).ok()?;
    Some(path)
}
