use crate::battly_host::Input;

impl Input {
    // Use the same event path as a keyboard and mouse for both the loading
    // menu and the game. A binding and its text belong to ONE event.
    pub(crate) fn window_event(self) -> Option<WindowEvent> {
        let device_id = DeviceId::dummy();
        Some(match self {
            Input::Key(code, down, label) => {
                let key = match code {
                    314 => KeyCode::F25,
                    _ => horizon_client::keybinds::key_code(&crate::battly_host::key_name(code)?)?,
                };
                WindowEvent::KeyboardInput {
                    device_id,
                    event: winit::event::KeyEvent::battly_button(key, down, label),
                    is_synthetic: true,
                }
            }
            Input::Cursor(x, y) => {
                let scale = winit::platform::android::native_input_scale();
                WindowEvent::CursorMoved {
                    device_id,
                    position: winit::dpi::PhysicalPosition::new(x * scale[0], y * scale[1]),
                }
            }
            Input::Mouse(button, down) => WindowEvent::MouseInput {
                device_id,
                state: if down { ElementState::Pressed } else { ElementState::Released },
                button: match button {
                    0 => MouseButton::Left, 1 => MouseButton::Right, 2 => MouseButton::Middle,
                    3 => MouseButton::Back, 4 => MouseButton::Forward, _ => return None,
                },
            },
            Input::Scroll(x, y) => WindowEvent::MouseWheel {
                device_id, delta: winit::event::MouseScrollDelta::LineDelta(x as f32, y as f32),
                phase: TouchPhase::Moved,
            },
            _ => return None,
        })
    }
}

impl Game<'_> {
    pub(super) fn battly_poll(&mut self, events: &dyn super::event_loop::EventLoopCtl) {
        use crate::battly_host::{self, CAPTURED};
        use std::sync::atomic::Ordering;
        let Some(id) = self.window.as_ref().map(|w| w.id()) else { return };
        battly_host::FPS.store(self.fps.max(0.0).round() as u32, Ordering::Relaxed);
        for input in battly_host::drain() {
            match input {
                Input::Motion(x, y) => {
                    if self.captured && !self.pad_in_menu() {
                        self.mouse.on_move(0.0, 0.0, x, y, true, true);
                    }
                }
                Input::Text(text) => { let _ = self.type_chars_into_screen(&text); }
                Input::Keyboard => self.android_show_keyboard(),
                Input::ToggleMouse => self.capture(!self.captured),
                Input::Release => {
                    self.keys.clear();
                    self.battly_taps.clear();
                    self.physical_keys.clear();
                    self.physical_buttons.clear();
                    self.pad.custom_keys.clear();
                    self.pad.hardware_keys.clear();
                    self.modifiers = Default::default();
                    self.toggles = Default::default();
                    self.left = false;
                    self.right = false;
                }
                other => {
                    let Some(event) = other.window_event() else { continue };
                    let mut pressed = None;
                    if let WindowEvent::KeyboardInput { event, .. } = &event
                        && let winit::keyboard::PhysicalKey::Code(key) = event.physical_key
                    {
                        let down = event.state == ElementState::Pressed;
                        self.press_modifier_key(key, down);
                        if down && self.captured && !self.pad_in_menu() { pressed = Some(key); }
                    }
                    self.handle_window_event(events, id, event);
                    if let Some(key) = pressed {
                        for mapped in self.settings.keys.translate_all(key).into_iter().flatten() {
                            if matches!(mapped, KeyCode::KeyW | KeyCode::KeyA | KeyCode::KeyS |
                                KeyCode::KeyD | KeyCode::Space | KeyCode::ControlLeft | KeyCode::ShiftLeft)
                                && self.keys.contains(&mapped) {
                                self.battly_taps.insert(mapped);
                            }
                        }
                    }
                }
            }
        }
        let playing = self.captured && !self.pad_in_menu();
        if !playing { self.battly_taps.clear(); }
        let size = self.renderer.as_ref().filter(|_| playing)
            .map_or(0, |r| (u64::from(r.config.width) << 32) | u64::from(r.config.height));
        battly_host::VIEWPORT.store(size, Ordering::Relaxed);
        CAPTURED.store(playing, Ordering::Relaxed);
    }
}
