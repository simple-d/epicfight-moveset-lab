package dev.simpled.movesetlab.client.gui;

import dev.simpled.movesetlab.client.ClientEvents;
import dev.simpled.movesetlab.data.MovesetDraft;
import dev.simpled.movesetlab.data.MovesetExtractor;
import dev.simpled.movesetlab.data.MovesetStorage;
import dev.simpled.movesetlab.network.C2SApplyMoveset;
import dev.simpled.movesetlab.network.C2SResetMoveset;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.item.CapabilityItem;
import yesman.epicfight.world.capabilities.item.WeaponTypeReloadListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Selector rápido (Quick Swap) para cambiar al vuelo el moveset del arma que llevas en la mano
 * entre tus borradores JSON y todos los presets de armas de Epic Fight / addons, sin recargar Minecraft.
 */
public final class QuickSwapScreen extends Screen {
    private enum Kind { DRAFT, PRESET }
    private record Choice(Kind kind, String id, String label) {}

    private final List<Choice> allChoices = new ArrayList<>();
    private String heldItemId = "";
    private String heldItemName = "";

    private EditBox searchBox;
    private ChoiceList list;
    private Button applyBtn, editBtn;
    private boolean draftsOnly = false;
    private String status = "";
    private int statusColor = 0xCCCCCC;

    public QuickSwapScreen() {
        super(Component.translatable("movesetlab.quickswap.title"));
    }

    @Override
    protected void init() {
        if (this.minecraft.player != null) {
            ItemStack held = this.minecraft.player.getMainHandItem();
            if (!held.isEmpty()) {
                this.heldItemId = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
                this.heldItemName = held.getHoverName().getString();
            } else {
                this.heldItemId = "";
                this.heldItemName = "";
            }
        }

        rebuildChoices();

        int panelW = Math.min(460, this.width - 24);
        int left = (this.width - panelW) / 2;

        int searchW = panelW - 124;
        this.searchBox = new EditBox(this.font, left, 38, searchW, 20, Component.translatable("movesetlab.gui.search"));
        this.searchBox.setHint(Component.translatable("movesetlab.gui.search_hint"));
        this.searchBox.setResponder(s -> refreshList());
        this.addRenderableWidget(this.searchBox);

        this.addRenderableWidget(Button.builder(filterLabel(), b -> {
            this.draftsOnly = !this.draftsOnly;
            b.setMessage(filterLabel());
            refreshList();
        }).bounds(left + searchW + 4, 38, 120, 20).build());

        int listTop = 64;
        int listH = Math.max(80, this.height - listTop - 44);
        this.list = new ChoiceList(this.minecraft, panelW, listH, listTop, 18);
        this.list.setX(left);
        this.addRenderableWidget(this.list);

        int bottomY = this.height - 26;
        int gap = 4;
        int bw = (panelW - gap * 3) / 4;
        int bx = left;

        this.applyBtn = Button.builder(Component.translatable("movesetlab.quickswap.apply"), b -> applySelected(true))
            .bounds(bx, bottomY, bw, 20).build();
        this.addRenderableWidget(this.applyBtn);
        bx += bw + gap;

        this.editBtn = Button.builder(Component.translatable("movesetlab.quickswap.edit"), b -> openInEditor())
            .bounds(bx, bottomY, bw, 20).build();
        this.addRenderableWidget(this.editBtn);
        bx += bw + gap;

        this.addRenderableWidget(Button.builder(Component.translatable("movesetlab.btn.reset"), b -> {
            if (this.heldItemId.isEmpty()) {
                setStatus("Sostén un arma en la mano principal.", 0xFFCC66);
                return;
            }
            PacketDistributor.sendToServer(new C2SResetMoveset(this.heldItemId));
            this.onClose();
        }).bounds(bx, bottomY, bw, 20).build());
        bx += bw + gap;

        this.addRenderableWidget(Button.builder(Component.translatable("movesetlab.btn.close"), b -> onClose())
            .bounds(bx, bottomY, bw, 20).build());

        refreshList();
        this.setInitialFocus(this.searchBox);
    }

