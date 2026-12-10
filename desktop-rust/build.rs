fn main() {
    #[cfg(target_os = "windows")]
    {
        println!("cargo:rerun-if-changed=assets/orbiters.ico");
        println!("cargo:rerun-if-changed=assets/orbiters.manifest");
        let mut res = winresource::WindowsResource::new();
        res.set_icon("assets/orbiters.ico");
        res.set_manifest_file("assets/orbiters.manifest");
        res.compile().expect("Failed to embed Windows resources");
    }
}
