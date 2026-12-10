/*
 * Copyright 2026 FrozenBlock
 * This file is part of SubPacks.
 *
 * This program is free software; you can modify it under
 * the terms of version 1 of the FrozenBlock Modding Oasis License
 * as published by FrozenBlock Modding Oasis.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * FrozenBlock Modding Oasis License for more details.
 *
 * You should have received a copy of the FrozenBlock Modding Oasis License
 * along with this program; if not, see <https://github.com/FrozenBlock/Licenses>.
 */

package net.frozenblock.subpacks.impl;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.regex.Pattern;
import org.jetbrains.annotations.Nullable;

public final class ConfigText {
	private static final Pattern NUMBER = Pattern.compile("[+-]?(\\d[\\d_]*)?(\\.\\d[\\d_]*)?([eE][+-]?\\d+)?");
	private static final Pattern HEX = Pattern.compile("[+-]?0[xX][0-9a-fA-F]+");
	public static final String OPTIONS = "options.txt";

	public static void parse(String fileName, String content, Map<String, String> into) {
		final String name = fileName.toLowerCase(Locale.ROOT);
		final String text = !content.isEmpty() && content.charAt(0) == 0xFEFF ? content.substring(1) : content;
		if (name.equals(OPTIONS)) {
			options(text, into);
		} else if (name.endsWith(".toml")) {
			toml(text, into);
		} else if (name.endsWith(".properties")) {
			properties(text, into);
		} else {
			new Cursor(text, false).value("", into);
		}
	}

	public static String number(double value) {
		return value == Math.rint(value) && !Double.isInfinite(value) && Math.abs(value) < 1.0E15D
			? String.valueOf((long) value)
			: String.valueOf(value);
	}

	public static @Nullable String answer(@Nullable Object value) {
		return value == null ? null : normalize(String.valueOf(value));
	}

	public static String normalize(String token) {
		final String bare = token.replace("_", "");
		if (HEX.matcher(bare).matches()) {
			try {
				return String.valueOf(Long.decode(bare));
			} catch (NumberFormatException tooLarge) {
				return token;
			}
		}
		if (!bare.isEmpty() && !bare.equals("+") && !bare.equals("-") && !bare.equals(".") && NUMBER.matcher(bare).matches()) {
			try {
				return number(Double.parseDouble(bare));
			} catch (NumberFormatException notANumber) {
				return token;
			}
		}
		return token;
	}

	private static void properties(String text, Map<String, String> into) {
		final Properties properties = new Properties();
		try {
			properties.load(new StringReader(text));
		} catch (IOException impossible) {
			throw new IllegalStateException(impossible);
		}
		for (String key : properties.stringPropertyNames()) into.putIfAbsent(key, normalize(properties.getProperty(key).trim()));
	}

