package org.mtr.mod.ui;

import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.mapper.ResourceManagerHelper;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Font;
import java.io.*;
import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Immutable decoded pack resources, shared by every page of a single reload. */
final class UiAssets {
	private static final long MAX_BYTES = 64L << 20;
	private final Map<String, Object> resources = new HashMap<>();
	private long bytes;
	private final BiConsumer<String, Consumer<InputStream>> reader;

	UiAssets() {
		this((id, consumer) -> ResourceManagerHelper.readResource(new Identifier(id), consumer));
	}

	UiAssets(BiConsumer<String, Consumer<InputStream>> reader) {
		this.reader = reader;
	}

	Object get(String id, boolean font) {
		final String key = (font ? "font:" : "image:") + id;
		Object resource = resources.get(key);
		if (resource != null) return resource;
		if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || id.contains("..") || resources.size() >= 128) {
			throw new IllegalArgumentException("Invalid UI asset " + id);
		}
		final Object[] loaded = {null};
		reader.accept(id, input -> {
			try {
				final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
				final byte[] chunk = new byte[8192];
				int length;
				while ((length = input.read(chunk)) != -1) {
					if (buffer.size() + length > (font ? 32 << 20 : 8 << 20)) throw new IOException("UI asset too large");
					buffer.write(chunk, 0, length);
				}
				try (ByteArrayInputStream stream = new ByteArrayInputStream(buffer.toByteArray())) {
					if (font) {
						if (bytes + buffer.size() > MAX_BYTES) throw new IOException("UI asset budget exceeded");
						loaded[0] = Font.createFont(Font.TRUETYPE_FONT, stream);
						bytes += buffer.size();
					} else {
						try (ImageInputStream imageInput = ImageIO.createImageInputStream(stream)) {
							final Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
							if (!readers.hasNext()) throw new IOException("Unknown image format");
							final ImageReader reader = readers.next();
							try {
								reader.setInput(imageInput);
								final long size = 4L * reader.getWidth(0) * reader.getHeight(0);
								if (size <= 0 || size > 16L << 20 || bytes + size > MAX_BYTES) throw new IOException("UI image budget exceeded");
								loaded[0] = reader.read(0);
								bytes += size;
							} finally {
								reader.dispose();
							}
						}
					}
				}
			} catch (Exception e) {
				throw new IllegalArgumentException("Could not load UI asset " + id, e);
			}
		});
		resource = loaded[0];
		if (resource == null) throw new IllegalArgumentException("Missing UI asset " + id);
		resources.put(key, resource);
		return resource;
	}
}
