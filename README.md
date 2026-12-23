# Outlay

A private Android calendar of your subscriptions and recurring bills: what you pay for, what each month and year costs, and when each one charges next.

<img src="docs/screenshot.png" width="320" alt="Outlay showing a month calendar with the active subscriptions below it">

Your data stays on the phone. There is no account, server or sync, and the app goes online only to fetch an icon from a URL you type. English and Spanish.

## Install

Download the APK from [Releases](https://github.com/luisnquin/outlay/releases/latest) and open it on the phone. It needs Android 10 or later.

Uninstalling the app deletes your data. Back it up with `outlay pull` below.

## Use it from a computer

The `outlay` command reads and writes the subscriptions over USB or wireless debugging. It needs [Nix](https://nixos.org/download) with flakes and `adb`, on x86-64 Linux or an Apple silicon Mac.

```sh
export OUTLAY_DEVICE=<serial>                               # from `adb devices`
nix run github:luisnquin/outlay -- pull > backup.json
nix run github:luisnquin/outlay -- push backup.json
nix run github:luisnquin/outlay -- --help                   # every command and the data format
```

A coding agent can do this for you, for example from your receipts. Point it at [AGENTS.md](AGENTS.md).

## Build

```sh
nix develop -c just build
nix develop -c just deploy <serial>
```

A build of your own is signed with your own key, so Android will not install it over the one from Releases.

## License

[MIT](LICENSE). The font is Bricolage Grotesque, under the [OFL](src/main/assets/bricolage-OFL.txt). Logos belong to their owners.
