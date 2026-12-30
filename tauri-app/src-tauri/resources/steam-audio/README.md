# Steam Streaming audio driver (Windows)

MicYou uses Valve's Steam Streaming audio driver as its Windows virtual
microphone path instead of requiring a separate VB-CABLE download:

- `SteamStreamingMicrophone.{inf,sys,cat}` is the device MicYou needs. MicYou
  renders microphone audio into its **playback/render endpoint**, and calls,
  games and streaming apps capture from the same device's **recording/capture
  endpoint**.
- `SteamStreamingSpeakers.{inf,sys,cat}` is Valve's playback sibling, used by
  Steam Link for game audio. It is **not** the virtual microphone and must not
  be selected for microphone routing: its capture side never appears on the
  Microphone endpoint.

Valve's driver defaults are not usable as a microphone cable without
configuration: the Microphone render endpoint starts at 8 channels (the loopback
then decimates, turning 1 kHz into 125 Hz), the capture endpoint starts at
+30 dB (which clips every recording app), and the render and capture sides can
advertise different formats (which makes the loopback resampler produce
extremely loud artifacts). The driver's ring buffer copies raw bytes without
format conversion, so both sides must present the same byte geometry. A 24-bit
packed endpoint is ambiguous because Windows mixes through a 32-bit container
and the engine can choose 24-bit for one side and 32-bit for the other; the raw
ring then misreads the bytes as a periodic explosion. `configure.ps1` therefore
sets both endpoints to stereo 48 kHz 32-bit PCM (matching MicYou's stereo
48 kHz F32LE DSP chain) via `IPolicyConfig::SetDeviceFormat`, applies 0 dB
capture gain via `IAudioEndpointVolume`, disables the per-endpoint exclusive-mode
policy so an application cannot reopen either side with another format, and then
cycles `AudioEndpointBuilder`.

The installer stages both packages with `pnputil /add-driver <inf> /install`
during setup (admin mode), and the onboarding flow can install or repair them
later through the same code path with a single UAC prompt.

## Fallbacks

- **Windows installer.** If either bundled INF file is missing, the installer
  skips driver installation.
- **In-app installation.** MicYou first looks for both INF files in its
  bundled resources. If it cannot find them together, it checks local Steam
  driver directories such as
  `%CommonProgramFiles(x86)%\Steam\drivers\Windows10\x64`.
- **Audio output.** You can install VB-CABLE separately as an alternative.
  In automatic mode, MicYou prefers Steam Streaming Microphone, then a
  detected virtual cable such as VB-CABLE, then the Windows default output.
  If MicYou cannot match a manual selection, it uses the default output
  directly. This may play audio through your speakers.

## Provenance

These files are Valve Software's Steam Link audio drivers, mirrored from
<https://github.com/milo-src/SteamLinkAudioDriver> at commit
`3ec213b905526cd3c54b1a3389b7a08befb2bf97` (the `Steam VAC/drivers/Windows10/x64`
directory). Valve does not publish an official standalone download for them;
they normally arrive with the Steam client. The `.cat` files carry Valve's
WHQL signature and must stay next to the matching `.inf`/`.sys` files.

## SHA-256

```text
a767b5f76a5f9eddde5793b81370280adeddd4658e164798dcd451ede7e1a212  steamstreamingmicrophone.cat
996fe11be464a2be518e4cbab5c46fc7a250c6a67cf705a75ce3bb7b2f2611f4  SteamStreamingMicrophone.inf
0ec2de32da3afbc63ea84e76d1f0322382c273b3162885c7254f3960802b3b5e  SteamStreamingMicrophone.sys
97a03a1567e6913eb7972f96f98fb0284e41d10be1de13a846a1a529c2d4bfc1  steamstreamingspeakers.cat
40899fad06a5f0b23f202e96dec9fed3b7fa38979eeeb5f62613b172e927203b  SteamStreamingSpeakers.inf
ee1ee0d1346328da18d70988f01bd961437e95be5ab82059a28cbcc7d4b23239  SteamStreamingSpeakers.sys
```

Only the Windows x64 build uses this directory. It is copied into the Inno
Setup installer and into `%ProgramFiles%\MicYou\resources\steam-audio\x64`.
