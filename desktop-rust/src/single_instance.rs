#[cfg(windows)]
mod imp {
    use std::ffi::c_void;
    use std::sync::OnceLock;

    const ERROR_ALREADY_EXISTS: u32 = 183;
    const EVENT_MODIFY_STATE: u32 = 0x0002;
    const WAIT_OBJECT_0: u32 = 0;

    #[link(name = "kernel32")]
    extern "system" {
        fn CreateMutexW(
            lp_mutex_attributes: *const c_void,
            b_initial_owner: i32,
            lp_name: *const u16,
        ) -> *mut c_void;
        fn GetLastError() -> u32;
        fn CreateEventW(
            lp_event_attributes: *const c_void,
            b_manual_reset: i32,
            b_initial_state: i32,
            lp_name: *const u16,
        ) -> *mut c_void;
        fn OpenEventW(
            dw_desired_access: u32,
            b_inherit_handle: i32,
            lp_name: *const u16,
        ) -> *mut c_void;
        fn SetEvent(h_event: *mut c_void) -> i32;
        fn WaitForSingleObject(h_handle: *mut c_void, dw_milliseconds: u32) -> u32;
        fn CloseHandle(h_object: *mut c_void) -> i32;
    }

    struct InstanceHandles {
        _mutex: usize,
        wake_event: usize,
    }

    static HANDLES: OnceLock<InstanceHandles> = OnceLock::new();

    fn wide(s: &str) -> Vec<u16> {
        s.encode_utf16().chain(std::iter::once(0)).collect()
    }

    pub fn acquire_or_focus_existing() -> bool {
        let mutex_name = wide("Local\\OrbitersDesktopSingleInstance");
        let event_name = wide("Local\\OrbitersDesktopWakeEvent");

        unsafe {
            let mutex = CreateMutexW(std::ptr::null(), 1, mutex_name.as_ptr());
            if mutex.is_null() {
                return true;
            }
            if GetLastError() == ERROR_ALREADY_EXISTS {
                let ev = OpenEventW(EVENT_MODIFY_STATE, 0, event_name.as_ptr());
                if !ev.is_null() {
                    let _ = SetEvent(ev);
                    let _ = CloseHandle(ev);
                }
                let _ = CloseHandle(mutex);
                return false;
            }

            let wake_event = CreateEventW(std::ptr::null(), 0, 0, event_name.as_ptr());
            let _ = HANDLES.set(InstanceHandles {
                _mutex: mutex as usize,
                wake_event: wake_event as usize,
            });
            true
        }
    }

    pub fn take_wake_signal() -> bool {
        let Some(handles) = HANDLES.get() else {
            return false;
        };
        if handles.wake_event == 0 {
            return false;
        }
        unsafe { WaitForSingleObject(handles.wake_event as *mut c_void, 0) == WAIT_OBJECT_0 }
    }
}

#[cfg(not(windows))]
mod imp {
    pub fn acquire_or_focus_existing() -> bool {
        true
    }

    pub fn take_wake_signal() -> bool {
        false
    }
}

pub use imp::{acquire_or_focus_existing, take_wake_signal};
