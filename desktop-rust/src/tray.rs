#[allow(dead_code)]
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum TrayAction {
    Show,
    TogglePlay,
    Next,
    Quit,
}

#[cfg(windows)]
mod imp {
    use super::TrayAction;
    use tray_icon::menu::{Menu, MenuEvent, MenuItem, PredefinedMenuItem};
    use tray_icon::{Icon, MouseButton, MouseButtonState, TrayIcon, TrayIconBuilder, TrayIconEvent};

    pub struct SystemTray {
        _tray: TrayIcon,
    }

    impl SystemTray {
        pub fn new() -> Option<Self> {
            let menu = Menu::new();
            let show_item = MenuItem::with_id("show", "Open Orbiters", true, None);
            let toggle_item = MenuItem::with_id("toggle", "Play / Pause", true, None);
            let next_item = MenuItem::with_id("next", "Next Track", true, None);
            let sep = PredefinedMenuItem::separator();
            let quit_item = MenuItem::with_id("quit", "Quit Orbiters", true, None);

            menu.append(&show_item).ok()?;
            menu.append(&toggle_item).ok()?;
            menu.append(&next_item).ok()?;
            menu.append(&sep).ok()?;
            menu.append(&quit_item).ok()?;

            let icon = Icon::from_resource(1, Some((32, 32)))
                .or_else(|_| fallback_icon())
                .ok()?;

            let tray = TrayIconBuilder::new()
                .with_menu(Box::new(menu))
                .with_tooltip("Orbiters")
                .with_icon(icon)
                .with_menu_on_left_click(false)
                .build()
                .ok()?;

            Some(Self { _tray: tray })
        }

        pub fn poll_actions(&self) -> Vec<TrayAction> {
            let mut actions = Vec::new();
            while let Ok(event) = MenuEvent::receiver().try_recv() {
                match event.id.as_ref() {
                    "show" => actions.push(TrayAction::Show),
                    "toggle" => actions.push(TrayAction::TogglePlay),
                    "next" => actions.push(TrayAction::Next),
                    "quit" => actions.push(TrayAction::Quit),
                    _ => {}
                }
            }
            while let Ok(event) = TrayIconEvent::receiver().try_recv() {
                match event {
                    TrayIconEvent::Click {
                        button: MouseButton::Left,
                        button_state: MouseButtonState::Up,
                        ..
                    }
                    | TrayIconEvent::DoubleClick {
                        button: MouseButton::Left,
                        ..
                    } => actions.push(TrayAction::Show),
                    _ => {}
                }
            }
            actions
        }

        pub fn set_tooltip(&self, now_playing: Option<&str>) {
            let text = match now_playing {
                Some(t) if !t.is_empty() => format!("Orbiters — {t}"),
                _ => String::from("Orbiters"),
            };
            let _ = self._tray.set_tooltip(Some(text));
        }
    }

    fn fallback_icon() -> Result<Icon, tray_icon::BadIcon> {
        let size = 32u32;
        let mut rgba = vec![0u8; (size * size * 4) as usize];
        let center = 15.5f32;
        for y in 0..size {
            for x in 0..size {
                let dx = x as f32 - center;
                let dy = y as f32 - center;
                let dist = (dx * dx + dy * dy).sqrt();
                let idx = ((y * size + x) * 4) as usize;
                if dist <= 13.5 {
                    rgba[idx] = 16;
                    rgba[idx + 1] = 20;
                    rgba[idx + 2] = 30;
                    rgba[idx + 3] = 255;
                }
                if (dist - 10.5).abs() <= 1.8 {
                    rgba[idx] = 160;
                    rgba[idx + 1] = 216;
                    rgba[idx + 2] = 200;
                    rgba[idx + 3] = 255;
                }
            }
        }
        Icon::from_rgba(rgba, size, size)
    }
}

#[cfg(not(windows))]
mod imp {
    use super::TrayAction;

    pub struct SystemTray;

    impl SystemTray {
        pub fn new() -> Option<Self> {
            None
        }

        pub fn poll_actions(&self) -> Vec<TrayAction> {
            Vec::new()
        }

        pub fn set_tooltip(&self, _now_playing: Option<&str>) {}
    }
}

pub use imp::SystemTray;
