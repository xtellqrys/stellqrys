use crate::{htr_client::HtrThemeConfig, paths, resource_packs};
use png::{BitDepth, ColorType, Encoder};
use std::path::{Path, PathBuf};

pub const PACK_NAME: &str = "HTR Launcher Theme";

#[derive(Clone, Copy)]
struct Rgba(u8, u8, u8, u8);

struct Canvas {
    width: u32,
    height: u32,
    pixels: Vec<u8>,
}

impl Canvas {
    fn new(width: u32, height: u32, color: Rgba) -> Self {
        let mut canvas = Self {
            width,
            height,
            pixels: vec![0; (width * height * 4) as usize],
        };
        canvas.fill(0, 0, width, height, color);
        canvas
    }

    fn fill(&mut self, x: u32, y: u32, width: u32, height: u32, color: Rgba) {
        let end_x = x.saturating_add(width).min(self.width);
        let end_y = y.saturating_add(height).min(self.height);
        for row in y.min(self.height)..end_y {
            for column in x.min(self.width)..end_x {
                let index = ((row * self.width + column) * 4) as usize;
                self.pixels[index..index + 4]
                    .copy_from_slice(&[color.0, color.1, color.2, color.3]);
            }
        }
    }

    fn border(&mut self, x: u32, y: u32, width: u32, height: u32, color: Rgba) {
        if width == 0 || height == 0 {
            return;
        }
        self.fill(x, y, width, 1, color);
        self.fill(x, y + height - 1, width, 1, color);
        self.fill(x, y, 1, height, color);
        self.fill(x + width - 1, y, 1, height, color);
    }

    fn write(&self, path: &Path) -> Result<(), String> {
        let mut bytes = Vec::new();
        {
            let mut encoder = Encoder::new(&mut bytes, self.width, self.height);
            encoder.set_color(ColorType::Rgba);
            encoder.set_depth(BitDepth::Eight);
            let mut writer = encoder
                .write_header()
                .map_err(|error| format!("Could not encode a theme texture: {error}"))?;
            writer
                .write_image_data(&self.pixels)
                .map_err(|error| format!("Could not encode a theme texture: {error}"))?;
        }
        paths::atomic_write(path, &bytes)
    }
}

#[derive(Clone, Copy)]
struct Palette {
    base: Rgba,
    panel: Rgba,
    border: Rgba,
    accent: Rgba,
    accent_bright: Rgba,
    text: Rgba,
    gradient_start: Rgba,
    gradient_middle: Rgba,
    gradient_end: Rgba,
    gradient_angle: f32,
}

impl Palette {
    fn from_theme(theme: &HtrThemeConfig) -> Result<Self, String> {
        let start = parse_color(&theme.gradient_start)?;
        let middle = parse_color(if theme.gradient_middle.is_empty() {
            &theme.accent_color
        } else {
            &theme.gradient_middle
        })?;
        let end = parse_color(&theme.gradient_end)?;
        let background = parse_color(&theme.background_color)?;
        if theme.gradient_angle > 360 {
            return Err("The selected theme contains an invalid gradient angle.".into());
        }
        let base = darken(background, 0.16);
        let panel = blend(base, middle, 0.12);
        let border = blend(base, middle, 0.42);
        let accent = blend(start, end, 0.5);
        let accent_bright = blend(accent, Rgba(255, 255, 255, 255), 0.28);
        Ok(Self {
            base,
            panel,
            border,
            accent,
            accent_bright,
            text: Rgba(232, 226, 244, 255),
            gradient_start: start,
            gradient_middle: middle,
            gradient_end: end,
            gradient_angle: theme.gradient_angle as f32,
        })
    }

    fn gradient_at(self, x: f32, y: f32) -> Rgba {
        let radians = (self.gradient_angle - 90.0).to_radians();
        let dx = x - 0.5;
        let dy = y - 0.5;
        let projection = dx * radians.cos() + dy * radians.sin();
        let span = (radians.cos().abs() + radians.sin().abs()) * 0.5;
        let position = (projection / (2.0 * span.max(f32::EPSILON)) + 0.5).clamp(0.0, 1.0);
        if position <= 0.5 {
            blend(self.gradient_start, self.gradient_middle, position * 2.0)
        } else {
            blend(
                self.gradient_middle,
                self.gradient_end,
                (position - 0.5) * 2.0,
            )
        }
    }
}

