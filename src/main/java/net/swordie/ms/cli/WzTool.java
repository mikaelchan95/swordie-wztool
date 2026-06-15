/*
 * WzTool - command-line inspector/extractor for MapleStory .wz files.
 * Copyright (C) 2026 mikaelchan95
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * Built on JWzLib (net.swordie.ms.jwzlib) by Brenterino, also GPL-3.0.
 */
package net.swordie.ms.cli;

import net.swordie.ms.ServerConstants;
import net.swordie.ms.jwzlib.WzDirectory;
import net.swordie.ms.jwzlib.WzFile;
import net.swordie.ms.jwzlib.WzImage;
import net.swordie.ms.jwzlib.WzObject;
import net.swordie.ms.jwzlib.WzProperty;
import net.swordie.ms.jwzlib.common.MP3;
import net.swordie.ms.jwzlib.common.PNG;
import net.swordie.ms.jwzlib.common.WzDataTool;

import javax.imageio.ImageIO;
import java.awt.Point;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Standalone command-line tool for inspecting MapleStory .wz files. It reuses the
 * vendored jwzlib parser the loaders use, and is not part of the server runtime.
 *
 * <pre>
 *   ls      &lt;wz&gt; [path] [--json]                 list a node's children
 *   cat     &lt;wz&gt; &lt;path&gt; [--json]                 print a node + its immediate children
 *   export  &lt;wz&gt; [path] [--depth N] [-o file]    dump a node subtree as JSON
 *   find    &lt;wz&gt; &lt;pattern&gt; [--under p] [--values] [--regex] [--limit N] [--json]
 *   extract &lt;wz&gt; [path] [-o dir]                 export canvas-&gt;PNG and sound-&gt;MP3
 * </pre>
 *
 * {@code <wz>} may be a path ({@code wz/Character.wz}) or a bare name ({@code Character}).
 * Image nodes carry a {@code .img} suffix; a path segment also matches with {@code .img}
 * appended, so {@code Accessory/01010001} resolves to {@code Accessory/01010001.img}.
 * Run from the project root (paths resolve against {@link ServerConstants#WZ_DIR}).
 *
 * <p>For agentic use, pass {@code --json} (ls/cat/find) or use {@code export}: every
 * command then emits machine-readable JSON on stdout. Human-formatted output is the
 * default when {@code --json} is absent.
 */
public final class WzTool {

	private static final java.util.Set<String> VALUE_OPTS =
			java.util.Set.of("-o", "--depth", "--under", "--limit");

	private WzTool() {
	}

	public static void main(String[] args) {
		if (args.length < 2) {
			usage();
			return;
		}
		String cmd = args[0];
		String wz = resolveWz(args[1]);
		List<String> rest = new ArrayList<>();
		for (int i = 2; i < args.length; i++) {
			rest.add(args[i]);
		}
		try {
			switch (cmd) {
				case "ls":      ls(wz, rest); break;
				case "cat":     cat(wz, rest); break;
				case "export":  export(wz, rest); break;
				case "find":    find(wz, rest); break;
				case "extract": extract(wz, rest); break;
				default:
					System.err.println("Unknown command: " + cmd);
					usage();
					System.exit(2);
			}
		} catch (Exception e) {
			System.err.println("error: " + e.getMessage());
			e.printStackTrace();
			System.exit(1);
		}
	}

	// ---- commands ---------------------------------------------------------

	private static void ls(String wz, List<String> rest) {
		String path = firstPositional(rest);
		WzObject<?, ?> node = require(open(wz), path);
		Map<String, WzObject<?, ?>> children = childrenOf(node);
		if (flag(rest, "--json")) {
			StringBuilder sb = new StringBuilder("[");
			if (children != null) {
				boolean first = true;
				for (WzObject<?, ?> c : children.values()) {
					if (!first) {
						sb.append(',');
					}
					first = false;
					sb.append(childJson(c));
				}
			}
			System.out.println(sb.append(']'));
			return;
		}
		if (children == null || children.isEmpty()) {
			System.out.println("(" + typeLabel(node) + ", no children) " + valueLabel(node));
			return;
		}
		for (WzObject<?, ?> c : children.values()) {
			System.out.printf("%-28s %-14s %s%n", c.getName(), "[" + typeLabel(c) + "]", valueLabel(c));
		}
	}

	private static void cat(String wz, List<String> rest) {
		String path = firstPositional(rest);
		if (path == null) {
			System.err.println("cat requires a <path>");
			System.exit(2);
		}
		WzObject<?, ?> node = require(open(wz), path);
		Map<String, WzObject<?, ?>> children = childrenOf(node);
		if (flag(rest, "--json")) {
			StringBuilder sb = new StringBuilder("{\"name\":").append(quote(node.getName()));
			sb.append(",\"type\":").append(quote(typeLabel(node)));
			if (node instanceof WzProperty) {
				sb.append(",\"value\":").append(jsonValue((WzProperty<?>) node));
			}
			sb.append(",\"children\":[");
			if (children != null) {
				boolean first = true;
				for (WzObject<?, ?> c : children.values()) {
					if (!first) {
						sb.append(',');
					}
					first = false;
					sb.append(childJson(c));
				}
			}
			System.out.println(sb.append("]}"));
			return;
		}
		System.out.println(path + "  [" + typeLabel(node) + "]  " + valueLabel(node));
		if (children != null && !children.isEmpty()) {
			System.out.println("children:");
			for (WzObject<?, ?> c : children.values()) {
				System.out.printf("  %-26s %-14s %s%n", c.getName(), "[" + typeLabel(c) + "]", valueLabel(c));
			}
		}
	}

	private static void export(String wz, List<String> rest) throws IOException {
		String path = firstPositional(rest);
		int depth = intOpt(rest, "--depth", -1);
		String out = strOpt(rest, "-o", null);
		WzObject<?, ?> node = require(open(wz), path);
		StringBuilder sb = new StringBuilder();
		toJson(node, sb, 0, depth);
		if (out != null) {
			try (PrintWriter w = new PrintWriter(out, StandardCharsets.UTF_8)) {
				w.print(sb);
			}
			System.out.println("wrote " + out + " (" + sb.length() + " bytes)");
		} else {
			System.out.println(sb);
		}
	}

	private static void find(String wz, List<String> rest) {
		String pattern = firstPositional(rest);
		if (pattern == null) {
			System.err.println("find requires a <pattern>");
			System.exit(2);
		}
		String under = strOpt(rest, "--under", null);
		boolean values = flag(rest, "--values");
		boolean regex = flag(rest, "--regex");
		boolean json = flag(rest, "--json");
		int limit = intOpt(rest, "--limit", 200);
		WzObject<?, ?> start = require(open(wz), under);
		Pattern pat = regex ? Pattern.compile(pattern, Pattern.CASE_INSENSITIVE) : null;
		String needle = pattern.toLowerCase();
		int[] count = {0};
		List<String> jsonOut = json ? new ArrayList<>() : null;
		walkFind(start, under == null ? "" : under, pat, needle, values, limit, count, jsonOut);
		if (json) {
			System.out.println("[" + String.join(",", jsonOut) + "]");
		} else {
			System.err.println("(" + count[0] + " match" + (count[0] == 1 ? "" : "es")
					+ (limit > 0 && count[0] >= limit ? "; limit reached, raise --limit" : "") + ")");
		}
	}

	private static void extract(String wz, List<String> rest) {
		WzProperty.PARSE_AUDIO_VIDEO_PIC = true; // retain canvas/sound bytes during parse
		String path = firstPositional(rest);
		File base = new File(strOpt(rest, "-o", "wz-extract"));
		WzObject<?, ?> node = require(open(wz), path);
		int[] counts = new int[4]; // png, mp3, errors, canvas-without-data
		walkExtract(node, path == null ? "" : sanitizePath(path), base, counts);
		System.out.println("extracted: " + counts[0] + " png, " + counts[1] + " mp3"
				+ (counts[2] > 0 ? ", " + counts[2] + " errors" : "")
				+ (counts[3] > 0 ? ", " + counts[3] + " canvas w/o data" : "")
				+ " -> " + base.getPath());
	}

	// ---- traversal --------------------------------------------------------

	private static void toJson(WzObject<?, ?> node, StringBuilder sb, int depth, int maxDepth) {
		sb.append("{\"name\":").append(quote(node.getName()));
		sb.append(",\"type\":").append(quote(typeLabel(node)));
		if (node instanceof WzProperty) {
			sb.append(",\"value\":").append(jsonValue((WzProperty<?>) node));
		}
		Map<String, WzObject<?, ?>> children = childrenOf(node);
		boolean canDescend = maxDepth < 0 || depth < maxDepth;
		if (children != null && !children.isEmpty() && canDescend) {
			sb.append(",\"children\":{");
			boolean first = true;
			for (WzObject<?, ?> c : children.values()) {
				if (!first) {
					sb.append(',');
				}
				first = false;
				sb.append(quote(c.getName())).append(':');
				toJson(c, sb, depth + 1, maxDepth);
			}
			sb.append('}');
		}
		sb.append('}');
	}

	private static void walkFind(WzObject<?, ?> node, String path, Pattern pat, String needle,
								 boolean values, int limit, int[] count, List<String> jsonOut) {
		if (limit > 0 && count[0] >= limit) {
			return;
		}
		if (!path.isEmpty() && matches(node.getName(), pat, needle)) {
			emitFind(path, node, null, jsonOut);
			count[0]++;
		}
		if (values && node instanceof WzProperty) {
			WzProperty<?> p = (WzProperty<?>) node;
			if (p.getPropertyType() == WzProperty.Type.STRING || p.getPropertyType() == WzProperty.Type.UOL) {
				Object v = p.getValue();
				if (v != null && matches(v.toString(), pat, needle)) {
					emitFind(path, node, v.toString(), jsonOut);
					count[0]++;
				}
			}
		}
		Map<String, WzObject<?, ?>> children = childrenOf(node);
		if (children != null) {
			for (WzObject<?, ?> c : children.values()) {
				if (limit > 0 && count[0] >= limit) {
					return;
				}
				String cp = path.isEmpty() ? c.getName() : path + "/" + c.getName();
				walkFind(c, cp, pat, needle, values, limit, count, jsonOut);
			}
		}
	}

	private static void emitFind(String path, WzObject<?, ?> node, String valueMatch, List<String> jsonOut) {
		if (jsonOut != null) {
			StringBuilder o = new StringBuilder("{\"path\":").append(quote(path));
			o.append(",\"type\":").append(quote(typeLabel(node)));
			if (valueMatch != null) {
				o.append(",\"value\":").append(quote(valueMatch));
			}
			jsonOut.add(o.append('}').toString());
		} else {
			System.out.println(valueMatch != null
					? path + "  [" + typeLabel(node) + "] = " + valueMatch
					: path + "  [" + typeLabel(node) + "]");
		}
	}

	private static void walkExtract(WzObject<?, ?> node, String path, File base, int[] counts) {
		if (node instanceof WzProperty) {
			WzProperty<?> p = (WzProperty<?>) node;
			if (p.getPropertyType() == WzProperty.Type.CANVAS) {
				PNG png = WzDataTool.getPNG(p, null);
				if (png == null) {
					counts[3]++;
				} else {
					try {
						BufferedImage img = (BufferedImage) png.getImage(false);
						ImageIO.write(img, "png", outFile(base, path, ".png"));
						counts[0]++;
					} catch (Exception e) {
						counts[2]++;
						System.err.println("  png failed: " + path + " (" + e + ")");
					}
				}
			} else if (p.getPropertyType() == WzProperty.Type.SOUND) {
				MP3 mp3 = WzDataTool.getMP3(p, null);
				if (mp3 != null && mp3.getData() != null) {
					try (FileOutputStream fo = new FileOutputStream(outFile(base, path, ".mp3"))) {
						fo.write(mp3.getData());
						counts[1]++;
					} catch (Exception e) {
						counts[2]++;
						System.err.println("  mp3 failed: " + path + " (" + e + ")");
					}
				}
			}
		}
		Map<String, WzObject<?, ?>> children = childrenOf(node);
		if (children != null) {
			for (WzObject<?, ?> c : children.values()) {
				String cp = path.isEmpty() ? safeName(c.getName()) : path + "/" + safeName(c.getName());
				walkExtract(c, cp, base, counts);
			}
		}
	}

	// ---- node helpers -----------------------------------------------------

	private static WzFile open(String wz) {
		if (!new File(wz).isFile()) {
			throw new RuntimeException("wz file not found: " + wz
					+ " (run from the project root, or pass a name like 'Character')");
		}
		return new WzFile(wz);
	}

	private static WzObject<?, ?> require(WzFile file, String path) {
		WzObject<?, ?> node = resolve(file, path);
		if (node == null) {
			System.err.println("path not found: " + path);
			System.exit(2);
		}
		return node;
	}

	private static WzObject<?, ?> resolve(WzFile file, String path) {
		if (path == null || path.isEmpty() || path.equals("/")) {
			return file;
		}
		WzObject<?, ?> cur = file;
		for (String seg : path.split("/")) {
			if (seg.isEmpty()) {
				continue;
			}
			WzObject<?, ?> next = cur.getChild(seg);
			if (next == null) {
				next = cur.getChild(seg + ".img");
			}
			if (next == null) {
				return null;
			}
			cur = next;
		}
		return cur;
	}

	@SuppressWarnings("unchecked")
	private static Map<String, WzObject<?, ?>> childrenOf(WzObject<?, ?> node) {
		return (Map<String, WzObject<?, ?>>) (Map<String, ?>) node.getChildren();
	}

	private static String childJson(WzObject<?, ?> c) {
		StringBuilder sb = new StringBuilder("{\"name\":").append(quote(c.getName()));
		sb.append(",\"type\":").append(quote(typeLabel(c)));
		if (c instanceof WzProperty) {
			sb.append(",\"value\":").append(jsonValue((WzProperty<?>) c));
		}
		return sb.append('}').toString();
	}

	private static String typeLabel(WzObject<?, ?> o) {
		if (o instanceof WzFile) {
			return "WZ";
		}
		if (o instanceof WzDirectory) {
			return "DIR";
		}
		if (o instanceof WzImage) {
			return "IMG";
		}
		if (o instanceof WzProperty) {
			return ((WzProperty<?>) o).getPropertyType().name();
		}
		return o.getClass().getSimpleName();
	}

	private static String valueLabel(WzObject<?, ?> o) {
		if (o instanceof WzImage) {
			return ""; // don't force a full image parse just to count children in a listing
		}
		if (!(o instanceof WzProperty)) {
			Map<String, WzObject<?, ?>> ch = childrenOf(o);
			return ch == null ? "" : "{" + ch.size() + " children}";
		}
		WzProperty<?> p = (WzProperty<?>) o;
		switch (p.getPropertyType()) {
			case CANVAS: {
				Object v = p.getValue();
				if (v instanceof PNG) {
					PNG png = (PNG) v;
					return "canvas " + png.getWidth() + "x" + png.getHeight() + " (fmt " + png.getFormat() + ")";
				}
				return "canvas (no pixel data; use 'extract')";
			}
			case SOUND:
				return p.getValue() instanceof MP3
						? "sound (" + ((MP3) p.getValue()).getData().length + " bytes)"
						: "sound (use 'extract')";
			case SUB_PROPERTY:
			case CONVEX: {
				Map<String, WzProperty<?>> ch = p.getChildren();
				return "{" + (ch == null ? 0 : ch.size()) + " children}";
			}
			case VECTOR: {
				Object v = p.getValue();
				return v instanceof Point ? "(" + ((Point) v).x + ", " + ((Point) v).y + ")" : "vector";
			}
			case NULL:
				return "(null)";
			default:
				return String.valueOf(p.getValue());
		}
	}

	private static String jsonValue(WzProperty<?> p) {
		Object v = p.getValue();
		switch (p.getPropertyType()) {
			case STRING:
			case UOL:
				return v == null ? "null" : quote(v.toString());
			case UNSIGNED_SHORT:
			case COMPRESSED_INTEGER:
			case COMPRESSED_LONG:
				return v == null ? "null" : v.toString();
			case BYTE_FLOAT:
			case DOUBLE: {
				if (v == null) {
					return "null";
				}
				double d = ((Number) v).doubleValue();
				return Double.isNaN(d) || Double.isInfinite(d) ? "null" : v.toString();
			}
			case VECTOR:
				return v instanceof Point ? "{\"x\":" + ((Point) v).x + ",\"y\":" + ((Point) v).y + "}" : "null";
			default:
				return "null"; // NULL, SUB_PROPERTY, CANVAS, SOUND, CONVEX
		}
	}

	private static boolean matches(String s, Pattern pat, String needle) {
		if (s == null) {
			return false;
		}
		return pat != null ? pat.matcher(s).find() : s.toLowerCase().contains(needle);
	}

	// ---- output paths -----------------------------------------------------

	private static File outFile(File base, String path, String ext) throws IOException {
		String[] segs = path.isEmpty() ? new String[]{"node"} : path.split("/");
		File dir = base;
		for (int i = 0; i < segs.length - 1; i++) {
			if (!segs[i].isEmpty()) {
				dir = new File(dir, segs[i]);
			}
		}
		if (!dir.exists() && !dir.mkdirs() && !dir.exists()) {
			throw new IOException("cannot create directory: " + dir);
		}
		String leaf = segs[segs.length - 1];
		return new File(dir, (leaf.isEmpty() ? "node" : leaf) + ext);
	}

	private static String safeName(String s) {
		return s == null ? "node" : s.replaceAll("[\\\\/:*?\"<>|]", "_");
	}

	private static String sanitizePath(String path) {
		StringBuilder b = new StringBuilder();
		for (String s : path.split("/")) {
			if (s.isEmpty()) {
				continue;
			}
			if (b.length() > 0) {
				b.append('/');
			}
			b.append(safeName(s));
		}
		return b.toString();
	}

	// ---- arg parsing ------------------------------------------------------

	private static String firstPositional(List<String> rest) {
		for (int i = 0; i < rest.size(); i++) {
			String a = rest.get(i);
			if (a.startsWith("-")) {
				if (VALUE_OPTS.contains(a)) {
					i++;
				}
				continue;
			}
			return a;
		}
		return null;
	}

	private static String strOpt(List<String> rest, String name, String def) {
		for (int i = 0; i < rest.size() - 1; i++) {
			if (rest.get(i).equals(name)) {
				return rest.get(i + 1);
			}
		}
		return def;
	}

	private static int intOpt(List<String> rest, String name, int def) {
		String s = strOpt(rest, name, null);
		if (s == null) {
			return def;
		}
		try {
			return Integer.parseInt(s);
		} catch (NumberFormatException e) {
			return def;
		}
	}

	private static boolean flag(List<String> rest, String name) {
		return rest.contains(name);
	}

	private static String resolveWz(String arg) {
		if (new File(arg).isFile()) {
			return arg;
		}
		String p = ServerConstants.WZ_DIR + "/" + arg;
		if (new File(p).isFile()) {
			return p;
		}
		if (!arg.toLowerCase().endsWith(".wz")) {
			String p2 = ServerConstants.WZ_DIR + "/" + arg + ".wz";
			if (new File(p2).isFile()) {
				return p2;
			}
		}
		return arg;
	}

	private static String quote(String s) {
		if (s == null) {
			return "null";
		}
		StringBuilder b = new StringBuilder("\"");
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			switch (c) {
				case '"':  b.append("\\\""); break;
				case '\\': b.append("\\\\"); break;
				case '\n': b.append("\\n"); break;
				case '\r': b.append("\\r"); break;
				case '\t': b.append("\\t"); break;
				default:
					if (c < 0x20) {
						b.append(String.format("\\u%04x", (int) c));
					} else {
						b.append(c);
					}
			}
		}
		return b.append('"').toString();
	}

	private static void usage() {
		System.out.println(String.join("\n",
				"WzTool - inspect MapleStory .wz files (reuses jwzlib). Run from the project root.",
				"",
				"  ls      <wz> [path] [--json]                list a node's children",
				"  cat     <wz> <path> [--json]                print a node + its immediate children",
				"  export  <wz> [path] [--depth N] [-o file]   dump a node subtree as JSON",
				"  find    <wz> <pattern> [--under p] [--values] [--regex] [--limit N] [--json]",
				"  extract <wz> [path] [-o dir]                export canvas->PNG and sound->MP3",
				"",
				"  <wz> is a path (wz/Character.wz) or a bare name (Character).",
				"  A path segment also matches with a '.img' suffix appended.",
				"  --json makes ls/cat/find emit machine-readable JSON (export is always JSON).",
				"",
				"Examples:",
				"  WzTool ls Character --json",
				"  WzTool cat Character Accessory/01010001/info --json",
				"  WzTool export Skill 1000/skill -o skill.json",
				"  WzTool find Character icon --under Accessory/01010001.img --json",
				"  WzTool extract Character Accessory/01010001 -o icons"));
	}
}
