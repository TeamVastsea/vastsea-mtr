package org.mtr.mod.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Native edit box with the input normalization used by MTR's configuration screens. */
public final class ValidatedEditBox extends EditBox {

	private final int maxLength;
	private final TextCase textCase;
	@Nullable
	private final Pattern excludedCharacters;
	@Nullable
	private final String placeholder;
	private boolean normalizing;
	private Consumer<String> onChange = value -> {};

	public ValidatedEditBox(int x, int y, int width, int height, int maxLength, TextCase textCase, @Nullable String filter, @Nullable String placeholder) {
		super(Minecraft.getInstance().font, x, y, width, height, Component.empty());
		this.maxLength = maxLength;
		this.textCase = textCase;
		this.excludedCharacters = filter == null || filter.isEmpty() ? null : Pattern.compile(filter);
		this.placeholder = placeholder;
		setMaxLength(Integer.MAX_VALUE);
		super.setResponder(this::normalize);
		setSuggestion(placeholder);
	}

	@Override
	public void setResponder(Consumer<String> responder) {
		onChange = responder;
	}

	private void normalize(String value) {
		if (normalizing) return;
		String normalized = switch (textCase) {
			case DEFAULT -> value;
			case UPPER -> value.toUpperCase(Locale.ENGLISH);
			case LOWER -> value.toLowerCase(Locale.ENGLISH);
		};
		if (excludedCharacters != null) normalized = excludedCharacters.matcher(normalized).replaceAll("");
		if (normalized.length() > maxLength) normalized = normalized.substring(0, maxLength);
		if (!normalized.equals(value)) {
			normalizing = true;
			try {
				setValue(normalized);
			} finally {
				normalizing = false;
			}
		}
		setSuggestion(normalized.isEmpty() ? placeholder : null);
		onChange.accept(normalized);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (!visible || !isMouseOver(mouseX, mouseY)) {
			setFocused(false);
			return false;
		}
		if (button == 1) setValue("");
		return super.mouseClicked(mouseX, mouseY, 0);
	}

	public enum TextCase {
		DEFAULT, UPPER, LOWER
	}
}
