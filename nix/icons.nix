{ lib, runCommand, fetchurl, perl, resvg, libwebp }:
let
  sets = [
    (fetchurl {
      url = "https://registry.npmjs.org/@iconify-json/thesvg-color/-/thesvg-color-1.2.41.tgz";
      hash = "sha256-OSFGbAYdUQ0mOY//i7xBv7EYfxGsmFm/oUDZ+Ig1UEE=";
    })
    (fetchurl {
      url = "https://registry.npmjs.org/@iconify-json/logos/-/logos-1.2.21.tgz";
      hash = "sha256-1LoRi/dZ+ZnnyD2u3e72/rjSXZ/L6RUVGtlJHmN6AwA=";
    })
  ];
in
runCommand "outlay-icons" { nativeBuildInputs = [ perl resvg libwebp ]; } ''
  mkdir -p svg $out/icons
  perl ${./icons.pl} svg ${lib.escapeShellArgs sets}
  render() {
    local slug=$(basename "$2" .svg)
    resvg "$1" 96 "$2" "$slug.png" 2>/dev/null && cwebp -quiet -q 85 "$slug.png" -o "$out/icons/$slug.webp" || echo "skipped $slug"
    rm -f "$slug.png"
  }
  export -f render
  xargs -P "$NIX_BUILD_CORES" -L 1 bash -c 'render "$@"' _ < svg/list
  cp $out/icons/openai-chatgpt.webp $out/icons/chatgpt.webp
  # Peruvian banks and wallets, from their app store icons: no icon set carries them.
  # They replace the sets' own "bbva" and an unrelated "io".
  cp -f ${./banks}/*.webp $out/icons/
''
