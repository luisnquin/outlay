{
  description = "Outlay: a private calendar of your subscriptions";

  inputs.nixpkgs.url = "github:NixOS/nixpkgs/nixos-unstable";

  outputs = { self, nixpkgs }:
    let
      forAll = f: nixpkgs.lib.genAttrs [ "x86_64-linux" "aarch64-darwin" ] (system:
        f (import nixpkgs {
          inherit system;
          config = { allowUnfree = true; android_sdk.accept_license = true; };
        }));
    in
    {
      packages = forAll (pkgs: rec {
        icons = pkgs.callPackage ./nix/icons.nix { };
        default = pkgs.writeShellApplication {
          name = "outlay";
          runtimeInputs = [ pkgs.jq pkgs.resvg pkgs.libwebp ];
          runtimeEnv.OUTLAY_ICONS = icons;
          text = builtins.readFile ./bin/outlay;
        };
      });

      devShells = forAll (pkgs:
        let
          sdk = (pkgs.androidenv.composeAndroidPackages {
            platformVersions = [ "37.0" ];
            buildToolsVersions = [ "36.0.0" ];
          }).androidsdk;
        in
        {
          default = pkgs.mkShell rec {
            packages = [ pkgs.gradle_9 pkgs.jdk21 pkgs.just ];
            JAVA_HOME = pkgs.jdk21.home;
            ANDROID_HOME = "${sdk}/libexec/android-sdk";
            ANDROID_SDK_ROOT = ANDROID_HOME;
            # The aapt2 from Maven is a generic linux binary that NixOS cannot run.
            GRADLE_OPTS = "-Dorg.gradle.project.android.aapt2FromMavenOverride=${ANDROID_HOME}/build-tools/36.0.0/aapt2";
            OUTLAY_ICONS = self.packages.${pkgs.stdenv.hostPlatform.system}.icons;
          };
        });
    };
}
