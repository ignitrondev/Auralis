use rodio::source::Source;
use rodio::{Decoder, DeviceSinkBuilder, MixerDeviceSink, Player};
use std::io::Cursor;
use std::sync::{Arc, Mutex};
use std::time::Duration;

#[derive(Debug, Clone, Copy, Default)]
pub struct PlaybackSnapshot {
    pub is_playing: bool,
    pub position_ms: u64,
    pub duration_ms: u64,
    pub finished: bool,
}

struct EngineInner {
    sink_handle: MixerDeviceSink,
    player: Player,
    duration_ms: u64,
    volume: f32,
    has_track: bool,
}

#[derive(Clone)]
pub struct AudioEngine {
    inner: Arc<Mutex<Option<EngineInner>>>,
}

impl AudioEngine {
    pub fn new() -> Self {
        let inner = DeviceSinkBuilder::open_default_sink().ok().map(|handle| {
            let player = Player::connect_new(&handle.mixer());
            player.set_volume(0.85);
            EngineInner {
                sink_handle: handle,
                player,
                duration_ms: 0,
                volume: 0.85,
                has_track: false,
            }
        });
        Self {
            inner: Arc::new(Mutex::new(inner)),
        }
    }

    pub fn play_bytes(&self, bytes: Vec<u8>, fallback_duration_ms: u64) -> Result<u64, String> {
        let mut guard = self.inner.lock().map_err(|_| String::from("Audio engine lock error"))?;
        if guard.is_none() {
            let handle = DeviceSinkBuilder::open_default_sink()
                .map_err(|e| format!("Could not open audio device: {e}"))?;
            let player = Player::connect_new(&handle.mixer());
            player.set_volume(0.85);
            *guard = Some(EngineInner {
                sink_handle: handle,
                player,
                duration_ms: 0,
                volume: 0.85,
                has_track: false,
            });
        }

        let engine = guard.as_mut().ok_or_else(|| String::from("No audio device available"))?;
        let source = Decoder::try_from(Cursor::new(bytes))
            .map_err(|e| format!("Audio decode error: {e}"))?;
        let duration_ms = source
            .total_duration()
            .map(|d| d.as_millis() as u64)
            .filter(|&ms| ms > 0)
            .unwrap_or(fallback_duration_ms);

        let player = Player::connect_new(engine.sink_handle.mixer());
        player.set_volume(engine.volume);
        player.append(source);
        engine.player = player;
        engine.duration_ms = duration_ms;
        engine.has_track = true;
        Ok(duration_ms)
    }

    pub fn stop(&self) {
        if let Ok(mut guard) = self.inner.lock() {
            if let Some(engine) = guard.as_mut() {
                engine.player.stop();
                engine.has_track = false;
            }
        }
    }

    pub fn toggle(&self) -> bool {
        let Ok(mut guard) = self.inner.lock() else {
            return false;
        };
        let Some(engine) = guard.as_mut() else {
            return false;
        };
        if !engine.has_track {
            return false;
        }
        if engine.player.is_paused() {
            engine.player.play();
            true
        } else {
            engine.player.pause();
            false
        }
    }

    pub fn seek_to(&self, position_ms: u64) {
        if let Ok(mut guard) = self.inner.lock() {
            if let Some(engine) = guard.as_mut() {
                if engine.has_track {
                    let clamped = position_ms.min(engine.duration_ms);
                    let _ = engine.player.try_seek(Duration::from_millis(clamped));
                }
            }
        }
    }

    pub fn set_volume(&self, volume: f32) {
        let clamped = volume.clamp(0.0, 1.0);
        if let Ok(mut guard) = self.inner.lock() {
            if let Some(engine) = guard.as_mut() {
                engine.volume = clamped;
                engine.player.set_volume(clamped);
            }
        }
    }

    pub fn snapshot(&self) -> PlaybackSnapshot {
        let Ok(mut guard) = self.inner.lock() else {
            return PlaybackSnapshot::default();
        };
        let Some(engine) = guard.as_mut() else {
            return PlaybackSnapshot::default();
        };
        if !engine.has_track {
            return PlaybackSnapshot::default();
        }
        let empty = engine.player.empty();
        if empty {
            engine.has_track = false;
            return PlaybackSnapshot {
                is_playing: false,
                position_ms: engine.duration_ms,
                duration_ms: engine.duration_ms,
                finished: true,
            };
        }
        PlaybackSnapshot {
            is_playing: !engine.player.is_paused(),
            position_ms: engine.player.get_pos().as_millis() as u64,
            duration_ms: engine.duration_ms,
            finished: false,
        }
    }
}
