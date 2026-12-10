use iced::mouse;
use iced::widget::canvas::{self, Frame, Geometry};
use iced::widget::{button, container, slider, text_input};
use iced::{Background, Border, Color, Point, Rectangle, Renderer, Shadow, Theme, Vector};

pub const OBSIDIAN: Color = Color::from_rgb(0.039, 0.043, 0.055);
pub const TEXT_PRIMARY: Color = Color::from_rgb(0.957, 0.965, 0.980);
pub const TEXT_SECONDARY: Color = if cfg!(windows) {
    Color::from_rgb(0.740, 0.766, 0.821)
} else {
    Color::from_rgb(0.620, 0.651, 0.710)
};
pub const DEFAULT_ACCENT: Color = Color::from_rgb(0.725, 0.949, 0.867);
pub const DEFAULT_SECONDARY: Color = Color::from_rgb(0.365, 0.490, 0.949);

pub fn small_text_size(size: u32) -> u32 {
    if cfg!(windows) {
        size.max(13)
    } else {
        size
    }
}

pub fn with_alpha(c: Color, a: f32) -> Color {
    Color { a, ..c }
}

pub fn lerp_color(a: Color, b: Color, t: f32) -> Color {
    let k = t.clamp(0.0, 1.0);
    Color {
        r: a.r + (b.r - a.r) * k,
        g: a.g + (b.g - a.g) * k,
        b: a.b + (b.b - a.b) * k,
        a: a.a + (b.a - a.a) * k,
    }
}

pub fn colors_close(a: Color, b: Color) -> bool {
    (a.r - b.r).abs() < 0.004 && (a.g - b.g).abs() < 0.004 && (a.b - b.b).abs() < 0.004
}

pub fn glass_panel(accent: Color, radius: f32) -> impl Fn(&Theme) -> container::Style {
    move |_| {
        let tint = Color::from_rgba(
            0.06 + accent.r * 0.04,
            0.065 + accent.g * 0.04,
            0.08 + accent.b * 0.04,
            0.76,
        );
        container::Style {
            background: Some(Background::Color(tint)),
            border: Border {
                color: Color::from_rgba(1.0, 1.0, 1.0, 0.11),
                width: 1.0,
                radius: radius.into(),
            },
            shadow: Shadow {
                color: Color::from_rgba(0.0, 0.0, 0.0, 0.24),
                offset: Vector::new(0.0, 8.0),
                blur_radius: 20.0,
            },
            text_color: Some(TEXT_PRIMARY),
            ..Default::default()
        }
    }
}

pub fn glass_card(
    selected: bool,
    accent: Color,
    radius: f32,
) -> impl Fn(&Theme, button::Status) -> button::Style {
    move |_, status| {
        let hovered = matches!(status, button::Status::Hovered | button::Status::Pressed);
        let bg = if selected {
            with_alpha(accent, 0.18)
        } else if hovered {
            Color::from_rgba(1.0, 1.0, 1.0, 0.09)
        } else {
            Color::from_rgba(1.0, 1.0, 1.0, 0.035)
        };
        let border_color = if selected {
            with_alpha(accent, 0.44)
        } else if hovered {
            Color::from_rgba(1.0, 1.0, 1.0, 0.20)
        } else {
            Color::from_rgba(1.0, 1.0, 1.0, 0.08)
        };
        button::Style {
            background: Some(Background::Color(bg)),
            text_color: if selected { accent } else { TEXT_PRIMARY },
            border: Border {
                color: border_color,
                width: 1.0,
                radius: radius.into(),
            },
            shadow: Shadow::default(),
            snap: true,
        }
    }
}

pub fn accent_pill_button(accent: Color) -> impl Fn(&Theme, button::Status) -> button::Style {
    move |_, status| {
        let alpha = match status {
            button::Status::Pressed => 0.80,
            button::Status::Hovered => 1.0,
            _ => 0.92,
        };
        button::Style {
            background: Some(Background::Color(with_alpha(accent, alpha))),
            text_color: OBSIDIAN,
            border: Border {
                color: Color::from_rgba(1.0, 1.0, 1.0, 0.40),
                width: 1.0,
                radius: 999.0.into(),
            },
            shadow: Shadow::default(),
            snap: true,
        }
    }
}

pub fn search_input_style(accent: Color) -> impl Fn(&Theme, text_input::Status) -> text_input::Style {
    move |_, status| {
        let focused = matches!(status, text_input::Status::Focused { .. });
        text_input::Style {
            background: Background::Color(Color::TRANSPARENT),
            border: Border {
                color: if focused {
                    with_alpha(accent, 0.35)
                } else {
                    Color::TRANSPARENT
                },
                width: if focused { 1.0 } else { 0.0 },
                radius: 999.0.into(),
            },
            icon: TEXT_SECONDARY,
            placeholder: TEXT_SECONDARY,
            value: TEXT_PRIMARY,
            selection: with_alpha(accent, 0.32),
        }
    }
}

