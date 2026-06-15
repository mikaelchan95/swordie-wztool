# Credits & Licensing

This project is licensed **GPL-3.0-or-later** (see [LICENSE](LICENSE)) because it
incorporates JWzLib, which is GPL-3.0.

## JWzLib

The entire `net.swordie.ms.jwzlib` package is **JWzLib** by **Brenterino**
(`brent@zygon.dev`) — a MapleStory WZ File Parser, licensed under the GNU General
Public License v3 (or later). Each source file retains its original GPL header.

Modifications made in this repository (marked per GPL §5):

- `jwzlib/WzProperty.java` — `PARSE_AUDIO_VIDEO_PIC` made non-final, and canvas/
  sound byte retention gated behind it (off by default) so the tool can decode
  images/audio on demand.
- `jwzlib/WzFile.java` — the supplementary `resources/Data.wz` overlay is now
  optional (skipped when the file is absent) so the tool runs standalone.

## SwordieMS

`net.swordie.ms.ServerConstants` here is a minimal standalone shim providing only
the WZ path/version constants. Those conventions come from SwordieMS,
© 2018 The Swordie Authors, MIT-licensed. MIT is GPL-compatible, so the values are
redistributed here under GPL-3.0.

## WzTool

`net.swordie.ms.cli.WzTool` is original code for this project, GPL-3.0.

## Not included

MapleStory client `.wz` files are the property of Nexon and are **not** part of
this repository. Provide your own.
