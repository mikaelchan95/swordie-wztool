/*
 * Minimal standalone replacement for SwordieMS's net.swordie.ms.ServerConstants,
 * providing only the path/version constants that jwzlib and WzTool require.
 *
 * The constant conventions are derived from SwordieMS, which is MIT-licensed
 * (Copyright (c) 2018 The Swordie Authors). MIT is GPL-compatible, so these
 * values are redistributed here as part of this GPL-3.0 work. See CREDITS.md.
 */
package net.swordie.ms;

public final class ServerConstants {

	private ServerConstants() {
	}

	/** Working directory; all WZ/resource paths resolve relative to it. */
	public static final String DIR = System.getProperty("user.dir");

	/** Directory holding the client .wz files (you supply these). */
	public static final String WZ_DIR = DIR + "/wz";

	/** Directory holding supplementary resources such as the optional Data.wz. */
	public static final String RESOURCES_DIR = DIR + "/resources";

	/** WZ encryption/version key used by jwzlib for v2xx clients. */
	public static final short VERSION_FOR_WZ = 777;
}