    private Component filterLabel() {
        return Component.literal((this.draftsOnly ? "[x] " : "[ ] ") + "Solo borradores");
    }

    private void rebuildChoices() {
        this.allChoices.clear();
        for (String d : MovesetStorage.listDrafts()) {
            this.allChoices.add(new Choice(Kind.DRAFT, d, "[DRAFT] " + d));
        }
        for (SearchSelectScreen.Option opt : RegistryCatalog.weaponTypePresets()) {
            this.allChoices.add(new Choice(Kind.PRESET, opt.value(), opt.label()));
        }
    }

    private void refreshList() {
        if (this.list == null) return;
        String q = this.searchBox == null ? "" : this.searchBox.getValue().trim().toLowerCase(Locale.ROOT);
        String[] tokens = q.isEmpty() ? new String[0] : q.split("\\s+");

        List<Choice> filtered = new ArrayList<>();
        for (Choice c : this.allChoices) {
            if (this.draftsOnly && c.kind() != Kind.DRAFT) continue;
            if (tokens.length > 0) {
                String hay = (c.id() + " " + c.label()).toLowerCase(Locale.ROOT);
                boolean ok = true;
                for (String t : tokens) {
                    if (!hay.contains(t)) {
                        ok = false;
                        break;
                    }
                }
                if (!ok) continue;
            }
            filtered.add(c);
        }
        this.list.replaceChoices(filtered);
        updateButtonState();
    }

    private void updateButtonState() {
        boolean hasSel = this.list != null && this.list.getSelected() != null;
        if (this.applyBtn != null) this.applyBtn.active = hasSel && !this.heldItemId.isEmpty();
        if (this.editBtn != null) this.editBtn.active = hasSel;
    }

    private void applySelected(boolean closeOnSuccess) {
        if (this.heldItemId.isEmpty()) {
            setStatus("Sostén un arma en la mano principal para cambiarle el moveset.", 0xFFCC66);
            return;
        }
        ChoiceList.Entry entry = this.list.getSelected();
        if (entry == null) return;
        Choice c = entry.choice;
        try {
            if (c.kind() == Kind.DRAFT) {
                MovesetDraft draft = MovesetStorage.loadDraft(c.id());
                draft.item = this.heldItemId;
                CompoundTag wt = MovesetExtractor.weaponTypeTag(draft);
                CompoundTag ic = MovesetExtractor.itemCapabilityTag(draft);
                PacketDistributor.sendToServer(new C2SApplyMoveset(this.heldItemId, wt, ic));
                ClientEvents.setSessionDraft(draft);
            } else {
                // Preset directo de Epic Fight / addon
                CompoundTag emptyType = new CompoundTag();
                CompoundTag itemCap = new CompoundTag();
                itemCap.putString("type", c.id());
                PacketDistributor.sendToServer(new C2SApplyMoveset(this.heldItemId, emptyType, itemCap));
            }
            if (closeOnSuccess) {
                this.onClose();
            } else {
                setStatus("Aplicado " + c.id() + " a " + this.heldItemId, 0x88FFAA);
            }
        } catch (Exception e) {
            setStatus("Error: " + e.getMessage(), 0xFF6666);
        }
    }

