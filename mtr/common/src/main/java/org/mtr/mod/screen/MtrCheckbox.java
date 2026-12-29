package org.mtr.mod.screen;

import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.network.chat.Component;
import java.util.function.Consumer;

public final class MtrCheckbox extends Checkbox {
	private final Consumer<Boolean> onPress;

	public MtrCheckbox(int x, int y, int width, int height, boolean showMessage, Consumer<Boolean> onPress) {
		this(x, y, width, height, Component.empty(), showMessage, onPress);
	}

	public MtrCheckbox(int x, int y, int width, int height, String message, boolean showMessage, Consumer<Boolean> onPress) {
		this(x, y, width, height, Component.literal(message), showMessage, onPress);
	}

	public MtrCheckbox(int x, int y, int width, int height, Component message, boolean showMessage, Consumer<Boolean> onPress) {
		super(x, y, width, height, message, false, showMessage);
		this.onPress = onPress;
	}

	@Override
	public void onPress() {
		super.onPress();
		onPress.accept(selected());
	}

	public void setChecked(boolean checked) {
		if (checked != selected()) super.onPress();
	}
}
