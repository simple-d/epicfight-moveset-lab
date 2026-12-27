package dev.simpled.movesetlab.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Pantalla modal de selección con buscador en tiempo real y un filtro opcional (p. ej. "Solo ataques").
 */
public final class SearchSelectScreen extends Screen {
    public record Option(String value, String label, boolean primary) {
        public Option(String value) {
            this(value, value, true);
        }
    }

    private final Screen parent;
    private final List<Option> allOptions;
    private final Consumer<String> onSelect;
    @Nullable private final String filterToggleLabel;
    private boolean primaryOnly;

    private EditBox searchBox;
    private OptionList list;
    private Button filterButton;
    private Button selectButton;

    public SearchSelectScreen(Screen parent, Component title, List<Option> options, Consumer<String> onSelect) {
        this(parent, title, options, null, false, onSelect);
    }

    public SearchSelectScreen(
        Screen parent,
        Component title,
        List<Option> options,
        @Nullable String filterToggleLabel,
        boolean defaultPrimaryOnly,
        Consumer<String> onSelect
    ) {
        super(title);
        this.parent = parent;
        this.allOptions = options;
        this.filterToggleLabel = filterToggleLabel;
        this.primaryOnly = defaultPrimaryOnly;
        this.onSelect = onSelect;
    }

    @Override
    protected void init() {
        int panelW = Math.min(460, this.width - 24);
        int left = (this.width - panelW) / 2;

        int searchW = this.filterToggleLabel != null ? panelW - 134 : panelW;
        this.searchBox = new EditBox(this.font, left, 32, searchW, 20, Component.translatable("movesetlab.gui.search"));
        this.searchBox.setHint(Component.translatable("movesetlab.gui.search_hint"));
        this.searchBox.setResponder(s -> refreshList());
        this.addRenderableWidget(this.searchBox);

        if (this.filterToggleLabel != null) {
            this.filterButton = Button.builder(filterLabel(), b -> {
                this.primaryOnly = !this.primaryOnly;
                b.setMessage(filterLabel());
                refreshList();
            }).bounds(left + searchW + 4, 32, 130, 20).build();
            this.addRenderableWidget(this.filterButton);
        }

        int listTop = 58;
        int listHeight = Math.max(80, this.height - listTop - 38);
        this.list = new OptionList(this.minecraft, panelW, listHeight, listTop, 18);
        this.list.setX(left);
        this.addRenderableWidget(this.list);

        int bottomY = this.height - 28;
        this.selectButton = Button.builder(Component.translatable("movesetlab.gui.select"), b -> confirmSelection())
            .bounds(left, bottomY, (panelW - 8) / 2, 20).build();
        this.addRenderableWidget(this.selectButton);

        this.addRenderableWidget(Button.builder(Component.translatable("movesetlab.gui.cancel"), b -> onClose())
            .bounds(left + (panelW - 8) / 2 + 8, bottomY, (panelW - 8) / 2, 20).build());

        refreshList();
        this.setInitialFocus(this.searchBox);
    }

    private Component filterLabel() {
        return Component.literal((this.primaryOnly ? "[x] " : "[ ] ") + this.filterToggleLabel);
    }

    private void refreshList() {
        if (this.list == null) return;
        String q = this.searchBox == null ? "" : this.searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        String[] tokens = q.isEmpty() ? new String[0] : q.split("\\s+");

        List<Option> filtered = new ArrayList<>();
        for (Option opt : this.allOptions) {
            if (this.primaryOnly && !opt.primary()) continue;
            if (tokens.length > 0) {
                String hay = (opt.value() + " " + opt.label()).toLowerCase(Locale.ROOT);
                boolean ok = true;
                for (String t : tokens) {
                    if (!hay.contains(t)) {
                        ok = false;
                        break;
                    }
                }
                if (!ok) continue;
            }
            filtered.add(opt);
        }
        this.list.replaceOptions(filtered);
        if (this.selectButton != null) {
            this.selectButton.active = this.list.getSelected() != null;
        }
    }

    private void confirmSelection() {
        OptionList.Entry sel = this.list.getSelected();
        if (sel == null) return;
        String val = sel.option.value();
        this.minecraft.setScreen(this.parent);
        this.onSelect.accept(val);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == 257 || keyCode == 335) && this.list != null && this.list.getSelected() != null) {
            confirmSelection();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.render(gg, mouseX, mouseY, partialTick);
        gg.drawCenteredString(this.font, this.title, this.width / 2, 12, 0xFFFFFF);
        if (this.list != null) {
            String count = this.list.children().size() + " / " + this.allOptions.size();
            gg.drawString(this.font, count, this.list.getX() + this.list.getWidth() - this.font.width(count), 14, 0xAAAAAA);
        }
    }

    private final class OptionList extends ObjectSelectionList<OptionList.Entry> {
        private long lastClickMs = 0;
        private String lastClickedVal = null;

        public OptionList(Minecraft mc, int width, int height, int y, int itemHeight) {
            super(mc, width, height, y, itemHeight);
        }

        public void replaceOptions(List<Option> opts) {
            this.clearEntries();
            for (Option o : opts) {
                this.addEntry(new Entry(o));
            }
            this.setScrollAmount(0);
            if (!this.children().isEmpty()) {
                this.setSelected(this.children().get(0));
            }
        }

        @Override
        public int getRowWidth() {
            return this.width - 14;
        }

        @Override
        protected int getScrollbarPosition() {
            return this.getX() + this.width - 6;
        }

        @Override
        public void setSelected(@Nullable Entry entry) {
            super.setSelected(entry);
            if (selectButton != null) selectButton.active = entry != null;
        }

        final class Entry extends ObjectSelectionList.Entry<Entry> {
            final Option option;

            Entry(Option option) {
                this.option = option;
            }

            @Override
            public void render(GuiGraphics gg, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovered, float partialTick) {
                int color = hovered ? 0xFFFF88 : (option.primary() ? 0xFFFFFF : 0xB8C0CC);
                String text = font.plainSubstrByWidth(option.label(), width - 8);
                gg.drawString(font, text, left + 4, top + 4, color);
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                setSelected(this);
                long now = System.currentTimeMillis();
                if (this.option.value().equals(lastClickedVal) && now - lastClickMs < 350) {
                    confirmSelection();
                }
                lastClickedVal = this.option.value();
                lastClickMs = now;
                return true;
            }

            @Override
            public Component getNarration() {
                return Component.literal(option.label());
            }
        }
    }
}