pub fn glass_slider_style(accent: Color) -> impl Fn(&Theme, slider::Status) -> slider::Style {
    move |_, status| {
        let active = matches!(status, slider::Status::Hovered | slider::Status::Dragged);
        slider::Style {
            rail: slider::Rail {
                backgrounds: (
                    Background::Color(with_alpha(accent, 0.90)),
                    Background::Color(Color::from_rgba(1.0, 1.0, 1.0, 0.14)),
                ),
                width: 4.5,
                border: Border {
                    color: Color::TRANSPARENT,
                    width: 0.0,
                    radius: 999.0.into(),
                },
            },
            handle: slider::Handle {
                shape: slider::HandleShape::Circle {
                    radius: if active { 6.5 } else { 5.0 },
                },
                background: Background::Color(TEXT_PRIMARY),
                border_width: 1.5,
                border_color: with_alpha(accent, 0.85),
            },
        }
    }
}

pub struct AtmosphereCanvas {
    pub accent: Color,
    pub secondary: Color,
    pub phase: f32,
}

impl<Message> canvas::Program<Message> for AtmosphereCanvas {
    type State = ();

    fn draw(
        &self,
        _state: &Self::State,
        renderer: &Renderer,
        _theme: &Theme,
        bounds: Rectangle,
        _cursor: mouse::Cursor,
    ) -> Vec<Geometry> {
        let mut frame = Frame::new(renderer, bounds.size());
        let w = bounds.width;
        let h = bounds.height;

        let drift_x = self.phase.cos() * 0.12;
        let drift_y = self.phase.sin() * 0.08;

        let start = Point::new(w * (0.15 + drift_x), h * (0.0 + drift_y).max(0.0));
        let end = Point::new(w * (0.85 - drift_x), h);

        let top_tint = Color::from_rgb(
            OBSIDIAN.r + self.accent.r * 0.16,
            OBSIDIAN.g + self.accent.g * 0.16,
            OBSIDIAN.b + self.accent.b * 0.16,
        );
        let mid_tint = Color::from_rgb(
            OBSIDIAN.r + self.secondary.r * 0.07,
            OBSIDIAN.g + self.secondary.g * 0.07,
            OBSIDIAN.b + self.secondary.b * 0.07,
        );

        let grad = canvas::gradient::Linear::new(start, end)
            .add_stop(0.0, top_tint)
            .add_stop(0.52, mid_tint)
            .add_stop(1.0, OBSIDIAN);

        frame.fill_rectangle(Point::ORIGIN, bounds.size(), grad);
        vec![frame.into_geometry()]
    }
}

pub fn extract_palette_from_bytes(bytes: &[u8]) -> Option<(Color, Color)> {
    let img = image::load_from_memory(bytes).ok()?.to_rgb8();
    let (w, h) = img.dimensions();
    if w == 0 || h == 0 {
        return None;
    }
    let step_x = (w / 24).max(1);
    let step_y = (h / 24).max(1);

    let mut r_sum = 0u64;
    let mut g_sum = 0u64;
    let mut b_sum = 0u64;
    let mut count = 0u64;
    let mut best_score = -1.0f32;
    let mut best_rgb = (185u8, 242u8, 221u8);

    let mut y = 0;
    while y < h {
        let mut x = 0;
        while x < w {
            let p = img.get_pixel(x, y);
            let (r, g, b) = (p[0], p[1], p[2]);
            r_sum += u64::from(r);
            g_sum += u64::from(g);
            b_sum += u64::from(b);
            count += 1;

            let max_c = r.max(g).max(b);
            let min_c = r.min(g).min(b);
            let luma = (f32::from(r) * 0.299 + f32::from(g) * 0.587 + f32::from(b) * 0.114) / 255.0;
            let sat = if max_c == 0 {
                0.0
            } else {
                f32::from(max_c - min_c) / f32::from(max_c)
            };
            let score = sat * (1.0 - (luma - 0.55).abs());
            if (0.18..=0.88).contains(&luma) && score > best_score {
                best_score = score;
                best_rgb = (r, g, b);
            }
            x += step_x;
        }
        y += step_y;
    }

    if count == 0 {
        return None;
    }
    let avg_r = (r_sum / count).clamp(40, 220) as f32 / 255.0;
    let avg_g = (g_sum / count).clamp(40, 220) as f32 / 255.0;
    let avg_b = (b_sum / count).clamp(40, 220) as f32 / 255.0;

    let accent = Color::from_rgb(
        ((f32::from(best_rgb.0) * 0.8 + 51.0) / 255.0).clamp(0.35, 0.96),
        ((f32::from(best_rgb.1) * 0.8 + 51.0) / 255.0).clamp(0.35, 0.96),
        ((f32::from(best_rgb.2) * 0.8 + 51.0) / 255.0).clamp(0.35, 0.96),
    );
    let secondary = Color::from_rgb(avg_r, avg_g, avg_b);
    Some((accent, secondary))
}
