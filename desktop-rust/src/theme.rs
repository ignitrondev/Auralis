use iced::gradient;
use iced::mouse;
use iced::widget::canvas::{self, Frame, Geometry, Path};
use iced::widget::{button, container, slider, text_input};
use iced::{Background, Border, Color, Point, Radians, Rectangle, Renderer, Shadow, Theme, Vector};
use std::f32::consts::FRAC_PI_4;

pub const OBSIDIAN: Color = Color::from_rgb(0.027, 0.035, 0.059);
pub const TEXT_PRIMARY: Color = Color::from_rgb(0.961, 0.969, 0.984);
pub const TEXT_SECONDARY: Color = Color::from_rgb(0.627, 0.659, 0.729);
pub const DEFAULT_ACCENT: Color = Color::from_rgb(0.725, 0.949, 0.867);
pub const DEFAULT_SECONDARY: Color = Color::from_rgb(0.365, 0.490, 0.949);

pub fn with_alpha(c: Color, a: f32) -> Color {
    Color { a, ..c }
}

pub fn glass_panel(accent: Color, radius: f32) -> impl Fn(&Theme) -> container::Style {
    move |_| {
        let grad = gradient::Linear::new(Radians(FRAC_PI_4))
            .add_stop(0.0, Color::from_rgba(0.11, 0.13, 0.19, 0.78))
            .add_stop(0.55, with_alpha(accent, 0.09))
            .add_stop(1.0, Color::from_rgba(0.05, 0.07, 0.11, 0.84));
        container::Style {
            background: Some(Background::Gradient(grad.into())),
            border: Border {
                color: Color::from_rgba(1.0, 1.0, 1.0, 0.18),
                width: 1.0,
                radius: radius.into(),
            },
            shadow: Shadow {
                color: Color::from_rgba(0.0, 0.0, 0.0, 0.35),
                offset: Vector::new(0.0, 10.0),
                blur_radius: 26.0,
            },
            text_color: Some(TEXT_PRIMARY),
            ..Default::default()
        }
    }
}

pub fn glass_card(selected: bool, accent: Color, radius: f32) -> impl Fn(&Theme, button::Status) -> button::Style {
    move |_, status| {
        let hovered = matches!(status, button::Status::Hovered | button::Status::Pressed);
        let bg = if selected {
            with_alpha(accent, 0.22)
        } else if hovered {
            Color::from_rgba(1.0, 1.0, 1.0, 0.11)
        } else {
            Color::from_rgba(1.0, 1.0, 1.0, 0.05)
        };
        let border_color = if selected {
            with_alpha(accent, 0.50)
        } else if hovered {
            Color::from_rgba(1.0, 1.0, 1.0, 0.28)
        } else {
            Color::from_rgba(1.0, 1.0, 1.0, 0.11)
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
            button::Status::Pressed => 0.78,
            button::Status::Hovered => 1.0,
            _ => 0.90,
        };
        button::Style {
            background: Some(Background::Color(with_alpha(accent, alpha))),
            text_color: OBSIDIAN,
            border: Border {
                color: Color::from_rgba(1.0, 1.0, 1.0, 0.55),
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
                    with_alpha(accent, 0.45)
                } else {
                    Color::TRANSPARENT
                },
                width: if focused { 1.0 } else { 0.0 },
                radius: 999.0.into(),
            },
            icon: TEXT_SECONDARY,
            placeholder: TEXT_SECONDARY,
            value: TEXT_PRIMARY,
            selection: with_alpha(accent, 0.35),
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
                width: 5.0,
                border: Border {
                    color: Color::from_rgba(1.0, 1.0, 1.0, 0.16),
                    width: 0.5,
                    radius: 999.0.into(),
                },
            },
            handle: slider::Handle {
                shape: slider::HandleShape::Circle {
                    radius: if active { 7.0 } else { 5.5 },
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

        frame.fill_rectangle(Point::ORIGIN, bounds.size(), OBSIDIAN);

        let top_right = Point::new(w * 0.84, h * 0.14);
        let r1 = w.min(h) * 0.58;
        for step in (1..=6).rev() {
            let frac = step as f32 / 6.0;
            let alpha = (1.0 - frac) * 0.09 + 0.025;
            frame.fill(&Path::circle(top_right, r1 * frac), with_alpha(self.accent, alpha));
        }

        let bottom_left = Point::new(w * 0.15, h * 0.86);
        let r2 = w.min(h) * 0.54;
        for step in (1..=6).rev() {
            let frac = step as f32 / 6.0;
            let alpha = (1.0 - frac) * 0.08 + 0.02;
            frame.fill(
                &Path::circle(bottom_left, r2 * frac),
                with_alpha(self.secondary, alpha),
            );
        }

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
