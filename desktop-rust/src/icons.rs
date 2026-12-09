use iced::widget::svg;
use iced::{Color, Element, Length};

const SVG_HOME: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"/></svg>"#;
const SVG_SEARCH: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"/></svg>"#;
const SVG_CLOSE: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"/></svg>"#;
const SVG_BACK: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20z"/></svg>"#;
const SVG_PLAY: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="M8 5v14l11-7z"/></svg>"#;
const SVG_PAUSE: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="M6 19h4V5H6zm8-14v14h4V5z"/></svg>"#;
const SVG_PREV: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="M6 6h2v12H6zm3.5 6 8.5 6V6z"/></svg>"#;
const SVG_NEXT: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="m6 18 8.5-6L6 6zm10-12v12h2V6z"/></svg>"#;
const SVG_VOLUME_UP: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="M3 9v6h4l5 5V4L7 9zm13.5 3A4.5 4.5 0 0 0 14 7.97v8.05c1.48-.73 2.5-2.25 2.5-4.02zM14 3.23v2.06c2.89.86 5 3.54 5 6.71s-2.11 5.85-5 6.71v2.06c4.01-.91 7-4.49 7-8.77s-2.99-7.86-7-8.77z"/></svg>"#;
const SVG_VOLUME_OFF: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="M16.5 12A4.5 4.5 0 0 0 14 7.97v2.21l2.45 2.45c.03-.2.05-.41.05-.63zm2.5 0c0 .94-.2 1.82-.54 2.64l1.51 1.51A8.8 8.8 0 0 0 21 12c0-4.28-2.99-7.86-7-8.77v2.06c2.89.86 5 3.54 5 6.71zM4.27 3 3 4.27 7.73 9H3v6h4l5 5v-6.73l4.25 4.25c-.67.52-1.42.93-2.25 1.18v2.06a8.99 8.99 0 0 0 3.69-1.81L19.73 21 21 19.73l-9-9zM12 4 9.91 6.09 12 8.18z"/></svg>"#;
const SVG_EQ: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="M7 18h2V6H7zm4 4h2V2h-2zm-8-8h2v-4H3zm12 4h2V6h-2zm4-8v4h2v-4z"/></svg>"#;
const SVG_NOTE: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="M12 3v10.55A4 4 0 1 0 14 17V7h4V3z"/></svg>"#;
const SVG_ORBITERS: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><g fill="none" stroke="white" stroke-width="5"><ellipse cx="50" cy="50" rx="38" ry="14" transform="rotate(35 50 50)"/><ellipse cx="50" cy="50" rx="38" ry="14" transform="rotate(-35 50 50)"/><path d="M44 47v6M50 43v14M56 46v8" stroke-width="6" stroke-linecap="round"/></g><circle cx="76" cy="27" r="4.5" fill="white"/></svg>"#;
const SVG_MOTION: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="M12 2a10 10 0 1 0 10 10A10 10 0 0 0 12 2zm0 18a8 8 0 1 1 8-8 8 8 0 0 1-8 8zm-1-13h2v6h-2zm0 8h2v2h-2z"/></svg>"#;
const SVG_TRAY: &[u8] = br#"<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"><path fill="white" d="M19 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2zm0 16H5v-4h3.56c.69 1.19 1.97 2 3.44 2s2.75-.81 3.44-2H19v4zm0-6h-5v1a2 2 0 0 1-4 0v-1H5V5h14v8z"/></svg>"#;

fn render<'a, Message: 'a>(bytes: &'static [u8], size: f32, color: Color) -> Element<'a, Message> {
    svg(svg::Handle::from_memory(bytes))
        .width(Length::Fixed(size))
        .height(Length::Fixed(size))
        .style(move |_, _| svg::Style { color: Some(color) })
        .into()
}

pub fn home<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_HOME, size, color)
}

pub fn search<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_SEARCH, size, color)
}

pub fn close<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_CLOSE, size, color)
}

pub fn back<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_BACK, size, color)
}

pub fn play<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_PLAY, size, color)
}

pub fn pause<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_PAUSE, size, color)
}

pub fn prev<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_PREV, size, color)
}

pub fn next<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_NEXT, size, color)
}

pub fn volume_up<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_VOLUME_UP, size, color)
}

pub fn volume_off<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_VOLUME_OFF, size, color)
}

pub fn eq<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_EQ, size, color)
}

pub fn note<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_NOTE, size, color)
}

pub fn orbiters_mark<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_ORBITERS, size, color)
}

pub fn motion<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_MOTION, size, color)
}

pub fn tray<'a, Message: 'a>(size: f32, color: Color) -> Element<'a, Message> {
    render(SVG_TRAY, size, color)
}