    private void openInEditor() {
        ChoiceList.Entry entry = this.list.getSelected();
        if (entry == null) return;
        Choice c = entry.choice;
        try {
            MovesetDraft draft;
            if (c.kind() == Kind.DRAFT) {
                draft = MovesetStorage.loadDraft(c.id());
                if (!this.heldItemId.isEmpty()) draft.item = this.heldItemId;
            } else {
                // Construye el preset temporalmente sobre el item en mano (o espada de hierro) y lo extrae al borrador editable
                ItemStack refStack = (this.minecraft.player != null && !this.minecraft.player.getMainHandItem().isEmpty())
                    ? this.minecraft.player.getMainHandItem()
                    : new ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
                var fn = WeaponTypeReloadListener.get(c.id());
                if (fn != null) {
                    CapabilityItem built = fn.apply(refStack.getItem()).build();
                    CapabilityItem prev = EpicFightCapabilities.ITEM_CAPABILITY_PROVIDER.get(refStack.getItem());
                    try {
                        EpicFightCapabilities.ITEM_CAPABILITY_PROVIDER.put(refStack.getItem(), built);
                        draft = MovesetExtractor.fromItemStack(refStack, EpicFightCapabilities.getLocalPlayerPatch(this.minecraft.player));
                    } finally {
                        EpicFightCapabilities.ITEM_CAPABILITY_PROVIDER.put(refStack.getItem(), prev);
                    }
                    draft.name = MovesetExtractor.sanitizeName(c.id().replace(':', '_') + "_edit");
                    draft.typeId = "movesetlab:" + draft.name;
                } else {
                    draft = MovesetDraft.createDefault();
                }
            }
            ClientEvents.setSessionDraft(draft);
            this.minecraft.setScreen(new MovesetEditorScreen(draft));
        } catch (Exception e) {
            setStatus("No se pudo abrir en el editor: " + e.getMessage(), 0xFF6666);
        }
    }

    private void setStatus(String msg, int color) {
        this.status = msg;
        this.statusColor = color;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if ((keyCode == 257 || keyCode == 335) && this.list != null && this.list.getSelected() != null) {
            applySelected(true);
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void render(GuiGraphics gg, int mouseX, int mouseY, float partialTick) {
        super.render(gg, mouseX, mouseY, partialTick);
        gg.drawCenteredString(this.font, this.title, this.width / 2, 10, 0xFFFFFF);
        String target = this.heldItemId.isEmpty()
            ? "Mano principal vacía — sostén un arma para aplicar"
            : "Arma en mano: " + this.heldItemName + " (" + this.heldItemId + ")";
        gg.drawCenteredString(this.font, target, this.width / 2, 24, this.heldItemId.isEmpty() ? 0xFF8888 : 0x88FFAA);

        if (!this.status.isEmpty()) {
            gg.drawCenteredString(this.font, this.status, this.width / 2, this.height - 40, this.statusColor);
        }
    }

    private final class ChoiceList extends ObjectSelectionList<ChoiceList.Entry> {
        private long lastClickMs = 0;
        private String lastClickedKey = null;

        public ChoiceList(Minecraft mc, int width, int height, int y, int itemHeight) {
            super(mc, width, height, y, itemHeight);
        }

        public void replaceChoices(List<Choice> items) {
            this.clearEntries();
            for (Choice c : items) this.addEntry(new Entry(c));
            this.setScrollAmount(0);
            if (!this.children().isEmpty()) this.setSelected(this.children().get(0));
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
            updateButtonState();
        }

        final class Entry extends ObjectSelectionList.Entry<Entry> {
            final Choice choice;

            Entry(Choice choice) {
                this.choice = choice;
            }

            @Override
            public void render(GuiGraphics gg, int index, int top, int left, int width, int height, int mouseX, int mouseY, boolean hovered, float partialTick) {
                int color = hovered ? 0xFFFF88 : (choice.kind() == Kind.DRAFT ? 0x88FFAA : 0xDDE6F0);
                String text = font.plainSubstrByWidth(choice.label(), width - 8);
                gg.drawString(font, text, left + 4, top + 4, color);
            }

            @Override
            public boolean mouseClicked(double mouseX, double mouseY, int button) {
                setSelected(this);
                String key = choice.kind() + ":" + choice.id();
                long now = System.currentTimeMillis();
                if (key.equals(lastClickedKey) && now - lastClickMs < 350) {
                    applySelected(true);
                }
                lastClickedKey = key;
                lastClickMs = now;
                return true;
            }

            @Override
            public Component getNarration() {
                return Component.literal(choice.label());
            }
        }
    }
}
