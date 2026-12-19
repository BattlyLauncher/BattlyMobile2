//! Battly's native-only host. No launcher UI, mod browser or account picker.
use jni::{JNIEnv, objects::{JClass, JObject, JString, JValue}, sys::{jboolean, jdouble, jint, jstring}};
use std::{collections::VecDeque, path::PathBuf, sync::{Mutex, atomic::{AtomicBool, AtomicU32, AtomicU64, Ordering}}};

pub static CAPTURED: AtomicBool = AtomicBool::new(false);
pub static FPS: AtomicU32 = AtomicU32::new(0);
pub static VIEWPORT: AtomicU64 = AtomicU64::new(0);
pub static INPUT: Mutex<VecDeque<Input>> = Mutex::new(VecDeque::new());
pub enum Input {
    Key(i32, bool, Option<char>), Cursor(f64, f64), Motion(f64, f64), Mouse(i32, bool),
    Scroll(f64, f64), Text(String), Keyboard, Release, ToggleMouse,
}

pub fn drain() -> VecDeque<Input> {
    std::mem::take(&mut *INPUT.lock().unwrap_or_else(|e| e.into_inner()))
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_net_kdt_pojavlaunch_horizon_HorizonNative_apiVersion(
    _env: JNIEnv, _class: JClass,
) -> jint { 1 }

#[unsafe(no_mangle)]
pub extern "system" fn Java_net_kdt_pojavlaunch_horizon_HorizonNative_isCaptured(
    _env: JNIEnv, _class: JClass,
) -> jboolean { CAPTURED.load(Ordering::Relaxed) as jboolean }

#[unsafe(no_mangle)]
pub extern "system" fn Java_net_kdt_pojavlaunch_horizon_HorizonNative_fps(
    _env: JNIEnv, _class: JClass,
) -> jint { FPS.load(Ordering::Relaxed) as jint }

#[unsafe(no_mangle)]
pub extern "system" fn Java_net_kdt_pojavlaunch_horizon_HorizonNative_hotbarSlot(
    _env: JNIEnv, _class: JClass, x: jdouble, y: jdouble,
) -> jint {
    let size = VIEWPORT.load(Ordering::Relaxed);
    if size == 0 { return -1; }
    let batch = horizon_client::hud::HudBatch::new([(size >> 32) as u32, size as u32]);
    horizon_client::touch::hotbar_slot(batch.width, batch.height,
        [x as f32 * batch.width, y as f32 * batch.height]).map_or(-1, |slot| slot as jint)
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_net_kdt_pojavlaunch_horizon_HorizonNative_input(
    mut env: JNIEnv, _class: JClass, kind: jint, code: jint, x: jdouble, y: jdouble, text: JString,
) {
    if !x.is_finite() || !y.is_finite() { return; }
    let event = match kind {
        1 => Input::Key(code, x != 0.0, char::from_u32(y as u32).filter(|c| !c.is_control())),
        2 => Input::Cursor(x, y), 3 => Input::Motion(x, y),
        4 => Input::Mouse(code, x != 0.0), 5 => Input::Scroll(x, y),
        6 => match env.get_string(&text) { Ok(s) => Input::Text(s.to_string_lossy().into_owned()), Err(_) => return },
        7 => Input::Keyboard, 8 => Input::Release, 9 => Input::ToggleMouse, _ => return,
    };
    let mut queue = INPUT.lock().unwrap_or_else(|e| e.into_inner());
    if queue.len() >= 4096 { queue.clear(); queue.push_back(Input::Release); }
    queue.push_back(event);
}

#[unsafe(no_mangle)]
pub extern "system" fn Java_net_kdt_pojavlaunch_horizon_HorizonNative_prepare(
    mut env: JNIEnv, _class: JClass, home: JString, callback: JObject,
) -> jstring {
    let result = (|| -> Result<(), String> {
        let home = PathBuf::from(env.get_string(&home).map_err(|e| e.to_string())?.to_string_lossy().into_owned());
        if !home.is_absolute() { return Err("Horizon home must be absolute".into()); }
        std::fs::create_dir_all(&home).map_err(|e| e.to_string())?;
        if horizon_client::official_install::ready(&home) {
            horizon_client::android_resources::repair_structure_transforms(&home.join("engine-data.zip"),
                &home.join(".local/horizon-client").join(horizon_core::VANILLA_VERSION)).map_err(|e| e.to_string())?;
            return Ok(());
        }
        let vm = env.get_java_vm().map_err(|e| e.to_string())?;
        let callback = env.new_global_ref(callback).map_err(|e| e.to_string())?;
        horizon_client::official_install::install_with_progress(&home, |progress| {
            if let Ok(mut thread) = vm.attach_current_thread() {
                if thread.call_method(callback.as_obj(), "onProgress", "(IJJ)V", &[
                    JValue::Int(progress.stage as i32), JValue::Long(progress.done as i64),
                    JValue::Long(progress.total as i64),
                ]).is_err() { let _ = thread.exception_clear(); }
            }
        }).map_err(|e| e.to_string())
    })();
    match result {
        Ok(()) => std::ptr::null_mut(),
        Err(error) => env.new_string(error).map(|s| s.into_raw()).unwrap_or(std::ptr::null_mut()),
    }
}

pub struct NativeGame(Box<dyn winit::application::ApplicationHandler>);
impl winit::application::ApplicationHandler for NativeGame {
    fn resumed(&mut self, e: &winit::event_loop::ActiveEventLoop) { self.0.resumed(e); }
    fn suspended(&mut self, e: &winit::event_loop::ActiveEventLoop) { self.0.suspended(e); }
    fn window_event(&mut self, e: &winit::event_loop::ActiveEventLoop, id: winit::window::WindowId, event: winit::event::WindowEvent) { self.0.window_event(e, id, event); }
    fn device_event(&mut self, e: &winit::event_loop::ActiveEventLoop, id: winit::event::DeviceId, event: winit::event::DeviceEvent) { self.0.device_event(e, id, event); }
    fn about_to_wait(&mut self, e: &winit::event_loop::ActiveEventLoop) {
        self.0.about_to_wait(e);
        // The upstream Android launcher normally consumes Quit. Battly hosts the
        // game directly, so let winit run exiting() and finish the world save.
        if horizon_client::android_runtime::take_launcher_return() {
            e.exit();
        }
    }
    fn new_events(&mut self, e: &winit::event_loop::ActiveEventLoop, cause: winit::event::StartCause) { self.0.new_events(e, cause); }
    fn exiting(&mut self, e: &winit::event_loop::ActiveEventLoop) { self.0.exiting(e); }
    fn memory_warning(&mut self, e: &winit::event_loop::ActiveEventLoop) { self.0.memory_warning(e); }
}

pub fn game(home: &std::path::Path) -> horizon_client::Result<NativeGame> {
    let value: serde_json::Value = serde_json::from_slice(&std::fs::read(home.join("battly-launch.json"))?)?;
    if !horizon_client::official_install::ready(home) { return Err("Battly must install Horizon resources before launch".into()); }
    crate::configure_input_mode(crate::catalog::InputHost::KeyboardMouse);
    crate::display::set_scale(crate::display::RenderScale::new(
        value["resolution_percent"].as_u64().unwrap_or(100).clamp(25, 100) as u32));
    crate::game_launch::start(crate::game_launch::LaunchRequest {
        resources: home.join(".local/horizon-client").join(horizon_core::VANILLA_VERSION),
        game_home: home.to_owned(), session_file: None,
        offline_name: value["name"].as_str().unwrap_or("Steve").to_owned(),
        server: String::new(), control_socket: None, extra_arguments: Vec::new(),
        open_gl: value["open_gl"].as_bool().unwrap_or(false), gpu_batching: false,
    }).map(NativeGame)
}

pub fn key_name(code: i32) -> Option<String> {
    let suffix = match code {
        65..=90 => return Some(format!("key.keyboard.{}", (code as u8 as char).to_ascii_lowercase())),
        48..=57 => return Some(format!("key.keyboard.{}", code as u8 as char)),
        290..=313 => return Some(format!("key.keyboard.f{}", code - 289)),
        161 => "world.1", 162 => "international1",
        320..=329 => return Some(format!("key.keyboard.keypad.{}", code - 320)),
        32 => "space", 256 => "escape", 257 => "enter", 258 => "tab", 259 => "backspace",
        260 => "insert", 261 => "delete", 262 => "right", 263 => "left", 264 => "down", 265 => "up",
        266 => "page.up", 267 => "page.down", 268 => "home", 269 => "end",
        280 => "caps.lock", 281 => "scroll.lock", 282 => "num.lock", 283 => "print.screen", 284 => "pause",
        330 => "keypad.period", 331 => "keypad.divide", 332 => "keypad.multiply", 333 => "keypad.subtract",
        334 => "keypad.add", 335 => "keypad.enter", 336 => "keypad.equal", 348 => "menu",
        340 => "left.shift", 341 => "left.control", 342 => "left.alt", 343 => "left.win",
        344 => "right.shift", 345 => "right.control", 346 => "right.alt", 347 => "right.win",
        39 => "apostrophe", 44 => "comma", 45 => "minus", 46 => "period", 47 => "slash",
        59 => "semicolon", 61 => "equal", 91 => "left.bracket", 92 => "backslash", 93 => "right.bracket", 96 => "grave.accent",
        _ => return None,
    };
    Some(format!("key.keyboard.{suffix}"))
}

pub fn open_controls() {
    crate::APP.with(|slot| {
        let slot = slot.borrow();
        let Some(app) = slot.as_ref() else { return };
        let Ok(vm) = (unsafe { jni::JavaVM::from_raw(app.vm_as_ptr().cast()) }) else { return };
        let Ok(mut env) = vm.attach_current_thread() else { return };
        let activity = unsafe { JObject::from_raw(app.activity_as_ptr().cast()) };
        if env.call_method(&activity, "requestControlsEditor", "()V", &[]).is_err() {
            let _ = env.exception_clear();
            log::warn!("Cannot open Battly's control editor");
        }
    });
}
