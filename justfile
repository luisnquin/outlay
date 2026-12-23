set shell := ["bash", "-euc"]

apk := "build/outputs/apk/release/outlay-release.apk"

test:
    nix develop -c gradle test --console=plain -q

build:
    nix develop -c gradle assembleRelease --console=plain -q

deploy device: test build
    if command -v phone >/dev/null; then phone app install -t {{device}} {{apk}}; else adb -s {{device}} install -r {{apk}}; fi