pub fn regenerate(
    game_dir: &str,
    version_id: &str,
    theme: &HtrThemeConfig,
    enabled: bool,
) -> Result<(), String> {
    let game = Path::new(game_dir);
    if game.exists() && !game.is_dir() {
        return Err(
            "Choose an existing Minecraft game directory before generating the theme pack.".into(),
        );
    }
    let metadata = resource_packs::pack_metadata(
        game_dir,
        version_id,
        "Dark Minecraft interface colors generated from the HTR Launcher theme",
    )?;
    paths::ensure_directory(game)?;
    let palette = Palette::from_theme(theme)?;
    let pack = game.join("resourcepacks").join(PACK_NAME);
    paths::ensure_directory(&pack)?;
    write_pack_assets(&pack, palette)?;
    paths::atomic_write(&pack.join("pack.mcmeta"), &metadata)?;
    write_pack_icon(&pack, palette)?;
    resource_packs::set_enabled(game_dir, PACK_NAME, enabled)
}

pub fn disable(game_dir: &str) -> Result<(), String> {
    let pack = Path::new(game_dir).join("resourcepacks").join(PACK_NAME);
    if pack.is_dir() {
        resource_packs::set_enabled(game_dir, PACK_NAME, false)?;
    }
    Ok(())
}

fn write_pack_assets(pack: &Path, palette: Palette) -> Result<(), String> {
    let widgets = [
        ("widget/button.png", 200, 20, 0),
        ("widget/button_highlighted.png", 200, 20, 1),
        ("widget/button_disabled.png", 200, 20, 2),
        ("widget/text_field.png", 200, 20, 3),
        ("widget/text_field_highlighted.png", 200, 20, 4),
        ("widget/slider.png", 200, 20, 3),
        ("widget/slider_highlighted.png", 200, 20, 1),
        ("widget/slider_handle.png", 8, 20, 6),
        ("widget/slider_handle_highlighted.png", 8, 20, 1),
        ("widget/checkbox.png", 20, 20, 3),
        ("widget/checkbox_highlighted.png", 20, 20, 1),
        ("widget/checkbox_selected.png", 20, 20, 5),
        ("widget/checkbox_selected_highlighted.png", 20, 20, 1),
        ("widget/tab.png", 130, 24, 3),
        ("widget/tab_highlighted.png", 130, 24, 1),
        ("widget/tab_selected.png", 130, 24, 5),
        ("widget/tab_selected_highlighted.png", 130, 24, 1),
        ("widget/scroller_background.png", 6, 32, 3),
        ("widget/scroller.png", 6, 32, 1),
    ];
    for (name, width, height, style) in widgets {
        let path = gui_texture(pack, name);
        make_widget(width, height, style, palette).write(&path)?;
    }

    for (name, width, height, style) in [
        ("container/slot.png", 18, 18, 0),
        ("container/slot_highlight_back.png", 24, 24, 1),
        ("container/slot_highlight_front.png", 24, 24, 2),
        ("container/slot/banner.png", 18, 18, 0),
        ("container/slot/shield.png", 18, 18, 0),
        ("hud/hotbar.png", 182, 22, 3),
        ("hud/hotbar_selection.png", 24, 23, 1),
        ("hud/hotbar_offhand_left.png", 29, 24, 3),
        ("hud/hotbar_offhand_right.png", 29, 24, 3),
        ("hud/experience_bar_background.png", 182, 5, 0),
        ("hud/experience_bar_progress.png", 182, 5, 1),
        ("popup/background.png", 16, 16, 3),
        ("tooltip/background.png", 16, 16, 3),
    ] {
        make_widget(width, height, style, palette).write(&gui_texture(pack, name))?;
    }

    for name in [
        "menu_background.png",
        "menu_list_background.png",
        "inworld_menu_background.png",
        "inworld_menu_list_background.png",
    ] {
        write_tiled_background(&gui_texture(pack, name), palette)?;
    }

    write_inventory_background(pack, palette)?;
    write_title_backgrounds(pack, palette)?;
    Ok(())
}

fn gui_texture(pack: &Path, name: &str) -> PathBuf {
    pack.join("assets/minecraft/textures/gui/sprites")
        .join(name)
}

fn make_widget(width: u32, height: u32, style: u8, palette: Palette) -> Canvas {
    let mut image = Canvas::new(width, height, palette.panel);
    let is_highlighted = matches!(style, 1 | 4 | 5);
    let is_disabled = style == 2;
    let fill = if is_disabled {
        blend(palette.base, palette.panel, 0.35)
    } else if is_highlighted || style == 5 {
        blend(palette.panel, palette.accent, 0.46)
    } else {
        palette.panel
    };
    image.fill(
        1,
        1,
        width.saturating_sub(2),
        height.saturating_sub(2),
        fill,
    );
    if !is_disabled && width > 40 {
        for x in 1..width.saturating_sub(1) {
            let accent = palette.gradient_at(x as f32 / width as f32, 0.5);
            image.fill(
                x,
                1,
                1,
                height.saturating_sub(2),
                blend(fill, accent, if is_highlighted { 0.42 } else { 0.16 }),
            );
        }
    }
    image.border(
        0,
        0,
        width,
        height,
        if is_disabled {
            blend(palette.border, palette.base, 0.55)
        } else if is_highlighted {
            palette.accent_bright
        } else {
            palette.border
        },
    );
    if width > 40 && height >= 16 {
        image.fill(
            1,
            height.saturating_sub(2),
            width.saturating_sub(2),
            1,
            if is_highlighted {
                palette.accent
            } else {
                blend(palette.border, palette.base, 0.45)
            },
        );
    }
    if style == 5 && width <= 24 {
        image.fill(width / 2, height / 3, 1, height / 3, palette.text);
        image.fill(width / 2, height * 2 / 3, width / 4, 1, palette.text);
    }
    image
}

