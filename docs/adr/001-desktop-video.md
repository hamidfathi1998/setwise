# ADR 001: OpenJFX for the Desktop video feasibility lab

Date: 2026-12-07. Status: accepted for the bounded SW-010 spike; release acceptance
remains subject to runtime, OS and measured coverage gates.

## Context and decision

The shared [video port](../video-player.md) needs real Desktop playback without
placing native dependencies in common code. Use pinned OpenJFX **21.0.13.1**
`javafx.base`, `javafx.graphics`, `javafx.media` and `javafx.swing` in `desktopApp`.
`MediaPlayer` decodes media; `MediaView` renders through `JFXPanel` inside Compose
`SwingPanel`. The shared, localized controls own transport actions, with no separate
native control bar. Existing Kotlin, Compose, Gradle and Android versions are preserved.

A standalone HTTPS playback probe on this macOS arm64 host succeeded before the
dependency was introduced. The four host-classified dependency JARs total 7,080,509
bytes on that host. This bounds the added player dependency, not total installed app
size or future media storage. No external VLC installation, command-line media
process, WebView or downloaded codec pack is required for this selected host.
Those alternatives were not independently benchmarked or certified by this spike.

## Threading, ownership and failure behavior

- The Swing event thread owns the port, state, source generation and a 20-second
  preparation deadline. JavaFX scene/player operations run on the FX application
  thread; callback values return to Swing before changing state.
- Prepare validates the port's HTTPS policy, releases its predecessor and starts
  without autoplay. Old callbacks/deadlines cannot affect the replacement. Invalid
  input never constructs a decoder; retry cannot revive a previous valid source.
- Finite positive native duration establishes readiness. Native errors map to
  `UnsupportedMedia` or `Unavailable`; raw messages and URLs are absent from UI state.
  Retry is explicit, creates fresh native resources and preserves no play intent.
- Seeking clamps to zero/duration; seeking to the end pauses. Replay seeks to zero.
  Position callbacks older than a pending seek cannot overwrite the requested
  position until a native update acknowledges it within one second. This is not
  frame-exact seeking. Background/minimize uses the shared lifecycle pause contract.
- Navigation/disposal detaches the surface and releases native resources once.
  Reopening owns a fresh Idle player. The FX toolkit remains available between lab
  visits and exits when the application closes. No background playback is promised.
- JavaFX may return no Swing `AccessibleContext`. Updating an optional native
  accessible name must tolerate that; the surrounding shared media surface supplies
  the localized Compose semantics. This is not OS screen-reader certification.

## Native runtime and packaging

Build on the target OS/architecture; the Gradle host mapping selects exactly one
classifier and disables Maven profile/transitive classifier inference:

| Build host | OpenJFX classifier | Playback verification |
| --- | --- | --- |
| macOS arm64 | `mac-aarch64` | Available host; evidence in the playback report |
| macOS x86_64 | `mac` | Not tested |
| Linux x86_64 | `linux` | Not tested |
| Linux arm64 | `linux-aarch64` | Not tested |
| Windows x86_64 | `win` | Not tested |

Other combinations fail configuration with an explicit unsupported-host message.
A classifier being available is not proof of decoder or installer compatibility.
Windows arm64 is not silently mapped to a foreign native runtime.

The app image bundles its Java 21 runtime and native-classified JavaFX JARs. The
declared jlink modules are `java.desktop`, `java.instrument`, `java.logging`,
`java.xml`, `jdk.crypto.ec`, `jdk.unsupported` and `jdk.unsupported.desktop`;
their dependencies are included by jlink. `jdk.crypto.ec` retains the EC TLS
provider needed for ordinary HTTPS. No trust-all TLS handler, custom CA or disabled
certificate check is introduced. JavaFX loads its native libraries from the
packaged classifier artifacts using its normal extraction/cache mechanism, which
requires a writable process temp/cache location.

The inspected macOS media artifacts contain `libjfxmedia_avf`, `libjfxmedia`,
`libgstreamer-lite`, `libglib-lite` and `libfxplugins`. The host provides Apple's
media/graphics frameworks and native codec support. Linux additionally needs its
display/GTK, graphics, audio and compatible media-system libraries; Windows needs
its corresponding graphics/media services. Exact supported distribution versions
and clean-machine prerequisites are unverified. The upstream
[JavaFX media reference](https://openjfx.io/javadoc/21/javafx.media/javafx/scene/media/package-summary.html)
describes formats and protocols; its capability table is not a tested SetWise matrix.

Compose currently packages JavaFX on the classpath. JavaFX emits
`Unsupported JavaFX configuration: classes were loaded from 'unnamed module ...'`.
Keep that warning visible. A passing host smoke does not establish upstream support
for this launch configuration or remove the need to evaluate module-path packaging
before a production player decision.

## License and media

OpenJFX is published under **GPL version 2 with the Classpath Exception**. SetWise
does not modify its library or native binaries. Preserve the actual upstream
license, additional-license information, assembly exception and included graphics/
media third-party notices under
[the packaged legal directory](../../desktopApp/src/main/resources/META-INF/setwise-licenses/openjfx/NOTICE.txt).
That notice identifies the exact upstream source commit
`5497f2f46abff58bea405b310fb6c9670686709e` (21.0.13.1+1). External evidence records
original/bundled hashes; only trailing whitespace was normalized. Included native
third-party components retain their own notice/license terms, including LGPL
notices. No codec-patent, commercial distribution or legal-review approval is inferred.

Use the same unmodified **Sintel trailer**, © Blender Foundation,
`durian.blender.org`, [CC BY 3.0](https://durian.blender.org/sharing/), via the W3C
HTTPS mirror as Android. Its complete credit is visible in the lab. Large media,
recordings and downloaded native artifacts remain outside Git. The Ogg sample
exercises an unsupported container/codec path; a missing MP4 path exercises HTTPS
failure. They are public development fixtures, not authorized workout content.

## Consequences and remaining gates

This implementation supplies a real Desktop adapter while keeping shared controls,
English/Persian direction and Light/Dark/System lab state. Durable preferences,
private media authorization, adaptive streaming, DRM, subtitle selection, other
codec profiles, installer signing/notarization and other OS playback need their own
evidence. The lab does not claim these production capabilities.

Meaningful adapter tests and actual app-image smoke supplement one another. Neither
proves real **100% first-party line and branch coverage** of the adapter, FX bridge
or handwritten UI. SW-015 instrumentation/source mapping remains a blocking gate;
no handwritten files are excluded. See [Desktop playback verification](../desktop-video.md)
for exact commands, observed behavior and retained failed attempts.
