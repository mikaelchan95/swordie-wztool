# swordie-wztool

A standalone command-line tool for inspecting and extracting MapleStory `.wz`
data files: browse the node tree, dump subtrees to JSON, search, and export
`canvas` images to PNG and `sound` nodes to MP3.

It reuses [JWzLib](#credits) — the WZ parser from the SwordieMS server emulator —
so it reads the same v2xx client files SwordieMS targets.

> **License:** GPL-3.0-or-later. This tool bundles JWzLib, which is GPL-3.0, so the
> combined work is GPL-3.0. See [LICENSE](LICENSE) and [CREDITS.md](CREDITS.md).

## Requirements

- **JDK 21+** — no other runtime dependencies (pure JDK).
- Your own MapleStory client `.wz` files. **They are not included** (they are
  Nexon's property). Put them in a `wz/` directory and run the tool from its parent.

## Build

With Maven:

```bash
mvn package          # -> target/wztool.jar
```

Or with just a JDK (no Maven):

```bash
javac -d out $(find src/main/java -name '*.java')
```

## Usage

Run from a directory that contains your `wz/` folder:

```bash
java -jar target/wztool.jar <command> ...
# or via the wrapper:
./wztool <command> ...          # bash / Git Bash
.\wztool.bat <command> ...      # Windows cmd / PowerShell
```

| Command | Description |
|---|---|
| `ls <wz> [path] [--json]` | list a node's children |
| `cat <wz> <path> [--json]` | print a node + its immediate children, with typed values |
| `export <wz> [path] [--depth N] [-o file]` | dump a node subtree as JSON |
| `find <wz> <pattern> [--under p] [--values] [--regex] [--limit N] [--json]` | search node names (and, with `--values`, string values) |
| `extract <wz> [path] [-o dir]` | export `canvas` nodes to PNG and `sound` nodes to MP3 |

`<wz>` is a path (`wz/Character.wz`) or a bare name (`Character`). A path segment
also matches with a `.img` suffix appended, so `Accessory/01010001` resolves to
`Accessory/01010001.img`. `--json` makes `ls`/`cat`/`find` emit machine-readable
JSON (`export` is always JSON) — handy for scripting and agentic tooling.

### Examples

```bash
java -jar target/wztool.jar ls Character
java -jar target/wztool.jar cat Character Accessory/01010001/info --json
java -jar target/wztool.jar export Skill 1000/skill --depth 3 -o skill.json
java -jar target/wztool.jar find Character icon --under Accessory/01010001.img --json
java -jar target/wztool.jar extract Sound UI.img -o assets
```

## Notes

- Image (`canvas`) and audio (`sound`) bytes are decoded only by `extract`;
  `ls`/`cat`/`export` show them as metadata, which keeps listing fast.
- An optional `resources/Data.wz` overlay is used if present; the tool runs fine
  without it.
- Not affiliated with or endorsed by Nexon. Use only with WZ files you are
  entitled to read.

## Credits

See [CREDITS.md](CREDITS.md). In short: WZ parsing is JWzLib by Brenterino
(GPL-3.0); the path/version constants follow SwordieMS (MIT).
