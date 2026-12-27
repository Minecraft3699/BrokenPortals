"""Run with Python 3.9+ from the BrokenPortals repository root using Linux Docker."""
from pathlib import Path
import os
import subprocess
import tempfile
import zipfile

CRATE = Path.cwd() / "natives/portal_rapier"

OUTPUT = Path.cwd() / "src/main/resources/natives/portal_rapier/portal_rapier_binaries.zip"

TOOLCHAIN = "nightly-2026-01-29"

IMAGES = {
    "zigbuild": "messense/cargo-zigbuild@sha256:4c18634a3d9c7775683b0f1e313584770d32216623a1273a104b634fa294bf4c",
    "xwin": "messense/cargo-xwin@sha256:f3e680c963eff35f77908c78d97ac095d4bef1f69e4fe200447576b34cd251cb",
}

PLATFORMS = {
    "linux": ("zigbuild", "unknown-linux-gnu", "libportal_rapier.so"),
    "macos": ("zigbuild", "apple-darwin", "libportal_rapier.dylib"),
    "windows": ("xwin", "pc-windows-msvc", "portal_rapier.dll"),
}

CPUS = ("x86_64", "aarch64")

JNI = b"Java_dev_dominiklol_brokenportals_impl_compat_sable_natives_PortalRapierNatives_"

METHODS = (b"mountedTransitVersion", b"updateImageTransform", b"setRimHost")

BUILD = """
rustup toolchain install "$RUST_TOOLCHAIN" --profile minimal
while [ "$#" -gt 0 ]; do
    triple=$1
    library=$2
    output=$3
    shift 3
    rustup target add --toolchain "$RUST_TOOLCHAIN" "$triple"
    case "$triple" in
        *-linux-gnu) cargo zigbuild --release --locked --target "$triple.2.17" ;;
        *-apple-darwin) cargo zigbuild --release --locked --target "$triple" ;;
        *-windows-msvc) cargo xwin build --release --locked --target "$triple" ;;
        *) exit 2 ;;
    esac
    install -m 644 "$CARGO_TARGET_DIR/$triple/release/$library" "/dist/$output"
done
"""


def filename(system, cpu):
    return f"portal_rapier_{cpu}_{system}{Path(PLATFORMS[system][2]).suffix}"


def build(builder, stage):
    args = [
        "docker", "run", "--rm", "--platform", "linux/amd64",
        "--dns", "1.1.1.1",
        "--dns", "8.8.8.8",
        "-v", f"{CRATE}:/io:ro", "-v", f"{stage}:/dist",
        "-w", "/io/rapier", "-e", f"RUST_TOOLCHAIN={TOOLCHAIN}",
        "-e", f"RUSTUP_TOOLCHAIN={TOOLCHAIN}",
        "-e", "CARGO_TARGET_DIR=/tmp/portal-target",
    ]
    if builder == "xwin":
        args.extend(["-e", "XWIN_SDK_VERSION=10.0.22621"])
    args.extend(["--entrypoint", "/bin/sh", IMAGES[builder], "-ec", BUILD, "build"])
    for system, (tool, suffix, library) in PLATFORMS.items():
        if tool == builder:
            for cpu in CPUS:
                args.extend([f"{cpu}-{suffix}", library, filename(system, cpu)])
    subprocess.run(args, check=True)


def check_binary(data, system, cpu):
    if system == "linux":
        machine = {"x86_64": 62, "aarch64": 183}[cpu]
        valid = data.startswith(b"\x7fELF\x02\x01") and int.from_bytes(data[18:20], "little") == machine
    elif system == "macos":
        machine = {"x86_64": 0x01000007, "aarch64": 0x0100000C}[cpu]
        valid = data.startswith(b"\xcf\xfa\xed\xfe") and int.from_bytes(data[4:8], "little") == machine
    else:
        offset = int.from_bytes(data[60:64], "little")
        machine = {"x86_64": 0x8664, "aarch64": 0xAA64}[cpu]
        valid = data.startswith(b"MZ") and data[offset:offset+6] == b"PE\0\0" + machine.to_bytes(2, "little")
    if not valid:
        raise ValueError(f"Unexpected binary format or CPU for {system} {cpu}")
    for method in METHODS:
        if JNI + method not in data:
            raise ValueError(f"{system} {cpu} lacks {method.decode()} — check the mounted transit patch")


def pack(stage, output):
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output.parent) as tmp:
        bundle = Path(tmp) / output.name
        with zipfile.ZipFile(bundle, "w") as archive:
            for system in PLATFORMS:
                for cpu in CPUS:
                    name = filename(system, cpu)
                    data = (stage / name).read_bytes()
                    check_binary(data, system, cpu)
                    info = zipfile.ZipInfo(name, date_time=(2026, 1, 1, 0, 0, 0))
                    info.external_attr = 0o644 << 16
                    archive.writestr(info, data, compress_type=zipfile.ZIP_DEFLATED, compresslevel=9)
                    print("Checked", name)
        with zipfile.ZipFile(bundle) as archive:
            if len(archive.namelist()) != 6 or archive.testzip() is not None:
                raise RuntimeError("Archive verification failed")
        os.replace(bundle, output)
    print("Updated", output)


def main():
    if not (CRATE / "rapier/Cargo.toml").is_file() or not (CRATE / "Cargo.lock").is_file():
        raise SystemExit("Run from the repository root containing natives/portal_rapier")
    if not (Path.cwd() / "src/main/resources").is_dir():
        raise SystemExit("Expected src/main/resources in the repository root")
    subprocess.run(["docker", "info"], stdout=subprocess.DEVNULL, check=True)
    with tempfile.TemporaryDirectory(prefix="portal-build-", dir=Path.cwd()) as temp:
        stage = Path(temp)
        for builder in IMAGES:
            build(builder, stage)
        pack(stage, OUTPUT)


if __name__ == "__main__":
    main()