fn write_tiled_background(path: &Path, palette: Palette) -> Result<(), String> {
    let mut image = Canvas::new(16, 16, palette.base);
    image.fill(0, 0, 8, 8, blend(palette.base, palette.panel, 0.35));
    image.fill(8, 8, 8, 8, blend(palette.base, palette.panel, 0.35));
    image.fill(7, 0, 1, 16, blend(palette.base, palette.accent, 0.08));
    image.fill(0, 7, 16, 1, blend(palette.base, palette.accent, 0.08));
    image.write(path)
}

fn write_inventory_background(pack: &Path, palette: Palette) -> Result<(), String> {
    let path = pack.join("assets/minecraft/textures/gui/container/inventory.png");
    let mut image = Canvas::new(256, 256, Rgba(0, 0, 0, 0));
    image.fill(0, 0, 176, 166, palette.panel);
    image.border(0, 0, 176, 166, palette.border);
    image.fill(8, 8, 60, 72, blend(palette.panel, palette.base, 0.22));
    image.border(8, 8, 60, 72, blend(palette.border, palette.base, 0.28));
    draw_slot_grid(&mut image, 8, 8, 1, 4, palette);
    draw_slot_grid(&mut image, 98, 18, 2, 2, palette);
    draw_slot_grid(&mut image, 154, 28, 1, 1, palette);
    draw_slot_grid(&mut image, 8, 84, 9, 3, palette);
    draw_slot_grid(&mut image, 8, 142, 9, 1, palette);
    image.write(&path)
}

fn draw_slot_grid(image: &mut Canvas, x: u32, y: u32, columns: u32, rows: u32, palette: Palette) {
    for row in 0..rows {
        for column in 0..columns {
            let slot_x = x + column * 18;
            let slot_y = y + row * 18;
            image.fill(
                slot_x,
                slot_y,
                18,
                18,
                blend(palette.base, palette.panel, 0.52),
            );
            image.border(slot_x, slot_y, 18, 18, palette.border);
        }
    }
}

fn write_title_backgrounds(pack: &Path, palette: Palette) -> Result<(), String> {
    for face in 0..6 {
        let path = pack.join(format!(
            "assets/minecraft/textures/gui/title/background/panorama_{face}.png"
        ));
        let mut image = Canvas::new(256, 256, palette.base);
        for y in 0..256 {
            for x in 0..256 {
                let horizontal = (x as f32 / 255.0 + face as f32 * 0.11) % 1.0;
                let vertical = y as f32 / 255.0;
                let accent = palette.gradient_at(horizontal, vertical);
                let gradient = blend(palette.base, accent, 0.22);
                let glow = (1.0 - ((horizontal - 0.78).abs() + (vertical - 0.2).abs()) * 1.3)
                    .clamp(0.0, 0.18);
                let pixel = blend(gradient, palette.accent, glow);
                image.fill(x, y, 1, 1, pixel);
            }
        }
        image.write(&path)?;
    }
    let overlay = pack.join("assets/minecraft/textures/gui/title/background/panorama_overlay.png");
    Canvas::new(
        1,
        1,
        Rgba(palette.base.0, palette.base.1, palette.base.2, 100),
    )
    .write(&overlay)
}

fn write_pack_icon(pack: &Path, palette: Palette) -> Result<(), String> {
    let mut image = Canvas::new(64, 64, palette.base);
    image.border(0, 0, 64, 64, palette.border);
    for y in 8..56 {
        let t = (y - 8) as f32 / 48.0;
        let color = blend(palette.gradient_at(0.5, t), palette.accent_bright, 0.15);
        image.fill(12, y, 40, 1, color);
    }
    image.fill(18, 18, 28, 28, palette.panel);
    image.border(18, 18, 28, 28, palette.accent_bright);
    image.write(&pack.join("pack.png"))
}