	private static void options(String text, Map<String, String> into) {
		for (String line : text.split("\\R")) {
			final int colon = line.indexOf(':');
			if (colon <= 0) continue;

			String value = line.substring(colon + 1).trim();
			if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
				try {
					value = JsonParser.parseString(value).getAsString();
				} catch (RuntimeException notJson) {
					value = value.substring(1, value.length() - 1);
				}
			}
			into.putIfAbsent(line.substring(0, colon).trim(), normalize(value));
		}
	}

	private static void toml(String text, Map<String, String> into) {
		final Map<String, Integer> tableArrays = new HashMap<>();
		final String[] lines = text.split("\r?\n", -1);
		String table = "";
		for (int index = 0; index < lines.length; index++) {
			final String line = withoutComment(lines[index]).trim();
			if (line.isEmpty()) continue;

			if (line.startsWith("[[")) {
				final String name = keyPath(line.substring(2, Math.max(2, line.lastIndexOf("]]"))));
				table = join(name, String.valueOf(tableArrays.merge(name, 1, Integer::sum) - 1));
				continue;
			}
			if (line.startsWith("[")) {
				table = keyPath(line.substring(1, Math.max(1, line.lastIndexOf(']'))));
				continue;
			}

			final int equals = outsideQuotes(line, '=');
			if (equals < 0) continue;

			final String key = join(table, keyPath(line.substring(0, equals)));
			final StringBuilder value = new StringBuilder(line.substring(equals + 1).trim());
			final String quotes = value.toString().startsWith("\"\"\"") ? "\"\"\"" : value.toString().startsWith("'''") ? "'''" : null;
			if (quotes != null) {
				final StringBuilder body = new StringBuilder(value.substring(3));
				while (body.indexOf(quotes) < 0 && index + 1 < lines.length) body.append('\n').append(lines[++index]);
				final int end = body.indexOf(quotes);
				into.putIfAbsent(key, (end < 0 ? body.toString() : body.substring(0, end)).stripLeading());
				continue;
			}

			while (depth(value) > 0 && index + 1 < lines.length) value.append(' ').append(withoutComment(lines[++index]).trim());
			new Cursor(value.toString(), true).value(key, into);
		}
	}

	private static String keyPath(String text) {
		final StringBuilder path = new StringBuilder();
		for (String part : splitOutsideQuotes(text.trim())) {
			String key = part.trim();
			if (key.length() >= 2 && (key.charAt(0) == '"' || key.charAt(0) == '\'') && key.charAt(key.length() - 1) == key.charAt(0)) {
				key = key.substring(1, key.length() - 1);
			}
			if (!path.isEmpty()) path.append('.');
			path.append(key);
		}
		return path.toString();
	}

	private static List<String> splitOutsideQuotes(String text) {
		final List<String> parts = new ArrayList<>();
		int start = 0;
		char quote = 0;
		for (int index = 0; index < text.length(); index++) {
			final char character = text.charAt(index);
			if (quote != 0) {
				if (character == quote) quote = 0;
			} else if (character == '"' || character == '\'') {
				quote = character;
			} else if (character == '.') {
				parts.add(text.substring(start, index));
				start = index + 1;
			}
		}
		parts.add(text.substring(start));
		return parts;
	}

	private static int outsideQuotes(String text, char wanted) {
		char quote = 0;
		for (int index = 0; index < text.length(); index++) {
			final char character = text.charAt(index);
			if (quote != 0) {
				if (character == '\\' && quote == '"') {
					index++;
				} else if (character == quote) {
					quote = 0;
				}
			} else if (character == '"' || character == '\'') {
				quote = character;
			} else if (character == wanted) {
				return index;
			}
		}
		return -1;
	}

	private static String withoutComment(String line) {
		final int hash = outsideQuotes(line, '#');
		return hash < 0 ? line : line.substring(0, hash);
	}

	private static int depth(CharSequence text) {
		int depth = 0;
		char quote = 0;
		for (int index = 0; index < text.length(); index++) {
			final char character = text.charAt(index);
			if (quote != 0) {
				if (character == '\\' && quote == '"') {
					index++;
				} else if (character == quote) {
					quote = 0;
				}
			} else if (character == '"' || character == '\'') {
				quote = character;
			} else if (character == '[' || character == '{') {
				depth++;
			} else if (character == ']' || character == '}') {
				depth--;
			}
		}
		return depth;
	}

	private static String join(String path, String key) {
		return path.isEmpty() ? key : key.isEmpty() ? path : path + "." + key;
	}

	// JSON, JSON5, JSONC and TOML values; objects also take '=' for TOML inline tables.
	private static final class Cursor {
		private final String text;
		private final boolean toml;
		private int at;

		Cursor(String text, boolean toml) {
			this.text = text;
			this.toml = toml;
		}

		void value(String path, Map<String, String> into) {
			this.skip();
			if (this.at >= this.text.length()) return;

			final char character = this.text.charAt(this.at);
			if (character == '{') {
				this.object(path, into);
			} else if (character == '[') {
				this.array(path, into);
			} else if (character == '"' || character == '\'') {
				into.putIfAbsent(path, this.string());
			} else {
				final String token = this.bare();
				if (!token.equals("null")) into.putIfAbsent(path, normalize(token));
			}
		}

		private void object(String path, Map<String, String> into) {
			this.at++;
			while (true) {
				this.skip();
				if (this.peek() == '}') {
					this.at++;
					return;
				}

				final char first = this.peek();
				final String key = first == '"' || first == '\'' ? this.string() : this.name();
				this.skip();
				if (this.peek() != ':' && this.peek() != '=') throw this.error("expected ':' after '" + key + "'");

				this.at++;
				this.value(join(path, key), into);
				if (this.separated('}')) return;
			}
		}

		private void array(String path, Map<String, String> into) {
			this.at++;
			int index = 0;
			while (true) {
				this.skip();
				if (this.peek() == ']') {
					this.at++;
					return;
				}

				this.value(join(path, String.valueOf(index++)), into);
				if (this.separated(']')) return;
			}
		}

		private boolean separated(char close) {
			this.skip();
			if (this.peek() == ',') {
				this.at++;
				return false;
			}
			if (this.peek() == close) {
				this.at++;
				return true;
			}
			throw this.error("expected ',' or '" + close + "'");
		}

		private String string() {
			final char quote = this.text.charAt(this.at++);
			final StringBuilder value = new StringBuilder();
			while (this.at < this.text.length()) {
				final char character = this.text.charAt(this.at++);
				if (character == quote) return value.toString();
				if (character != '\\' || (this.toml && quote == '\'')) {
					value.append(character);
					continue;
				}

				if (this.at >= this.text.length()) break;
				final char escaped = this.text.charAt(this.at++);
				switch (escaped) {
					case 'n' -> value.append('\n');
					case 't' -> value.append('\t');
					case 'r' -> value.append('\r');
					case 'b' -> value.append('\b');
					case 'f' -> value.append('\f');
					case 'u' -> {
						if (this.at + 4 > this.text.length()) throw this.error("cut-off \\u escape");
						value.append((char) Integer.parseInt(this.text.substring(this.at, this.at + 4), 16));
						this.at += 4;
					}
					case '\n', '\r' -> {}
					default -> value.append(escaped);
				}
			}
			throw this.error("a string is never closed");
		}

		private String name() {
			final int start = this.at;
			while (this.at < this.text.length()) {
				final char character = this.text.charAt(this.at);
				if (Character.isWhitespace(character) || character == ':' || character == '=' || character == ',' || character == '}') break;
				this.at++;
			}
			if (start == this.at) throw this.error("expected a key");
			return this.text.substring(start, this.at);
		}

		private String bare() {
			final int start = this.at;
			while (this.at < this.text.length()) {
				final char character = this.text.charAt(this.at);
				if (character == ',' || character == '}' || character == ']' || character == '\n' || character == '\r') break;
				if (!this.toml && character == '/' && this.at + 1 < this.text.length()) {
					final char next = this.text.charAt(this.at + 1);
					if (next == '/' || next == '*') break;
				}
				if (character == '#') break;
				this.at++;
			}
			return this.text.substring(start, this.at).trim();
		}

		private void skip() {
			while (this.at < this.text.length()) {
				final char character = this.text.charAt(this.at);
				if (Character.isWhitespace(character)) {
					this.at++;
				} else if (character == '#') {
					this.skipLine();
				} else if (character == '/' && this.at + 1 < this.text.length() && this.text.charAt(this.at + 1) == '/') {
					this.skipLine();
				} else if (character == '/' && this.at + 1 < this.text.length() && this.text.charAt(this.at + 1) == '*') {
					final int end = this.text.indexOf("*/", this.at + 2);
					this.at = end < 0 ? this.text.length() : end + 2;
				} else {
					return;
				}
			}
		}

		private void skipLine() {
			while (this.at < this.text.length() && this.text.charAt(this.at) != '\n') this.at++;
		}

		private char peek() {
			if (this.at >= this.text.length()) throw this.error("the file ends early");
			return this.text.charAt(this.at);
		}

		private IllegalArgumentException error(String message) {
			final int line = (int) this.text.substring(0, Math.min(this.at, this.text.length())).chars().filter(c -> c == '\n').count() + 1;
			return new IllegalArgumentException(message + (this.toml ? "" : " on line " + line));
		}
	}

	private ConfigText() {}
}
