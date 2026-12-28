package org.mtr.mod.screen;

import gg.essential.elementa.components.ScrollComponent;
import gg.essential.elementa.components.input.UITextInput;
import kotlin.Unit;
import org.mtr.core.data.NameColorDataBase;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;

public abstract class EditNameColorScreenBase<T extends NameColorDataBase> extends ElementaFormScreen {

	protected final T data;
	private final TranslationProvider.TranslationHolder nameKey, colorKey;
	private UITextInput nameInput;
	private int selectedColor;

	public EditNameColorScreenBase(T data, TranslationProvider.TranslationHolder nameKey, TranslationProvider.TranslationHolder colorKey, ScreenExtension previousScreenExtension) {
		super(previousScreenExtension);
		this.data = data;
		this.nameKey = nameKey;
		this.colorKey = colorKey;
		selectedColor = data.getColor();
	}

	protected final ScrollComponent buildNameTab() {
		final ScrollComponent page = addTab(IGui.formatStationName(IGui.textOrUntitled(data.getName())), GENERAL_ICON);
		nameInput = labeledField(page, nameKey.getString(), data.getName());
		nameInput.onUpdate(name -> {
			setTabTitle(0, IGui.formatStationName(IGui.textOrUntitled(name)));
			return Unit.INSTANCE;
		});
		colorTab(colorKey.getString(), selectedColor, color -> selectedColor = color);
		return page;
	}

	protected void saveData() {
		if (nameInput != null) data.setName(nameInput.getText());
		data.setColor(selectedColor);
	}

	@Override
	public void onClose2() {
		saveData();
		super.onClose2();
	}
}