fn parse_color(value: &str) -> Result<Rgba, String> {
    let hex = value.strip_prefix('#').unwrap_or(value);
    if hex.len() != 6 || !hex.bytes().all(|byte| byte.is_ascii_hexdigit()) {
        return Err("The selected theme contains an invalid color value.".into());
    }
    let channel = |range| {
        u8::from_str_radix(&hex[range], 16)
            .map_err(|_| "The selected theme contains an invalid color value.".to_string())
    };
    Ok(Rgba(channel(0..2)?, channel(2..4)?, channel(4..6)?, 255))
}

fn darken(color: Rgba, amount: f32) -> Rgba {
    Rgba(
        (color.0 as f32 * amount).round() as u8,
        (color.1 as f32 * amount).round() as u8,
        (color.2 as f32 * amount).round() as u8,
        255,
    )
}

fn blend(left: Rgba, right: Rgba, amount: f32) -> Rgba {
    let amount = amount.clamp(0.0, 1.0);
    let mix = |a: u8, b: u8| (a as f32 + (b as f32 - a as f32) * amount).round() as u8;
    Rgba(
        mix(left.0, right.0),
        mix(left.1, right.1),
        mix(left.2, right.2),
        mix(left.3, right.3),
    )
}

#[cfg(test)]
mod tests {
    use super::{regenerate, HtrThemeConfig, Palette, PACK_NAME};
    use std::{fs, path::PathBuf};

    fn temporary_game_dir() -> PathBuf {
        let id = std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .unwrap()
            .as_nanos();
        let path = std::env::temp_dir().join(format!("htr-theme-pack-{id}"));
        fs::create_dir_all(&path).unwrap();
        path
    }

    fn theme() -> HtrThemeConfig {
        HtrThemeConfig {
            theme: "midnight".into(),
            primary_color: "#7C3AED".into(),
            accent_color: "#C084FC".into(),
            background_color: "#0B0814".into(),
            success_color: "#66D49B".into(),
            danger_color: "#FF7A7A".into(),
            gradient_start: "#2563EB".into(),
            gradient_middle: "#38BDF8".into(),
            gradient_end: "#0EA5E9".into(),
            gradient_angle: 135,
            corner_radius: 16,
            font_family: "tansclient:inter".into(),
            blur_enabled: true,
            reduce_motion: false,
            design_tokens: serde_json::json!({}),
        }
    }

    #[test]
    fn generates_gui_only_pack_and_preserves_existing_options() {
        let game_dir = temporary_game_dir();
        fs::write(
            game_dir.join("options.txt"),
            "soundDevice:default\nresourcePacks:[\"file/User Pack.zip\"]\nresourcePacksDisabled:[\"file/Other Pack\"]\n",
        )
        .unwrap();
        let game_dir_string = game_dir.to_string_lossy().into_owned();
        regenerate(&game_dir_string, "1.21.11", &theme(), true).unwrap();
        let pack = game_dir.join("resourcepacks").join(PACK_NAME);
        assert!(pack.join("pack.mcmeta").is_file());
        assert!(pack
            .join("assets/minecraft/textures/gui/sprites/widget/button.png")
            .is_file());
        assert!(pack
            .join("assets/minecraft/textures/gui/container/inventory.png")
            .is_file());
        assert!(pack
            .join("assets/minecraft/textures/gui/title/background/panorama_0.png")
            .is_file());
        assert!(!pack.join("assets/minecraft/textures/block").exists());
        let options = fs::read_to_string(game_dir.join("options.txt")).unwrap();
        assert!(options.contains("file/User Pack.zip"));
        assert!(options.contains(&format!("file/{PACK_NAME}")));
        assert!(options.contains("file/Other Pack"));
        fs::remove_dir_all(game_dir).unwrap();
    }

    #[test]
    fn rejects_non_121_pack_targets_before_writing() {
        let game_dir = temporary_game_dir();
        let game_dir_string = game_dir.to_string_lossy().into_owned();
        assert!(regenerate(&game_dir_string, "1.20.4", &theme(), true).is_err());
        assert!(!game_dir.join("resourcepacks").exists());
        fs::remove_dir_all(game_dir).unwrap();
    }

    #[test]
    fn uses_all_gradient_stops_and_respects_the_gradient_angle() {
        let mut theme = theme();
        theme.gradient_angle = 90;
        let horizontal = Palette::from_theme(&theme).unwrap();
        assert_eq!(horizontal.gradient_at(0.0, 0.5).0, 0x25);
        assert_eq!(horizontal.gradient_at(0.5, 0.5).0, 0x38);
        assert_eq!(horizontal.gradient_at(1.0, 0.5).0, 0x0E);

        theme.gradient_angle = 0;
        let vertical = Palette::from_theme(&theme).unwrap();
        assert_eq!(vertical.gradient_at(0.5, 0.0).0, 0x0E);
        assert_eq!(vertical.gradient_at(0.5, 1.0).0, 0x25);
    }
}
